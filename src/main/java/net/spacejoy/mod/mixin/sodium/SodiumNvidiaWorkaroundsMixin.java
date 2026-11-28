package net.spacejoy.mod.mixin.sodium;

import net.caffeinemc.mods.sodium.client.compatibility.workarounds.nvidia.NvidiaWorkarounds;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 摘除 NVIDIA workaround 的另一半：进程命令行伪装。
 *
 * <p>{@code applyEnvironmentChanges} 只判「有没有 NVIDIA 卡」，不经过
 * {@code isWorkaroundEnabled}，所以光拦那边不够。它在建 GLFW 窗口前把进程命令行
 * 改成 {@code "net.caffeinemc.sodium / net.minecraft.client.main.Main /"}，
 * 让驱动把 javaw 识别成 Minecraft 并套用负优化档案。这里直接取消整个方法。
 *
 * <p>之后的 {@code undoEnvironmentChanges}（resetCommandLine）是幂等复位，照常放行无害。
 */
@Mixin(value = NvidiaWorkarounds.class, remap = false)
public abstract class SodiumNvidiaWorkaroundsMixin {
    @Inject(method = "applyEnvironmentChanges", at = @At("HEAD"), cancellable = true, require = 1)
    private static void spacejoy$skipCommandLineSpoof(CallbackInfo ci) {
        if (SpaceJoyConfig.isSodiumNvidiaWorkaroundRemoval()) {
            ci.cancel();
        }
    }
}