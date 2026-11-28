package net.spacejoy.mod.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.Rarity;
import net.spacejoy.mod.network.SpaceJoyPackets.ConfigS2C;
import org.jetbrains.annotations.Nullable;

/**
 * 服务端权威配置：这些开关改的是「专用服务器上真正生效的那份」。
 *
 * <p>客户端 GUI 改动通过 C2S 包发到服务端（服务端按 OP 重新鉴权），服务端保存后广播 S2C，
 * 两端都读这个类的静态字段：单人同一 JVM 天然共享，连服靠 S2C 同步。
 * 路径点表按「玩家 + 维度 + 坐标」存，传送时只认表里登记过的坐标。
 */
public final class SpaceJoyServerConfig {

    /**
     * 小地图接管的生效范围。
     *
     * <p>单人世界用的是同一条链路，但它本来就不需要服务端校验（整台服务器就在自己进程里），
     * 而 Xaero 自己的传送在那里本来就能用。所以默认只在多人环境接管，
     * 单人完全交还给 Xaero —— 这就是「恢复原版行为」的落脚点。
     */
    public enum WaypointScope {
        /** 从不接管：路径点只存在本地，Xaero 行为与本模组无关。 */
        NEVER,
        /** 只在多人环境接管；单人完全不碰。默认值。 */
        MULTIPLAYER_ONLY,
        /** 任何环境都接管，包括单人。 */
        ALWAYS
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = "spacejoy-mod-server.json";
    private static final String WP_FILE = "spacejoy-waypoints.json";

    public static final boolean DEFAULT_WAYPOINT_ENABLED = true;
    /**
     * 小地图接管的生效范围。
     *
     * <p>「接管」指：把 Xaero 路径点登记到服务端，让 {@code /sjwp} 能校验并传送。
     * 关掉之后我们不再登记、也不再参与这条链路，Xaero 完全回到它自己的行为
     * （本地保存路径点、用它自己的传送逻辑），和没装本模组时一致。
     */
    public static final WaypointScope DEFAULT_WAYPOINT_SCOPE = WaypointScope.MULTIPLAYER_ONLY;
    public static final boolean DEFAULT_ELITE_ABILITY_DROP = true;
    public static final String DEFAULT_ELITE_ABILITY_MIN_RARITY = "RARE";
    public static final boolean DEFAULT_POLYMER_RECIPE_FIX = true;
    public static final boolean DEFAULT_TACZ_CONCURRENCY_FIX = true;
    public static final boolean DEFAULT_QUIET_DISCONNECT_ENCODE_ERROR = true;
    public static final boolean DEFAULT_BUFF_MOBS_STATE_GUARD = true;
    /** 状态表留下的条目上限：旧档 19747 条时单次解码卡了 60 秒，6000 条是实测安全量级。 */
    public static final int DEFAULT_BUFF_MOBS_STATE_LIMIT = 6000;
    public static final int MIN_BUFF_MOBS_STATE_LIMIT = 500;
    public static final int MAX_BUFF_MOBS_STATE_LIMIT = 20000;
    /**
     * 运行期裁剪的触发倍数：表长到「上限 × 倍数」才一次性裁回上限。
     *
     * <p>刚过上限就裁十来条的话，日志每 10 秒刷一行，表也长期贴着上限抖动；
     * 攒够一批再一次性裁干净，日志和开销都只出现在批次边界上。
     * 1 = 一过上限就裁（旧行为）。
     */
    public static final int DEFAULT_BUFF_MOBS_STATE_TRIM_FACTOR = 4;
    public static final int MIN_BUFF_MOBS_STATE_TRIM_FACTOR = 1;
    public static final int MAX_BUFF_MOBS_STATE_TRIM_FACTOR = 16;

