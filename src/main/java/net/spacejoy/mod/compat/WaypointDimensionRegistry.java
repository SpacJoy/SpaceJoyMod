package net.spacejoy.mod.compat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

/**
 * 记录「每个 WaypointSet 属于哪个维度」，供路径点登记时上报。
 *
 * <h2>为什么需要这张表</h2>
 * Xaero 的 {@code Waypoint} 只有坐标、<b>没有维度</b>；维度在宿主
 * {@link MinimapWorld#getDimId()} 上，而 {@link WaypointSet} 也不指回宿主。
 * 服务端登记必须带维度，否则跨维度传送既进不了表、也传不到正确维度。
 *
 * <h2>怎么填</h2>
 * 由 {@code XaeroWaypointSetDimensionMixin} 在 {@code MinimapWorld#addWaypointSet}
 * 返回时写入 —— 那是 set 与 world 建立归属的唯一入口。
 *
 * <h2>为什么用弱键</h2>
 * set 在切换世界/删档时会被丢弃，弱引用让条目自动消失，不需要手动清理，
 * 也不会拦住 Xaero 回收内存。
 */
public final class WaypointDimensionRegistry {
    private static final Map<WaypointSet, String> DIMENSIONS = new WeakHashMap<>();

    private WaypointDimensionRegistry() {
    }

    /** 由 mixin 调用：记录（或更新）某个 set 所属的维度。 */
    public static void record(WaypointSet set, ResourceKey<Level> dim) {
        if (set == null || dim == null) {
            return;
        }
        synchronized (DIMENSIONS) {
            DIMENSIONS.put(set, dim.identifier().toString());
        }
    }

    /**
     * @return 该 set 所属维度 id；没记录到时 {@code null}
     *
     * <p>返回 {@code null} 时调用方退回「只登记坐标、不限维度」的旧语义 ——
     * 宁可放宽，也不要因为一次查不到就丢掉玩家的路径点。
     */
    public static String dimensionOf(WaypointSet set) {
        if (set == null) {
            return null;
        }
        synchronized (DIMENSIONS) {
            return DIMENSIONS.get(set);
        }
    }
}
