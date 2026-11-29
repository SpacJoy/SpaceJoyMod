package net.spacejoy.mod.compat.emc;

import moze_intel.projecte.api.mapper.EMCMapper;
import moze_intel.projecte.api.mapper.IEMCMapper;
import moze_intel.projecte.api.mapper.collector.IMappingCollector;
import moze_intel.projecte.api.nss.NSSItem;
import moze_intel.projecte.api.nss.NormalizedSimpleStack;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.crafting.RecipeManager;
import net.spacejoy.mod.config.SpaceJoyConfig;
import net.spacejoy.mod.feature.totem.TotemBottleRegistries;

/**
 * 配置里关掉「经验瓶有 EMC 值」时，把经验瓶的 EMC 抹成 0。
 *
 * <h2>为什么不用开关把处理器关掉</h2>
 * 光停掉 {@link ExperienceBottleEmcProcessor} 不够：数据包里还给经验瓶本体种了占位底价 1，
 * 处理器不跑就只剩那个 1，玩家会看到「EMC: 1」而不是没有 EMC 值。
 * ProjectEF 对 0 的处理是直接从最终表里剔除（{@code EMCMappingHandler#filterEMCMap}
 * 只保留正数），所以清零才是真正的「没有 EMC 值」。
 *
 * <h2>为什么优先级是负的</h2>
 * 所有 mapper 默认优先级 0、按降序执行；我们这个必须排在给经验瓶写种子值的
 * {@code CustomConversionMapper} 之后，否则刚清完又被写回 1。用 -100 即可，
 * 仍然早于 {@code CustomEMCMapper}（{@code Integer.MIN_VALUE}）和末尾手动追加的 {@code TagMapper}。
 */
@EMCMapper(priority = -100, requiredMods = "projecte")
public class ExperienceBottleEmcOffMapper implements IEMCMapper<NormalizedSimpleStack, Long> {

	private static final String NAME = "SpaceJoy Experience Bottle Off";
	private static final String TRANSLATION_KEY = "spacejoy_mod.config.emcMapper.experienceBottleOff";
	private static final String DESCRIPTION = "Clears the EMC value of the ability experience bottle when the option for it is turned off.";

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

	@Override
	public void addMappings(IMappingCollector<NormalizedSimpleStack, Long> mapper, RecipeManager recipeManager,
			RegistryAccess registryAccess, ResourceManager resourceManager) {
		// 开关在这里现读，而不是放进 isAvailable()：ProjectEF 会把 isAvailable() 的返回值
		// 写成 mapping.toml 里 enabled 的默认值，而且只写一次，之后改配置就不再生效了。
		if (SpaceJoyConfig.isExperienceBottleEmc() || TotemBottleRegistries.experienceBottle == null) {
			return;
		}
		NSSItem bottle = NSSItem.createItem(TotemBottleRegistries.experienceBottle);
		mapper.setValueBefore(bottle, 0L);
		mapper.setValueAfter(bottle, 0L);
	}
}