    /** 能力图腾换经验瓶功能总开关。 */
    public static final boolean DEFAULT_TOTEM_BOTTLE = true;
    /**
     * 图腾经验转换成瓶装经验的百分比：100 = 等价回收（与 EA 自己的回收折算一致）。
     *
     * <p>做成整数百分比而不是浮点：配置界面是滑块，浮点在 JSON 里还会带来
     * 0.1+0.2 这类显示误差，百分比整数足够表达玩家想要的任何档位。
     */
    public static final int DEFAULT_TOTEM_BOTTLE_RATIO_PERCENT = 100;
    public static final int MIN_TOTEM_BOTTLE_RATIO_PERCENT = 1;
    public static final int MAX_TOTEM_BOTTLE_RATIO_PERCENT = 1000;

    private static boolean loaded;
    private static boolean waypointEnabled = DEFAULT_WAYPOINT_ENABLED;
    private static WaypointScope waypointScope = DEFAULT_WAYPOINT_SCOPE;
    private static boolean eliteAbilityDrop = DEFAULT_ELITE_ABILITY_DROP;
    private static String eliteAbilityMinRarity = DEFAULT_ELITE_ABILITY_MIN_RARITY;
    private static boolean polymerRecipeFix = DEFAULT_POLYMER_RECIPE_FIX;
    private static boolean taczConcurrencyFix = DEFAULT_TACZ_CONCURRENCY_FIX;
    private static boolean quietDisconnectEncodeError = DEFAULT_QUIET_DISCONNECT_ENCODE_ERROR;
    private static boolean buffMobsStateGuard = DEFAULT_BUFF_MOBS_STATE_GUARD;
    private static int buffMobsStateLimit = DEFAULT_BUFF_MOBS_STATE_LIMIT;
    private static int buffMobsStateTrimFactor = DEFAULT_BUFF_MOBS_STATE_TRIM_FACTOR;
    private static boolean totemBottle = DEFAULT_TOTEM_BOTTLE;
    private static int totemBottleRatioPercent = DEFAULT_TOTEM_BOTTLE_RATIO_PERCENT;
    /** 客户端能不能改服务端设置（由 S2C 下发的 isOp 决定；单人默认 true）。 */
    private static boolean canEdit = true;

    /** 玩家 UUID → "维度|x|y|z" 集合；非 OP 手敲坐标也传不了没登记过的点。 */
    private static final Map<String, Set<String>> WAYPOINTS = new HashMap<>();

