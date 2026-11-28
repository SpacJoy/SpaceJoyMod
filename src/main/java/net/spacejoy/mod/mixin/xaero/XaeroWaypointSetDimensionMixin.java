package net.spacejoy.mod.mixin.xaero;

import net.spacejoy.mod.compat.WaypointDimensionRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

/**
 * 在 {@code MinimapWorld#addWaypointSet} 返回时记下「这个 set 属于哪个维度」。
 *
 * <p>Xaero 的 {@code Waypoint} 只有坐标、没有维度；维度在宿主世界对象上，
 * 而 {@link WaypointSet} 不指回宿主。这是 set 与 world 建立归属的唯一入口
 * （{@code getWaypointSet} 在缺失时内部也会调它），所以挂这里。
 *
 * <p>{@code require = 0}：Xaero 换版本改了签名时这条只静默失效，
 * 路径点退回「不限维度」的旧语义，不至于让游戏起不来。
 */
@Mixin(targets = "xaero.hud.minimap.world.MinimapWorld", remap = false)
public abstract class XaeroWaypointSetDimensionMixin {

    @Inject(method = "addWaypointSet(Lxaero/hud/minimap/waypoint/set/WaypointSet;)"
            + "Lxaero/hud/minimap/waypoint/set/WaypointSet;",
            at = @At("RETURN"), require = 0)
    private void spacejoy$recordSetDimension(WaypointSet set, CallbackInfoReturnable<WaypointSet> cir) {
        WaypointSet added = cir.getReturnValue();
        if (added == null) {
            added = set;
        }
        // 每次赋值都覆盖：世界被重新绑到别的维度时（维度 id 改名等）要跟着更新。
        WaypointDimensionRegistry.record(added, ((MinimapWorld) (Object) this).getDimId());
    }
}
