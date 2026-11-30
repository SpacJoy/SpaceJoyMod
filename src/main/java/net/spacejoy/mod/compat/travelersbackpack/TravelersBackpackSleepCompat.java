package net.spacejoy.mod.compat.travelersbackpack;

import com.tiviacz.travelersbackpack.attachment.AttachmentUtils;
import com.tiviacz.travelersbackpack.block.SleepingBagBlock;
import com.tiviacz.travelersbackpack.blockentity.BackpackBlockEntity;
import com.tiviacz.travelersbackpack.common.ServerActions;
import com.tiviacz.travelersbackpack.config.TravelersBackpackConfig;
import com.tiviacz.travelersbackpack.init.ModAdvancements;
import com.tiviacz.travelersbackpack.init.ModDataComponents;
import com.tiviacz.travelersbackpack.item.SleepingBagItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 穿戴着旅行者背包直接铺睡袋睡觉。
 *
 * <p>调用方必须先判断 {@link net.spacejoy.mod.CompatFlags#TRAVELERS_BACKPACK_LOADED}，
 * 否则本类加载时会 NoClassDefFoundError。
 *
 * <p>为什么不直接调 {@code ServerActions#toggleSleepingBag}：它睡下去的整段包在
 * {@code player.containerMenu instanceof BackpackBaseMenu} 里面 —— 那条路的前提是背包界面开着。
 * 不开界面就没有 menu，铺得住但睡不下。所以这里复用它的铺块逻辑
 * （{@code placeAndUseSleepingBag}），睡觉与推进度自己来。
 */
public final class TravelersBackpackSleepCompat {
    private TravelersBackpackSleepCompat() {
    }

    /** 客户端侧判一下在不在穿背包，省得没穿时白发包。 */
    public static boolean isWearing(net.minecraft.world.entity.player.Player player) {
        return !AttachmentUtils.getWearingBackpack(player).isEmpty();
    }

    public static void placeAndSleep(ServerPlayer player) {
        if (player.isSleeping() || player.isPassenger()) {
            return;
        }
        ItemStack backpack = AttachmentUtils.getWearingBackpack(player);
        if (backpack.isEmpty()) {
            return;
        }
        // 背包模组自己那个「不脱背包就能睡」的开关关掉时，本功能也一起停：
        // 玩家关它就是要恢复「睡袋必须放地上」的原行为。
        if (!TravelersBackpackConfig.SERVER.backpackSettings.quickSleepingBag.get()) {
            return;
        }
        int color = backpack.getOrDefault(ModDataComponents.SLEEPING_BAG_COLOR, SleepingBagItem.getDefaultColor());
        if (color == -1) {
            player.sendSystemMessage(Component.translatable("message.spacejoy_mod.sleeping_bag.missing"));
            return;
        }

        Level level = player.level();
        Direction direction = player.getDirection();
        BlockPos footPos = player.blockPosition();
        BlockPos headPos = footPos.relative(direction);
        if (!ServerActions.placeAndUseSleepingBag(player, footPos, headPos, footPos, level, direction)) {
            player.sendSystemMessage(Component.translatable("action.travelersbackpack.deploy_sleeping_bag"));
            return;
        }

        BlockState sleepingBagState = BackpackBlockEntity.getProperSleepingBag(color);
        AbstractBedBlock bedBlock = (AbstractBedBlock) sleepingBagState.getBlock();
        player.startSleepInBed(bedBlock, bedBlock.defaultBlockState(), BedRule.DESTROY_ON_LEAVE, headPos)
                .ifLeft(problem -> {
                    // 睡不下（不是夜晚、太远、被占用……）就把刚铺的两格撤掉，
                    // 否则地上会留一张带 CAN_DROP=false 的睡袋，玩家捡不回来。
                    if (problem.message() != null) {
                        player.sendOverlayMessage(problem.message());
                    }
                    if (level.getBlockState(footPos).getBlock() instanceof SleepingBagBlock) {
                        level.setBlockAndUpdate(footPos, Blocks.AIR.defaultBlockState());
                    }
                    if (level.getBlockState(headPos).getBlock() instanceof SleepingBagBlock) {
                        level.setBlockAndUpdate(headPos, Blocks.AIR.defaultBlockState());
                    }
                });
        ModAdvancements.ACTION_TRIGGER.trigger(player, "use_sleeping_bag");
    }
}
