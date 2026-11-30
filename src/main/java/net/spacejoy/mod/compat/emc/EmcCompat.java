package net.spacejoy.mod.compat.emc;

import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * ProjectE 的 EMC 兼容层：让 Unbound / Create / TaCZ 里「有配方但 ProjectEF 推不出来」的物品拿到 EMC。
 *
 * <h2>思路</h2>
 * ProjectEF 的 EMC 是<b>从配方反推</b>的图计算：它扫 {@code RecipeManager} 里每条配方，
 * 把「输入 → 输出」当一次物质转换，输入有值就推出输出。所以：
 * <ol>
 *   <li><b>原版配方类型</b>（crafting / smelting / stonecutting / smithing）它本来就认，
 *       这些不用我们管 —— Unbound 的 2240 个物品里有 1042 个靠这个就能拿到值，
 *       Create 的 693 个里有 1011 个出现在配方产物中。</li>
 *   <li><b>Create 的机器配方</b>（crushing / milling / cutting / pressing / splashing / haunting /
 *       sandpaper_polishing）和 <b>Unbound 自己的机器配方</b>（crushing / zero_g_forging）
 *       不是原版类，ProjectEF 一条都扫不到。这些由 {@link SpaceJoyRecipeTypeMapper} 教会它 ——
 *       走它的 {@code IRecipeTypeMapper} 接口，<b>用关系而不是写死值</b>，
 *       这样上游改价时下游自动跟着变。</li>
 *   <li><b>既没配方、也不是矿石/原料 tag 成员的基础材料</b>（宝石、特殊粉尘等）必须给种子值。
 *       这批数是穷举出来的：物品全集减去「原版或我们接管的配方能推导出来的」，
 *       再人工剔除工具、集装箱、创造专属、战利品盒、合成中间物，
 *       见 {@code data/spacejoy_mod/pe_custom_conversions/*_seed_emc.json}。</li>
 * </ol>
 *
 * <h2>为什么种子值走数据包而不是配置文件</h2>
 * ProjectEF 提供两条通道写死值：{@code config/ProjectE/custom_emc.json}（玩家存档级配置）
 * 与数据包 {@code data/<ns>/pe_custom_conversions/*.json}。选数据包的理由：
 * <ul>
 *   <li>数据包随 jar 分发，玩家不用手动改文件，更新时也不会被覆盖；</li>
 *   <li>{@code custom_emc.json} 是<b>玩家自己的</b>设置，模组不该往里塞东西 ——
 *       塞了之后玩家没法区分「哪些是我定的、哪些是模组加的」，想改也无从下手。</li>
 * </ul>
 * 本模组 jar 的 {@code data/} 目录本身就是 Fabric 认可的内置数据包，会自动参与加载，
 * 不需要额外注册 ResourcePack。
 *
 * <h2>TaCZ 只给子弹</h2>
 * 子弹是<b>一个物品</b>（{@code tacz:ammo}）+ 数据组件区分型号，ProjectEF 按物品给值，
 * 同一物品不可能有多个 EMC。但 TaCZ 的配方里根本没有子弹这一项（配方只覆盖弹药盒、工作台、
 * 靶子这些），所以不给种子值的话子弹会永远「无来源」、堆在仓库里当垃圾。
 * 这里只给一个代表值，让子弹不至于一文不值。
 *
 * <p>枪（{@code tacz:modern_kinetic_gun}）、配件、工作台<b>刻意不给</b>：
 * 它们同样是「一个物品 + 组件区分型号」，一旦给了值，任何一把枪都能换成任何另一把枪，
 * 这会彻底破坏枪械的获取难度。
 */
public final class EmcCompat {

    private EmcCompat() {
    }

    /**
     * 初始化。在 {@code onInitialize} 里调。
     *
     * <p>该方法<b>刻意不碰 {@link SpaceJoyRecipeTypeMapper}</b>：
     * 那个类在字段/方法签名里引用了 {@code moze_intel.projecte.api.*}，
     * 一旦被加载，没装 ProjectEF 的整合包就会撞上 {@code NoClassDefFoundError}。
     * 它的实例化完全交给 ProjectEF 自己 —— 本项目在 {@code fabric.mod.json} 的
     * {@code projecte:recipe_type_mappers} 里登记了类名，ProjectEF 存在时才会去读那个键
     * （Fabric 没有跨模组注解扫描，这是 ProjectEF 约定的发现机制）。
     */
    public static void init() {
        if (!CompatFlags.PROJECTE_LOADED) {
            // 没装 ProjectEF 就什么都不做。
            return;
        }
        ExperienceBottleLearnGuard.init();
        if (SpaceJoyConfig.isDebugLog()) {
            SpaceJoyMod.LOGGER.info("[emc] EMC 兼容已启用（数据包 + 配方类型映射器，由 ProjectEF 自行发现）");
        }
    }

    /**
     * 诊断入口：把当前兼容状态汇总成一行。
     *
     * <p>同样不引用 {@link SpaceJoyRecipeTypeMapper} 的静态成员，理由见 {@link #init()}。
     */
    public static String status() {
        if (!CompatFlags.PROJECTE_LOADED) {
            return "ProjectEF 未安装";
        }
        boolean unbound = SpaceJoyConfig.isUnboundEmc();
        boolean create = SpaceJoyConfig.isCreateEmc();
        if (!unbound && !create) {
            return "已在配置中关闭";
        }
        if (unbound && create) {
            return "启用中（Unbound + Create）";
        }
        return unbound ? "启用中（仅 Unbound）" : "启用中（仅 Create）";
    }
}
