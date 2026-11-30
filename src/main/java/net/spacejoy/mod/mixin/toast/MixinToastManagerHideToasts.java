package net.spacejoy.mod.mixin.toast;

import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 拦掉右上角弹出来的通知条（toast）。
 *
 * <p>原版所有通知最后都走同一个入口 {@code ToastManager#addToast}，进队之后才由
 * {@code update()} 摆到右上角。所以这里在入队前取消就够，不用碰队列、槽位和渲染。
 *
 * <p>按类型分两组开关，理由是不该一刀切：
 * <ul>
 *   <li>{@code AdvancementToast}（进度达成）+ {@code RecipeToast}（解锁新配方）—— 这两类是刷屏主力，
 *       合成表一多、成就一多，玩着玩着右上角就没停过</li>
 *   <li>{@code SystemToast}（存档/截图/加入服务器等系统提示）+ {@code TutorialToast}（新手引导）</li>
 * </ul>
 * 音乐播放提示（{@code NowPlayingToast}）不在这里拦：它是玩家自己按了播放才出现的，属于反馈不是打扰。
 *
 * <p>只拦「弹出来」这一步，数据本身照常记录 —— 进度照旧达成、配方照旧解锁，
 * 打开进度界面和配方书都在，只是不再弹条。
 */
@Mixin(ToastManager.class)
public abstract class MixinToastManagerHideToasts {
    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void spacejoy$hideToast(Toast toast, CallbackInfo ci) {
        if (spacejoy$shouldHide(toast)) {
            ci.cancel();
        }
    }

    /**
     * 判定放在这里而不是 {@code SpaceJoyConfig}：那些类型都是客户端专属类，
     * 放进配置类会让服务端加载配置时去解析 {@code net.minecraft.client.*}。
     */
    private static boolean spacejoy$shouldHide(Toast toast) {
        if (toast instanceof AdvancementToast || toast instanceof RecipeToast) {
            return SpaceJoyConfig.isHideProgressToasts();
        }
        if (toast instanceof SystemToast || toast instanceof TutorialToast) {
            return SpaceJoyConfig.isHideSystemToasts();
        }
        return false;
    }
}
