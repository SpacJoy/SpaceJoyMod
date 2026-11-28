package net.spacejoy.mod.feature.melee;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 近战目标查找：用挥击范围（{@link OrientedBoundingBox}）+ 扇形角度 + 距离 + 遮挡，找出一次攻击能打到的实体。
 *
 * <p>和原版的区别：原版只认准星正对着的那一个实体；这里只要实体落在挥击范围内就算，
 * 所以准星没压在怪身上也能打到。判定分四步，一步比一步严：
 * <ol>
 *   <li>粗筛：玩家周围一个大球里的全部可选中实体（便宜，先缩小范围）</li>
 *   <li>碰撞：实体的碰撞箱和挥击范围相交，或实体中心在挥击范围内</li>
 *   <li>径向：到实体的距离 ≤ 攻击范围，且（角度不限 或 实体在视线两侧的扇形内）</li>
 *   <li>遮挡：肩膀到实体的射线没有被方块挡住（除非开了穿墙）</li>
 * </ol>
 *
 * <p>关系判定只放行「敌对」实体：怪物，以及当前正把玩家当攻击目标的中立生物（被打了会反击的那些）。
 * 宠物、村民、队友、玩家自己一律不碰 —— 这样准星没对准也不会误伤。
 */
public final class MeleeTargetFinder {
    private MeleeTargetFinder() {
    }

    /**
     * 挥击参数：形状、角度（度，0 = 不限角度）、范围（格）、是否穿墙、是否对所有可攻击生物生效。
     *
     * <p>{@code targetAllMobs} 关着时只打怪物和正盯着玩家的生物（防误伤）；开着时动物、村民、宠物
     * 只要能被攻击且在范围内都算目标，自己骑着的坐骑仍然排除。
     */
    public record Parameters(MeleeHitbox hitbox, double angle, double range, boolean thruWalls, boolean targetAllMobs) {
        public boolean fullCircle() {
            return angle > 180.0;
        }
    }

    /** 查找结果：按「离视线偏角最小 → 距离最近」排好序的目标。 */
    public record Result(List<Entity> targets, OrientedBoundingBox hitbox) {
    }

    /**
     * 找出一次挥击能打到的全部实体。
     *
     * @param cursorTarget 准星当前压着的实体，可为 null。它会被当成「直接命中」优先放进列表，
     *                     且不受关系过滤（玩家自己瞄着谁就打谁，和原版一致）。
     */
    public static Result find(Player player, Entity cursorTarget, Parameters params) {
        Vec3 origin = traceOrigin(player);
        boolean fullCircle = params.fullCircle();
        Vec3 size = params.hitbox().size(params.range(), fullCircle);
        OrientedBoundingBox obb = new OrientedBoundingBox(origin, size, player.getYRot(), player.getXRot());
        if (!fullCircle) {
            obb.forward(size.z / 2.0);
        }
        obb.updateVertex();

        List<Entity> candidates = coarsePass(player, cursorTarget, params.range(), params.targetAllMobs());
        List<Entity> hits = new ArrayList<>();
        for (Entity entity : candidates) {
            if (obb.intersects(entity.getBoundingBox().inflate(entity.getPickRadius()))
                    || obb.contains(centerOf(entity))) {
                if (radialPass(player, origin, obb.axisZ(), entity, params)) {
                    hits.add(entity);
                }
            }
        }

        boolean cursorFirst = cursorTarget != null && hits.remove(cursorTarget);
        Vec3 view = player.getViewVector(1.0F);
        hits.sort(Comparator
                .comparingDouble((Entity e) -> MeleeMath.angleBetween(centerOf(e).subtract(origin), view))
                .thenComparingDouble(e -> origin.distanceToSqr(centerOf(e))));
        if (cursorFirst) {
            hits.add(0, cursorTarget);
        }
        return new Result(hits, obb);
    }

    /** 肩膀位置：从眼睛往下一点。从这里出发算距离，比从眼睛算更贴近「手挥出去」的位置。 */
    public static Vec3 traceOrigin(Player player) {
        double shoulder = player.getBbHeight() * 0.15 * player.getAgeScale();
        return player.getEyePosition().subtract(0, shoulder, 0);
    }

    private static Vec3 centerOf(Entity entity) {
        return entity.position().add(0, entity.getBbHeight() / 2.0, 0);
    }

    private static List<Entity> coarsePass(Player player, Entity cursorTarget, double range, boolean targetAllMobs) {
        AABB box = player.getBoundingBox().inflate(range * 2.0 + 1.0);
        List<Entity> entities = player.level().getEntities(player, box,
                e -> !e.isSpectator() && e.isPickable());
        List<Entity> result = new ArrayList<>(entities.size());
        for (Entity entity : entities) {
            if (entity == player || !entity.isAttackable()) {
                continue;
            }
            // 别打到自己正骑着的坐骑（除非它本身是怪）。
            if (entity == player.getVehicle() && !(entity instanceof Enemy)) {
                continue;
            }
            boolean direct = entity == cursorTarget;
            if (!direct && !targetAllMobs && !isHostile(player, entity)) {
                continue;
            }
            result.add(entity);
        }
        if (cursorTarget != null && cursorTarget.isAttackable() && !result.contains(cursorTarget)) {
            result.add(cursorTarget);
        }
        return result;
    }

    /**
     * 非准星目标的关系过滤：只放行敌对。
     *
     * <p>「敌对」= 怪物，或者当前正把玩家当攻击目标的生物（狼被你打了会反击，这时它也算敌对）。
     * 宠物、村民、交易动物都不满足这两条，所以不会被扫到。
     */
    private static boolean isHostile(Player player, Entity entity) {
        if (entity instanceof Enemy) {
            return true;
        }
        return entity instanceof Mob mob && mob.getTarget() == player;
    }

    private static boolean radialPass(Player player, Vec3 origin, Vec3 view, Entity entity, Parameters params) {
        Vec3 toBox = MeleeMath.towardsBox(origin, entity.getBoundingBox());
        if (toBox.length() > params.range()) {
            return false;
        }
        if (params.angle() > 0.0) {
            double half = params.angle() / 2.0;
            Vec3 toCenter = centerOf(entity).subtract(origin);
            boolean inCone = MeleeMath.angleBetween(toCenter, view) <= half
                    || MeleeMath.angleBetween(toBox, view) <= half;
            if (!inCone) {
                return false;
            }
        }
        if (params.thruWalls()) {
            return true;
        }
        return clearLine(player.level(), player, origin, origin.add(toBox))
                || clearLine(player.level(), player, origin, centerOf(entity));
    }

    /** 从 start 到 end 的射线有没有撞到实心方块。 */
    private static boolean clearLine(net.minecraft.world.level.Level level, Player player, Vec3 start, Vec3 end) {
        BlockHitResult hit = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() != HitResult.Type.BLOCK;
    }
}
