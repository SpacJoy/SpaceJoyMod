package net.spacejoy.mod.mixin.unbound;

import net.minecraft.resources.Identifier;
import net.spacejoy.mod.compat.iris.UnboundFieldPipelineCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 让 Unbound 的力场管线在光影下不映射到 Iris 的实体着色器。
 *
 * <p>注入点是 {@code RenderCompat.built(Identifier, Object)} 的 HEAD，对
 * {@code field_glow} / {@code field_tint} 直接取消整个方法 —— Unbound 就不会把它们交给 Iris，
 * 管线于是走回原版渲染路径，效果等价于登记成 {@code Program.NONE}。
 *
 * <h2>为什么选 built，而不选 assign 或改 PROGRAMS 表</h2>
 * <b>第一版（0.23.0）</b>：反射把 {@code RenderCompat.PROGRAMS} 里的这两条改成 {@code NONE}。
 * 运行时抛
 * {@code IllegalAccessException: Can not set static final java.util.Map field ... PROGRAMS}——
 * 那个字段是 {@code static final}，{@code setAccessible(true)} 只绕访问权限、<b>绕不过 final</b>。
 *
 * <p><b>第二版（0.23.1）</b>：改拦下游的 {@code assign(Identifier, Object, Program)}。
 * 运行时抛
 * {@code InvalidInjectionException: Invalid descriptor ... Expected (...RenderCompat$Program...) but found (...Object...)}——
 * Mixin 要求注入方法的参数类型<b>精确匹配</b>，而 {@code RenderCompat$Program} 这个类型
 * 本工程编译期拿不到（没把 18MB 的 Unbound 整包加进 compileOnly），只能退而写 Object，
 * 于是注入直接失败、连日志都打不出来。
 *
 * <p><b>本版</b>：回到 {@code built(Identifier, Object)}。它的两个参数都是原版类型
 * （{@code Identifier} / {@code Object}），签名能精确写出来，不需要任何 Unbound 的类。
 * 而 0.23.0 已经证明这个注入点<b>能成功应用</b>（那次的异常是从我们自己的方法体里抛出的，
 * 说明混入已经注进去了）。
 *
 * <h2>为什么取消 built 是安全的</h2>
 * 反汇编 {@code built} 可见它只做两件事：查 {@code PROGRAMS} 表拿到 {@code Program}，
 * 非 {@code NONE} 且开着光影时调 {@code assign(...)}。没有别的副作用。
 * 取消它只是不把这个管线交给 Iris —— 管线对象本身早就构造好了，渲染照旧，
 * 只是走原版路径而不是光影包的实体着色器。
 *
 * <p>混入配置里标 {@code remap = false}（目标是 Unbound 的类、非原版）；
 * 没装 Unbound 时由 {@code SpaceJoyMixinPlugin} 直接跳过本混入。
 */
@Mixin(targets = "me.moltea.unbound.client.RenderCompat", remap = false)
public abstract class UnboundFieldPipelineMixin {

    /**
     * 在 Unbound 登记每条管线时拦一道：力场那两条在开光影时直接不登记。
     *
     * <p>用 {@code require = 0}：Unbound 换版本把 {@code built} 改名或改签名时，
     * 宁可这条修复静默失效，也不要在启动期抛 {@code InvalidInjectionException} 把游戏带崩。
     *
     * @param id       管线 id
     * @param pipeline 管线对象（本混入不用，但要保持签名一致）
     */
    @Inject(method = "built", at = @At("HEAD"), cancellable = true, require = 0)
    private static void spacejoy$skipFieldPipeline(Identifier id, Object pipeline, CallbackInfo ci) {
        if (UnboundFieldPipelineCompat.shouldSkip(id)) {
            ci.cancel();
        }
    }
}
