package net.spacejoy.mod.feature.totem;

import net.minecraft.world.item.ItemStack;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.compat.EACompat;
import net.spacejoy.mod.config.SpaceJoyServerConfig;

/**
 * 「图腾 → 经验」的取值口径，把 EA 的接触面挡在配方类外面。
 *
 * <p>配方类会被服务端在任意世界加载时实例化，包括根本没装 EA 的环境。EACompat 里有
 * {@code import org.cyclops...}，一旦 JVM 去解析它就会抛 {@code NoClassDefFoundError}。
 * 所以所有 EA 调用都必须先过 {@link CompatFlags#EA_LOADED}，且封在单独的类里。
 */
public final class TotemRecycleSupport {
    private TotemRecycleSupport() {
    }

    /**
     * 这个物品是不是能力图腾。
     *
     * <p>不使用 {@code instanceof ItemAbilityTotem}：那个类来自 EA，没装 EA 时 JVM 解析
     * 这段字节码就会失败。按 EA 的注册 id 判断更安全 —— 图腾的 id 是别人定义的公开数据。
     */
    public static boolean isAbilityTotem(ItemStack stack) {
        if (!CompatFlags.EA_LOADED || stack.isEmpty()) {
            return false;
        }
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && "everlastingabilities".equals(id.getNamespace())
                && "ability_totem".equals(id.getPath());
    }

    /**
     * 图腾能换出的经验瓶经验量。
     *
     * <p>底数是 EA 自己的折算（{@link EACompat#getTotemExperience}，等于玩家在 EA 界面里
     * 退回能力能拿到的经验），再乘服务端配置的转换比例。比例是百分比整数，
     * 100 表示等价回收。
     */
    static int experienceFor(ItemStack totem) {
        if (!CompatFlags.EA_LOADED) {
            return 0;
        }
        int base = EACompat.getTotemExperience(totem);
        if (base <= 0) {
            return 0;
        }
        int percent = SpaceJoyServerConfig.getTotemBottleRatioPercent();
        long scaled = (long) base * percent / 100L;
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, scaled));
    }
}
