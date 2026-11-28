package net.spacejoy.mod.feature.melee;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 近战判定用的向量小工具。 */
public final class MeleeMath {
    private MeleeMath() {
    }

    /** 两向量夹角（度）。任一向量为零长度时返回 0，不抛异常。 */
    public static double angleBetween(Vec3 a, Vec3 b) {
        double lengths = a.length() * b.length();
        if (lengths < 1.0E-8) {
            return 0.0;
        }
        double cosine = a.dot(b) / lengths;
        // 浮点误差会把 cos 顶出 [-1, 1]，acos 就会出 NaN，所以先夹一下。
        cosine = Math.max(-1.0, Math.min(1.0, cosine));
        return Math.toDegrees(Math.acos(cosine));
    }

    /**
     * 从某点指向某盒子的向量：点在盒子外面时指向最近的盒面，点在盒子里面时是零向量。
     * 用它算距离的好处是「大块头贴着你就等于零距离」，不会因为中心远就算打不到。
     */
    public static Vec3 towardsBox(Vec3 point, AABB box) {
        double dx = 0;
        if (box.minX > point.x) {
            dx = box.minX - point.x;
        } else if (box.maxX < point.x) {
            dx = box.maxX - point.x;
        }
        double dy = 0;
        if (box.minY > point.y) {
            dy = box.minY - point.y;
        } else if (box.maxY < point.y) {
            dy = box.maxY - point.y;
        }
        double dz = 0;
        if (box.minZ > point.z) {
            dz = box.minZ - point.z;
        } else if (box.maxZ < point.z) {
            dz = box.maxZ - point.z;
        }
        return new Vec3(dx, dy, dz);
    }
}
