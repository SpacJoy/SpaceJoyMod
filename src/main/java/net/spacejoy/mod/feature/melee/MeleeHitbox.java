package net.spacejoy.mod.feature.melee;

import net.minecraft.world.phys.Vec3;

/**
 * 近战挥击范围的形状。
 *
 * <p>三种形状对应三种挥法：横扫是一条扁宽的「带子」竖在面前；竖劈是一条窄高的「门板」；
 * 直刺是一个「方盒」往前伸。尺寸都是「以攻击范围 {@code range} 为基准」算的，
 * 所以调范围时挥击范围跟着等比缩放。
 */
public enum MeleeHitbox {
    /** 横扫：宽 {@code 2r}、高 {@code r/3}、深 {@code r}。 */
    HORIZONTAL_PLANE,
    /** 竖劈：宽 {@code r/3}、高 {@code 2r}、深 {@code r}。 */
    VERTICAL_PLANE,
    /** 直刺：宽 {@code r/2}、高 {@code r/2}、深 {@code r}。 */
    FORWARD_BOX;

    /** 全向（角度 &gt; 180°）的攻击深度翻倍：以玩家为中心，前后各 {@code r}。 */
    public Vec3 size(double range, boolean fullCircle) {
        double depth = range * (fullCircle ? 2.0 : 1.0);
        return switch (this) {
            case HORIZONTAL_PLANE -> new Vec3(range * 2.0, range / 3.0, depth);
            case VERTICAL_PLANE -> new Vec3(range / 3.0, range * 2.0, depth);
            case FORWARD_BOX -> new Vec3(range * 0.5, range * 0.5, depth);
        };
    }
}
