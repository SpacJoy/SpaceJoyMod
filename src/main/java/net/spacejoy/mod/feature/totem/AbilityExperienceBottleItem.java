package net.spacejoy.mod.feature.totem;

import java.util.List;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Position;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 带经验量的经验瓶：能力图腾合成出来的那一瓶。
 *
 * <p>为什么不直接产出原版 {@code minecraft:experience_bottle}：原版瓶子压根不存经验量，
 * 投掷时固定给 3~11 点（见 {@code ThrownExperienceBottle#onHit}），转换比例没有落脚点。
 * 这里自己注册一件物品，经验量存在 {@link TotemBottleRegistries#BOTTLE_XP} 组件里。
 *
 * <p>为什么是「当场砸开」而不是真的发射一个投掷物：原版投掷物绑定
 * {@code EntityTypes.EXPERIENCE_BOTTLE}，而我们没有自己的实体类型；借用原版类型会让
 * 它的 {@code onHit} 按 3~11 点随机发经验，组件值根本传不过去。要另起一个投掷物就得
 * 注册实体类型、写一套同步与渲染，对「把图腾换成经验」这个功能来说是多余的一大坨。
 * 所以改成右键当场开瓶：音效、统计、消耗都与原版一致，差的只是那半秒飞行时间。
 */
public final class AbilityExperienceBottleItem extends Item implements ProjectileItem {
    public AbilityExperienceBottleItem(Properties properties) {
        super(properties);
    }

    /** 造一瓶装 {@code xp} 点经验的瓶子。 */
    public static ItemStack create(int xp) {
        ItemStack stack = new ItemStack(TotemBottleRegistries.experienceBottle);
        stack.set(TotemBottleRegistries.BOTTLE_XP, Math.max(0, xp));
        return stack;
    }

    /** 读瓶子里的经验量；没写组件时按 0 处理。 */
    public static int getExperience(ItemStack stack) {
        return stack.getOrDefault(TotemBottleRegistries.BOTTLE_XP, 0);
    }

    /** 注册到某个创造模式物品页；排在原版经验瓶后面。 */
    public static void registerCreativeTabEntry(ResourceKey<CreativeModeTab> tab) {
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output ->
                output.insertAfter(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE, List.of(create(100))));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int xp = getExperience(stack);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_BOTTLE_THROW, SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));

        if (level instanceof ServerLevel serverLevel) {
            // 直接在脚下吐经验球（而不是加进 player.totalExperience）：
            // 经验球和原版瓶子砸出去的效果一致，会被磁吸收集，也不绕过任何经验获取逻辑。
            if (xp > 0) {
                ExperienceOrb.awardWithDirection(serverLevel, player.position(),
                        new Vec3(0.0D, 0.4D, 0.0D), xp);
            }
            serverLevel.levelEvent(2002, player.blockPosition(), -13083194);
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public Projectile asProjectile(Level level, Position pos, ItemStack stack, Direction direction) {
        // 发射器场合：退回原版行为，按原版瓶子的随机经验走。
        // 发射器里的瓶子不经过合成，本来就不会带组件值。
        return new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle(
                level, pos.x(), pos.y(), pos.z(), new ItemStack(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE));
    }

    @Override
    public ProjectileItem.DispenseConfig createDispenseConfig() {
        return ProjectileItem.DispenseConfig.builder()
                .uncertainty(ProjectileItem.DispenseConfig.DEFAULT.uncertainty() * 0.5F)
                .power(ProjectileItem.DispenseConfig.DEFAULT.power() * 1.25F)
                .build();
    }

    /** 提示行：拿到手就能看到这瓶值多少经验，不用砸下去才知道。 */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.spacejoy_mod.ability_experience_bottle.xp",
                getExperience(stack)).withStyle(ChatFormatting.GREEN));
    }
}
