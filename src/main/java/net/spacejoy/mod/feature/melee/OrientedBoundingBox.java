package net.spacejoy.mod.feature.melee;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * 带朝向的长方体（OBB）：近战判定用的「挥击范围」。
 *
 * <p>原版的碰撞箱是轴对齐的（AABB），只能表达「世界里的一块方格子」；
 * 而挥剑的范围是跟着玩家转的 —— 玩家往左转身，挥击范围也要跟着往左转。
 * 所以这里用三根互相垂直的轴（axisX / axisY / axisZ）加一个半长（extent）来描述，
 * axisZ 指向玩家视线方向，axisX 是右手边，axisY 是头顶。
 *
 * <p>判断「挥击范围碰没碰到某个实体」用的是分离轴定理（SAT）：两个凸多面体不相交，
 * 当且仅当存在一根轴，让它们在这根轴上的投影完全分开。两个盒子各 3 根轴，
 * 再加上两两叉积 9 根，一共 15 根候选轴，全部投影不分开就是相交。
 */
public final class OrientedBoundingBox {
    private Vec3 center;
    private final Vec3 extent;
    private final Vec3 axisX;
    private final Vec3 axisY;
    private final Vec3 axisZ;

    private Matrix3f rotation = new Matrix3f();
    private Vec3 scaledAxisX;
    private Vec3 scaledAxisY;
    private Vec3 scaledAxisZ;
    private Vec3[] vertices;

    /** 按朝向构造：yaw / pitch 是玩家的水平 / 垂直视角（度）。 */
    public OrientedBoundingBox(Vec3 center, Vec3 size, float yaw, float pitch) {
        this.center = center;
        this.extent = new Vec3(size.x / 2.0, size.y / 2.0, size.z / 2.0);
        this.axisZ = Vec3.directionFromRotation(pitch, yaw).normalize();
        // 右手边：视线绕 Y 轴顺时针转 90°，再抬到同样的俯仰角。
        this.axisX = Vec3.directionFromRotation(0.0F, yaw + 90.0F).normalize();
        this.axisY = axisX.cross(axisZ).normalize();
    }

    /** 从轴对齐盒子构造（实体的碰撞箱就是这种）。 */
    public OrientedBoundingBox(AABB box) {
        this.center = box.getCenter();
        this.extent = new Vec3(box.getXsize() / 2.0, box.getYsize() / 2.0, box.getZsize() / 2.0);
        this.axisX = new Vec3(1, 0, 0);
        this.axisY = new Vec3(0, 1, 0);
        this.axisZ = new Vec3(0, 0, 1);
    }

    public Vec3 axisZ() {
        return axisZ;
    }

    public Vec3 center() {
        return center;
    }

    /** 沿视线方向平移（正值往前）。 */
    public OrientedBoundingBox forward(double offset) {
        this.center = this.center.add(axisZ.scale(offset));
        return this;
    }

    /** 沿头顶方向平移（正值往上）。 */
    public OrientedBoundingBox up(double offset) {
        this.center = this.center.add(axisY.scale(offset));
        return this;
    }

    /** 把朝向和半长合成 8 个顶点，之后才能做相交判定。 */
    public OrientedBoundingBox updateVertex() {
        rotation.set(0, 0, (float) axisX.x);
        rotation.set(0, 1, (float) axisX.y);
        rotation.set(0, 2, (float) axisX.z);
        rotation.set(1, 0, (float) axisY.x);
        rotation.set(1, 1, (float) axisY.y);
        rotation.set(1, 2, (float) axisY.z);
        rotation.set(2, 0, (float) axisZ.x);
        rotation.set(2, 1, (float) axisZ.y);
        rotation.set(2, 2, (float) axisZ.z);

        scaledAxisX = axisX.scale(extent.x);
        scaledAxisY = axisY.scale(extent.y);
        scaledAxisZ = axisZ.scale(extent.z);
        vertices = new Vec3[]{
                center.subtract(scaledAxisX).subtract(scaledAxisY).subtract(scaledAxisZ),
                center.add(scaledAxisX).subtract(scaledAxisY).subtract(scaledAxisZ),
                center.add(scaledAxisX).add(scaledAxisY).subtract(scaledAxisZ),
                center.subtract(scaledAxisX).add(scaledAxisY).subtract(scaledAxisZ),
                center.subtract(scaledAxisX).subtract(scaledAxisY).add(scaledAxisZ),
                center.add(scaledAxisX).subtract(scaledAxisY).add(scaledAxisZ),
                center.add(scaledAxisX).add(scaledAxisY).add(scaledAxisZ),
                center.subtract(scaledAxisX).add(scaledAxisY).add(scaledAxisZ),
        };
        return this;
    }

    /** 点是否在盒内。把点变换到盒子自己的坐标系里，再和半长比。 */
    public boolean contains(Vec3 point) {
        Vector3f local = point.subtract(center).toVector3f();
        local.mulTranspose(rotation);
        return Math.abs(local.x()) < extent.x
                && Math.abs(local.y()) < extent.y
                && Math.abs(local.z()) < extent.z;
    }

    /** 这个盒子（已 updateVertex）和轴对齐盒子相交吗。 */
    public boolean intersects(AABB box) {
        return intersects(new OrientedBoundingBox(box).updateVertex());
    }

    public boolean intersects(OrientedBoundingBox other) {
        return !separatedBy(other, axisX) && !separatedBy(other, axisY) && !separatedBy(other, axisZ)
                && !separatedBy(other, other.axisX) && !separatedBy(other, other.axisY)
                && !separatedBy(other, other.axisZ)
                && !separatedBy(other, axisX.cross(other.axisX)) && !separatedBy(other, axisX.cross(other.axisY))
                && !separatedBy(other, axisX.cross(other.axisZ)) && !separatedBy(other, axisY.cross(other.axisX))
                && !separatedBy(other, axisY.cross(other.axisY)) && !separatedBy(other, axisY.cross(other.axisZ))
                && !separatedBy(other, axisZ.cross(other.axisX)) && !separatedBy(other, axisZ.cross(other.axisY))
                && !separatedBy(other, axisZ.cross(other.axisZ));
    }

    /** 两盒子在这根轴上的投影是否完全分开（分开 = 找到了分离轴）。 */
    private boolean separatedBy(OrientedBoundingBox other, Vec3 axis) {
        if (axis.lengthSqr() < 1.0E-8) {
            return false;
        }
        Vec3[] a = this.vertices;
        Vec3[] b = other.vertices;
        double aMin = Double.POSITIVE_INFINITY;
        double aMax = Double.NEGATIVE_INFINITY;
        double bMin = Double.POSITIVE_INFINITY;
        double bMax = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            double av = a[i].dot(axis);
            aMin = Math.min(aMin, av);
            aMax = Math.max(aMax, av);
            double bv = b[i].dot(axis);
            bMin = Math.min(bMin, bv);
            bMax = Math.max(bMax, bv);
        }
        return Math.max(aMax, bMax) - Math.min(aMin, bMin) >= aMax - aMin + bMax - bMin;
    }
}
