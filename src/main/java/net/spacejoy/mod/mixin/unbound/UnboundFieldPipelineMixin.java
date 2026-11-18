package net.spacejoy.mod.mixin.unbound;

import net.minecraft.resources.Identifier;
import net.spacejoy.mod.compat.iris.UnboundFieldPipelineCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 Unbound 登记每条渲染管线时，顺手把力场那两条在光影下退回原版渲染。
 *
 * <p>注入点选 {@code RenderCompat.built(Identifier, Object)} 的 HEAD，因为：
 * <ul>
 *   <li>它是 Unbound 每建好一条管线就会进来的地方，静态块此时一定已经跑完
 *       （{@code PROGRAMS} 已初始化，可以安全反射改写）</li>
 *   <li>在这里改，比在 {@code built} 之后再补更早 —— 首次 {@code built} 调用就会用上新表</li>
 * </ul>
 *
 * <p>目标类是 {@code me.moltea.unbound.client.RenderCompat}，属于 Unbound 而非原版，
 * 所以混入配置里标 {@code remap = false}；没装 Unbound 时由
 * {@code SpaceJoyMixinPlugin} 直接跳过本混入。
 *
 * <p>具体为什么要把 {@code field_glow}/{@code field_tint} 改成 {@code NONE}，
 * 见 {@link UnboundFieldPipelineCompat} 的类注释。
 */
@Mixin(targets = "me.moltea.unbound.client.RenderCompat", remap = false)
public abstract class UnboundFieldPipelineMixin {

    /**
     * 第一次有管线建好时先调 {@link UnboundFieldPipelineCompat#applyIfShadersActive()}，
     * 之后它内部会自己判重，不会重复改表。
     *
     * <p>用 {@code require = 0}：Unbound 换版本把 {@code built} 改名或改签名时，
     * 宁可这条修复静默失效，也不要在启动期抛 {@code InvalidInjectionException} 把游戏带崩。
     */
    @Inject(method = "built", at = @At("HEAD"), require = 0)
    private static void spacejoy$fixFieldPipelineUnderShaders(Identifier id, Object pipeline, CallbackInfo ci) {
        UnboundFieldPipelineCompat.applyIfShadersActive();
    }
}
