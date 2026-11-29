package net.spacejoy.mod.feature.totem;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.config.SpaceJoyServerConfig;

/**
 * 工作台配方：把能力图腾和经验瓶换成经验瓶，产物经验是「摆上去的所有材料」之和。
 *
 * <p>为什么是 {@link CustomRecipe} 而不是 JSON 配方：产物经验量取决于图腾里装了什么能力、
 * 瓶子里装了多少经验，JSON 的固定 result 表达不了。EA 自己的图腾回收配方
 * （{@code TotemRecycleRecipe}）也是同一套做法。
 *
 * <p>输入规则：格子里每个非空物品必须是能力图腾或本模组的经验瓶，至少一个；
 * 可以摆多格、混着摆，每格也可以是一整摞，经验按实际张数累加。
 * 放一瓶进来得到同样的经验，所以单瓶合成是原地踏步，多瓶才是合并。
 *
 * <p>整摞的消耗靠 {@code TotemRecipeResultConsumeMixin} 配合：原版取出产物时每格只扣 1 个，
 * 光靠累加会「扣一张出整摞的经验」，所以那个 mixin 会在扣之前把每格削到只剩 1 张。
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
        if (!SpaceJoyServerConfig.isTotemBottle()) {
            return false;
        }
        return experienceOf(input) > 0;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        return AbilityExperienceBottleItem.create(experienceOf(input));
    }

    /**
     * 输入里所有材料的经验总和：图腾按它装的能力算，经验瓶按瓶里的经验算，都乘上格内张数。
     *
     * <p>只要有一个非空物品既不是能力图腾也不是本模组的经验瓶就返回 0 ——
     * 空的返回 0 也顺带让 {@link #matches} 判不匹配。
     */
    public static int experienceOf(CraftingInput input) {
        long total = 0L;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            int perItem;
            if (isExperienceBottle(stack)) {
                perItem = AbilityExperienceBottleItem.getExperience(stack);
            } else if (TotemRecycleSupport.isAbilityTotem(stack)) {
                perItem = TotemRecycleSupport.experienceFor(stack);
            } else {
                return 0;
            }
            if (perItem > 0) {
                total += (long) perItem * stack.getCount();
            }
        }
        if (total <= 0L) {
            return 0;
        }
        return (int) Math.min(total, Integer.MAX_VALUE);
    }

    /** 是不是本模组造的经验瓶；物品没注册（初始化前）时按「不是」处理。 */
    public static boolean isExperienceBottle(ItemStack stack) {
        return TotemBottleRegistries.experienceBottle != null
                && stack.is(TotemBottleRegistries.experienceBottle);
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

    /**
     * 让配方书收录这条配方。
     *
     * <p>{@link CustomRecipe} 把 isSpecial() 写死成 true，RecipeManager 会直接当「不可学」跳过。
     * 改成 false 之后 RecipeManager 会额外要求 placementInfo 可摆放，见下面 {@link #placementInfo()}。
     *
     * <p>原料一个都拿不到（既没 EA 也没有经验瓶）时仍返回 true，维持「特殊配方」语义，
     * 免得 RecipeManager 因为 placementInfo 是 NOT_PLACEABLE 报警告。
     */
    @Override
    public boolean isSpecial() {
        return recipeBookIngredient() == null;
    }

    /**
     * 配方书里显示的原料：一张能力图腾；没装 EA 时退化成一个经验瓶（多瓶合并那一路）。
     *
     * <p>图腾的 id 来自 EA，所以按 id 查注册表拿 Holder，不引用 EA 的类。
     */
    @Override
    public PlacementInfo placementInfo() {
        Holder<Item> ingredient = recipeBookIngredient();
        if (ingredient == null) {
            return PlacementInfo.NOT_PLACEABLE;
        }
        return PlacementInfo.create(Ingredient.of(HolderSet.direct(ingredient)));
    }

    /**
     * 配方书里显示的样子：原料 → 经验瓶（预览用 100 点，实际产物按材料里的经验算）。
     *
     * <p>产物经验量是动态的，配方书没法逐条枚举，拿一个固定量当预览图最直观。
     */
    @Override
    public List<RecipeDisplay> display() {
        Holder<Item> ingredient = recipeBookIngredient();
        if (ingredient == null) {
            return List.of();
        }
        SlotDisplay result = new SlotDisplay.ItemStackSlotDisplay(
                ItemStackTemplate.fromNonEmptyStack(AbilityExperienceBottleItem.create(DISPLAY_PREVIEW_XP)));
        return List.of(new ShapelessCraftingRecipeDisplay(
                List.of(new SlotDisplay.ItemSlotDisplay(ingredient)),
                result,
                new SlotDisplay.ItemSlotDisplay(Blocks.CRAFTING_TABLE.asItem())));
    }

    /** 配方书拿到的原料示例：图腾优先（主玩法），没有图腾时用本模组的经验瓶。 */
    private static Holder<Item> recipeBookIngredient() {
        Holder<Item> totem = abilityTotem();
        if (totem != null) {
            return totem;
        }
        return TotemBottleRegistries.experienceBottle == null
                ? null
                : TotemBottleRegistries.experienceBottle.builtInRegistryHolder();
    }

    /** 配方书预览里那瓶「图腾能换出什么」的示意经验量。 */
    private static final int DISPLAY_PREVIEW_XP = 100;

    /**
     * 拿能力图腾的注册表 Holder，EA 没装或没注册时返回 null。
     *
     * <p>这里按 id 查而不是引用 EA 的类，理由同 {@link TotemRecycleSupport#isAbilityTotem}：
     * 没装 EA 时不能碰它的类。
     */
    private static Holder<Item> abilityTotem() {
        if (!CompatFlags.EA_LOADED) {
            return null;
        }
        Optional<Holder.Reference<Item>> holder = BuiltInRegistries.ITEM.get(
                Identifier.fromNamespaceAndPath("everlastingabilities", "ability_totem"));
        return holder.map(h -> (Holder<Item>) h).orElse(null);
    }
}
