package net.spacejoy.mod.mixin.ea;

import net.spacejoy.mod.compat.EACompat;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.cyclops.everlastingabilities.api.AbilityTypeAdapter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 把飞行能力的等级上限从 1 抬到 2，让 2 级有独立含义（见 {@link PlayerAirborneMiningMixin}）。
 *
 * <p>EA 的 {@code flight.json} 写死 {@code max_level: 1}，而数据包覆盖要赌内置包的加载顺序，
 * 不如在 {@code getMaxLevel} 的返回处直接抬 —— {@code DefaultMutableAbilityStore.addAbility}
 * 就是拿 {@code getMaxLevelInfinitySafe()}（内部转发到 {@code getMaxLevel()}）当钳制上限的。
 *
 * <p>只抬不压：原值已经不低于 2 时原样返回，免得 EA 以后自己调高反被我们按回去。
 */
@Mixin(AbilityTypeAdapter.class)
public abstract class FlightMaxLevelMixin {
    @Inject(method = "getMaxLevel", at = @At("RETURN"), cancellable = true)
    private void spacejoy$raiseFlightMaxLevel(CallbackInfoReturnable<Integer> cir) {
        if (!SpaceJoyConfig.isFlightLevelTwo()) {
            return;
        }
        if (cir.getReturnValueI() >= EACompat.FLIGHT_MAX_LEVEL) {
            return;
        }
        if (!EACompat.FLIGHT_TRANSLATION_KEY.equals(((AbilityTypeAdapter) (Object) this).getTranslationKey())) {
            return;
        }
        cir.setReturnValue(EACompat.FLIGHT_MAX_LEVEL);
    }
}
