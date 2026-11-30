package net.spacejoy.mod.network;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import org.jetbrains.annotations.Nullable;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.compat.SwthbCompat;
import net.spacejoy.mod.config.SpaceJoyServerConfig;
import net.spacejoy.mod.network.SpaceJoyPackets.ConfigC2S;
import net.spacejoy.mod.network.SpaceJoyPackets.ConfigS2C;
import net.spacejoy.mod.network.SpaceJoyPackets.StatusRequestC2S;
import net.spacejoy.mod.network.SpaceJoyPackets.WaypointC2S;

/**
 * 服务端侧：注册自定义包、配置广播、路径点登记，以及 {@code /sjwp} 传送命令。
 *
 * <p>安全模型：配置改动 {[@code ConfigC2S]} 在服务端用 {@code PlayerList.isOp} 重新鉴权，
 * 客户端 GUI 的置灰只是显示；{@code /sjwp} 不放 OP，但只在「坐标已登记过」时才传送，
 * 非 OP 手敲任意坐标也传不了（表里没有）。OP 不受登记表约束：他们本来就有 {@code /tp}。
 */
public final class SpaceJoyNetwork {
    private SpaceJoyNetwork() {
    }

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(ConfigC2S.TYPE, ConfigC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(WaypointC2S.TYPE, WaypointC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(StatusRequestC2S.TYPE, StatusRequestC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ConfigS2C.TYPE, ConfigS2C.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(ConfigC2S.TYPE, SpaceJoyNetwork::onConfig);
        ServerPlayNetworking.registerGlobalReceiver(WaypointC2S.TYPE, SpaceJoyNetwork::onWaypoint);
        ServerPlayNetworking.registerGlobalReceiver(StatusRequestC2S.TYPE, SpaceJoyNetwork::onStatusRequest);

        // 玩家进服：下发当前权威配置 + 这个人能不能改（OP）。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.player;
            if (p != null) {
                ServerPlayNetworking.send(p, SpaceJoyServerConfig.snapshot(isOp(server, p)));
            }
        });

        CommandRegistrationCallback.EVENT.register(SpaceJoyNetwork::registerCommands);
    }

    private static boolean isOp(MinecraftServer server, ServerPlayer player) {
        return server.getPlayerList().isOp(player.nameAndId());
    }

