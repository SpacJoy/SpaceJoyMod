package net.spacejoy.mod.mixin.sodium;

import net.caffeinemc.mods.sodium.client.compatibility.workarounds.Workarounds;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 Sodium 的 NVIDIA「线程优化屏蔽」workaround 可以被配置摘除。
 *
 * <p>Sodium 只要检测到 NVIDIA 卡就无条件启用 {@code NVIDIA_THREADED_OPTIMIZATIONS_BROKEN}，
 * 不看驱动版本。它对应的崩溃 bug（issue #1486）只存在于 526.47 ≤ 驱动 &lt; 536.23，
 * 之后的驱动早已修复；workaround 本身靠 {@code GL_DEBUG_OUTPUT_SYNCHRONOUS} 强制驱动
 * 单线程提交 GL 命令，在渲染线程 CPU 吃紧的整合包里是实打实的帧率代价。
 *
 * <p>这里让 {@code isWorkaroundEnabled} 对该项返回 false，所有消费方
 * （GL 上下文改动、选项可用性等）统一视为未启用。其它 workaround 不受影响。
 * 命令行伪装那一半在 {@link SodiumNvidiaWorkaroundsMixin} 里拦。
 */
@Mixin(value = Workarounds.class, remap = false)
public abstract class SodiumWorkaroundsMixin {
    @Inject(method = "isWorkaroundEnabled", at = @At("HEAD"), cancellable = true, require = 1)
    private static void spacejoy$skipNvidiaThreadedOptWorkaround(Workarounds.Reference id,
                                                                 CallbackInfoReturnable<Boolean> cir) {
        if (id == Workarounds.Reference.NVIDIA_THREADED_OPTIMIZATIONS_BROKEN
                && SpaceJoyConfig.isSodiumNvidiaWorkaroundRemoval()) {
            cir.setReturnValue(false);
        }
    }
}