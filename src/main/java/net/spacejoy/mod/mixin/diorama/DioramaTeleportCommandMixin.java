package net.spacejoy.mod.mixin.diorama;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.spacejoy.mod.network.SpaceJoyClientNetwork;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 Diorama 地图上的「传送」按钮改走 {@code /sjwp}。
 *
 * <p>Diorama 自己拼的是 {@code Settings.teleportCommand}（默认 {@code tp @s {x} {y} {z}}），
 * 跨维度时再套一层 {@code execute in <dim> run}。它的按钮亮不亮由 {@code canTeleport()}
 * 决定 —— 后者看的是服务端有没有下发那条命令的第一个词。
 *
 * <p>这里拦的是<b>读取</b>而不是改配置值：{@code teleportCommand} 是会被
 * {@code Settings.save()} 写回玩家 Diorama 配置文件的字段，改内存等于污染玩家的设置，
 * 和 Xaero 那条混入是同一个理由。
 *
 * <p>三个注入点：
 * <ul>
 *   <li>{@code canTeleport()} —— 服务端没有 {@code /sjwp} 时让按钮变灰；</li>
 *   <li>{@code canTeleport(String)} —— 绕开它「跨维度必须是原版 tp」那条判断；</li>
 *   <li>{@code teleport(...)} —— 真正发出去的换成 {@code /sjwp}。</li>
 * </ul>
 *
 * <p>接管条件除了本模组的配置开关，还要求「服务端真的注册了 {@code /sjwp}」：
 * 没装 SpaceJoyMod 的服务器上把按钮点亮、点下去发一条不存在的命令，比不接管更糟。
 */
@Mixin(targets = "dev.diorama.waypoint.Waypoints", remap = false)
public class DioramaTeleportCommandMixin {

    @Inject(method = "canTeleport()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void spacejoy$canTeleport(CallbackInfoReturnable<Boolean> cir) {
        if (spacejoy$takeover()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "canTeleport(Ljava/lang/String;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void spacejoy$canTeleportTo(String dimension, CallbackInfoReturnable<Boolean> cir) {
        if (spacejoy$takeover()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "teleport(Ljava/lang/String;III)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void spacejoy$teleport(String dimension, int x, int y, int z, CallbackInfo ci) {
        if (!spacejoy$takeover()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        // 维度不写进命令：/sjwp 先按当前维度找，找不到再按「任意维度」找一遍，
        // 跨维度自然就落到目标维度上。和 Xaero 那条接管用的是同一个形状。
        player.connection.sendCommand("sjwp " + x + " " + y + " " + z);
        ci.cancel();
    }

    /**
     * 接管条件：本模组接管了路径点 + 服务端确实有 {@code /sjwp}。
     *
     * <p>和 Xaero 那条一样只看「路径点接管是否生效」，不另设开关：两条地图的传送按钮
     * 走同一条判定，玩家在一个地方关掉接管，另一个地方也不会偷偷留着绕过校验的后门。
     *
     * <p>{@code getCommands()} 只在连上服务器后才非 null，进世界前按钮本来就不可用，
     * 这里顺带把它挡掉。
     */
    private static boolean spacejoy$takeover() {
        if (!SpaceJoyClientNetwork.waypointsHandled()) {
            return false;
        }
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.getCommands().getRoot().getChild("sjwp") != null;
    }
}