    /**
     * 路径点传送是否对这名玩家放行。
     *
     * <p>「关闭」只应该挡住普通玩家 —— 它存在的理由是防止非 OP 借路径点绕过传送限制。
     * OP 本来就有 {@code /tp}，单人世界的房主更是整台服务器的主人，对他们关掉等于
     * 把一个自己给自己设的便利开关锁死。所以这里放行两类人：
     * <ul>
     *   <li>配置开着：所有人（原语义）；</li>
     *   <li>配置关着：OP，以及单人游戏。</li>
     * </ul>
     *
     * <p>单人判断走 {@code MinecraftServer#isSingleplayer}，不用「玩家人数为 1」——
     * 局域网开放给一个人玩的时候人数也是 1，但那是正经的多人环境，不该顺带放开。
     */
    private static boolean waypointAllowed(ServerPlayer player) {
        if (SpaceJoyServerConfig.isWaypointEnabled()) {
            return true;
        }
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return false;
        }
        return server.isSingleplayer() || isOp(server, player);
    }

    /**
     * 主动把「当前这个人的权限快照」推给他。
     *
     * <p>由 {@code PlayerListOpSyncMixin} 在 {@code /op}、{@code /deop} 之后调用，
     * 也让客户端打开配置界面时的那次查询复用同一条路径。
     */
    public static void pushStatus(MinecraftServer server, ServerPlayer player) {
        ServerPlayNetworking.send(player, SpaceJoyServerConfig.snapshot(isOp(server, player)));
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher,
                                         CommandBuildContext buildContext,
                                         Commands.CommandSelection selection) {
        dispatcher.register(Commands.literal("sjwp")
                .then(Commands.argument("coords", StringArgumentType.greedyString())
                        .executes(SpaceJoyNetwork::executeSjwp)));
    }

    /** 收到 GUI 的配置改动：只在服务端确认是 OP 才写，写完广播给所有人。 */
    private static void onConfig(ConfigC2S payload, ServerPlayNetworking.Context ctx) {
        MinecraftServer server = ctx.server();
        ServerPlayer player = ctx.player();
        if (!isOp(server, player)) {
            player.sendSystemMessage(Component.literal("§c只有管理员能修改服务端设置"));
            // 顺手把真实权限推回去：客户端手里的「我是 OP」可能是进服时那份旧快照，
            // 界面会立刻按新状态置灰，不用等玩家关掉重开。
            ServerPlayNetworking.send(player, SpaceJoyServerConfig.snapshot(false));
            return;
        }
        SpaceJoyServerConfig.set(payload.key(), payload.value());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, SpaceJoyServerConfig.snapshot(isOp(server, p)));
        }
    }

    /** 客户端打开配置界面时来问一次：按当前连接重新查 OP，把最新快照推回去。 */
    private static void onStatusRequest(StatusRequestC2S payload, ServerPlayNetworking.Context ctx) {
        pushStatus(ctx.server(), ctx.player());
    }

    /** 客户端建点/删点时同步登记表；不需要 OP（跟 /sethome 一样，登记自己的点）。 */
    private static void onWaypoint(WaypointC2S payload, ServerPlayNetworking.Context ctx) {
        ServerPlayer player = ctx.player();
        if (!waypointAllowed(player)) {
            return; // 开关关掉时，非 OP 不登记
        }
        String uuid = player.getUUID().toString();
        if ("add".equals(payload.op())) {
            SpaceJoyServerConfig.addWaypoint(uuid, payload.dimension(),
                    payload.x(), payload.y(), payload.z());
        } else if ("del".equals(payload.op())) {
            SpaceJoyServerConfig.removeWaypoint(uuid, payload.dimension(),
                    payload.x(), payload.y(), payload.z());
        }
    }

    /** Xaero 路径点传送实际执行的命令：只认表里登记过的坐标。 */
    private static int executeSjwp(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer();
        if (player == null) {
            src.sendFailure(Component.literal("只有玩家能用这条命令"));
            return 0;
        }
        if (!waypointAllowed(player)) {
            player.sendSystemMessage(Component.literal("§c服务端已关闭路径点传送"));
            return 0;
        }
        String[] parts = StringArgumentType.getString(ctx, "coords").trim().split("\\s+");
        if (parts.length < 3) {
            player.sendSystemMessage(Component.literal("§c用法：/sjwp <x> <y> <z> [yaw] [维度]"));
            return 0;
        }
        double x;
        double y;
        double z;
        float yaw = player.getYRot();
        String explicitDim = null;
        try {
            x = Double.parseDouble(parts[0]);
            y = Double.parseDouble(parts[1]);
            z = Double.parseDouble(parts[2]);
            // 第 4 段是 yaw、第 5 段是维度；也允许省掉 yaw 把维度直接写在第 4 段。
            if (parts.length >= 4) {
                if (isNumber(parts[3])) {
                    yaw = Float.parseFloat(parts[3]);
                    if (parts.length >= 5) {
                        explicitDim = parts[4];
                    }
                } else {
                    explicitDim = parts[3];
                }
            }
        } catch (NumberFormatException e) {
            player.sendSystemMessage(Component.literal("§c坐标不是数字"));
            return 0;
        }
        String currentDim = player.level().dimension().identifier().toString();
        boolean op = isOp(src.getServer(), player);
        String targetDim;
        if (explicitDim != null) {
            // 指定维度等于跳过登记表，只有 OP 能这么用。
            if (!op) {
                player.sendSystemMessage(Component.literal("§c只有管理员能指定传送维度"));
                return 0;
            }
            targetDim = normalizeDimension(explicitDim);
            if (targetDim == null) {
                player.sendSystemMessage(Component.literal("§c无效的维度：" + explicitDim));
                return 0;
            }
        } else {
            // 先按当前维度查，再按「不限维度」查一次：登记时拿不到维度会写成通配。
            targetDim = SpaceJoyServerConfig.findWaypointDimension(
                    player.getUUID().toString(), currentDim, x, y, z);
            if (targetDim == null) {
                targetDim = SpaceJoyServerConfig.findWaypointDimension(
                        player.getUUID().toString(), null, x, y, z);
            }
            if (targetDim == null) {
                // OP 本来就有 /tp，登记表对他们只是「省事的入口」，不该反过来变成限制。
                if (!op) {
                    player.sendSystemMessage(Component.literal("§c这个坐标没有登记过的路径点（先在地图上建一个路径点）"));
                    return 0;
                }
                // 表外坐标没有维度信息，只能落在当前维度。
                targetDim = currentDim;
                player.sendSystemMessage(Component.literal("§7该坐标未登记，以管理员权限直接传送"));
            }
        }
        // 目标世界：同维度就留在原地，否则跨维度传送。
        ResourceKey<Level> targetKey = ResourceKey.create(Registries.DIMENSION,
                Identifier.parse(targetDim));
        ServerLevel targetLevel = player.level().getServer().getLevel(targetKey);
        if (targetLevel == null) {
            player.sendSystemMessage(Component.literal("§c找不到维度 " + targetDim + "（未加载或已移除）"));
            return 0;
        }
        // 先记返回点再传送：和 /home、/warp 的顺序一致，否则 /back 拿不到「之前的位置」。
        if (CompatFlags.SWTHB_LOADED) {
            SwthbCompat.saveBackPoint(player);
        }
        TeleportTransition transition = new TeleportTransition(targetLevel,
                new Vec3(x, y, z), player.getDeltaMovement(), yaw, player.getXRot(),
                TeleportTransition.DO_NOTHING);
        Runnable onArrived = () -> player.sendSystemMessage(Component.literal("§a已传送到路径点"));
        if (CompatFlags.SWTHB_LOADED) {
            // 走它的通道：传送延时这些设置对路径点一样生效，落地后才提示。
            SwthbCompat.teleport(player, transition, onArrived);
        } else {
            player.teleport(transition);
            onArrived.run();
        }
        return 1;
    }

    private static boolean isNumber(String s) {
        try {
            Float.parseFloat(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * 把命令里写的维度变成完整 id，允许 {@code overworld}/{@code nether}/{@code end} 简写。
     *
     * @return 合法 id；写坏了返回 {@code null}
     */
    private static @Nullable String normalizeDimension(String raw) {
        String s = raw.trim();
        String lower = s.toLowerCase(java.util.Locale.ROOT);
        switch (lower) {
            case "overworld", "主世界" -> {
                return Level.OVERWORLD.identifier().toString();
            }
            case "nether", "下界" -> {
                return Level.NETHER.identifier().toString();
            }
            case "end", "末地" -> {
                return Level.END.identifier().toString();
            }
            default -> {
            }
        }
        if (lower.indexOf(':') < 0) {
            s = "minecraft:" + lower;
        }
        try {
            return Identifier.parse(s).toString();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
