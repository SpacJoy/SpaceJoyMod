package net.spacejoy.mod.compat.emc;

import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.event.PlayerAttemptLearnEvent;
import net.spacejoy.mod.feature.totem.TotemBottleRegistries;

/**
 * 让能力经验瓶只换 EMC，不进转换桌的知识库。
 *
 * <h2>为什么需要拦</h2>
 * ProjectEF 把物品塞进转换桌时走两条线：{@code addEmc(getSellValue(...))} 加能量，
 * 与 {@code handleKnowledge(...)} 记知识。经验瓶按内含经验定价（见
 * {@link ExperienceBottleEmcProcessor}），记进知识库就意味着玩家能把任意经验量的瓶子
 * 无限复制出来 —— 而经验本身来自图腾，等于把图腾的价值白送。
 *
 * <h2>为什么不是 {@code ISellProxy.isUnsellable}</h2>
 * 那个接口会同时挡掉「换 EMC」和「记知识」，而需求正好相反：EMC 要照给，只挡知识。
 * ProjectEF 为此单独开了 {@link PlayerAttemptLearnEvent}，取消它只影响 addKnowledge。
 *
 * <h2>为什么比对整件物品而不是 NSS</h2>
 * 经验瓶的 NSS 不只看物品 id，还看 {@code spacejoy_mod:bottle_experience} 组件；
 * 而这里要拦的正是这个物品的<b>所有</b>变体，所以只比 {@code ItemInfo.getItem()}。
 */
public final class ExperienceBottleLearnGuard {

    private ExperienceBottleLearnGuard() {
    }

    public static void init() {
        PlayerAttemptLearnEvent.EVENT.register(event -> {
            if (isExperienceBottle(event.getSourceInfo()) || isExperienceBottle(event.getReducedInfo())) {
                event.setCanceled(true);
            }
        });
    }

    private static boolean isExperienceBottle(ItemInfo info) {
        return TotemBottleRegistries.experienceBottle != null
                && info.getItem().value() == TotemBottleRegistries.experienceBottle;
    }
}
