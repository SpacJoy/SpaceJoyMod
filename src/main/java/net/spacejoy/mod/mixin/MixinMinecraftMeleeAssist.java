package net.spacejoy.mod.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.config.SpaceJoyConfig;
import net.spacejoy.mod.feature.melee.MeleeHitbox;
import net.spacejoy.mod.feature.melee.MeleeTargetFinder;
import net.spacejoy.mod.feature.melee.PunchyMoveShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 近战辅助瞄准：挥剑时不用把准星压在怪身上，只要怪在挥击范围内就能打到。
 *
 * <p>原版 {@code Minecraft.startAttack} 只认准星正对着的那一个实体，准星偏一点就打空，
 * 还会被 {@code missTime} 卡住 10 tick 不能连击。这里在它开头插一手：开着功能、手里拿着近战武器、
 * 准星又没压在实体上时，用 {@link MeleeTargetFinder} 在挥击范围里找一个最靠近视线的目标，
 * 把 {@code hitResult} 临时换成「准星命中这个实体」，再让原版流程照常走下去 ——
 * 攻击包、挥手动画、攻击蓄力都还是原版那一套，服务端看到的和普通攻击没有任何区别。
 *
 * <p>只在准星打空（MISS）或压在方块上时顶替：准星已经压在实体上就完全不动，原版行为原样保留。
 * 走完再换回原来的 {@code hitResult}，不然客户端后续的拾取 / 交互会以为玩家一直盯着这只怪。
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraftMeleeAssist {
    @Shadow
    public HitResult hitResult;

    @Shadow
    private boolean startAttack() {
        throw new AssertionError();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void spacejoy$meleeAssist(CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = (Minecraft) (Object) this;
        if (!spacejoy$canAssist(mc)) {
            return;
        }

        Entity target = spacejoy$pickTarget(mc);
        if (target == null) {
            return;
        }

        HitResult original = this.hitResult;
        this.hitResult = new EntityHitResult(target, target.position().add(0, target.getBbHeight() / 2.0, 0));
        try {
            // 让原版流程照常跑：攻击、挥手、发攻击包都由它做。
            // 这次重入时 hitResult 已经是 ENTITY，canAssist 会直接放行，不会再抢一次。
            cir.setReturnValue(this.startAttack());
        } finally {
            this.hitResult = original;
        }
    }

    private static boolean spacejoy$canAssist(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.gameMode == null || mc.hitResult == null) {
            return false;
        }
        if (!SpaceJoyConfig.isMeleeAssist()) {
            return false;
        }
        // 开着界面时左键不属于游戏世界。
        if (mc.gui != null && mc.gui.screen() != null) {
            return false;
        }
        // 准星已经压在实体上：原版行为，不插手。
        return mc.hitResult.getType() != HitResult.Type.ENTITY;
    }

    private static Entity spacejoy$pickTarget(Minecraft mc) {
        HitResult hit = mc.hitResult;
        // 准星压在方块上、而且玩家正在挖：那他多半是想挖方块，不抢。
        if (hit.getType() == HitResult.Type.BLOCK && mc.gameMode.isDestroying()) {
            return null;
        }
        if (!spacejoy$isMeleeWeapon(mc.player.getMainHandItem())) {
            return null;
        }

        List<Entity> targets = MeleeTargetFinder.find(mc.player, null, spacejoy$parameters(mc)).targets();
        return targets.isEmpty() ? null : targets.getFirst();
    }

    private static MeleeTargetFinder.Parameters spacejoy$parameters(Minecraft mc) {
        MeleeHitbox shape = MeleeHitbox.HORIZONTAL_PLANE;
        if (SpaceJoyConfig.isMeleeAssistFollowPunchy() && CompatFlags.PUNCHY_MOVES_LOADED) {
            shape = PunchyMoveShape.resolve(mc.player);
        }
        return new MeleeTargetFinder.Parameters(
                shape,
                SpaceJoyConfig.getMeleeAssistAngle(),
                SpaceJoyConfig.getMeleeAssistRange(),
                SpaceJoyConfig.isMeleeAssistThruWalls(),
                SpaceJoyConfig.isMeleeAssistAllMobs());
    }

    /**
     * 近战武器 = 主手装备后攻击伤害高于空手（1.0）的物品。
     *
     * <p>不能靠 {@code DataComponents.WEAPON} 判：26.3 里那个组件只挂在重锤和三叉戟上，而且
     * {@code itemDamagePerAttack} 都是 1；剑、斧等常规武器根本没有这个组件。攻击伤害是所有武器共有的属性，
     * 镐、铲、锄和空手一样是 1，正好被这个阈值挡在外面。
     */
    private static boolean spacejoy$isMeleeWeapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers == null) {
            return false;
        }
        return modifiers.compute(Attributes.ATTACK_DAMAGE, 0.0, EquipmentSlot.MAINHAND) > 1.0;
    }
}