    private SpaceJoyServerConfig() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            Path p = dir().resolve(FILE);
            if (Files.isRegularFile(p)) {
                JsonObject r = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                waypointEnabled = bool(r, "waypointEnabled", waypointEnabled);
                waypointScope = scope(r, "waypointScope", waypointScope);
                eliteAbilityDrop = bool(r, "eliteAbilityDrop", eliteAbilityDrop);
                eliteAbilityMinRarity = str(r, "eliteAbilityMinRarity", eliteAbilityMinRarity);
                polymerRecipeFix = bool(r, "polymerRecipeFix", polymerRecipeFix);
                taczConcurrencyFix = bool(r, "taczConcurrencyFix", taczConcurrencyFix);
                quietDisconnectEncodeError = bool(r, "quietDisconnectEncodeError", quietDisconnectEncodeError);
                buffMobsStateGuard = bool(r, "buffMobsStateGuard", buffMobsStateGuard);
                buffMobsStateLimit = clampLimit(intOr(r, "buffMobsStateLimit", buffMobsStateLimit));
                buffMobsStateTrimFactor = clampFactor(
                        intOr(r, "buffMobsStateTrimFactor", buffMobsStateTrimFactor));
                totemBottle = bool(r, "totemBottle", totemBottle);
                totemBottleRatioPercent = clampRatio(
                        intOr(r, "totemBottleRatioPercent", totemBottleRatioPercent));
            }
            Path wp = dir().resolve(WP_FILE);
            if (Files.isRegularFile(wp)) {
                JsonObject r = JsonParser.parseString(Files.readString(wp)).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : r.entrySet()) {
                    Set<String> set = new HashSet<>();
                    for (JsonElement v : e.getValue().getAsJsonArray()) {
                        set.add(v.getAsString());
                    }
                    WAYPOINTS.put(e.getKey(), set);
                }
            }
        } catch (Exception ignored) {
            // 文件坏了就退回默认值，不让模组起不来。
        }
    }

    private static Path dir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(dir());
            JsonObject r = new JsonObject();
            r.addProperty("waypointEnabled", waypointEnabled);
            r.addProperty("waypointScope", waypointScope.name());
            r.addProperty("eliteAbilityDrop", eliteAbilityDrop);
            r.addProperty("eliteAbilityMinRarity", eliteAbilityMinRarity);
            r.addProperty("polymerRecipeFix", polymerRecipeFix);
            r.addProperty("taczConcurrencyFix", taczConcurrencyFix);
            r.addProperty("quietDisconnectEncodeError", quietDisconnectEncodeError);
            r.addProperty("buffMobsStateGuard", buffMobsStateGuard);
            r.addProperty("buffMobsStateLimit", buffMobsStateLimit);
            r.addProperty("buffMobsStateTrimFactor", buffMobsStateTrimFactor);
            r.addProperty("totemBottle", totemBottle);
            r.addProperty("totemBottleRatioPercent", totemBottleRatioPercent);
            Files.writeString(dir().resolve(FILE), GSON.toJson(r));

            JsonObject w = new JsonObject();
            for (Map.Entry<String, Set<String>> e : WAYPOINTS.entrySet()) {
                JsonArray a = new JsonArray();
                e.getValue().forEach(a::add);
                w.add(e.getKey(), a);
            }
            Files.writeString(dir().resolve(WP_FILE), GSON.toJson(w));
        } catch (Exception ignored) {
            // 写不进去只影响持久化，不影响本次运行。
        }
    }

    /** 按 key 改一个值并落盘；GUI 保存与服务端 C2S 收包都走这里。 */
    public static synchronized void set(String key, String value) {
        load();
        switch (key) {
            case "waypointEnabled" -> waypointEnabled = Boolean.parseBoolean(value);
            case "waypointScope" -> waypointScope = parseScope(value, waypointScope);
            case "eliteAbilityDrop" -> eliteAbilityDrop = Boolean.parseBoolean(value);
            case "eliteAbilityMinRarity" ->
                    eliteAbilityMinRarity = value == null ? DEFAULT_ELITE_ABILITY_MIN_RARITY : value;
            case "polymerRecipeFix" -> polymerRecipeFix = Boolean.parseBoolean(value);
            case "taczConcurrencyFix" -> taczConcurrencyFix = Boolean.parseBoolean(value);
            case "quietDisconnectEncodeError" -> quietDisconnectEncodeError = Boolean.parseBoolean(value);
            case "buffMobsStateGuard" -> buffMobsStateGuard = Boolean.parseBoolean(value);
            case "buffMobsStateLimit" -> {
                try {
                    buffMobsStateLimit = clampLimit(Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    return;
                }
            }
            case "buffMobsStateTrimFactor" -> {
                try {
                    buffMobsStateTrimFactor = clampFactor(Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    return;
                }
            }
            case "totemBottle" -> totemBottle = Boolean.parseBoolean(value);
            case "totemBottleRatioPercent" -> {
                try {
                    totemBottleRatioPercent = clampRatio(Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    return;
                }
            }
            default -> {
                return;
            }
        }
        save();
    }

    public static synchronized ConfigS2C snapshot(boolean op) {
        load();
        return new ConfigS2C(op, waypointEnabled, waypointScope.name(),
                eliteAbilityDrop, eliteAbilityMinRarity,
                polymerRecipeFix, taczConcurrencyFix, quietDisconnectEncodeError,
                buffMobsStateGuard, buffMobsStateLimit, buffMobsStateTrimFactor,
                totemBottle, totemBottleRatioPercent);
    }

    /** 客户端收到 S2C：把服务端的值覆盖到本地，同时记住自己有没有权限改。 */
    public static synchronized void setFromS2C(boolean edit, boolean we, String wscope,
                                                boolean ead, String rarity,
                                                boolean prf, boolean tcf, boolean qdee,
                                                boolean bsg, int bsl, int bstf,
                                                boolean tb, int tbr) {
        loaded = true;
        canEdit = edit;
        waypointEnabled = we;
        waypointScope = parseScope(wscope, waypointScope);
        eliteAbilityDrop = ead;
        eliteAbilityMinRarity = rarity;
        polymerRecipeFix = prf;
        taczConcurrencyFix = tcf;
        quietDisconnectEncodeError = qdee;
        buffMobsStateGuard = bsg;
        buffMobsStateLimit = clampLimit(bsl);
        buffMobsStateTrimFactor = clampFactor(bstf);
        totemBottle = tb;
        totemBottleRatioPercent = clampRatio(tbr);
    }

    public static synchronized void addWaypoint(String uuid, String dim, int x, int y, int z) {
        load();
        WAYPOINTS.computeIfAbsent(uuid, k -> new HashSet<>()).add(key(dim, x, y, z));
        save();
    }

    public static synchronized void removeWaypoint(String uuid, String dim, int x, int y, int z) {
        load();
        Set<String> set = WAYPOINTS.get(uuid);
        if (set != null) {
            set.remove(key(dim, x, y, z));
            save();
        }
    }

    /**
     * 传送前查表：坐标允许小误差（Xaero 的 y 会加 0.5，x/z 可能带小数）。
     *
     * @param dim 玩家当前维度；传 {@code null} 表示不限制维度
     *
     * @return 命中的路径点所属维度；没命中返回 {@code null}
     */
    public static synchronized String findWaypointDimension(String uuid, @Nullable String dim, double x, double y, double z) {
        load();
        Set<String> set = WAYPOINTS.get(uuid);
        if (set == null) {
            return null;
        }
        for (String k : set) {
            String[] p = k.split("\\|", -1);
            // 三段 = 早期只存坐标的旧条目（维度通配）；四段 = 带维度的新条目。
            // 旧条目必须继续能查出来，否则升级后那些点会全部失效。
            boolean legacy = p.length == 3;
            if (!legacy && p.length != 4) {
                continue;
            }
            int off = legacy ? 0 : 1;
            String entryDim = legacy ? "*" : p[0];
            try {
                boolean wildcard = entryDim.isEmpty() || "*".equals(entryDim);
                if (!wildcard && dim != null && !entryDim.equals(dim)) {
                    continue;
                }
                if (Math.abs(Double.parseDouble(p[off]) - x) < 1.5
                        && Math.abs(Double.parseDouble(p[off + 1]) - y) < 2.5
                        && Math.abs(Double.parseDouble(p[off + 2]) - z) < 1.5) {
                    return wildcard ? dim : entryDim;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    /** 是否登记过（按当前维度查）。 */
    public static synchronized boolean hasWaypoint(String uuid, String dim, double x, double y, double z) {
        return findWaypointDimension(uuid, dim, x, y, z) != null;
    }

    private static String key(String dim, int x, int y, int z) {
        // 维度进 key：同一次会话要跨主世界/下界/末地，只按坐标会让三个维度的同名坐标互相放行。
        // 通配（"*"）与空串都表示「不限维度」，读表时对任何维度都命中。
        String d = dim == null || dim.isEmpty() ? "*" : dim;
        return d + "|" + x + "|" + y + "|" + z;
    }

    private static int clampLimit(int v) {
        return Math.max(MIN_BUFF_MOBS_STATE_LIMIT, Math.min(MAX_BUFF_MOBS_STATE_LIMIT, v));
    }

    private static int clampFactor(int v) {
        return Math.max(MIN_BUFF_MOBS_STATE_TRIM_FACTOR,
                Math.min(MAX_BUFF_MOBS_STATE_TRIM_FACTOR, v));
    }

    private static int clampRatio(int v) {
        return Math.max(MIN_TOTEM_BOTTLE_RATIO_PERCENT,
                Math.min(MAX_TOTEM_BOTTLE_RATIO_PERCENT, v));
    }

    private static int intOr(JsonObject r, String k, int f) {
        return r.has(k) && r.get(k).isJsonPrimitive() ? r.get(k).getAsInt() : f;
    }

    private static boolean bool(JsonObject r, String k, boolean f) {
        return r.has(k) && r.get(k).isJsonPrimitive() ? r.get(k).getAsBoolean() : f;
    }

    /** 读枚举：存的是 {@code name()}，写坏了或旧档没有就退回给定默认值。 */
    private static WaypointScope scope(JsonObject r, String k, WaypointScope f) {
        return r.has(k) && r.get(k).isJsonPrimitive() ? parseScope(r.get(k).getAsString(), f) : f;
    }

    private static WaypointScope parseScope(String value, WaypointScope fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return WaypointScope.valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static String str(JsonObject r, String k, String f) {
        return r.has(k) && r.get(k).isJsonPrimitive() ? r.get(k).getAsString() : f;
    }

    public static synchronized boolean canEdit() {
        load();
        return canEdit;
    }

    public static synchronized boolean isWaypointEnabled() {
        load();
        return waypointEnabled;
    }

    public static synchronized WaypointScope getWaypointScope() {
        load();
        return waypointScope;
    }

    /**
     * 当前环境是否应该接管路径点（登记 + 校验）。
     *
     * @param singleplayer 当前是否单人世界（客户端用 {@code getSingleplayerServer() != null}）
     *
     * <p>这是「恢复小地图原版行为」的判定点：返回 {@code false} 时我们完全不登记，
     * Xaero 的路径点只存在本地，传送由它自己走原版命令，本模组不参与。
     * 单人默认走 {@link WaypointScope#MULTIPLAYER_ONLY}，所以默认就不接管。
     */
    public static synchronized boolean shouldHandleWaypoints(boolean singleplayer) {
        load();
        if (!waypointEnabled) {
            // 「路径点传送」关掉：不再登记。多人里 /sjwp 仍对 OP 放行（见 waypointAllowed），
            // 但那走的是已登记的历史条目，不是新登记 —— 开关的语义是「别再往里加」。
            return false;
        }
        return switch (waypointScope) {
            case NEVER -> false;
            case MULTIPLAYER_ONLY -> !singleplayer;
            case ALWAYS -> true;
        };
    }

    public static synchronized boolean isEliteAbilityDrop() {
        load();
        return eliteAbilityDrop;
    }

    public static synchronized boolean isPolymerRecipeFix() {
        load();
        return polymerRecipeFix;
    }

    public static synchronized boolean isTaczConcurrencyFix() {
        load();
        return taczConcurrencyFix;
    }

    /** 是否静音「disconnect 包编码失败」那条 ERROR 日志（只静音日志，不改变发包行为）。 */
    public static synchronized boolean isQuietDisconnectEncodeError() {
        load();
        return quietDisconnectEncodeError;
    }

    /** BuffMobs 状态表裁剪总开关（服务端权威）。 */
    public static synchronized boolean isBuffMobsStateGuard() {
        load();
        return buffMobsStateGuard;
    }

    /** 状态表保留的条目上限。 */
    public static synchronized int getBuffMobsStateLimit() {
        load();
        return buffMobsStateLimit;
    }

    /** 运行期裁剪的触发倍数：表长到「上限 × 它」时一次性裁回上限。 */
    public static synchronized int getBuffMobsStateTrimFactor() {
        load();
        return buffMobsStateTrimFactor;
    }

    public static synchronized String getEliteAbilityMinRarityName() {
        load();
        return eliteAbilityMinRarity;
    }

    /** 能力图腾换经验瓶功能总开关（服务端权威）。 */
    public static synchronized boolean isTotemBottle() {
        load();
        return totemBottle;
    }

    /** 图腾经验转换成瓶装经验的百分比，100 = 等价回收。 */
    public static synchronized int getTotemBottleRatioPercent() {
        load();
        return totemBottleRatioPercent;
    }

    public static synchronized Rarity getEliteAbilityMinRarity() {
        load();
        for (Rarity r : Rarity.values()) {
            if (r.name().equalsIgnoreCase(eliteAbilityMinRarity)) {
                return r;
            }
        }
        return Rarity.RARE;
    }
}
