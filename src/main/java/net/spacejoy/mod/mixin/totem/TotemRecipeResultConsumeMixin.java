package net.spacejoy.mod.mixin.totem;

import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.spacejoy.mod.feature.totem.TotemBottleRecipe;
import net.spacejoy.mod.feature.totem.TotemBottleRegistries;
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
 *
 * <p>判据分两路：普通点击时 {@code onTake} 的第二个参数是真实产物栈，直接看它；
 * Shift 快速移动走 {@code CraftingMenu#quickMoveStack}，它先把产物整摞搬进背包，再拿
 * 已经空掉的栈调 {@code onTake}，此时参数是 {@code ItemStack.EMPTY}，只能回查
 * 「当前格子匹配出来的配方是不是本模组的配方」—— 和原版算出结果槽内容走同一次查询，
 * 结论一致，也顺带避开 EA 自己的图腾回收配方（同样吃一网格图腾）。
 */
@Mixin(ResultSlot.class)
public abstract class TotemRecipeResultConsumeMixin {
    @Shadow
    @Final
    private CraftingContainer craftSlots;

    @Inject(method = "onTake", at = @At("HEAD"))
    private void spacejoy$consumeWholeInputStacks(Player player, ItemStack carried, CallbackInfo ci) {
        if (TotemBottleRegistries.experienceBottle == null) {
            return;
        }
        // 普通点击时 carried 是真实产物栈，直接看它最准；Shift 时 carried 已被搬空，只能回查配方。
        boolean bottleResult = carried.isEmpty()
                ? spacejoy$craftedBottleRecipe(player)
                : carried.is(TotemBottleRegistries.experienceBottle);
        if (!bottleResult) {
            return;
        }
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            ItemStack stack = craftSlots.getItem(i);
            int extra = stack.getCount() - 1;
            if (extra > 0) {
                craftSlots.removeItem(i, extra);
            }
        }
    }

    /** 当前格子匹配出来的是不是 {@link TotemBottleRecipe}；客户端没有配方表，按否处理。 */
    private boolean spacejoy$craftedBottleRecipe(Player player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        CraftingInput input = craftSlots.asCraftInput();
        Optional<RecipeHolder<CraftingRecipe>> recipe = level.getServer().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, level);
        return recipe.isPresent() && recipe.get().value() instanceof TotemBottleRecipe;
    }
}
