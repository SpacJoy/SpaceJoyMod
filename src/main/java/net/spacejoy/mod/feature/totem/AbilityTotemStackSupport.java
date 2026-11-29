package net.spacejoy.mod.feature.totem;

import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 让相同的能力图腾能堆叠。
 *
 * <p>为什么要改数据组件而不是 mixin：26.x 里堆叠上限只有一个读取点 ——
 * {@code ItemInstance#getMaxStackSize()} 这个接口 default 方法，
 * 内容是 {@code getOrDefault(DataComponents.MAX_STACK_SIZE, 1)}。
 * EA 在自己建物品时用 {@code Item.Properties.stacksTo(1)} 把默认组件写死成 1，
 * 所以把那条默认组件覆盖掉就是唯一正确的入口，不需要碰 Item 或 ItemStack。
 *
 * <p>为什么走 {@link DefaultItemComponentEvents#MODIFY}：EA 自己也在同一个事件里给图腾塞能力存储组件，
 * 两边都是「在物品注册完之后改默认组件」，不会互相覆盖。事件在注册表初始化末尾触发，
 * 所以这里拿得到真实物品实例。
 *
 * <p>不同能力的图腾组件不同，{@code ItemStack.isSameItemSameComponents} 判它们不是同一种东西，
 * 自然合不到一格 —— 这正好就是「只有完全相同的图腾才堆叠」。
 *
 * <p>改完要重启游戏才生效（默认组件只在启动时算一次）。
 */
public final class AbilityTotemStackSupport {
    private AbilityTotemStackSupport() {
    }

    private static final Identifier ABILITY_TOTEM_ID =
            Identifier.fromNamespaceAndPath("everlastingabilities", "ability_totem");

    public static void init() {
        if (!CompatFlags.EA_LOADED) {
            return;
        }
        // 三参 lambda 是为了选中 ModifyConsumer 那个重载：ModifyContext 里还有一个只收
        // BiConsumer 的 default 重载，两参写法会撞上它产生歧义。
        DefaultItemComponentEvents.MODIFY.register(context -> context.modify(
                AbilityTotemStackSupport::isAbilityTotem,
                (builder, lookupProvider, item) -> {
                    int size = SpaceJoyConfig.getAbilityTotemStackSize();
                    // 1 就是 EA 原本的值，不用多写一次组件。
                    if (size > 1) {
                        builder.set(DataComponents.MAX_STACK_SIZE, size);
                    }
                }));
    }

    /** 按 id 判，不碰 EA 的类：没装 EA 时这里也要能安全跑完。 */
    private static boolean isAbilityTotem(Item item) {
        return ABILITY_TOTEM_ID.equals(BuiltInRegistries.ITEM.getKey(item));
    }
}
