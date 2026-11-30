package net.spacejoy.mod.compat.emc;

import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.components.DataComponentProcessor;
import moze_intel.projecte.api.components.IDataComponentProcessor;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.compat.EACompat;
import net.spacejoy.mod.config.SpaceJoyConfig;
import org.cyclops.everlastingabilities.RegistryEntries;
import org.cyclops.everlastingabilities.api.capability.IAbilityStore;

/**
 * 让 EA 的能力瓶按「瓶内能力折算的经验」计价。
 *
 * <p>能力瓶（{@code everlastingabilities:ability_bottle}）本体是普通合成品，ProjectEF 能从
 * EA 自带的配方推出一个基础价；但瓶里装着的技能才是它真正值钱的地方，固定价等于白送。
 * 这里读出瓶内的能力存储组件，用 EA 自己的 {@code getExperience(Ability)} 口径折算经验，
 * 再乘本模组经验瓶那套兑换比例。
 *
 * <p>和 {@link ExperienceBottleEmcProcessor} 的区别：那个读的是本模组自己的
 * {@code spacejoy_mod:bottle_experience} 整数组件，这个读的是 EA 的能力集合组件。
 */
@DataComponentProcessor(requiredMods = {"projecte", "everlastingabilities"})
public final class AbilityBottleEmcProcessor implements IDataComponentProcessor {

	private static final String NAME = "SpaceJoy Ability Bottle";
	private static final String TRANSLATION_KEY = "spacejoy_mod.config.emcProcessor.abilityBottle";
	private static final String DESCRIPTION = "Valued from the abilities inside the bottle: emc = total ability experience * (configurable rate).";

	private static final String EA_NAMESPACE = "everlastingabilities";
	private static final String BOTTLE_PATH = "ability_bottle";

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
	 * 只读总开关，不看物品注册状态也不看兑换开关。
	 *
	 * <p>这里返回的值会被 ProjectEF 写进玩家 mapping.toml 的 {@code enabled} 并且不再重算，
	 * 所以任何运行期会变的开关都不能参与判断，否则一次误判就永久失效。
	 */
	@Override
	public boolean isAvailable() {
		return SpaceJoyConfig.isEnabled();
	}

	/**
	 * 价格 = 瓶子本体价 + 瓶内能力折算价。
	 *
	 * <p>本体价用 {@code currentEMC}，也就是 ProjectEF 从 EA 自带配方推出来的那个数。
	 * 不能只返回能力价：那样装能力的瓶子反而比空瓶便宜（空瓶还能卖个玻璃瓶的钱），
	 * 玩家把能力取出来再卖瓶就能凭空赚一笔。
	 */
	@Override
	public long recalculateEMC(ItemInfo info, long currentEMC) {
		if (!CompatFlags.EA_LOADED || !SpaceJoyConfig.isExperienceBottleEmc() || !isAbilityBottle(info)) {
			return currentEMC;
		}
		int xp = EACompat.getItemExperience(info.createStack());
		if (xp <= 0) {
			// 空瓶没有能力可折，保持配方推出的基础价。
			return currentEMC;
		}
		// 溢出必须抛给 ProjectEF：它捕获算术异常后按「无 EMC」处理，比回绕成一个荒谬的负数安全。
		return Math.addExact(currentEMC, Math.multiplyExact(xp, (long) SpaceJoyConfig.getExperienceBottleEmcPerXp()));
	}

	/**
	 * 能力数据是有效数据而不是缓存，不带上它的话，瓶子进出知识库或凝聚器后会变成空瓶。
	 */
	@Override
	public boolean hasPersistentComponents() {
		return true;
	}

	@Override
	public void collectPersistentComponents(ItemInfo info, DataComponentPatch.Builder builder) {
		if (!CompatFlags.EA_LOADED || !isAbilityBottle(info)) {
			return;
		}
		IAbilityStore store = info.getOrNull(RegistryEntries.DATACOMPONENT_ABILITY_STORE.value());
		if (store != null) {
			builder.set(RegistryEntries.DATACOMPONENT_ABILITY_STORE.value(), store);
		}
	}

	/**
	 * 按注册名判断而不是 {@code instanceof}，避免在没装 EA 的环境里因为加载 EA 类而炸掉。
	 */
	private static boolean isAbilityBottle(ItemInfo info) {
		var key = BuiltInRegistries.ITEM.getKey(info.getItem().value());
		return EA_NAMESPACE.equals(key.getNamespace()) && BOTTLE_PATH.equals(key.getPath());
	}
}
