package net.spacejoy.mod.mixin.ea;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.inventory.ItemLocation;
import org.cyclops.everlastingabilities.api.Ability;
import org.cyclops.everlastingabilities.inventory.container.ContainerAbilityContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 能力图腾取走能力时只消耗一个，而不是把整摞抹掉。
 *
 * <p>EA 的 {@code ContainerAbilityContainer#moveToPlayer} 在能力被抽空后直接
 * {@code itemLocation.setItemStack(player, ItemStack.EMPTY)}。单个图腾时这是对的，
 * 但本模组把图腾堆叠上限放开到 99 之后，整摞会被一起清空。
 *
 * <p>修法：抽能力前先留一份整摞的快照，抽完发现槽位被清空就把它按
 * {@code count - 1} 放回去 —— 相当于只消耗最上面那一个，剩下每个都还是原样。
 *
 * <p>只在槽位被清空时补回：EA 若因为玩家能力等级上限只搬走了一部分，
 * 图腾会留着剩余等级、槽位不为空，这时不能补 —— 补了等于白送能力。
 */
@Mixin(ContainerAbilityContainer.class)
public abstract class AbilityTotemStackConsumeMixin {
    @Shadow
    @Final
    protected Player player;

    @Shadow
    protected ItemLocation itemLocation;

    @Unique
    private ItemStack spacejoy$stackSnapshot = ItemStack.EMPTY;

    @Inject(method = "moveToPlayer", at = @At("HEAD"))
    private void spacejoy$captureStack(Ability ability, CallbackInfo ci) {
        ItemStack stack = itemLocation.getItemStack(player);
        spacejoy$stackSnapshot = stack.getCount() > 1 ? stack.copy() : ItemStack.EMPTY;
    }

    @Inject(method = "moveToPlayer", at = @At("TAIL"))
    private void spacejoy$restoreRemainingStack(Ability ability, CallbackInfo ci) {
        if (spacejoy$stackSnapshot.isEmpty()) {
            return;
        }
        ItemStack snapshot = spacejoy$stackSnapshot;
        spacejoy$stackSnapshot = ItemStack.EMPTY;
        // 槽位还在说明 EA 没销毁图腾（部分转移），保持原样，绝不补回。
        if (!itemLocation.getItemStack(player).isEmpty()) {
            return;
        }
        itemLocation.setItemStack(player, snapshot.copyWithCount(snapshot.getCount() - 1));
    }
}
