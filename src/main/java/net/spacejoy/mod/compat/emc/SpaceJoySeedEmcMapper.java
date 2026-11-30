package net.spacejoy.mod.compat.emc;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongSortedMaps;
import java.io.IOException;
import java.io.Reader;
import java.util.List;
import java.util.Map;
import moze_intel.projecte.api.conversion.CustomConversionFile;
import moze_intel.projecte.api.mapper.EMCMapper;
import moze_intel.projecte.api.mapper.IEMCMapper;
import moze_intel.projecte.api.mapper.collector.IMappingCollector;
import moze_intel.projecte.api.nss.NormalizedSimpleStack;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.crafting.RecipeManager;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 给 Unbound / Create 里没有配方的宝石和原料补 EMC 种子值。
 *
 * <h2>为什么种子表不放 {@code pe_custom_conversions}</h2>
 * {@code CustomConversionMapper} 会无条件扫描 {@code data/*}{@code /pe_custom_conversions/*.json}，
 * 文件只要在那儿就一定会被解码，而解码时每条 {@code projecte:item} 都要去物品注册表里查一次。
 * 模组没装时那六百多条全都查不到，进一次世界就刷满 ERROR。开关挡不住解码，
 * 只能让文件离开扫描路径，改由本 mapper 按配置决定读不读。
 *
 * <h2>为什么优先级是正的</h2>
 * 种子值是「在算派生配方之前就钉死的数」，必须早于 {@code CustomConversionMapper}（0）写入，
 * 否则后者写入时的 {@code setValueBefore} 会把我们设的 {@code setValueAfter} 清掉。
 * 玩家自己的 {@code custom_emc.json} 优先级是 {@code Integer.MIN_VALUE}，最后执行，仍能覆盖这里的值。
 *
 * <p>种子表只放固定值，不放 {@code conversion}；本 mapper 也只读 {@code before} / {@code after}。
 */
@EMCMapper(priority = 100, requiredMods = "projecte")
public class SpaceJoySeedEmcMapper implements IEMCMapper<NormalizedSimpleStack, Long> {

	private static final String NAME = "SpaceJoy EMC Seeds";
	private static final String TRANSLATION_KEY = "spacejoy_mod.config.emcMapper.seedValues";
	private static final String DESCRIPTION = "Seeds EMC values for Unbound and Create materials that have no recipe to derive them from.";
	private static final FileToIdConverter SEED_LISTER = FileToIdConverter.json("emc_seed");
	private static final String UNBOUND_FILE_PREFIX = "unbound_";
	private static final String CREATE_FILE_PREFIX = "create_";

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
		boolean unbound = CompatFlags.UNBOUND_LOADED && SpaceJoyConfig.isUnboundEmc();
		boolean create = CompatFlags.CREATE_LOADED && SpaceJoyConfig.isCreateEmc();
		if (!unbound && !create) {
			return;
		}
		RegistryOps<JsonElement> ops = registryAccess.createSerializationContext(JsonOps.INSTANCE);
		int applied = 0;
		for (Map.Entry<Identifier, List<Resource>> entry : SEED_LISTER.listMatchingResourceStacks(resourceManager).entrySet()) {
			Identifier file = entry.getKey();
			Identifier id = SEED_LISTER.fileToId(file);
			if (!isWanted(id, unbound, create)) {
				continue;
			}
			for (Resource resource : entry.getValue()) {
				applied += apply(ops, file, resource, mapper);
			}
		}
		SpaceJoyMod.LOGGER.info("[emc] 种子值已写入 {} 条（unbound={}, create={}）", applied, unbound, create);
	}

	private static boolean isWanted(Identifier id, boolean unbound, boolean create) {
		String path = id.getPath();
		if (path.startsWith(UNBOUND_FILE_PREFIX)) {
			return unbound;
		}
		if (path.startsWith(CREATE_FILE_PREFIX)) {
			return create;
		}
		return false;
	}

	private static int apply(RegistryOps<JsonElement> ops, Identifier file, Resource resource,
			IMappingCollector<NormalizedSimpleStack, Long> mapper) {
		JsonElement json;
		try (Reader reader = resource.openAsReader()) {
			json = JsonParser.parseReader(reader);
		} catch (IOException | JsonParseException e) {
			SpaceJoyMod.LOGGER.warn("[emc] 读不了种子表 {}", file, e);
			return 0;
		}
		DataResult<CustomConversionFile> result = CustomConversionFile.CODEC.parse(ops, json);
		if (result.isError()) {
			SpaceJoyMod.LOGGER.warn("[emc] 解析种子表 {} 失败：{}", file, result.error().orElseThrow().message());
			return 0;
		}
		CustomConversionFile parsed = result.result().orElse(null);
		if (parsed == null) {
			return 0;
		}
		int applied = 0;
		for (var iterator = Object2LongSortedMaps.fastIterator(parsed.values().setValueBefore()); iterator.hasNext(); ) {
			Object2LongMap.Entry<NormalizedSimpleStack> entry = iterator.next();
			entry.getKey().forSelfAndEachElement(mapper, entry.getLongValue(), IMappingCollector::setValueBefore);
			applied++;
		}
		for (var iterator = Object2LongSortedMaps.fastIterator(parsed.values().setValueAfter()); iterator.hasNext(); ) {
			Object2LongMap.Entry<NormalizedSimpleStack> entry = iterator.next();
			entry.getKey().forSelfAndEachElement(mapper, entry.getLongValue(), IMappingCollector::setValueAfter);
			applied++;
		}
		return applied;
	}
}
