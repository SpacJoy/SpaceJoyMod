package net.spacejoy.mod.mixin.ea;

import net.minecraft.world.entity.player.Player;
import org.cyclops.cyclopscore.inventory.container.ContainerExtended;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 暴露 {@link ContainerExtended#player}，理由同 {@link ItemInventoryContainerAccessor}：
 * 字段声明在父类上，{@code @Shadow} 在子类混入里解析不到。
 */
@Mixin(ContainerExtended.class)
public interface ContainerExtendedAccessor {
    @Accessor("player")
    Player spacejoy$getPlayer();
}
