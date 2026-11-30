package net.spacejoy.mod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.spacejoy.mod.compat.BuffMobsStateGuard;
import net.spacejoy.mod.compat.EliteAbilityDrop;
import net.spacejoy.mod.compat.MobGlow;
import net.spacejoy.mod.compat.emc.EmcCompat;
import net.spacejoy.mod.config.SpaceJoyConfig;
import net.spacejoy.mod.config.SpaceJoyServerConfig;
import net.spacejoy.mod.feature.flight.FlightAssist;
import net.spacejoy.mod.feature.totem.AbilityTotemStackSupport;
import net.spacejoy.mod.feature.totem.TotemBottleRegistries;
import net.spacejoy.mod.network.SpaceJoyNetwork;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * SpaceJoyMod：一个整合包里的兼容性修复 + 便利功能模组。
 *
 * <p>当前内容：
 * <ul>
 *   <li>修复：polymer-core 的 ingredient 编解码在「无包上下文」时崩溃
 *       （连带 TACZ 配方同步失败、JEI 合成页空掉）</li>
 *   <li>修复：TaCZ 的实体同步数据表是裸 HashMap，服务端 tick 与实体存档读写撞车时
 *       抛 {@code ConcurrentModificationException}（装了 c2me 之后必现）</li>
 *   <li>修复：BuffMobs 的生物状态表只增不减，条目上万后每次冷启动都要在解码上
 *       卡满 60 秒，被服务端 Watchdog 判成卡死强杀。这里在开服前把表裁到上限内</li>
 *   <li>功能：Jade 显示生物可掉落的能力（需要 Jade + Everlasting Abilities）</li>
 *   <li>功能：给带能力的生物加头顶标签（走原版命名牌通道，标签挂在名字下方那一行，不动任何生物的名字）</li>
 *   <li>功能：BuffMobs 精英生物必掉高稀有度能力图腾（需要 BuffMobs + Everlasting Abilities）</li>
 *   <li>功能：按维度切换 Iris 光影包（需要 Iris）</li>
 *   <li>修复：Unbound 的 Create 兼容配方字段写成复数，导致整张 recipe 注册表加载失败、进不去存档</li>
 *   <li>兼容：让 ProjectEF 能给 Unbound / Create / TaCZ 的物品算 EMC（教它读自定义配方类型 + 补种子值）</li>
 *   <li>兼容：能力经验瓶进转换桌只换 EMC，不会被记进知识库（需要 ProjectEF）</li>
 *   <li>功能：能力图腾按配置的上限堆叠（需要 Everlasting Abilities；改完要重启游戏）</li>
 *   <li>功能：把图腾、经验瓶摆进合成格换经验瓶，多格与整摞都算，产物装的是所有材料的经验总和</li>
 *   <li>兼容：Diorama 地图上建的路径点自动登记进传送表，{@code /sjwp} 也能传过去（需要 Diorama）</li>
 * </ul>
 *
 * <p>每一项都能在 ModMenu 的配置界面里单独开关，配置存 {@code config/spacejoy-mod.json}；
 * 维度光影的规则单独存在 {@code config/spacejoy-mod/irisdim/config.json}。
 */
public class SpaceJoyMod implements ModInitializer {
    public static final String MOD_ID = "spacejoy_mod";
    public static final Logger LOGGER = LoggerFactory.getLogger("SpaceJoyMod");

    @Override
    public void onInitialize() {
        SpaceJoyConfig.load();
        if (SpaceJoyConfig.isDebugLog()) {
            String version = FabricLoader.getInstance().getModContainer(MOD_ID)
                    .map(c -> c.getMetadata().getVersion().getFriendlyString())
                    .orElse("?");
            LOGGER.info("SpaceJoyMod {} loaded (enabled={}, polymer={}, tacz={}, jade={}, everlastingabilities={}, buffmobs={}, iris={}, projecte={}, unbound={}, create={})",
                    version,
                    SpaceJoyConfig.isEnabled(),
                    CompatFlags.POLYMER_LOADED,
                    CompatFlags.TACZ_LOADED,
                    CompatFlags.JADE_LOADED,
                    CompatFlags.EA_LOADED,
                    CompatFlags.BUFFMOBS_LOADED,
                    CompatFlags.IRIS_LOADED,
                    CompatFlags.PROJECTE_LOADED,
                    CompatFlags.UNBOUND_LOADED,
                    CompatFlags.CREATE_LOADED);
        }
        MobGlow.init();
        EliteAbilityDrop.init();
        BuffMobsStateGuard.init();
        EmcCompat.init();
        // 图腾换经验瓶：注册物品、组件、配方序列化器。注册本身无条件（注册表是静态的），
        // 是否真正生效由配方在匹配时判断，见 AbilityTotemRecycle / TotemBottleRecipe。
        TotemBottleRegistries.init();
        // 图腾堆叠：改的是物品的默认组件，只在这里注册一次，改完重启才生效。
        AbilityTotemStackSupport.init();
        // 飞行能力 2 级的抗击退（升空那一半是纯客户端的，见 SpaceJoyClient）。
        FlightAssist.init();
        // 副手火把是纯客户端功能，不在这里注册（见 SpaceJoyClient）。
        SpaceJoyServerConfig.load();
        SpaceJoyNetwork.init();
    }
}
