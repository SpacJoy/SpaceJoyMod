package net.spacejoy.mod;

import net.fabricmc.loader.api.FabricLoader;

/**
 * 软依赖探测集中在这里：只碰 FabricLoader，不引用任何第三方模组的类，
 * 这样对应的模组缺失时也不会触发 NoClassDefFoundError。
 */
public final class CompatFlags {
    public static final boolean JADE_LOADED = FabricLoader.getInstance().isModLoaded("jade");
    public static final boolean EA_LOADED = FabricLoader.getInstance().isModLoaded("everlastingabilities");
    public static final boolean BUFFMOBS_LOADED = FabricLoader.getInstance().isModLoaded("buffmobs");
    public static final boolean POLYMER_LOADED = FabricLoader.getInstance().isModLoaded("polymer-core");
    public static final boolean TACZ_LOADED = FabricLoader.getInstance().isModLoaded("tacz");
    public static final boolean IRIS_LOADED = FabricLoader.getInstance().isModLoaded("iris");
    public static final boolean CLOTH_CONFIG_LOADED = FabricLoader.getInstance().isModLoaded("cloth-config");
    /** simple-warp-tpa-home-back：路径点传送要复用它记 /back 返回点、走它的传送通道。 */
    public static final boolean SWTHB_LOADED = FabricLoader.getInstance().isModLoaded("simple-warp-tpa-home-back");
    public static final boolean MODMENU_LOADED = FabricLoader.getInstance().isModLoaded("modmenu");
    /** ProjectEF：EMC 兼容的目标。它才是提供 EMC 系统的那个模组（ProjectE 的 26.3 移植）。 */
    public static final boolean PROJECTE_LOADED = FabricLoader.getInstance().isModLoaded("projecte");
    /** Unbound：Create 兼容配方 bug 的来源。 */
    public static final boolean UNBOUND_LOADED = FabricLoader.getInstance().isModLoaded("unbound");
    /** Create（本整合包是 zurrtum 的 Create Fly 分支）。 */
    public static final boolean CREATE_LOADED = FabricLoader.getInstance().isModLoaded("create");
    /** Sodium：NVIDIA workaround 摘除的目标。 */
    public static final boolean SODIUM_LOADED = FabricLoader.getInstance().isModLoaded("sodium");
    /** Punchy：黑名单剪枝的目标。 */
    public static final boolean PUNCHY_LOADED = FabricLoader.getInstance().isModLoaded("punchy");
    /** Punchy Moves：近战辅助瞄准按它的攻击动画名选拼击形状。 */
    public static final boolean PUNCHY_MOVES_LOADED = FabricLoader.getInstance().isModLoaded("punchy_moves");
    /** GGTU（mod id resolutionscaler）：手部插帧平滑要把 Punchy 的手臂姿态喂给它。 */
    public static final boolean GGTU_LOADED = FabricLoader.getInstance().isModLoaded("resolutionscaler");

    private CompatFlags() {
    }
}
