package net.spacejoy.mod.feature.punchy;

import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 把 Punchy 自绘手臂的姿态喂给 GGTU 的手部插帧通路。
 *
 * <p>GGTU 原本在 {@code FirstPersonHandsAndItemsRenderer.submitArmWithItem} 里抓手臂姿态。Punchy 在同一个
 * 位置取消原版手臂、改在自己的 {@code submitHandsWithItems} 里画，于是 GGTU 那两处注入一个都抓不到，
 * 插帧时手部只剩真实帧率。Punchy 的公开 API 能拿到它当帧画出来的手臂矩阵，这里取出来按 GGTU 期望的
 * 格式塞回去。
 *
 * <p>GGTU 是 ARR 许可、也没有可直链的构建，所以不引它的类，全部走反射；Punchy 有公开 API 且已在编译
 * 类路径里，直连。任一边缺失、改名或改签名时这里静默失效，不影响游戏。
 */
public final class PunchyGgtuHandBridge {
    private static final String HAND_MOTION_CLASS = "com.maxim.resolutionscaler.render.HandMotion";
    private static final String BRIDGE_ID = "spacejoy_ggtu_hand";

    /** GGTU 收的矩阵都是视图空间（已含 modelview），所以 modelview 传单位阵。 */
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final Matrix4f RIGHT_EYE = new Matrix4f();
    private static final Matrix4f LEFT_EYE = new Matrix4f();

    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private PunchyGgtuHandBridge() {
    }

    public static void init() {
        if (!CompatFlags.PUNCHY_LOADED || !CompatFlags.GGTU_LOADED) {
            return;
        }
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }
        try {
            punchy.api.PunchyApi.onFrame(BRIDGE_ID, "end", PunchyGgtuHandBridge::onFrameEnd);
        } catch (RuntimeException | LinkageError e) {
            SpaceJoyMod.LOGGER.warn("failed to register the Punchy frame hook for GGTU hand smoothing", e);
        }
    }

    private static void onFrameEnd(float partialTick, long pass) {
        if (!SpaceJoyConfig.isPunchyGgtuHandSmooth()) {
            return;
        }
        HandMotion hand = HandMotion.resolve();
        if (hand == null) {
            return;
        }
        // Punchy 的 armMatrix 读的是「刚画完的这一帧」：Frames.run 先做 frameEnd 的双缓冲交换再回调，
        // 时机正好对上 GGTU 在 present 末尾结算的那一次 endFrame。
        boolean right = punchy.api.PunchyApi.armMatrix(false, RIGHT_EYE);
        boolean left = punchy.api.PunchyApi.armMatrix(true, LEFT_EYE);
        if (!right && !left) {
            return;
        }
        if (right) {
            hand.captureArm(true, RIGHT_EYE);
            hand.captureHand(RIGHT_EYE);
        }
        if (left) {
            hand.captureArm(false, LEFT_EYE);
            if (!right) {
                // 只画了一只手时，整体手部矩阵跟着它走；两只都画时以主手为准（GGTU 自己也是后写覆盖）。
                hand.captureHand(LEFT_EYE);
            }
        }
    }

    /**
     * GGTU {@code com.maxim.resolutionscaler.render.HandMotion} 的反射外壳。
     *
     * <p>只用到三个静态方法，且都必须带单位 modelview 调用：Punchy 给的已经是视图空间矩阵，
     * 再乘一次 {@code RenderSystem.getModelViewStack()} 会把 modelview 算两遍。
     */
    private static final class HandMotion {
        private static HandMotion cached;
        private static boolean unavailable;

        private final Method captureArm;
        private final Method capture;

        private HandMotion(Method captureArm, Method capture) {
            this.captureArm = captureArm;
            this.capture = capture;
        }

        static HandMotion resolve() {
            if (cached != null || unavailable) {
                return cached;
            }
            try {
                Class<?> type = Class.forName(HAND_MOTION_CLASS);
                Method arm = type.getMethod("captureArm", boolean.class, Object.class,
                        org.joml.Matrix4fc.class, Matrix4f.class, boolean.class);
                Method hand = type.getMethod("capture", org.joml.Matrix4fc.class, Matrix4f.class);
                cached = new HandMotion(arm, hand);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // GGTU 改了签名或压根没这个类：记一次就不再重试，避免每帧抛异常。
                unavailable = true;
                SpaceJoyMod.LOGGER.debug("GGTU hand smoothing unavailable, hand matrices will not be forwarded", e);
            }
            return cached;
        }

        void captureArm(boolean right, Matrix4f armEye) {
            try {
                captureArm.invoke(null, right, null, IDENTITY, armEye, false);
            } catch (ReflectiveOperationException | RuntimeException e) {
                unavailable = true;
            }
        }

        void captureHand(Matrix4f armEye) {
            try {
                capture.invoke(null, IDENTITY, armEye);
            } catch (ReflectiveOperationException | RuntimeException e) {
                unavailable = true;
            }
        }
    }
}
