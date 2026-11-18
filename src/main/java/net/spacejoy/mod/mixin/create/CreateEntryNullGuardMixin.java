package net.spacejoy.mod.mixin.create;

import net.minecraft.world.entity.Entity;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修 Create 的 {@code AllSynchedDatas$Entry#get} 在「实体没注册过这条同步数据」时的 NPE。
 *
 * <h2>现象</h2>
 * 进创造模式物品栏翻 Unbound 的页签时游戏崩，崩溃报告是
 * {@code Description: Ticking entity} +
 * {@code java.lang.NullPointerException: Cannot invoke
 * "net.minecraft.network.syncher.EntityDataAccessor.id()" because "accessor" is null}，
 * 那只实体是一只<b>鸡</b>，正在掉羽毛。
 *
 * <h2>根因（Create 自己的 bug，与本模组无关）</h2>
 * Create 的 {@code MixinEntity#captureDrops} 用 MixinExtras 包了 {@code Entity#spawnAtLocation}，
 * 对<b>掉落物品的那个实体</b>无条件调
 * {@code AllSynchedDatas.CRUSH_DROP.get(this)} 与 {@code CAPTURE_DROPS.get(this)}。
 *
 * <p>而 {@code Entry#get(Entity)} 内部只有一个字段 {@code Function<Entity, T> get}，
 * 它初值是 {@code null}，<b>只</b>在 {@code Entry#add(Class, int)} 被调用后才赋值
 * （反汇编可见：{@code firstAdd(...)} 里 {@code this.get = lambda}）。
 * {@code add} 又只在该实体<b>构建自己的 SynchedEntityData</b> 时才被调用
 * （{@code SynchedEntityDataBuilderMixin#getSize → SynchedData.preparse → Entry.add}）。
 *
 * <p>于是只要「掉落物品的实体」不是 Create 关心的类型（原版的鸡、牛、僵尸……都不在它的表里），
 * {@code Entry.get} 字段就永远是 null，调用直接 NPE。
 *
 * <p>为什么看起来像「翻物品栏引起」：创造模式物品栏会让大量实体区块保持加载并 tick，
 * 鸡下蛋/掉羽毛恰好在这时发生。真正触发的是<b>任意实体的掉落时机</b>，与物品栏无因果关系。
 *
 * <h2>修法</h2>
 * 在 {@code get(Entity)} 的 HEAD 判空：内部 {@code get} 字段还没被赋值时，
 * 返回该条目自己的默认值（{@code Entry.def}，Create 构造时就存好了）。
 *
 * <p>不能直接返回 null —— 调用方 {@code captureDrops} 紧接着会把返回值当 {@code Boolean}
 * 拆箱（反汇编里紧跟 {@code Boolean.booleanValue()}），返回 null 只是把一个 NPE 换成另一个。
 * 返回默认值后：{@code CRUSH_DROP.get(e)} 得到 {@code false}、
 * {@code CAPTURE_DROPS.get(e)} 得到 {@code Optional.empty()}，
 * 语义正好等于「这个实体没有采集需求」，与 Create 本意的兜底分支一致。
 *
 * <p><b>字段名冲突提醒</b>：{@code Entry} 里的字段 {@code get} 与同名方法 {@code get(Entity)}
 * 共存。Mixin 的 {@code @Shadow} 按名字解析时字段/方法在不同命名空间，容易配错，
 * 所以这里对字段用 {@code remap = false} 显式声明，避免混淆。
 */
@Mixin(targets = "com.zurrtum.create.AllSynchedDatas$Entry")
public abstract class CreateEntryNullGuardMixin {

    /**
     * {@code Entry.def}：{@code Supplier<T>}，构造 Entry 时存好的默认值
     * （CompoundTag 会 copy 一份，其它类型直接返回引用）。
     *
     * <p>{@code remap = false}：这个字段名和下面的方法名 {@code get} 不是一回事，
     * 显式关掉重映射可以减少歧义。
     */
    @Shadow
    @Final
    private java.util.function.Supplier<?> def;

    /**
     * {@code Entry.get}（字段）：未初始化时是 null，这是本修复唯一的判据。
     *
     * <p>与同名方法 {@code get(Entity)} 区分：Mixin 里字段用 {@code @Shadow} + 字段声明类型，
     * 方法用 {@code @Inject(method=...)}，两者不冲突，但名字一样时读代码容易看混。
     */
    @Shadow
    private java.util.function.Function<?, ?> get;

    /**
     * 内部 {@code get} 未被 {@code firstAdd} 赋值时，返回条目默认值。
     */
    @Inject(
            method = "get(Lnet/minecraft/world/entity/Entity;)Ljava/lang/Object;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void spacejoy$guardUninitialized(Entity entity, CallbackInfoReturnable<Object> cir) {
        if (!SpaceJoyConfig.isCreateEntryNullGuard()) {
            return;
        }
        // 只有「这条 Entry 从没被这个实体注册过」才会走到这里：
        // 正常初始化的路径一定先经过 firstAdd，那里会把 get 赋成 lambda。
        if (this.get == null) {
            Object fallback = this.def == null ? null : this.def.get();
            cir.setReturnValue(fallback);
            // debug 级别：这条路径每次批量加载实体都可能命中几十次，别刷屏。
            if (SpaceJoyMod.LOGGER.isDebugEnabled()) {
                SpaceJoyMod.LOGGER.debug("[create-guard] {} 未初始化该同步数据，返回默认值 {}",
                        entity == null ? "null" : entity.getType().toString(), fallback);
            }
        }
    }
}
