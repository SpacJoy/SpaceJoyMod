package net.spacejoy.mod.compat.emc;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 让 ProjectEF 能给 Create / Unbound 的机器配方算 EMC。
 *
 * <h2>为什么需要它</h2>
 * ProjectEF 的 EMC 是<b>从配方反推</b>的图计算：它遍历 {@code RecipeManager} 里每条配方，
 * 把「输入 → 输出」当成一次物质转换，输入有值就推输出。
 * 但它只认原版的 {@code CraftingRecipe} / {@code AbstractCookingRecipe} /
 * {@code SingleItemRecipe} / {@code SmithingRecipe}（见 ProjectEF 的
 * {@code FallbackRecipeTypeMapper#handleRecipe}）。Create 的 {@code create:crushing} 和
 * Unbound 的 {@code unbound:crushing} / {@code unbound:zero_g_forging} 都是自己的 Recipe 实现，
 * 一条都扫不到 —— 结果这些机器的产出（各种粉、宝石、锭）在 ProjectEF 眼里「无来源」，不给 EMC。
 *
 * <h2>为什么必须实现接口而不是反射</h2>
 * ProjectEF 的 {@code AnnotationHelper#createOrGetInstance} 第一行就是
 * {@code Class.forName(className).asSubclass(baseClass)}；
 * 类没实现接口就直接抛 {@code ClassCastException}，根本走不到「实例化」那一步。
 * 所以只能用 {@code compileOnly} 引入 ProjectEF 的 api jar 来实现这个接口 ——
 * 好在 ProjectEF 的 api 包是稳定的公开面，而且它自己就是这整合包的固定组件。
 *
 * <h2>为什么用关系而不是写死值</h2>
 * 一旦调 {@code setValueBefore} 写死数值，就和 ProjectEF 的整张图谱脱钩：
 * 上游改一个矿石的价，这边不会跟着变。走 {@link IRecipeTypeMapper} 是把
 * 「这条配方怎么读」教给 ProjectEF，剩下的传播交给它自己算。
 *
 * <h2>为什么编译期依赖不违反本工程的「只走反射」约定</h2>
 * 那条约定是为了「换 MC 线 / 换加载器时能整块丢掉」。这里不同：ProjectEF 的 api 包
 * 从 1.20 到 26.3 结构没变，而且这个 mapper 是<b>可选</b>的 ——
 * {@code fabric.mod.json} 里只在 {@code projecte:recipe_type_mappers} 登记，
 * ProjectEF 自己读那个键才会加载本类；没装 ProjectEF 时没人碰它，
 * jar 里多几个 class 文件不影响启动。这也是 {@link EmcCompat#init()} 刻意
 * 不引用本类的原因（一旦引用就会被迫提前加载，进而 NoClassDefFoundError）。
 */
@RecipeTypeMapper(priority = 100)
public class SpaceJoyRecipeTypeMapper implements IRecipeTypeMapper {

    /**
     * 要接管的配方类型 id。按「单输入单输出」筛选：
     * 多输入的机器（Create 的 {@code mixing} / {@code compacting}）需要加热条件、流体输入，
     * 简单当物质转换会把值算歪，这里先不碰。
     */
    private static final Set<String> HANDLED_TYPES = Set.of(
            "create:crushing",
            "create:milling",
            "create:cutting",
            "create:pressing",
            "create:haunting",
            "create:splashing",
            "create:sandpaper_polishing",
            "unbound:crushing",
            "unbound:zero_g_forging"
    );

    @Override
    public String getName() {
        return "SpaceJoy Compat";
    }

    @Override
    public String getTranslationKey() {
        return "spacejoy_mod.projecte.mapper.spacejoy_compat";
    }

    @Override
    public String getDescription() {
        return "Adds conversions for Create and Unbound processing recipes "
                + "(crushing, milling, cutting, pressing, haunting, splashing, sandpaper polishing, zero-g forging).";
    }

    @Override
    public boolean canHandle(RecipeType<?> recipeType) {
        Identifier id = BuiltInRegistries.RECIPE_TYPE.getKey(recipeType);
        if (id == null || !HANDLED_TYPES.contains(id.toString())) {
            return false;
        }
        // 跟着 Unbound / Create 各自的开关走，玩家关掉哪一边就只接管另一边。
        return switch (id.getNamespace()) {
            case "create" -> SpaceJoyConfig.isCreateEmc();
            case "unbound" -> SpaceJoyConfig.isUnboundEmc();
            default -> false;
        };
    }

    @Override
    public boolean handleRecipe(IMappingCollector<NormalizedSimpleStack, Long> mapper, RecipeHolder<?> recipeHolder,
                                RegistryAccess registryAccess, INSSFakeGroupManager fakeGroupManager) {
        Recipe<?> recipe = recipeHolder.value();
        try {
            List<ItemStack> outputs = outputsOf(recipe, registryAccess);
            List<Ingredient> inputs = inputsOf(recipe);
            if (outputs.isEmpty() || inputs.isEmpty()) {
                return false;
            }
            boolean handled = false;
            for (ItemStack output : outputs) {
                if (output.isEmpty()) {
                    continue;
                }
                for (Ingredient input : inputs) {
                    // Ingredient 可能匹配多个物品（tag 形式）。ProjectEF 的语义是
                    // 「任意一个匹配到的物品都行」，所以拆成多条转换 —— 每条都用同一个输入物品，
                    // 由它的图算法取最小值，效果等价于「这个 tag 里最便宜的那个」。
                    for (NormalizedSimpleStack nss : toNss(input)) {
                        mapper.addConversion(output.getCount(), NSSItem.createItem(output.getItem()), List.of(nss));
                    }
                }
                handled = true;
            }
            return handled;
        } catch (Throwable t) {
            SpaceJoyMod.LOGGER.debug("[emc] 配方 {} 转换失败：{}", recipeHolder.id(), t.toString());
            return false;
        }
    }

    /**
     * 按配方实际类型取产物。
     *
     * <p>Create 的 crushing/milling 产物是 {@code List<ProcessingOutput>}（带 {@code chance}），
     * 这里只取 {@code chance >= 1}（也就是必定产出）的那几项：概率产物如果也算进去，
     * 会把平均收益当成保底收益，等价于变相刷 EMC。概率产物在 Create 的语义里属于「额外掉落」，
     * 和原版配方的「副产物」一个性质，ProjectEF 自己对原版概率产物也是忽略的。
     */
    private static List<ItemStack> outputsOf(Recipe<?> recipe, RegistryAccess registryAccess) {
        // Create 的 results() → List<ProcessingOutput>
        try {
            Method results = recipe.getClass().getMethod("results");
            Object value = results.invoke(recipe);
            if (value instanceof List<?> list && !list.isEmpty()) {
                List<ItemStack> out = new ArrayList<>(list.size());
                for (Object entry : list) {
                    if (entry == null) {
                        continue;
                    }
                    Object chance = null;
                    try {
                        chance = entry.getClass().getMethod("chance").invoke(entry);
                    } catch (ReflectiveOperationException ignored) {
                        // 没有 chance 字段就当成必定产出。
                    }
                    if (chance instanceof Float f && f < 1.0F) {
                        continue;
                    }
                    Object stack = entry.getClass().getMethod("create").invoke(entry);
                    if (stack instanceof ItemStack is && !is.isEmpty()) {
                        out.add(is);
                    }
                }
                if (!out.isEmpty()) {
                    return out;
                }
            }
        } catch (ReflectiveOperationException ignored) {
            // 不是 Create 那套，继续往下试。
        }
        // Unbound 的 result() → ItemStackTemplate
        try {
            Object v = recipe.getClass().getMethod("result").invoke(recipe);
            ItemStack stack = toStack(v);
            if (stack != null && !stack.isEmpty()) {
                return List.of(stack);
            }
        } catch (ReflectiveOperationException ignored) {
            // 继续。
        }
        // 最后试 getResultItem（26.x 是 getResultItem(RegistryAccess)，老版本是 display()）
        for (String name : new String[]{"getResultItem"}) {
            try {
                Method m = recipe.getClass().getMethod(name, RegistryAccess.class);
                Object v = m.invoke(recipe, registryAccess);
                if (v instanceof ItemStack stack && !stack.isEmpty()) {
                    return List.of(stack);
                }
            } catch (Throwable ignored) {
                // 签名对不上就换下一个。
            }
        }
        return List.of();
    }

    /**
     * 取输入。
     *
     * <p>Unbound 的 {@code zero_g_forging} 用 {@code List<Input>}（每个 Input 带 {@code count}），
     * 这里按元素拆成若干个 {@link Ingredient}，{@code count>1} 就重复添加，
     * 让 ProjectEF 按数量计价 —— 它内部会把重复的合并成 {@code amount=N}。
     */
    private static List<Ingredient> inputsOf(Recipe<?> recipe) {
        List<Ingredient> out = new ArrayList<>();
        // 单输入类型：ingredient()
        try {
            Object v = recipe.getClass().getMethod("ingredient").invoke(recipe);
            if (v instanceof Ingredient ing && !ing.isEmpty()) {
                out.add(ing);
                return out;
            }
        } catch (ReflectiveOperationException ignored) {
            // 不是单输入类型。
        }
        // 多输入类型：ingredients() / input()
        for (String name : new String[]{"ingredients", "input"}) {
            try {
                Object v = recipe.getClass().getMethod(name).invoke(recipe);
                if (v instanceof List<?> list) {
                    for (Object entry : list) {
                        collectIngredient(entry, out);
                    }
                    if (!out.isEmpty()) {
                        return out;
                    }
                }
            } catch (ReflectiveOperationException ignored) {
                // 换下一个候选方法名。
            }
        }
        // 最后走原版的 placementInfo（26.x 的新接口）
        try {
            var info = recipe.placementInfo();
            if (info != null) {
                for (Ingredient ing : info.ingredients()) {
                    if (!ing.isEmpty()) {
                        out.add(ing);
                    }
                }
            }
        } catch (Throwable ignored) {
            // 放弃。
        }
        return out;
    }

    /**
     * 把 {@link Ingredient} 展开成 ProjectEF 的 {@link NormalizedSimpleStack}。
     *
     * <p>Ingredient 里可能是单个物品、也可能是 tag。tag 用 {@code NSSTag} 表达，
     * ProjectEF 的 {@code TagMapper} 会在最后把 tag 和成员物品互相打通，
     * 所以这里直接交 tag 就行，不用自己枚举成员。
     */
    private static List<NormalizedSimpleStack> toNss(Ingredient ingredient) {
        List<NormalizedSimpleStack> out = new ArrayList<>();
        // 26.x 是 items()（Stream<Holder<Item>>）；早期版本叫 getItems()（List<ItemStack>）。
        // 用 items() 是本工程链接的版本，换 MC 线时这里需要跟着改。
        ingredient.items().forEach(holder -> out.add(NSSItem.createItem(holder)));
        return out;
    }

    /** 单个元素可能是 Ingredient，也可能是 Unbound 的 {@code ForgeRecipe$Input} 包装。 */
    private static void collectIngredient(Object entry, List<Ingredient> out) {
        if (entry == null) {
            return;
        }
        if (entry instanceof Ingredient ing) {
            if (!ing.isEmpty()) {
                out.add(ing);
            }
            return;
        }
        try {
            Object inner = entry.getClass().getMethod("ingredient").invoke(entry);
            if (!(inner instanceof Ingredient ing) || ing.isEmpty()) {
                return;
            }
            int count = 1;
            try {
                Object c = entry.getClass().getMethod("count").invoke(entry);
                if (c instanceof Integer i && i > 0) {
                    count = i;
                }
            } catch (ReflectiveOperationException ignored) {
                // 没有 count 就当 1 个。
            }
            for (int i = 0; i < count; i++) {
                out.add(ing);
            }
        } catch (ReflectiveOperationException ignored) {
            // 认不出来的元素直接跳过。
        }
    }

    /** {@code ItemStackTemplate} / {@code ItemStack} / {@code Holder<Item>} 统一转成 ItemStack。 */
    private static ItemStack toStack(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof ItemStack stack) {
            return stack;
        }
        for (String name : new String[]{"create", "toStack"}) {
            try {
                Object r = value.getClass().getMethod(name).invoke(value);
                if (r instanceof ItemStack is) {
                    return is;
                }
            } catch (ReflectiveOperationException ignored) {
                // 试下一个方法名。
            }
        }
        if (value instanceof Holder<?> holder && holder.value() instanceof Item item) {
            return new ItemStack(item);
        }
        return null;
    }

    /** 接管的配方类型数量，仅供日志排查。 */
    public static int handledTypeCount() {
        return HANDLED_TYPES.size();
    }
}
