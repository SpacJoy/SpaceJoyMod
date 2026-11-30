package net.spacejoy.mod.compat.diorama;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import dev.diorama.api.DioramaApi;
import dev.diorama.api.Waypoint;
import dev.diorama.api.Waypoints;
import dev.diorama.api.World;
import net.spacejoy.mod.network.SpaceJoyClientNetwork;

/**
 * 把 Diorama 的路径点登记进 SpaceJoyMod 的路径点表，让 {@code /sjwp} 能传送过去。
 *
 * <p>Diorama 不会通知 addon 任何变化，只能自己每 tick 读 {@code world()} / {@code revision()}：
 * 两者都没变时零分配，所以每 tick 调用是官方推荐的做法。
 *
 * <p>所有类型都同步，包括 Diorama 自动生成的死亡点、床、传送门、传送石、临时点和服主下发的点。
 * 这些点会自己增删（走到死亡点 4 格内就没了、传送门被拆就没了、临时点从不存盘），但
 * {@code revision} 每次变化都会重跑一遍比对，消失的点会跟着发一次删除，所以传送表不会留下
 * 失效坐标。
 *
 * <p>这里的 {@code pushed} 记的是「已经交给 SpaceJoyMod 的那些点」，不是 Diorama 的全部点，
 * 所以改名/挪位置会正确地变成一次「删旧 + 加新」。
 */
public final class DioramaWaypointSync {

    private static DioramaApi api;
    private static World lastWorld;
    private static long lastRevision = -1L;
    private static final Map<UUID, Pushed> pushed = new HashMap<>();

    private DioramaWaypointSync() {
    }

    static void attach(DioramaApi api) {
        DioramaWaypointSync.api = api;
        clear();
    }

    static void tick() {
        if (api == null) {
            return;
        }
        // 配置里关掉路径点接管（或还没加载）时清空快照：等它重新打开，所有点会重推一遍。
        // 代价是关闭期间被删掉的点会留成失效条目 —— 比漏登记一整批点好接受。
        if (!SpaceJoyClientNetwork.waypointsHandled()) {
            clear();
            return;
        }
        Optional<World> world = api.world();
        if (world.isEmpty()) {
            // 标题画面 / 服务端还没报出世界：先清掉，进世界后整批重推。
            clear();
            return;
        }
        World current = world.get();
        if (!current.equals(lastWorld)) {
            // 换世界、换维度、切存档地图：Diorama 的路径点整批换了一批，重新对齐。
            lastWorld = current;
            lastRevision = -1L;
            pushed.clear();
        }
        Waypoints waypoints = api.waypoints();
        long revision = waypoints.revision();
        if (revision == lastRevision) {
            return;
        }
        lastRevision = revision;
        sync(waypoints.all());
    }

    private static void sync(List<Waypoint> all) {
        Map<UUID, Pushed> current = new HashMap<>();
        for (Waypoint wp : all) {
            current.put(wp.id(), new Pushed(wp.name(), wp.dimension().toString(),
                    wp.pos().x(), wp.pos().y(), wp.pos().z()));
        }
        for (Map.Entry<UUID, Pushed> entry : pushed.entrySet()) {
            Pushed was = entry.getValue();
            if (!was.equals(current.get(entry.getKey()))) {
                SpaceJoyClientNetwork.sendWaypoint("del", was.name(), was.x, was.y, was.z, was.dim);
            }
        }
        for (Map.Entry<UUID, Pushed> entry : current.entrySet()) {
            Pushed now = entry.getValue();
            if (!now.equals(pushed.get(entry.getKey()))) {
                SpaceJoyClientNetwork.sendWaypoint("add", now.name, now.x, now.y, now.z, now.dim);
            }
        }
        pushed.clear();
        pushed.putAll(current);
    }

    private static void clear() {
        lastWorld = null;
        lastRevision = -1L;
        pushed.clear();
    }

    private record Pushed(String name, String dim, int x, int y, int z) {
    }
}
