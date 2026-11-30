package net.spacejoy.mod.mixin.ea;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import net.spacejoy.mod.compat.EACompat;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 飞行能力 2 级时，滞空挖掘不再吃那 5 倍减速。
 *
 * <p>原版 {@code Player.getDestroySpeed} 的最后一步是 {@code if (!onGround()) speed /= 5.0F}，
 * 全流程只有这一处判定滞空。所以不去改 speed 本身，而是把这唯一一次 {@code onGround()}
 * 的返回值按能力等级改写 —— 后面所有乘除都不受影响，也就不可能算错别的加成。
 *
 * <p>用 {@code @WrapOperation} 而不是 {@code @Redirect}：别的模组（例如各种挖掘增强）
 * 常常也包这一处，WrapOperation 可以层层叠加，Redirect 会互相顶掉。
 *
 * <p>客户端和服务端都要生效：挖掘进度是客户端预测的，两边给不同答案会抖。
 * EA 已经把能力存储同步到客户端，所以两边读得到同一个等级。
 */
@Mixin(Player.class)
public abstract class PlayerAirborneMiningMixin {
    @WrapOperation(
            method = "getDestroySpeed",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;onGround()Z"))
    private boolean spacejoy$treatAsGroundedWhenFlightMaxed(Player self, Operation<Boolean> original) {
        if (SpaceJoyConfig.isFlightLevelTwo() && EACompat.getFlightLevel(self) >= EACompat.FLIGHT_MAX_LEVEL) {
            return true;
        }
        return original.call(self);
    }
}
