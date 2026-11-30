package net.spacejoy.mod.mixin;

import java.util.List;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import net.spacejoy.mod.SpaceJoyMod;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * 让「修别的模组」的混入只在对应模组存在时才加载。
 *
 * <p>Mixin 在目标类不存在时会直接抛 {@code ClassNotFoundException} 把游戏带崩，
 * 而这些都是可选依赖（{@code fabric.mod.json} 里只写在 {@code suggests}）。
 * 与其给每个混入都配一个 {@code required: false} 的独立 config，不如在这里统一判断 ——
 * 也顺便让「模组装了但用户在配置里关掉了这项修复」时不激活混入。
 */
public final class SpaceJoyMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> IRIS_MIXINS = Set.of(
            "net.spacejoy.mod.mixin.MixinMinecraftIrisDimSwitch",
            "net.spacejoy.mod.mixin.MixinPipelineManagerRebuildGuard"
    );
    private static final String POLYMER_JEI_MIXIN = "net.spacejoy.mod.mixin.PolymerJeiCompatibilityMixin";
    /**
     * TaCZ 的 {@code DataHolder.dataMap} 是裸 {@code HashMap}，服务端 tick 线程和实体 NBT 读写线程
     * 会同时碰它，装了 c2me 之后必撞 {@code ConcurrentModificationException}。
     * 这是唯一一组挂在非 client 环境下的软依赖混入 —— 崩溃发生在 Integrated Server 线程，
     * 只修客户端等于没修。整包一起判，新增混入不用再改这里。
     */
    private static final String TACZ_MIXIN_PACKAGE = "net.spacejoy.mod.mixin.tacz.";
    /**
     * 自由相机在装了 Sodium 时需要额外把相机停留过的区块标脏 ——
     * Sodium 自己接管了可见区块的选取，原版那条 path 不走了。
     */
    private static final String SODIUM_FREE_CAMERA_MIXIN =
            "net.spacejoy.mod.mixin.freecam.MixinLevelRendererFreeCameraSodium";
    /** Xaero 小地图没装时，路径点登记混入连目标类都不存在，必须跳过。整包一起判，同包新增混入不用再改这里。 */
    private static final String XAERO_MIXIN_PACKAGE = "net.spacejoy.mod.mixin.xaero.";
    /**
     * BuffMobs 状态表裁剪要直接读写 {@code BuffMobsWorldData} 的私有 {@code mobStates}，
     * 没装 buffmobs 时目标类根本不存在。整包一起判，将来加同包混入不用再改这里。
     */
    private static final String BUFFMOBS_MIXIN_PACKAGE = "net.spacejoy.mod.mixin.buffmobs.";
    /**
     * Unbound 的 Create 兼容配方修复：把「失配的复数 ingredients 改回单数」重新解析。
     *
     * <p>两个前置缺一不可：目标配方来自 Unbound，而让它解析失败的 codec 来自 Create。
     * 只装 Unbound 不装 Create 时那些 {@code compat/create/*} 配方根本不会加载
     * （它们带 {@code fabric:all_mods_loaded: create} 条件），混入没有意义。
     */
    private static final String UNBOUND_CREATE_RECIPE_FIX_MIXIN =
            "net.spacejoy.mod.mixin.UnboundCreateRecipeFixMixin";
    /**
     * Create 同步数据 NPE 防护：{@code AllSynchedDatas$Entry#get} 对没注册过该数据的实体返默认值。
     * 注入目标类只存在于 Create，没装时必须跳过。
     */
    private static final String CREATE_GUARD_PACKAGE = "net.spacejoy.mod.mixin.create.";
    /**
     * Sodium 的 NVIDIA workaround 摘除：目标是 Sodium 内部类，没装 Sodium 时必须跳过。
     * 整包一起判，同包新增混入不用再改这里。
     */
    private static final String SODIUM_MIXIN_PACKAGE = "net.spacejoy.mod.mixin.sodium.";
    /**
     * Punchy 黑名单剪枝：目标是 Punchy 内部配置类，没装 Punchy 时必须跳过。整包一起判。
     */
    private static final String PUNCHY_MIXIN_PACKAGE = "net.spacejoy.mod.mixin.punchy.";
    /**
     * Diorama 传送命令接管：目标是 Diorama 的 {@code dev.diorama.waypoint.Waypoints}，没装必须跳过。整包一起判。
     */
    private static final String DIORAMA_MIXIN_PACKAGE = "net.spacejoy.mod.mixin.diorama.";
    /**
     * Everlasting Abilities 的图腾取能力逻辑：没装 EA 时 {@code ContainerAbilityContainer} 不存在，
     * 混入必须跳过。整包一起判，同包新增混入不用再改这里。
     */
    private static final String EA_MIXIN_PACKAGE = "net.spacejoy.mod.mixin.ea.";


    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (IRIS_MIXINS.contains(mixinClassName)) {
            return FabricLoader.getInstance().isModLoaded("iris");
        }
        if (POLYMER_JEI_MIXIN.equals(mixinClassName)) {
            return FabricLoader.getInstance().isModLoaded("polymer-core")
                    && FabricLoader.getInstance().isModLoaded("jei");
        }
        if (SODIUM_FREE_CAMERA_MIXIN.equals(mixinClassName)) {
            return FabricLoader.getInstance().isModLoaded("sodium");
        }
        if (mixinClassName.startsWith(SODIUM_MIXIN_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("sodium");
        }
        if (mixinClassName.startsWith(PUNCHY_MIXIN_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("punchy");
        }
        if (mixinClassName.startsWith(DIORAMA_MIXIN_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("diorama");
        }
        if (mixinClassName.startsWith(XAERO_MIXIN_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("xaerominimap");
        }
        if (mixinClassName.startsWith(TACZ_MIXIN_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("tacz");
        }
        if (mixinClassName.startsWith(BUFFMOBS_MIXIN_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("buffmobs");
        }
        if (mixinClassName.startsWith(CREATE_GUARD_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("create");
        }
        if (mixinClassName.startsWith(EA_MIXIN_PACKAGE)) {
            return FabricLoader.getInstance().isModLoaded("everlastingabilities");
        }
        if (UNBOUND_CREATE_RECIPE_FIX_MIXIN.equals(mixinClassName)) {
            // 注入目标 RegistryLoadTask 是原版类，永远存在；真正决定有没有意义的是数据来源，
            // 所以按「Unbound + Create 都在」判定。配置开关在混入内部判，热改配置能立刻生效。
            return FabricLoader.getInstance().isModLoaded("unbound")
                    && FabricLoader.getInstance().isModLoaded("create");
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
