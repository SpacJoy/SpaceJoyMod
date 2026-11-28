package net.spacejoy.mod.compat.emc;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import com.tacz.guns.crafting.GunSmithTableIngredient;
import com.tacz.guns.crafting.GunSmithTableRecipe;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import moze_intel.projecte.api.mapper.collector.IMappingCollector;
import moze_intel.projecte.api.mapper.recipe.INSSFakeGroupManager;
import moze_intel.projecte.api.mapper.recipe.IRecipeTypeMapper;
import moze_intel.projecte.api.mapper.recipe.RecipeTypeMapper;
import moze_intel.projecte.api.nss.NSSItem;
import moze_intel.projecte.api.nss.NormalizedSimpleStack;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 让 ProjectEF 按 TaCZ 自己的枪匠台配方给弹药算 EMC，子弹按型号分开计价。
 *
 * <h2>为什么必须自带 handleRecipe，不能继承 BaseRecipeTypeMapper</h2>
 * TaCZ 的 {@code GunSmithTableRecipe#isSpecial()} 返回 {@code true}（26.2 起为了跳过
 * {@code RecipeManager} 的 placement 校验），而 ProjectEF 的
 * {@code BaseRecipeTypeMapper#handleRecipe} 第一行就是
 * {@code if (recipe.isSpecial()) return false;}。继承基类等于一条都收不到，
 * 所以这里直接实现接口，绕开那条 special 拦截。
 *
 * <h2>为什么不再用「所有子弹统一一个值」</h2>
 * 原先 {@code data/spacejoy_mod/pe_custom_conversions/tacz_ammo_emc.json} 给
 * {@code tacz:ammo} 写死 32。问题是 TaCZ 只有<b>一个</b>弹药物品，型号靠
 * {@code custom_data.AmmoId} 区分，而 ProjectEF 的计价键是 {@code ItemInfo}
 * （物品 + 组件补丁），完全可以按型号分别记账 —— 写死一个值等于让
 * 「10 铜锭 + 2 火药 → 100 发 .22 马格南」和「一堆高级材料 → 6 发 RPG 火箭」
 * 同价，贵的子弹能被便宜子弹换出来。
 *
 * <h2>产物怎么拿到带 AmmoId 的栈</h2>
 * {@code GunSmithTableRecipe#getOutput()} 返回 {@code result.getResult()}，
 * 而 {@code result} 是延迟解析的 {@code RawGunTableResult}，必须等
 * {@code init()} 之后才不是 {@code EMPTY}。TaCZ 在服务端资源重载时
 * （{@code CommonAssetsManager#onReload}）会对 RecipeManager 里每条枪匠台配方调
 * {@code init()}，ProjectEF 的 EMC 映射也在同一轮重载里更晚触发，所以到这里
 * {@code getOutput()} 已经带有 {@code AmmoId}。若为空则退回
 * {@code TimelessAPI.getRecipe(id)} 自行 init 一次。
 *
 * <h2>材料为什么按 tag 手工枚举</h2>
 * {@code GunSmithTableIngredient#getIngredient()} 可能为 {@code null}
 * （tag 尚未绑定时解析失败），这时跳过该条配方而不是当空材料继续 ——
 * 后者会把配方算成「免费」，给子弹凭空造出 0 成本。
 */
@RecipeTypeMapper(priority = 100, requiredMods = {"projecte", "tacz"})
public class TaczGunSmithTableRecipeMapper implements IRecipeTypeMapper {

    private static final String RECIPE_TYPE_ID = "tacz:gun_smith_table_crafting";

    @Override
    public String getName() {
        return "SpaceJoy TaCZ Gun Smith Table";
    }

    @Override
    public String getTranslationKey() {
        return "spacejoy_mod.projecte.mapper.tacz_gun_smith_table";
    }

    @Override
    public String getDescription() {
        return "Values TaCZ ammo per caliber from the gun smith table recipes "
                + "(copper/gunpowder counts differ per round), instead of one flat value for every ammo type.";
    }

    @Override
    public boolean canHandle(RecipeType<?> recipeType) {
        Identifier id = BuiltInRegistries.RECIPE_TYPE.getKey(recipeType);
        return id != null && RECIPE_TYPE_ID.equals(id.toString());
    }

    /**
     * ProjectEF 在每轮 EMC 映射前会查这个开关，返回 {@code false} 时本映射器整轮跳过。
     *
     * <p>读的是配置而不是常量，所以玩家在 ModMenu 里关掉「TaCZ 弹药 EMC」之后，
     * 下一次重算（{@code /projecte reloadEMC} 或重进世界）子弹就回到「无 EMC」状态。
     */
    @Override
    public boolean isAvailable() {
        return SpaceJoyConfig.isTaczAmmoEmc();
    }

    @Override
    public boolean handleRecipe(IMappingCollector<NormalizedSimpleStack, Long> mapper, RecipeHolder<?> recipeHolder,
                                RegistryAccess registryAccess, INSSFakeGroupManager fakeGroupManager) {
        if (!(recipeHolder.value() instanceof GunSmithTableRecipe recipe)) {
            return false;
        }
        ItemStack output = outputOf(recipeHolder, recipe);
        if (output.isEmpty()) {
            return false;
        }
        Object2IntMap<NormalizedSimpleStack> ingredients = new Object2IntOpenHashMap<>();
        for (GunSmithTableIngredient material : recipe.getInputs()) {
            if (material == null) {
                continue;
            }
            Ingredient ingredient = material.getIngredient();
            if (ingredient == null || ingredient.isEmpty()) {
                //材料没解析出来就整条放弃：当空材料继续会把这条配方算成零成本。
                return false;
            }
            int count = Math.max(1, material.getCount());
            List<ItemStack> matches = matchingStacks(ingredient);
            if (matches.isEmpty()) {
                return false;
            } else if (matches.size() > 1) {
                //tag 材料：交给 ProjectEF 的 fake group 表示「这些里任意一个」，
                //它自己会取最便宜的那个成员。
                addFakeGroup(mapper, fakeGroupManager, ingredients, matches, count);
            } else {
                ingredients.mergeInt(NSSItem.createItem(matches.getFirst()), count, Integer::sum);
            }
        }
        if (ingredients.isEmpty()) {
            return false;
        }
        //产物是带 AmmoId 组件的完整栈，所以每种口径各自成一条 EMC。
        mapper.addConversion(output.getCount(), NSSItem.createItem(output), ingredients);
        return true;
    }

    /**
     * 取配方的产物。
     *
     * <p>优先用 {@code getOutput()}（TaCZ 重载时已 init）；为空说明这一轮还没解析完，
     * 走 {@code TimelessAPI.getRecipe} 现建一份 —— 那条路径内部会调 {@code init()}。
     * 两条都拿不到就返回空，由调用方放弃这条配方。
     */
    private static ItemStack outputOf(RecipeHolder<?> recipeHolder, GunSmithTableRecipe recipe) {
        try {
            ItemStack direct = recipe.getOutput();
            if (direct != null && !direct.isEmpty()) {
                return direct;
            }
        } catch (RuntimeException e) {
            SpaceJoyMod.LOGGER.debug("[emc] gun smith table output unreadable for {}: {}", recipeHolder.id(), e.toString());
        }
        try {
            Class<?> api = Class.forName("com.tacz.guns.api.TimelessAPI");
            Method getRecipe = api.getMethod("getRecipe", Identifier.class);
            Object found = getRecipe.invoke(null, recipeHolder.id().identifier());
            if (found instanceof java.util.Optional<?> optional && optional.isPresent()
                    && optional.get() instanceof GunSmithTableRecipe rebuilt) {
                ItemStack stack = rebuilt.getOutput();
                if (stack != null && !stack.isEmpty()) {
                    return stack;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            SpaceJoyMod.LOGGER.debug("[emc] could not rebuild gun smith table output for {}", recipeHolder.id(), e);
        }
        return ItemStack.EMPTY;
    }

    private static List<ItemStack> matchingStacks(Ingredient ingredient) {
        List<ItemStack> out = new ArrayList<>();
        //26.x 是 items()（Stream<Holder<Item>>）；保留老版本的 getItems 兜底。
        try {
            ingredient.items().map(Holder::value).map(ItemStack::new).forEach(out::add);
            return out;
        } catch (Throwable ignored) {
            //落到下面的反射兜底。
        }
        try {
            Method legacy = Ingredient.class.getMethod("getItems");
            Object value = legacy.invoke(ingredient);
            if (value instanceof ItemStack[] stacks) {
                for (ItemStack stack : stacks) {
                    if (!stack.isEmpty()) {
                        out.add(stack);
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            SpaceJoyMod.LOGGER.debug("[emc] could not resolve ingredient items", e);
        }
        return out;
    }

    /**
     * 多候选材料交给 {@code fakeGroupManager} 表达「任意一个」。
     *
     * <p>与 ProjectEF 自己 {@code BaseRecipeTypeMapper} 的做法一致：先建一个占位 NSS，
     * 再为每个候选项加一条「候选 → 占位」的转换，最后由图算法取最小值。
     * 这样 tag 里无论哪个成员更便宜，配方成本都会跟着它走，不需要我们枚举判断。
     */
    private static void addFakeGroup(IMappingCollector<NormalizedSimpleStack, Long> mapper,
                                     INSSFakeGroupManager fakeGroupManager,
                                     Object2IntMap<NormalizedSimpleStack> ingredients,
                                     List<ItemStack> matches, int count) {
        Object2IntMap<NormalizedSimpleStack> candidates = new Object2IntOpenHashMap<>(matches.size());
        for (ItemStack stack : matches) {
            if (!stack.isEmpty()) {
                candidates.put(NSSItem.createItem(stack), 1);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        INSSFakeGroupManager.FakeGroupData group = fakeGroupManager.getOrCreateFakeGroupDirect(candidates, true, true);
        NormalizedSimpleStack dummy = group.dummy();
        ingredients.mergeInt(dummy, count, Integer::sum);
        if (group.created()) {
            for (NormalizedSimpleStack candidate : candidates.keySet()) {
                Object2IntMap<NormalizedSimpleStack> one = new Object2IntOpenHashMap<>(1);
                one.put(candidate, 1);
                mapper.addConversion(1, dummy, one);
            }
        }
    }

    /** 供日志排查：本映射器接管的配方类型 id。 */
    public static String handledRecipeType() {
        return RECIPE_TYPE_ID;
    }
}
