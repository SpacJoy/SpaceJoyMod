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
 * <p>注入点是 {@code RenderCompat.assign(Identifier, Object, Program)} 的 HEAD ——
 * 那是 Unbound 唯一「把一条自定义管线交给 Iris」的出口。在这里对
 * {@code field_glow} / {@code field_tint} 直接取消，效果等价于把它们登记成
 * {@code Program.NONE}（不做映射、走原版渲染）。
 *
 * <p><b>为什么不在 {@code built} 里改 PROGRAMS 表</b>：第一版那么做，运行时抛了
 * {@code IllegalAccessException: Can not set static final ... PROGRAMS} ——
 * 那个字段是 {@code static final}，反射绕不过 final，现代 JVM 直接拒绝。
 * 改拦 {@code assign} 就不碰任何 final 状态，也顺带让 {@code ASSIGNED} 的登记照常发生，
 * Unbound 自己的逻辑不会察觉到异常。
 *
 * <p>混入配置里标 {@code remap = false}（目标是 Unbound 的类、非原版）；
 * 没装 Unbound 时由 {@code SpaceJoyMixinPlugin} 直接跳过本混入。
 */
@Mixin(targets = "me.moltea.unbound.client.RenderCompat", remap = false)
public abstract class UnboundFieldPipelineMixin {

    /**
     * 在 Unbound 准备把管线映射给 Iris 时拦一道。
     *
     * <p>用 {@code require = 0}：Unbound 换版本把 {@code assign} 改名或改签名时，
     * 宁可这条修复静默失效，也不要在启动期抛 {@code InvalidInjectionException} 把游戏带崩。
     *
     * @param id       管线 id
     * @param pipeline 管线对象（本混入不用，但要保持签名一致）
     * @param program  映射目标（本混入不用，但要保持签名一致）
     */
    @Inject(
            method = "assign(Lnet/minecraft/resources/Identifier;Ljava/lang/Object;"
                    + "Lme/moltea/unbound/client/RenderCompat$Program;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private static void spacejoy$skipFieldPipelineAssign(Identifier id, Object pipeline, Object program, CallbackInfo ci) {
        if (UnboundFieldPipelineCompat.shouldSkipAssign(id)) {
            ci.cancel();
        }
    }
}
