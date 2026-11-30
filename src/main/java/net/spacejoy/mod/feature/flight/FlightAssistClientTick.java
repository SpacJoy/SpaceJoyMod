package net.spacejoy.mod.feature.flight;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.compat.EACompat;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 飞行能力 2 级时，按住跳跃键可以在空中持续升空，手感照搬等价交换的疾风靴子。
 *
 * <p>为什么在客户端做：升空改的是玩家自己的速度向量，原版在客户端预测移动、
 * 再把结果同步给服务端，放服务端改会慢一个来回，手感是黏的。
 *
 * <p>为什么不复用 EA 的飞行：EA 的飞行是创造模式那种「双击空格开飞行」，
 * 开了以后垂直移动由原版接管；这里要的是不开飞行也能按住往上飘，
 * 所以只处理 {@code !flying} 的分支。
 *
 * <p>冲量分两段：刚按下的第一个 20 tick（一秒）给 0.08，让起步不至于猛地一窜；
 * 之后给疾风靴子那个 0.1。松开或条件不满足就把计时清零，下次重新从 0.08 起。
 *
 * <p>缓降和前后速度修正照搬 {@code GemFeetClientTick}：下落时竖直速度每 tick 乘 0.9 变成滑翔，
 * 后退时水平速度乘 0.9、前进时乘 1.1（水平速度平方和到 3 就封顶）。
 */
@Environment(EnvType.CLIENT)
public final class FlightAssistClientTick {
    private static final Vec3 RAMP_UP_MOVEMENT = new Vec3(0, 0.08, 0);
    private static final Vec3 VERTICAL_MOVEMENT = new Vec3(0, 0.1, 0);
    private static final int RAMP_UP_TICKS = 20;

    private static int heldTicks;

    private FlightAssistClientTick() {
    }

    public static void init() {
        if (!CompatFlags.EA_LOADED) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null) {
                tick(client.player);
            }
        });
    }

    private static void tick(LocalPlayer player) {
        if (!SpaceJoyConfig.isFlightLevelTwo()
                || EACompat.getFlightLevel(player) < EACompat.FLIGHT_MAX_LEVEL) {
            heldTicks = 0;
            return;
        }
        boolean flying = player.getAbilities().flying;
        if (!flying && player.input.keyPresses.jump()) {
            heldTicks++;
            player.addDeltaMovement(heldTicks <= RAMP_UP_TICKS ? RAMP_UP_MOVEMENT : VERTICAL_MOVEMENT);
        } else {
            heldTicks = 0;
        }
        if (!player.onGround()) {
            Vec3 deltaMovement = player.getDeltaMovement();
            if (deltaMovement.y() <= 0) {
                player.setDeltaMovement(deltaMovement = deltaMovement.multiply(1, 0.9, 1));
            }
            if (!flying) {
                if (player.zza < 0) {
                    player.setDeltaMovement(deltaMovement.multiply(0.9, 1, 0.9));
                } else if (player.zza > 0 && deltaMovement.lengthSqr() < 3) {
                    player.setDeltaMovement(deltaMovement.multiply(1.1, 1, 1.1));
                }
            }
        }
    }
}
