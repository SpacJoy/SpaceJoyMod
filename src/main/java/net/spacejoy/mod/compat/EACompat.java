package net.spacejoy.mod.compat;

import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import org.cyclops.everlastingabilities.EverlastingAbilitiesInstance;
import org.cyclops.everlastingabilities.GeneralConfig;
import org.cyclops.everlastingabilities.api.Ability;
import org.cyclops.everlastingabilities.api.IAbilityType;

/**
 * Everlasting Abilities 的全部接触面都收在这一个类里。
 *
 * <p>调用方必须先判断 {@link net.spacejoy.mod.CompatFlags#EA_LOADED}，
 * 否则本类加载时会因为找不到 EA 的类而抛 NoClassDefFoundError。
 */
public final class EACompat {
    /**
     * 飞行能力的翻译键，同时充当它的身份标识。
     *
     * <p>用翻译键而不是注册 id：注册 id 是数据包文件名（{@code everlastingabilities:flight}），
     * 别的整合包可以改文件名换 id，但翻译键写在能力 json 的 {@code name} 字段里，
     * 改动它会让 EA 的界面文案跟着变，没人会那么干。
     */
    public static final String FLIGHT_TRANSLATION_KEY = "ability.everlastingabilities.flight";

    /** 飞行能力的等级上限，2 级起免滞空挖掘惩罚。 */
    public static final int FLIGHT_MAX_LEVEL = 2;

    private EACompat() {
    }

    /**
     * 玩家身上飞行能力的等级，没有这个能力时返回 0。
     *
     * <p>客户端也能读到：EA 用 {@code SendAbilityStorePacket} 把能力存储同步到客户端，
     * 而挖掘速度是在客户端预测的，两边必须给同一个答案，否则会出现「挖了不掉」的抖动。
     */
    public static int getFlightLevel(Player player) {
        var store = EverlastingAbilitiesInstance.MOD.getAbilityHelpers()
                .getEntityAbilityStore(player)
                .orElse(null);
        if (store == null) {
            return 0;
        }
        for (Ability ability : store.getAbilities()) {
            if (!ability.isEmpty()
                    && FLIGHT_TRANSLATION_KEY.equals(ability.getAbilityType().getTranslationKey())) {
                return ability.getLevel();
            }
        }
        return 0;
    }

    /**
     * 生物当前携带的能力文本（已过滤掉等级 &lt;= 0 的空能力）。
     */
    public static List<Component> getAbilityLines(Entity entity) {
        return EverlastingAbilitiesInstance.MOD.getAbilityHelpers()
                .getEntityAbilityStore(entity)
                .map(store -> store.getAbilities().stream()
                        .filter(ability -> !ability.isEmpty())
                        .map(Ability::getTextComponent)
                        .toList())
                .orElse(List.of());
    }

    public static boolean hasAbilities(Entity entity) {
        return EverlastingAbilitiesInstance.MOD.getAbilityHelpers()
                .getEntityAbilityStore(entity)
                .map(store -> store.getAbilities().stream().anyMatch(ability -> !ability.isEmpty()))
                .orElse(false);
    }

    /**
     * 关掉 EA 自带的「生物身上冒能力粒子」。
     *
     * <p>那套粒子走 CyclopsCore 的渲染挂钩，在 Iris + 光影下会画出错误的渲染结果；
     * 我们的标记方案已经取代它，所以开着自己的功能时把它压掉。
     *
     * <p>只改运行期静态值，不动 EA 的配置文件：EA 下次启动会按 toml 重新加载，
     * 我们每次进游戏都会再压一次，行为一致但不污染别人的配置。
     */
    public static void suppressEntityParticles() {
        if (GeneralConfig.showEntityParticles) {
            GeneralConfig.showEntityParticles = false;
        }
    }

    /**
     * 按稀有度下限抽一个能力，做成图腾物品。
     *
     * <p>抽取范围是 EA 的「可战利品获得」池（{@code isObtainableOnLoot} 且没被禁用），
     * 和它自己在地牢箱子里塞图腾用的是同一批能力，不会抽出只在合成/出生时才给的能力。
     *
     * <p>稀有度取「不低于 {@code minRarity} 的最低那一档」而不是直接给 EPIC：
     * 直接给 EPIC 会让每一只精英都掉最高稀有度，多打几只就没感觉了。
     * 具体落到哪一档由 {@link RarityFilter} 里的权重决定。
     *
     * @param minRarity 最低稀有度；{@code COMMON} 表示不做限制
     * @return 做好能力的图腾；没有可用能力时返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack createEliteTotem(Level level, Rarity minRarity, RandomSource random) {
        var helpers = EverlastingAbilitiesInstance.MOD.getAbilityHelpers();
        List<Holder<IAbilityType>> pool = helpers.getAbilityTypesLoot(helpers.getRegistry(level.registryAccess()));
        if (pool.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Rarity picked = RarityFilter.pick(pool, minRarity, random);
        return helpers.getRandomAbility(pool, random, picked)
                .map(abilityType -> helpers.getTotem(new Ability(abilityType, 1)))
                .orElse(ItemStack.EMPTY);
    }

    /**
     * 图腾里所有能力折算成的总经验，按 EA 自己的公式算。
     *
     * <p>直接用 {@code getExperience(Ability)}（= {@code xpPerLevelScaled × level}），
     * 也就是玩家在 EA 界面里把能力退回去时能拿到的那个数。这样「图腾 → 经验瓶」
     * 和 EA 自己的回收口径完全一致，不会出现同一张图腾两处换出不同经验的情况。
     *
     * <p>空图腾（没写能力数据）返回 0，调用方据此拒绝合成，避免刷出 0 经验的瓶子。
     */
    public static int getTotemExperience(ItemStack totem) {
        return getItemExperience(totem);
    }

    /**
     * 任意 EA 能力容器（图腾、能力瓶）里所有能力折算成的总经验。
     *
     * <p>图腾和能力瓶用的是同一个能力存储组件，所以两者共用这一套口径。
     */
    public static int getItemExperience(ItemStack stack) {
        var helpers = EverlastingAbilitiesInstance.MOD.getAbilityHelpers();
        return helpers.getItemAbilityStore(stack)
                .map(store -> store.getAbilities().stream()
                        .filter(ability -> !ability.isEmpty())
                        .mapToInt(helpers::getExperience)
                        .sum())
                .orElse(0);
    }
}
