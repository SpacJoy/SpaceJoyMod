package net.spacejoy.mod.mixin;

import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.StrictJsonParser;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修复 Unbound 内嵌数据包里 Create 兼容配方的字段写成复数、导致整张 recipe 注册表加载失败的问题。
 *
 * <p><b>现象</b>：进存档时 {@code Failed to load registries due to errors}，
 * 日志里 74 条 {@code Errors in element unbound:compat/create/...}，
 * 每条都是 {@code No key ingredient in MapLike[... "type":"create:crushing","ingredients":[...]]}。
 *
 * <p><b>根因</b>：Create 的 {@code CrushingRecipe} / {@code MillingRecipe} codec 只认单数
 * {@code ingredient}（对照 Create 本体 {@code data/create/recipe/crushing/*.json} 全是单数），
 * 而 Unbound 的 {@code unbound_pack.jar} 里 74 个兼容配方写成了复数数组。
 * 这两个类型在 Create 里是「单输入单输出」，复数形式从语义上就不成立。
 *
 * <p><b>为什么在这里修而不是改 jar</b>：配方全在 Unbound 的 JiJ 内嵌包
 * {@code META-INF/jars/unbound_pack.jar} 里（98 MB / 34763 条目），改 jar 等于每次
 * Unbound 更新都得重打一遍，还破坏文件完整性。这里在「解析失败」之后补一次，
 * Unbound 换个版本、作者哪天修好了，本混入都自动失效，不需要跟着改。
 *
 * <p><b>为什么挂在「失败之后」而不是「解析之前」</b>：这是整个设计里最关键的一点。
 * Create 里确实有一批类型本来就用复数 {@code ingredients}（{@code compacting} / {@code mixing} /
 * 以及原版的 {@code crafting_shapeless}），如果无脑在解析前改写，会把这些正常配方改坏。
 * 挂在 RETURN 上、只在返回值是 {@code Either.right(异常)} 时才补救，就保证了
 * <b>任何原本能解析成功的配方都不会被这个混入碰一下</b>。
 *
 * <p><b>为什么方法不带泛型</b>：{@code loadFromResource} 是
 * {@code static <T> Either<T, Exception> loadFromResource(Decoder<T>, ...)}，
 * 但 Mixin 注入时<b>不能</b>把目标方法的类型变量写进混入方法的签名 —— 字节码层面
 * 类型变量已被擦除成 {@code Decoder} / {@code RegistryOps} / {@code ResourceKey} / {@code Either}，
 * 写 {@code <T>} 会让 Mixin 找不到匹配的注入点。这里一律用原始类型。
 */
@Mixin(targets = "net.minecraft.resources.RegistryLoadTask$PendingRegistration")
public abstract class UnboundCreateRecipeFixMixin {

    /**
     * Create 里「单输入」的配方类型白名单 —— 这些类型的 codec 只认 {@code ingredient}。
     *
     * <p>不收录 {@code create:compacting} / {@code create:mixing}：它们本来就用复数，
     * 属于正常写法。要加新类型，先从 Create 本体 {@code data/create/recipe/<type>/}
     * 抽一个文件确认字段名再往里加。
     */
    private static final Set<String> SINGLE_INPUT_TYPES = Set.of(
            "create:crushing",
            "create:milling",
            "create:cutting",
            "create:pressing",
            "create:haunting",
            "create:splashing",
            "create:deploying",
            "create:item_application",
            "create:filling",
            "create:emptying",
            "create:sandpaper_polishing"
    );

    /**
     * 补救入口：原解析失败 → 若像是「复数写成单数」的坑，改写后再解析一次。
     *
     * <p>描述符写全是因为同一个类里还有个 {@code findAndLoadFromResource}，
     * 只写方法名虽然不会撞上（名字不同），但写全能让 Mixin 在目标方法签名变化时
     * 直接报错而不是安静地不注入 —— 后者会变成「装了模组但没修好」这种最难查的情况。
     */
    @Inject(
            method = "loadFromResource(Lcom/mojang/serialization/Decoder;Lnet/minecraft/resources/RegistryOps;"
                    + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/server/packs/resources/Resource;)"
                    + "Lcom/mojang/datafixers/util/Either;",
            at = @At("RETURN"),
            cancellable = true
    )
    private static void spacejoy$rescueCreateCompatRecipe(Decoder decoder, RegistryOps ops, ResourceKey key,
                                                          Resource resource,
                                                          CallbackInfoReturnable<Either> cir) {
        if (!SpaceJoyConfig.isUnboundCreateRecipeFix()) {
            return;
        }
        // 只处理解析失败的情况。成功的一律不碰 —— 这是本混入不误伤正常配方的保证。
        Either result = cir.getReturnValue();
        if (result == null || result.right().isEmpty()) {
            return;
        }
        Identifier id = key.identifier();
        if (!"unbound".equals(id.getNamespace()) || !id.getPath().contains("create")) {
            return;
        }
        try {
            Object fixed = spacejoy$reparseWithSingularIngredient(decoder, ops, resource);
            if (fixed != null) {
                cir.setReturnValue(Either.left(fixed));
                SpaceJoyMod.LOGGER.debug("[unbound-create-fix] 已修正配方 {}", id);
            }
        } catch (Throwable t) {
            // 补救失败就把原始异常继续往上抛，行为和不装本模组时一致，不掩盖真实错误。
            SpaceJoyMod.LOGGER.debug("[unbound-create-fix] 修正 {} 失败：{}", id, t.toString());
        }
    }

    /**
     * 读出资源原文、把 {@code "ingredients":[X]} 改写成 {@code "ingredient":X}，再走一遍解码。
     *
     * @return 解码成功的配方；不是本混入该管的情况则返回 null
     */
    private static Object spacejoy$reparseWithSingularIngredient(Decoder decoder, RegistryOps ops, Resource resource)
            throws Exception {
        // Resource.open() 每次都向 IoSupplier 要一个新流，所以失败后重读完全安全。
        JsonElement parsed = StrictJsonParser.parse(resource.readAllAsString());
        if (!parsed.isJsonObject()) {
            return null;
        }
        JsonObject json = parsed.getAsJsonObject();
        JsonElement typeElement = json.get("type");
        if (typeElement == null || !typeElement.isJsonPrimitive()) {
            return null;
        }
        if (!SINGLE_INPUT_TYPES.contains(typeElement.getAsString())) {
            return null;
        }
        JsonElement ingredients = json.get("ingredients");
        if (ingredients == null || !ingredients.isJsonArray()) {
            return null;
        }
        JsonArray array = ingredients.getAsJsonArray();
        // 多输入的类型不该走这条补救路径：上面的白名单已经把多输入类型排除掉了，
        // 这里再挡一次，避免将来白名单加错类型时把配方静默改少。
        if (array.size() != 1) {
            return null;
        }
        json.remove("ingredients");
        json.add("ingredient", array.get(0));

        DataResult<?> decoded = decoder.parse(ops, json);
        Optional<?> value = decoded.result();
        return value.orElse(null);
    }
}
