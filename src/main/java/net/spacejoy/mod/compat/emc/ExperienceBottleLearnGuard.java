package net.spacejoy.mod.compat.emc;

import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.event.PlayerAttemptLearnEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.compat.EACompat;
import net.spacejoy.mod.feature.totem.TotemBottleRegistries;

/**
 * 让「按内容定价」的瓶子只换 EMC，不进转换桌的知识库。
 *
 * <h2>为什么需要拦</h2>
 * ProjectEF 把物品塞进转换桌时走两条线：{@code addEmc(getSellValue(...))} 加能量，
 * 与 {@code handleKnowledge(...)} 记知识。经验瓶按内含经验定价（见
 * {@link ExperienceBottleEmcProcessor}），EA 能力瓶按瓶内能力定价（见
 * {@link AbilityBottleEmcProcessor}），记进知识库就意味着玩家能把任意内容的瓶子
 * 无限复制出来 —— 而内容本身来自图腾，等于把图腾的价值白送。
 *
 * <p>只值基础价的空瓶没有这个问题：学进去就等于记住了「能力瓶」这件合成品，
 * 想用能力还得另外搞图腾，所以 EA 空瓶放行。
 *
 * <h2>为什么不是 {@code ISellProxy.isUnsellable}</h2>
 * 那个接口会同时挡掉「换 EMC」和「记知识」，而需求正好相反：EMC 要照给，只挡知识。
 * ProjectEF 为此单独开了 {@link PlayerAttemptLearnEvent}，取消它只影响 addKnowledge。
 *
 * <h2>为什么经验瓶比对整件物品而不是 NSS</h2>
 * 经验瓶的 NSS 不只看物品 id，还看 {@code spacejoy_mod:bottle_experience} 组件；
 * 而这里要拦的正是这个物品的<b>所有</b>变体，所以只比 {@code ItemInfo.getItem()}。
 * EA 能力瓶反过来，要看组件里有没有能力，才能分辨空瓶和装满的瓶子。
 */
public final class ExperienceBottleLearnGuard {

    private ExperienceBottleLearnGuard() {
    }

    public static void init() {
        PlayerAttemptLearnEvent.EVENT.register(event -> {
            if (isGuarded(event.getSourceInfo()) || isGuarded(event.getReducedInfo())) {
                event.setCanceled(true);
            }
        });
    }

    private static boolean isGuarded(ItemInfo info) {
        return isExperienceBottle(info) || isFilledEaAbilityBottle(info);
    }

    private static boolean isExperienceBottle(ItemInfo info) {
        return TotemBottleRegistries.experienceBottle != null
                && info.getItem().value() == TotemBottleRegistries.experienceBottle;
    }

    /**
     * 装过能力的 EA 能力瓶按瓶内能力折算 EMC（见 {@link AbilityBottleEmcProcessor}），
     * 一旦进了知识库，玩家就能用 EMC 无限买回带任意能力的瓶子，等于白送 EA 的能力。
     *
     * <p>空瓶按配方基础价计价，学进知识库没有风险，照常放行。
     */
    private static boolean isFilledEaAbilityBottle(ItemInfo info) {
        if (!CompatFlags.EA_LOADED || !isEaAbilityBottle(info)) {
            return false;
        }
        return EACompat.getItemExperience(info.createStack()) > 0;
    }

    private static boolean isEaAbilityBottle(ItemInfo info) {
        var key = BuiltInRegistries.ITEM.getKey(info.getItem().value());
        return "everlastingabilities".equals(key.getNamespace()) && "ability_bottle".equals(key.getPath());
    }
}
