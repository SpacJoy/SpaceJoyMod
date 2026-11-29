package net.spacejoy.mod.mixin.totem;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.spacejoy.mod.feature.totem.TotemBottleRecipe;
import net.spacejoy.mod.feature.totem.TotemBottleRegistries;
import net.spacejoy.mod.feature.totem.TotemRecycleSupport;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 取出经验瓶时把摆上去的整摞材料一次性消耗掉。
 *
 * <p>原版 {@link ResultSlot#onTake} 对每个非空格子只 {@code removeItem(i, 1)}，
 * 而 {@code TotemBottleRecipe} 是按 {@code getCount()} 累加经验的 —— 不削这一刀，
 * 一摞 64 张图腾（或 64 个经验瓶）换完整摞经验后还剩 63 个，能反复刷。
 *
 * <p>放在 HEAD：先把每格削到只剩 1 张，随后原版那一步正好扣掉最后一张，
 * 格子的清空/回填逻辑仍由原版跑，不用我们重复实现。
 */
@Mixin(ResultSlot.class)
public abstract class TotemRecipeResultConsumeMixin {
    @Shadow
    @Final
    private CraftingContainer craftSlots;

    @Inject(method = "onTake", at = @At("HEAD"))
    private void spacejoy$consumeWholeInputStacks(Player player, ItemStack result, CallbackInfo ci) {
        if (TotemBottleRegistries.experienceBottle == null
                || !result.is(TotemBottleRegistries.experienceBottle)) {
            return;
        }
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            ItemStack stack = craftSlots.getItem(i);
            if (stack.isEmpty()
                    || (!TotemRecycleSupport.isAbilityTotem(stack)
                            && !TotemBottleRecipe.isExperienceBottle(stack))) {
                continue;
            }
            int extra = stack.getCount() - 1;
            if (extra > 0) {
                craftSlots.removeItem(i, extra);
            }
        }
    }
}
