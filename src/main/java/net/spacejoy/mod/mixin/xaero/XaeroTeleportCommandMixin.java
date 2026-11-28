package net.spacejoy.mod.mixin.xaero;

import net.minecraft.client.Minecraft;
import net.spacejoy.mod.config.SpaceJoyServerConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions;
import xaero.lib.common.config.option.ConfigOption;

/**
 * 让小地图路径点传送用的命令跟着本模组的接管开关走。
 *
 * <p>接管时换成 {@code /sjwp}（模组自己的命令，带维度信息）；不接管时换回原版的
 * {@code /tp}。拦在 {@code getEffective} 上而不是改配置文件：Xaero 退出时会用内存里的值
 * 回写 {@code config/xaero/minimap/profiles/default.cfg}，改磁盘等于白改，而且会动玩家的配置。
 *
 * <p>{@code require = 0}：Xaero 换版本改了签名时这条只静默失效，传送退回配置文件里的写法。
 */
@Mixin(targets = "xaero.lib.client.config.ClientConfigManager", remap = false)
public class XaeroTeleportCommandMixin {

    private static final String VANILLA_FORMAT = "/tp @s {x} {y} {z}";
    private static final String VANILLA_ROTATION_FORMAT = "/tp @s {x} {y} {z} {yaw}";
    private static final String TAKEOVER_FORMAT = "/sjwp {x} {y} {z}";
    private static final String TAKEOVER_ROTATION_FORMAT = "/sjwp {x} {y} {z} {yaw}";

    @Inject(method = "getEffective(Lxaero/lib/common/config/option/ConfigOption;)Ljava/lang/Object;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void spacejoy$swapTeleportCommand(ConfigOption<?> option, CallbackInfoReturnable<Object> cir) {
        boolean takeover = SpaceJoyServerConfig.shouldHandleWaypoints(
                Minecraft.getInstance().getSingleplayerServer() != null);
        if (option == MinimapProfiledConfigOptions.WAYPOINT_DEFAULT_TELEPORT_FORMAT) {
            cir.setReturnValue(takeover ? TAKEOVER_FORMAT : VANILLA_FORMAT);
        } else if (option == MinimapProfiledConfigOptions.WAYPOINT_DEFAULT_TELEPORT_ROTATION_FORMAT) {
            cir.setReturnValue(takeover ? TAKEOVER_ROTATION_FORMAT : VANILLA_ROTATION_FORMAT);
        }
    }
}
