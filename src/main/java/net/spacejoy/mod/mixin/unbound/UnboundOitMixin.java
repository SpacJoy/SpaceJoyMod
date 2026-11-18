package net.spacejoy.mod.mixin.unbound;

import net.spacejoy.mod.compat.iris.UnboundOitCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 开光影时把 Unbound 特效的 OIT 渲染关掉。
 *
 * <p>注入 {@code RenderKind.Builder#build()} 的 HEAD —— 它是所有自定义 {@code RenderType}
 * 的唯一出口（力场、射线、BOSS 光束、天空全都走它）。一处改动覆盖全部特效。
 *
 * <p>方法签名 {@code ()Lnet/minecraft/client/renderer/rendertype/RenderType;} 里
 * 没有任何 Unbound 的类型，注入方法只需要 {@code this} 和 {@code CallbackInfoReturnable}，
 * 不存在之前 {@code RenderCompat$Program} 那种描述符对不上的问题。
 *
 * <p>为什么不用「把 {@code RenderKind.Oit} 换成 {@code NONE} 再重建 RenderType」的写法：
 * {@code build()} 里对 {@code NONE} 走 {@code default} 分支（不调 {@code setOitPipelines}），
 * 所以只要在 {@code build()} 执行前把字段改成 {@code NONE}，产出的 {@code RenderType}
 * 天然就是「无 OIT」的普通透明类型，不需要额外处理。
 *
 * <p>根因分析见 {@link UnboundOitCompat}。
 */
@Mixin(targets = "me.moltea.unbound.mc.render.RenderKind$Builder", remap = false)
public abstract class UnboundOitMixin {

    /**
     * 在构建 {@code RenderType} 之前改写 OIT 设置。
     *
     * <p>用 {@code require = 0}：Unbound 换版本改了这个方法名或签名时，
     * 宁可静默失效，也不要在启动期抛 {@code InvalidInjectionException}。
     */
    @Inject(method = "build", at = @At("HEAD"), require = 0)
    private void spacejoy$disableOitUnderShaders(CallbackInfoReturnable<Object> cir) {
        // this 就是 RenderKind.Builder 实例。
        UnboundOitCompat.disableOitUnderShaders(this);
    }
}
