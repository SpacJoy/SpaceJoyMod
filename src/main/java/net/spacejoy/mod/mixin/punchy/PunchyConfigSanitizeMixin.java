package net.spacejoy.mod.mixin.punchy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;
import net.spacejoy.mod.feature.punchy.PunchyBlacklistPruneStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import punchy.config.PunchyConfig;

/**
 * 在 Punchy 载入配置时剔除指向「未安装模组」的黑名单条目。
 *
 * <p>Punchy 的物品黑名单里常见别人整合包留下的命名空间（本实例有 superbwarfare、
 * cgs、lrtactical 等没装的模组），这些条目永远匹配不到物品，
 * 但 {@code findBlacklistMatch} 每帧仍要逐条线性扫描整个列表，双持还要扫两遍。
 * 把死条目去掉纯粹是省 CPU，不改变任何判定结果。剔掉多少条由启动时实际扫到的列表决定，
 * 结果记进 {@link PunchyBlacklistPruneStats} 供配置界面提示文案显示。
 *
 * <p>注入点是 {@code private static Data sanitize(Data)} 的 HEAD：它是
 * {@code load}、{@code applyRuntime}、{@code applyAndSave} 三条路径的唯一汇合点，
 * 直接改入参 {@code Data#itemBlacklist} 即可；随后 Punchy 自己的
 * {@code original$sanitize} 会做去重、小写归一，并按新列表重建
 * {@code blacklistApplyDualHanded}，孤儿键自动消失，不需要我们手动清理。
 */
@Mixin(value = PunchyConfig.class, remap = false)
public abstract class PunchyConfigSanitizeMixin {
    @Inject(method = "sanitize", at = @At("HEAD"), require = 1)
    private static void spacejoy$pruneMissingModEntries(PunchyConfig.Data data,
                                                        CallbackInfoReturnable<PunchyConfig.Data> cir) {
        if (data == null || data.itemBlacklist == null || data.itemBlacklist.isEmpty()) {
            return;
        }
        if (!SpaceJoyConfig.isPunchyBlacklistPrune()) {
            return;
        }

        Set<String> loadedNamespaces = loadedNamespaces();
        int scanned = data.itemBlacklist.size();
        List<String> kept = new ArrayList<>(scanned);
        List<String> dropped = new ArrayList<>();
        for (String entry : data.itemBlacklist) {
            if (entry == null) {
                continue;
            }
            // 带通配符的条目无法静态判断归属，原样保留
            String namespace = namespaceOf(entry);
            if (namespace == null || loadedNamespaces.contains(namespace)) {
                kept.add(entry);
            } else {
                dropped.add(entry);
            }
        }

        // 先记再返回：sanitize 一次启动会被调多次，第一次之后入参已是剪过的列表，
        // 统计类只认扫到条数最多的那一次，不会被后面的 0 覆盖。
        PunchyBlacklistPruneStats.record(scanned, dropped.size());
        if (dropped.isEmpty()) {
            return;
        }
        data.itemBlacklist = kept;
        SpaceJoyMod.LOGGER.info("Punchy blacklist: pruned {} entries of uninstalled mods ({})",
                dropped.size(), String.join(", ", dropped));
    }

    private static Set<String> loadedNamespaces() {
        Set<String> namespaces = new HashSet<>();
        namespaces.add("minecraft");
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            namespaces.add(mod.getMetadata().getId());
        }
        return namespaces;
    }

    /** 不含冒号的裸条目（如 tacz）本身就代表整个命名空间。 */
    private static String namespaceOf(String entry) {
        String normalized = entry.trim().toLowerCase(Locale.ROOT);
        if (normalized.endsWith(":")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.isEmpty() || hasWildcard(normalized)) {
            return null;
        }
        int colon = normalized.indexOf(':');
        return colon < 0 ? normalized : normalized.substring(0, colon);
    }

    private static boolean hasWildcard(String value) {
        for (int i = 0; i < value.length(); i++) {
            switch (value.charAt(i)) {
                case '*', '?', '[', ']', '{', '}' -> {
                    return true;
                }
                default -> {
                }
            }
        }
        return false;
    }
}
