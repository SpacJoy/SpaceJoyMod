package net.spacejoy.mod.mixin.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.ItemStack;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 让 TaCZ 弹药的堆叠上限可配置。
 *
 * <h2>TaCZ 原本怎么定这个值</h2>
 * {@code AmmoItemDataAccessor#applyMaxStackSize} 在每次写弹药 ID 时顺带写
 * {@code DataComponents.MAX_STACK_SIZE}，取的是枪包 index 里的 {@code stack_size}，
 * 而且写进去之前硬夹了一道 {@code Math.clamp(index.getStackSize(), 1, 99)} ——
 * 上限 99 是因为 26.x 的 {@code max_stack_size} 组件本身是
 * {@code ExtraCodecs.intRange(1, 99)}，超了会在序列化时被 codec 拒绝。
 *
 * <h2>这里改的是什么</h2>
 * 只改那个 clamp 的<b>结果</b>，不碰枪包数据，也不碰写组件的那一步：
 * 枪包若写 6（RPG 火箭）就还是 6，写 60 就还是 60，只有当配置值和枪包值不同时
 * 才按配置覆写。这样"关掉接管"就是彻底不介入，而不是把值改回某个我们猜的默认。
 *
 * <h2>为什么上限仍然是 99</h2>
 * 不跟着一起放宽，是因为那需要连 {@code DataComponents} 的 codec 一起改
 * （Stackable 就是这么做的）。我们不能假设玩家装了它，写超过 99 会让物品
 * 在网络同步时抛异常。要更高就用 ModMenu 里那个 1~99 的滑条顶到 99。
 */
@Mixin(targets = "com.tacz.guns.api.item.nbt.AmmoItemDataAccessor", remap = false)
public interface TaczAmmoStackSizeMixin {

    /**
     * 拦 {@code applyMaxStackSize} 那条 {@code Optional.map(CommonAmmoIndex::getStackSize -> clamp)} 的 lambda。
     *
     * <p>三点都不能写错，否则注入会静默失效（{@code require = 0}）：
     * <ul>
     *   <li>目标方法名是 {@code lambda$applyMaxStackSize$0}，clamp 在 lambda 体里，不在
     *       {@code applyMaxStackSize} 本体中 —— 本体只是把它交给 {@code Optional.map}。</li>
     *   <li>描述符是 {@code Math.clamp(JII)I}：第一个参数被提升成 {@code long}，
     *       因为 {@code CommonAmmoIndex.getStackSize()} 返回 {@code int} 而
     *       {@code Math.clamp} 的 long 重载在混用时会胜出。写成 {@code (III)I} 找不到目标。</li>
     *   <li>lambda 是静态方法，所以注入方法也必须是 {@code static}。</li>
     * </ul>
     *
     * <p>{@code require = 0} 是有意的：TaCZ 换版本改写这几行时，宁可这条功能静默失效，
     * 也不该让游戏起不来。
     */
    @ModifyExpressionValue(
            method = "lambda$applyMaxStackSize$0",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;clamp(JII)I")
    )
    private static int spacejoy$overrideStackSize(int original) {
        if (!SpaceJoyConfig.isTaczAmmoStackOverride()) {
            return original;
        }
        return SpaceJoyConfig.getTaczAmmoStackSize();
    }
}
