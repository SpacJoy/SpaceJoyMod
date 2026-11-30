package net.spacejoy.mod.mixin.ea;

import org.cyclops.cyclopscore.inventory.ItemLocation;
import org.cyclops.cyclopscore.inventory.container.ItemInventoryContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 暴露 {@link ItemInventoryContainer#itemLocation}。
 *
 * <p>EA 的 {@code ContainerAbilityContainer} 自身不声明这个字段，它来自父类
 * {@code ItemInventoryContainer}。Mixin 的 {@code @Shadow} 只解析目标类自身声明的成员，
 * 直接 shadow 会在应用阶段报 {@code field was not located}，所以只能给父类单独挂 accessor。
 */
@Mixin(ItemInventoryContainer.class)
public interface ItemInventoryContainerAccessor {
    @Accessor("itemLocation")
    ItemLocation spacejoy$getItemLocation();
}
