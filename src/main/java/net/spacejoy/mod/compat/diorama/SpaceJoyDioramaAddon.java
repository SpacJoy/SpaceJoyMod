package net.spacejoy.mod.compat.diorama;

import dev.diorama.api.DioramaAddon;
import dev.diorama.api.DioramaApi;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * Diorama 的 addon 入口点（{@code fabric.mod.json} 里 {@code diorama} 那一项）。
 *
 * <p>Diorama 没装时没人会去读这个入口点，这个类因此不会被加载 —— 所有
 * {@code dev.diorama.api} 的引用都关在这个包的两个类里，主流程一个都没碰。
 *
 * <p>Diorama 不主动通知 addon 任何变化，同步只能自己每 tick 去读；在这里挂 tick 回调，
 * 而不是在主客户端入口里判断模组是否加载，就省掉了「加载了才调用」的那层守卫。
 */
public final class SpaceJoyDioramaAddon implements DioramaAddon {

    @Override
    public void onReady(DioramaApi api) {
        DioramaWaypointSync.attach(api);
        ClientTickEvents.END_CLIENT_TICK.register(client -> DioramaWaypointSync.tick());
    }
}
