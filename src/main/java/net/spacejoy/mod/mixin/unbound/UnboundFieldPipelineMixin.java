package net.spacejoy.mod.mixin.unbound;

import net.minecraft.resources.Identifier;
import net.spacejoy.mod.compat.iris.UnboundFieldPipelineCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 让 Unbound 的发光特効管线在开光影时不登记给 Iris。
 *
 * <p>注入 {@code RenderCompat.built(Identifier, Object)} 的 HEAD，命中就取消整个方法。
 * 反汇编确认 {@code built} 的全部逻辑只有：判断 namespace/path → 查 {@code PROGRAMS} 拿 Program
 * → 非 NONE 且开着光影时往 {@code ASSIGNED} 登记并调 {@code assign}。没有别的副作用，
 * 取消它等于「这条管线不交给光影包」，管线照旧按原版路径渲染。
 *
 * <p>为什么挑这个注入点：它的两个参数都是原版类型（{@code Identifier} / {@code Object}），
 * 签名能精确写出。相比之下 {@code assign(Identifier, Object, RenderCompat$Program)}
 * 的第三个参数是 Unbound 的枚举，本工程编译期拿不到，写成 {@code Object} 会触发
 * {@code InvalidInjectionException}（试过，见 CHANGELOG 0.23.1）。
 *
 * <p>具体拦哪 7 条、为什么拦，见 {@link UnboundFieldPipelineCompat}。
 */
@Mixin(targets = "me.moltea.unbound.client.RenderCompat", remap = false)
public abstract class UnboundFieldPipelineMixin {

    /**
     * @param id       管线 id
     * @param pipeline 管线对象（本混入不用，但要保持签名一致）
     */
    @Inject(method = "built", at = @At("HEAD"), cancellable = true, require = 0)
    private static void spacejoy$skipEmissivePipelines(Identifier id, Object pipeline, CallbackInfo ci) {
        if (UnboundFieldPipelineCompat.shouldSkip(id)) {
            ci.cancel();
        }
    }
}
