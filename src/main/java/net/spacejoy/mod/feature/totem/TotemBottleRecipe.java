package net.spacejoy.mod.feature.totem;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.config.SpaceJoyServerConfig;

/**
 * 工作台「图腾独放」配方：一张能力图腾换成一瓶对应经验的经验瓶。
 *
 * <p>为什么是 {@link CustomRecipe} 而不是 JSON 配方：产物经验量取决于图腾里装了什么能力，
 * JSON 的固定 result 表达不了。EA 自己的图腾回收配方（{@code TotemRecycleRecipe}）也是同一套做法。
 *
 * <p>为什么「独放」：命中条件里要求输入格子里有且只有一个物品、且它是能力图腾。
 * 这样玩家把图腾和别的材料一起摆时不会误触，也让「想回收」这个意图非常明确。
 */
public final class TotemBottleRecipe extends CustomRecipe {
    /** 数据文件里只有 {@code "type": "spacejoy_mod:crafting_special_totem_recycle"} 一行，无参。 */
    public static final MapCodec<TotemBottleRecipe> MAP_CODEC = MapCodec.unit(TotemBottleRecipe::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, TotemBottleRecipe> STREAM_CODEC =
            StreamCodec.unit(new TotemBottleRecipe());

    public TotemBottleRecipe() {
        super();
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (!CompatFlags.EA_LOADED || !SpaceJoyServerConfig.isTotemBottle()) {
            return false;
        }
        ItemStack totem = null;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            // 只接受一张图腾，别的一概不匹配。
            if (totem != null || !TotemRecycleSupport.isAbilityTotem(stack)) {
                return false;
            }
            totem = stack;
        }
        if (totem == null) {
            return false;
        }
        // 0 经验的图腾不给合成：否则能刷出「0 点经验的瓶子」这种没意义的东西。
        return TotemRecycleSupport.experienceFor(totem) > 0;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.isEmpty() && TotemRecycleSupport.isAbilityTotem(stack)) {
                return AbilityExperienceBottleItem.create(TotemRecycleSupport.experienceFor(stack));
            }
        }
        return ItemStack.EMPTY;
    }

    /** 图腾被消耗掉，不留残余物，和 EA 自己回收配方的口径一致。 */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return NonNullList.withSize(input.size(), ItemStack.EMPTY);
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return TotemBottleRegistries.RECIPE_SERIALIZER;
    }

    @Override
    public RecipeType<CraftingRecipe> getType() {
        return RecipeType.CRAFTING;
    }

    @Override
    public CraftingBookCategory category() {
        return CraftingBookCategory.MISC;
    }

    @Override
    public boolean showNotification() {
        return true;
    }

    @Override
    public String group() {
        return "";
    }
}
