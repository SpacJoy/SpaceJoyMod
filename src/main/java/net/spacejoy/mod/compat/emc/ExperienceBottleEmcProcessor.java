package net.spacejoy.mod.compat.emc;

import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.components.DataComponentProcessor;
import moze_intel.projecte.api.components.IDataComponentProcessor;
import net.minecraft.core.component.DataComponentPatch;
import net.spacejoy.mod.config.SpaceJoyConfig;
import net.spacejoy.mod.feature.totem.TotemBottleRegistries;

/**
 * 让能力经验瓶按「内含经验量」折算 EMC。
 *
 * <h2>为什么不能只写一个固定值</h2>
 * 经验瓶是把图腾换算成的，每瓶经验量都不同（{@code spacejoy_mod:bottle_experience} 组件），
 * 转换桌里同一格可能放着 100 经验的也可能放着 3000 经验的。写死一个 EMC 等于让后者白送。
 * ProjectEF 为此提供了 {@link IDataComponentProcessor}：读物品的数据组件，按组件改价。
 *
 * <h2>为什么必须有 {@code experience_bottle_emc.json} 里那个基础值</h2>
 * {@code DataComponentManager#getEmcValue} 的顺序是：先查「带组件的精确值」，为 0 就退回
 * 「不带组件的基础值」，<b>基础值也是 0 时直接 return 0，处理器根本不会被调用</b>。
 * 所以数据包先给经验瓶本体种一个 1 的底价，剩下的全交给这里算。
 *
 * <h2>价格 = 瓶子本体价 + 经验价</h2>
 * 只返回经验价会让「装满经验的瓶子」和「经验被取空的瓶子」差出一个玻璃瓶的钱，
 * 而那个 1 正好就是玻璃瓶在 ProjectEF 里的价格（3 玻璃 → 3 瓶），所以直接加上它。
 * 空瓶没有经验可折时保持底价。
 */
@DataComponentProcessor(requiredMods = "projecte")
public final class ExperienceBottleEmcProcessor implements IDataComponentProcessor {

	private static final String NAME = "SpaceJoy Experience Bottle";
	private static final String TRANSLATION_KEY = "spacejoy_mod.config.emcProcessor.experienceBottle";
	private static final String DESCRIPTION = "Valued from the experience stored in the bottle: emc = experience * (configurable rate).";

	@Override
	public String getName() {
		return NAME;
	}

	@Override
	public String getTranslationKey() {
		return TRANSLATION_KEY;
	}

	@Override
	public String getDescription() {
		return DESCRIPTION;
	}

	/**
	 * 只读本模组自己的总开关，不看物品是否已注册。
	 *
	 * <p>ProjectEF 在 mapping.toml 里生成的 {@code enabled} 默认值来自这里，而它的初始化
	 * 早于本模组的物品注册，此时 {@code experienceBottle} 还是 null；一旦因此返回 false，
	 * 这个 false 会被写进玩家的 mapping.toml 并且永远不再重算。所以这里不许依赖注册状态，
	 * 物品是否已就绪交给 {@link #recalculateEMC} 自己判。
	 *
	 * <p>也不跟 Unbound / Create 的种子值开关联动：经验瓶是本模组自己的物品，
	 * 没装那两个模组时它照样该有 EMC。
	 */
	@Override
	public boolean isAvailable() {
		return SpaceJoyConfig.isEnabled();
	}

	@Override
	public long recalculateEMC(ItemInfo info, long currentEMC) {
		if (TotemBottleRegistries.experienceBottle == null
				|| info.getItem().value() != TotemBottleRegistries.experienceBottle) {
			return currentEMC;
		}
		Integer xp = info.getOrNull(TotemBottleRegistries.BOTTLE_XP);
		if (xp == null || xp <= 0) {
			return currentEMC;
		}
		// multiplyExact 的溢出必须往上抛：ProjectEF 捕获算术异常后按「无 EMC」处理，
		// 远比悄悄回绕成一个负数或者小得离谱的价格安全。
		// currentEMC 是瓶子本体的价（数据包种的玻璃瓶底价），能力价叠在上面。
		return Math.addExact(currentEMC, Math.multiplyExact(xp.longValue(), (long) SpaceJoyConfig.getExperienceBottleEmcPerXp()));
	}

	/**
	 * 经验量必须跟着物品进转换桌、知识库和凝聚器，否则取出来会变成 0 经验的空瓶。
	 *
	 * <p>这个组件是「有效数据」而不是缓存，所以 ProjectEF 的持久化收集阶段要带上它。
	 */
	@Override
	public boolean hasPersistentComponents() {
		return true;
	}

	@Override
	public void collectPersistentComponents(ItemInfo info, DataComponentPatch.Builder builder) {
		if (TotemBottleRegistries.experienceBottle == null
				|| info.getItem().value() != TotemBottleRegistries.experienceBottle) {
			return;
		}
		Integer xp = info.getOrNull(TotemBottleRegistries.BOTTLE_XP);
		if (xp != null && xp > 0) {
			builder.set(TotemBottleRegistries.BOTTLE_XP, xp);
		}
	}
}
