package net.spacejoy.mod.feature.flight;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.compat.EACompat;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 玩家有飞行能力（1 级起）就额外拿到疾风靴子的抗击退。
 *
 * <p>数值取等价交换宝石靴子那一档：{@code PEArmorMaterials.GEM_ARMOR} 的
 * {@code knockbackResistance = 0.25F}，物品提示里显示成「+2.5 击退抗性」。
 *
 * <p>走临时修饰符而不是永久修饰符：能力掉了要能干净地撤掉，永久修饰符会被
 * 写进玩家存档，撤的时候还得逐个找。
 */
public final class FlightAssist {
    private static final Identifier KNOCKBACK_RESISTANCE_ID =
            Identifier.fromNamespaceAndPath("spacejoy_mod", "flight_knockback_resistance");
    private static final double KNOCKBACK_RESISTANCE = 0.25;

    private FlightAssist() {
    }

    public static void init() {
        if (!CompatFlags.EA_LOADED) {
            return;
        }
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                syncKnockbackResistance(player);
            }
        });
    }

    private static void syncKnockbackResistance(ServerPlayer player) {
        AttributeInstance attribute = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (attribute == null) {
            return;
        }
        if (SpaceJoyConfig.isFlightLevelTwo() && EACompat.getFlightLevel(player) >= 1) {
            // 每 tick 都查一遍而不是只在升级时加：能力可能被摘走再装回，
            // 玩家也可能换维度、重生，修饰符跟着实体走，不补就会漏。
            if (!attribute.hasModifier(KNOCKBACK_RESISTANCE_ID)) {
                attribute.addOrUpdateTransientModifier(new AttributeModifier(
                        KNOCKBACK_RESISTANCE_ID, KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADD_VALUE));
            }
        } else if (attribute.hasModifier(KNOCKBACK_RESISTANCE_ID)) {
            attribute.removeModifier(KNOCKBACK_RESISTANCE_ID);
        }
    }
}
