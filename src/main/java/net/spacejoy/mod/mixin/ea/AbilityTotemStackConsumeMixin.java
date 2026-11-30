package net.spacejoy.mod.mixin.ea;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.inventory.ItemLocation;
import org.cyclops.cyclopscore.inventory.container.ContainerExtended;
import org.cyclops.cyclopscore.inventory.container.ItemInventoryContainer;
import org.cyclops.everlastingabilities.api.Ability;
import org.cyclops.everlastingabilities.inventory.container.ContainerAbilityContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 堆叠的能力图腾：1 级能力照旧一次消耗一个，1 级以上的禁止整摞吸收。
 *
 * <p>一摞图腾共用同一份 {@code everlastingabilities:ability_store} 组件，EA 的
 * {@code moveToPlayer} 会把那一行的等级整份搬给玩家再从组件里扣掉，扣完还直接
 * {@code setItemStack(player, ItemStack.EMPTY)} 抹掉整个槽位。等级高于 1 时无论怎么补
 * 都会出问题：补回整摞则等级被白搬（一次拿 N 级），补成「数量 - 1」则等级被一起削低。
 * 1 级能力没有这个问题——整份就是 1 级，所以照旧用快照写回数量 - 1。
 *
 * <p>{@code player} 与 {@code itemLocation} 都声明在父类上，{@code @Shadow} 解析不到，
 * 所以走 {@link ContainerExtendedAccessor} / {@link ItemInventoryContainerAccessor}。
 */
@Mixin(ContainerAbilityContainer.class)
public abstract class AbilityTotemStackConsumeMixin {
    @Unique
    private ItemStack spacejoy$stackSnapshot = ItemStack.EMPTY;

    @Inject(method = "moveToPlayer", at = @At("HEAD"), cancellable = true)
    private void spacejoy$guardStackedTransfer(Ability ability, CallbackInfo ci) {
        spacejoy$stackSnapshot = ItemStack.EMPTY;
        Player player = spacejoy$player();
        ItemStack stack = spacejoy$itemLocation().getItemStack(player);
        if (stack.getCount() <= 1) {
            return;
        }
        if (spacejoy$maxItemAbilityLevel() > 1) {
            player.sendSystemMessage(Component.translatable("spacejoy_mod.ability_totem.stacked_blocked"));
            ci.cancel();
            return;
        }
        spacejoy$stackSnapshot = stack.copy();
    }

    @Inject(method = "moveToPlayer", at = @At("TAIL"))
    private void spacejoy$consumeOne(Ability ability, CallbackInfo ci) {
        ItemStack snapshot = spacejoy$stackSnapshot;
        if (snapshot.isEmpty()) {
            return;
        }
        spacejoy$stackSnapshot = ItemStack.EMPTY;
        Player player = spacejoy$player();
        spacejoy$itemLocation().setItemStack(player, snapshot.copyWithCount(snapshot.getCount() - 1));
    }

    @Unique
    private int spacejoy$maxItemAbilityLevel() {
        int max = 0;
        for (Ability ability : ((ContainerAbilityContainer) (Object) this).getItemAbilities()) {
            max = Math.max(max, ability.getLevel());
        }
        return max;
    }

    @Unique
    private Player spacejoy$player() {
        return ((ContainerExtendedAccessor) (ContainerExtended) (Object) this).spacejoy$getPlayer();
    }

    @Unique
    private ItemLocation spacejoy$itemLocation() {
        return ((ItemInventoryContainerAccessor) (ItemInventoryContainer<?>) (Object) this)
                .spacejoy$getItemLocation();
    }
}
