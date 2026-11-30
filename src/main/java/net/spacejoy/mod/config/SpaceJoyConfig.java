package net.spacejoy.mod.config;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.SpaceJoyMod;

/**
 * SpaceJoyMod 的运行时配置。
 *
 * <p>文件放在 {@code config/spacejoy-mod.json}，用 ModMenu 的配置界面改，改完立刻生效。
 *
 * <p>开关分组：
 * <ul>
 *   <li>通用：总开关、日志</li>
 *   <li>修复：polymer 配方编码修复</li>
 *   <li>功能：Jade 能力显示、带能力生物的头顶标签</li>
 *   <li>维度光影：Iris 按维度切换光影包（规则本身在 {@code config/spacejoy-mod/irisdim/config.json}）</li>
 * </ul>
 */
public final class SpaceJoyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "spacejoy-mod.json";

    private static boolean loaded;

    // ---- 默认值 ----
    // 字段初始化和配置界面的「重置」按钮都读这里，只维护一份。
    // Cloth 的重置按钮是拿「当前值」和「默认值」比对来决定灰不灰的，两边对不上就会出现
    // 「本来默认关闭的项，反而在开启状态下按钮变灰」这种反向表现。
    public static final boolean DEFAULT_ENABLED = true;
    public static final boolean DEFAULT_DEBUG_LOG = true;
    public static final boolean DEFAULT_POLYMER_RECIPE_FIX = true;
    public static final boolean DEFAULT_TACZ_CONCURRENCY_FIX = true;
    public static final boolean DEFAULT_JADE_ABILITY_DISPLAY = true;
    public static final boolean DEFAULT_MOB_LABEL = true;
    /**
     * 头顶标签的可见距离默认值：跟原版名字下方那一行（计分板 {@code BELOW_NAME}）对齐成 10 格。
     *
     * <p>不是 64：标签挂在名字下方那一格，原版那一格本身就是给「近处才看」的信息准备的
     * （{@code Attributes.BELOW_NAME_DISTANCE} 默认 10）。名字栏 64 格是另一回事，
     * 我们并不占它。
     */
    public static final int DEFAULT_MOB_LABEL_DISTANCE = 10;
    /**
     * 距离下限 4 格：再近就只剩贴脸才看得见，等于把标签关掉了。
     */
    public static final int MIN_MOB_LABEL_DISTANCE = 4;
    /**
     * 距离上限 64 格：原版名字栏（{@code Attributes.NAME_TAG_DISTANCE}）的默认值。
     * 再远受实体渲染距离限制，调了也不会更远，只会白给每帧多算几帧标签。
     */
    public static final int MAX_MOB_LABEL_DISTANCE = 64;
    /**
     * 把 EA 的飞行能力上限抬到 2 级，并挂上抗击退（1 级起）、免滞空挖掘惩罚、长按升空、缓降滑翔（2 级起），默认开。
     *
     * <p>给一个总开关是因为这些都在改 EA 原本的能力强度：不想要的人关掉之后，
     * 飞行就退回 EA 自己那一套（1 级上限、只有创造式飞行），不用卸载模组。
     */
    public static final boolean DEFAULT_FLIGHT_LEVEL_TWO = true;
    public static final boolean DEFAULT_IRIS_DIMENSION_SHADERS = true;
    public static final boolean DEFAULT_ELITE_ABILITY_DROP = true;
    public static final boolean DEFAULT_OFFHAND_TORCH_GUARD = false;
    public static final boolean DEFAULT_FREE_CAMERA = false;
    public static final boolean DEFAULT_FREE_CAMERA_PLAYER_INPUTS = false;
    public static final boolean DEFAULT_FREE_CAMERA_SHOW_HANDS = false;
    public static final boolean DEFAULT_FREE_CAMERA_SHOW_HOTBAR = true;
    public static final boolean DEFAULT_FREE_CAMERA_SHOW_STATUS_BARS = true;
    public static final boolean DEFAULT_PERMANENT_SPRINT = false;
    public static final boolean DEFAULT_ANGEL_BLOCK = false;
    public static final boolean DEFAULT_AUTO_SWITCH_ELYTRA = false;
    public static final boolean DEFAULT_CUSTOM_INVENTORY_GUI_SCALE = false;
    public static final boolean DEFAULT_SPECTATOR_TELEPORT = false;
    public static final boolean DEFAULT_RECIPE_BOOK_SCROLL = true;
    public static final boolean DEFAULT_CHAT_HISTORY = true;
    /**
     * 屏蔽右上角的进度达成 / 解锁新配方通知，默认开。
     *
     * <p>默认开是因为这两类通知在装了大整合包之后几乎停不下来：合成表一多，随手做点东西就
     * 「解锁了新配方」；成就一多，随便走走就弹一条。想看的玩家可以在进度界面和配方书里翻，
     * 弹出来那一下只是打断视线。
     */
    public static final boolean DEFAULT_HIDE_PROGRESS_TOASTS = true;
    /**
     * 屏蔽右上角的系统提示 / 新手引导通知，默认开。
     *
     * <p>和进度那条分开：系统提示里偶尔有真需要看的东西（存档失败之类），
     * 想单独留着的玩家可以只关这一条，不影响上面那条。
     */
    public static final boolean DEFAULT_HIDE_SYSTEM_TOASTS = true;
    /** 隐藏 ProjectEF 盔甲：纯客户端渲染开关，默认关。 */
    public static final boolean DEFAULT_HIDE_PROJECTE_ARMOR = false;
    /**
     * Unbound 的 Create 兼容配方字段修复，默认开。
     *
     * <p>默认开而不是默认关：不修就是「进不去存档」，属于崩溃级故障，玩家没有不开的理由。
     * 关掉只是为了对照排查 —— 万一哪天 Unbound 自己修好了、和本修复打架，能快速验证。
     */
    public static final boolean DEFAULT_UNBOUND_CREATE_RECIPE_FIX = true;
    /**
     * 给 Unbound 补 EMC 种子值，默认「装了 Unbound 才开」。
     *
     * <p>默认值跟着模组走而不是写死 true：没装 Unbound 时那份种子表里的每一条
     * 都会在加载时被 ProjectEF 判成「注册表里没有这个物品」并刷一条 ERROR，
     * 一次进世界六百多条。缺省回落成「模组在不在」，玩家就不用手动关。
     */
    public static final boolean DEFAULT_UNBOUND_EMC = CompatFlags.UNBOUND_LOADED;
    /**
     * 给 Create 补 EMC 种子值，默认「装了 Create 才开」。
     *
     * <p>理由同 {@link #DEFAULT_UNBOUND_EMC}。
     */
    public static final boolean DEFAULT_CREATE_EMC = CompatFlags.CREATE_LOADED;
    /**
     * 是否给 TaCZ 的弹药按型号加 EMC，默认开。
     *
     * <p>与 {@link #DEFAULT_UNBOUND_EMC} / {@link #DEFAULT_CREATE_EMC} 分开：那两条管的是
     * Unbound / Create 的种子值，这条只管 TaCZ。有人想让子弹在转换桌里一文不值（枪战服常见），
     * 关掉这条即可，不必连 Create 的 EMC 一起关。
     *
     * <p>关掉后弹药的 EMC 映射完全不参与，子弹在转换桌里保持"无 EMC"。
     */
    public static final boolean DEFAULT_TACZ_AMMO_EMC = true;
    /**
     * 能力经验瓶是否有 EMC 值，默认开。
     *
     * <p>关掉后经验瓶在转换桌里就是「无 EMC」，既不能换也不能被换出来，
     * 适合不想让图腾变成货币的玩法。
     */
    public static final boolean DEFAULT_EXPERIENCE_BOTTLE_EMC = true;
    /**
     * 能力经验瓶每 1 点经验折算多少 EMC，默认 100。
     *
     * <p>一瓶 100 经验 = 10000 EMC，和一颗钻石同档；这样「图腾 → 经验瓶 → EMC」这条路
     * 不会变成刷钱机，也不至于让人宁可把图腾扔了。
     */
    public static final int DEFAULT_EXPERIENCE_BOTTLE_EMC_PER_XP = 100;
    /** 比例下限 1：再低就等于经验瓶没有价值，不如直接关掉整条功能。 */
    public static final int MIN_EXPERIENCE_BOTTLE_EMC_PER_XP = 1;
    /** 比例上限 200：再往上一个图腾换的经验瓶就能顶掉一堆钻石，等于绕过整个 EMC 经济。 */
    public static final int MAX_EXPERIENCE_BOTTLE_EMC_PER_XP = 200;
    /**
     * 是否接管 TaCZ 弹药的堆叠上限，默认开。
     *
     * <p>TaCZ 自己把 {@code MAX_STACK_SIZE} 夹在 [1, 99]（{@code AmmoItemDataAccessor}），
     * 所以 6 发的 RPG 火箭和 100 发的步枪弹在背包里都只能按枪包写的值堆。
     * 打开这条后统一覆写成 {@link #DEFAULT_TACZ_AMMO_STACK_SIZE}，可按需调。
     */
    public static final boolean DEFAULT_TACZ_AMMO_STACK_OVERRIDE = true;
    /** 弹药堆叠上限默认值。 */
    public static final int DEFAULT_TACZ_AMMO_STACK_SIZE = 99;
    /** 弹药堆叠上限下限：1 就是"一颗一摞"，不允许 0 或负数。 */
    public static final int MIN_TACZ_AMMO_STACK_SIZE = 1;
    /**
     * 弹药堆叠上限上限 99。
     *
     * <p>不是随便定的：26.x 的 {@code max_stack_size} 组件本身是
     * {@code ExtraCodecs.intRange(1, 99)}，超过 99 会在序列化/网络同步时被 codec 拒绝，
     * 表现为物品异常甚至断线。Stackable 之类的模组能放宽是因为它 mixin 掉了那个 codec，
     * 我们不能假设玩家一定装了它。
     */
    public static final int MAX_TACZ_AMMO_STACK_SIZE = 99;
    /**
     * 相同能力图腾的堆叠上限，默认 64。
     *
     * <p>只有能力存储完全相同的图腾才会真的合到一格，不同能力的图腾组件不同，
     * 原版判「不是同一种物品」，天然分开放。
     *
     * <p>设 1 就是回退到 EA 原本的「一张一格」。
     */
    public static final int DEFAULT_ABILITY_TOTEM_STACK_SIZE = 64;
    /** 图腾堆叠上限下限 1：等于关掉这条功能。 */
    public static final int MIN_ABILITY_TOTEM_STACK_SIZE = 1;
    /**
     * 图腾堆叠上限上限 99。
     *
     * <p>和弹药同理：{@code max_stack_size} 组件是 {@code ExtraCodecs.intRange(1, 99)}，
     * 超过 99 在序列化或网络同步时会被 codec 拒绝。
     */
    public static final int MAX_ABILITY_TOTEM_STACK_SIZE = 99;
    /**
     * Create 同步数据 NPE 防护，默认开。
     *
     * <p>默认开：不修就是「创造模式翻物品栏时随机崩」，属于崩溃级故障。
     */
    public static final boolean DEFAULT_CREATE_ENTRY_NULL_GUARD = true;
    /**
     * 摘除 Sodium 的 NVIDIA「线程优化屏蔽」workaround，默认开。
     *
     * <p>那个 workaround 对应的崩溃 bug 只存在于 526.47 ≤ 驱动 &lt; 536.23，早已修复；
     * 但 Sodium 见 NVIDIA 卡就无条件启用，靠 GL_DEBUG_OUTPUT_SYNCHRONOUS 强制驱动
     * 单线程提交 GL 命令，是渲染线程 CPU 吃紧时的帧率代价。关掉即回退 Sodium 原行为。
     */
    public static final boolean DEFAULT_SODIUM_NVIDIA_WORKAROUND_REMOVAL = true;
    /**
     * 剔除 Punchy 黑名单里指向未安装模组的条目，默认开。
     *
     * <p>这些条目匹配不到任何物品，但 Punchy 每帧仍要逐条线性扫描整个列表，
     * 双持还要扫两遍。去掉只是省 CPU，不改变判定结果。
     */
    public static final boolean DEFAULT_PUNCHY_BLACKLIST_PRUNE = true;
    /**
     * 把 Punchy 的手臂姿态喂给 GGTU 的手部插帧，默认开。
     *
     * <p>GGTU 抓的是原版 {@code submitArmWithItem} 里的手臂姿态，而 Punchy 在那里取消了原版手臂、
     * 改在 {@code submitHandsWithItems} 里自绘，于是 GGTU 一帧都抓不到，插帧生成的那些帧里手部停在
     * 真实帧的位置上，看起来就是手在卡。开了之后由这里把 Punchy 当帧画出来的矩阵转给 GGTU。
     */
    public static final boolean DEFAULT_PUNCHY_GGTU_HAND_SMOOTH = true;

    /**
     * 近战辅助瞄准默认关。
     *
     * <p>它改的是近战手感，玩原版剑法的人不一定会喜欢；默认关，想用的人自己去开。
     */
    public static final boolean DEFAULT_MELEE_ASSIST = false;
    public static final int DEFAULT_MELEE_ASSIST_ANGLE = 60;
    public static final int MIN_MELEE_ASSIST_ANGLE = 30;
    public static final int MAX_MELEE_ASSIST_ANGLE = 120;
    public static final int DEFAULT_MELEE_ASSIST_RANGE = 3;
    public static final int MIN_MELEE_ASSIST_RANGE = 2;
    public static final int MAX_MELEE_ASSIST_RANGE = 6;
    /** 「对所有生物生效」默认关：准星没对准也不误伤宠物、村民是近战辅助瞄准的基本承诺，想打谁就对准谁。 */
    public static final boolean DEFAULT_MELEE_ASSIST_ALL_MOBS = false;

    /**
     * 「按 Punchy Moves 动画选拼击形状」默认开。
     *
     * <p>它只是近战辅助瞄准的一个子选项：没装 Punchy Moves 时配置界面会把它置灰，运行时也不会去碰反射；
     * 装了之后读不到动画就退回默认横扫带，不会比关着更差，所以没有理由让人多手动开一次。
     */
    public static final boolean DEFAULT_MELEE_ASSIST_FOLLOW_PUNCHY = true;

    /**
     * Unbound 发光特效管线在光影下的修复，默认开。
     *
     * <p>默认开：不修就是「开光影后飞船力场/射线/BOSS 光束炸成彩虹条纹」，属于看得见的画面故障。
     */

    /** 聊天记录上限的默认值：与原 More Chat History 的 16384 一致。 */
    public static final int DEFAULT_CHAT_HISTORY_LENGTH = 16384;
    /** 下限就是原版自己的 100，再小等于把记录砍到比原版还短，没有意义。 */
    public static final int MIN_CHAT_HISTORY_LENGTH = 100;
    public static final int MAX_CHAT_HISTORY_LENGTH = 16384;

    private static boolean enabled = DEFAULT_ENABLED;
    private static boolean debugLog = DEFAULT_DEBUG_LOG;
    private static boolean polymerRecipeFix = DEFAULT_POLYMER_RECIPE_FIX;
    private static boolean taczConcurrencyFix = DEFAULT_TACZ_CONCURRENCY_FIX;
    private static boolean jadeAbilityDisplay = DEFAULT_JADE_ABILITY_DISPLAY;
    private static boolean mobLabel = DEFAULT_MOB_LABEL;
    /** 头顶标签的可见距离（格）。超出就不画，也不进缓存。 */
    private static int mobLabelDistance = DEFAULT_MOB_LABEL_DISTANCE;
    private static boolean irisDimensionShaders = DEFAULT_IRIS_DIMENSION_SHADERS;
    private static boolean eliteAbilityDrop = DEFAULT_ELITE_ABILITY_DROP;
    private static String eliteAbilityMinRarity = "RARE";

    /** 副手火把保留数哨兵：-1 = 整摞都不许从副手放置（永远留火把）；0 = 不拦。 */
    public static final int TORCH_KEEP_ALWAYS = -1;
    /** 副手火把保留数的默认值：-1（整摞都不许从副手放置）。功能默认关闭，打开时按这个最保守的值来。 */
    public static final int DEFAULT_TORCH_KEEP = TORCH_KEEP_ALWAYS;
    /** 保留数上限。再高就等于「副手永远不放火把」，不如直接关掉功能。 */
    public static final int MAX_TORCH_KEEP = 16;
    /** 保留数下限：只允许 -1（永远保留）这一种负值。 */
    public static final int MIN_TORCH_KEEP = TORCH_KEEP_ALWAYS;

    private static boolean offhandTorchGuard = DEFAULT_OFFHAND_TORCH_GUARD;
    private static int offhandTorchKeepCount = DEFAULT_TORCH_KEEP;

    // ---- 自由相机（移植自 tweakeroo 的 tweakFreeCamera 及其关联设置）----
    private static boolean freeCamera = DEFAULT_FREE_CAMERA;
    /** 自由相机开着时，本体还能不能操作（挖方块、右键、攻击）。默认不能。 */
    private static boolean freeCameraPlayerInputs = DEFAULT_FREE_CAMERA_PLAYER_INPUTS;
    /**
     * 自由相机开着时第一人称手默认不画：相机已经飞出去了，画面里还挂着一双站在原地的胳膊
     * 没有意义。快捷栏和状态栏仍要留着，那是玩家判断自身状态的信息。
     */
    private static boolean freeCameraShowHands = DEFAULT_FREE_CAMERA_SHOW_HANDS;
    private static boolean freeCameraShowHotbar = DEFAULT_FREE_CAMERA_SHOW_HOTBAR;
    private static boolean freeCameraShowStatusBars = DEFAULT_FREE_CAMERA_SHOW_STATUS_BARS;

    /** 浮空放置方块（Angel Block）的落点距离默认值，对应 tweakeroo 的 angelBlockPlacementDistance。 */
    public static final int DEFAULT_ANGEL_BLOCK_DISTANCE = 3;
    public static final int MIN_ANGEL_BLOCK_DISTANCE = 1;
    public static final int MAX_ANGEL_BLOCK_DISTANCE = 5;

    /** 背包界面缩放的默认值与取值范围，对应 tweakeroo 的 customInventoryGuiScale。 */
    public static final int DEFAULT_INVENTORY_SCALE = 2;
    public static final int MIN_INVENTORY_SCALE = 1;
    public static final int MAX_INVENTORY_SCALE = 10;

    // ---- 其它 tweak 移植 ----
    private static boolean permanentSprint = DEFAULT_PERMANENT_SPRINT;
    private static boolean angelBlock = DEFAULT_ANGEL_BLOCK;
    private static int angelBlockPlacementDistance = DEFAULT_ANGEL_BLOCK_DISTANCE;
    private static boolean autoSwitchElytra = DEFAULT_AUTO_SWITCH_ELYTRA;
    private static boolean customInventoryGuiScale = DEFAULT_CUSTOM_INVENTORY_GUI_SCALE;
    private static int customInventoryScale = DEFAULT_INVENTORY_SCALE;
    private static boolean spectatorTeleport = DEFAULT_SPECTATOR_TELEPORT;
    private static boolean recipeBookScroll = DEFAULT_RECIPE_BOOK_SCROLL;

    // ---- 聊天记录长度（移植自 More Chat History）----
    private static boolean chatHistory = DEFAULT_CHAT_HISTORY;
    private static int chatHistoryLength = DEFAULT_CHAT_HISTORY_LENGTH;

    // ---- 右上角通知 ----
    private static boolean hideProgressToasts = DEFAULT_HIDE_PROGRESS_TOASTS;
    private static boolean hideSystemToasts = DEFAULT_HIDE_SYSTEM_TOASTS;

    // ---- 隐藏 ProjectEF 盔甲 ----
    private static boolean hideProjectEArmor = DEFAULT_HIDE_PROJECTE_ARMOR;

    // ---- 配方兼容 / EMC 兼容 ----
    private static boolean unboundCreateRecipeFix = DEFAULT_UNBOUND_CREATE_RECIPE_FIX;
    private static boolean unboundEmc = DEFAULT_UNBOUND_EMC;
    private static boolean createEmc = DEFAULT_CREATE_EMC;
    private static boolean taczAmmoEmc = DEFAULT_TACZ_AMMO_EMC;
    private static boolean taczAmmoStackOverride = DEFAULT_TACZ_AMMO_STACK_OVERRIDE;
    private static int taczAmmoStackSize = DEFAULT_TACZ_AMMO_STACK_SIZE;
    private static int abilityTotemStackSize = DEFAULT_ABILITY_TOTEM_STACK_SIZE;
    private static boolean experienceBottleEmc = DEFAULT_EXPERIENCE_BOTTLE_EMC;
    private static int experienceBottleEmcPerXp = DEFAULT_EXPERIENCE_BOTTLE_EMC_PER_XP;
    private static boolean createEntryNullGuard = DEFAULT_CREATE_ENTRY_NULL_GUARD;
    private static boolean sodiumNvidiaWorkaroundRemoval = DEFAULT_SODIUM_NVIDIA_WORKAROUND_REMOVAL;
    private static boolean punchyBlacklistPrune = DEFAULT_PUNCHY_BLACKLIST_PRUNE;
    private static boolean punchyGgtuHandSmooth = DEFAULT_PUNCHY_GGTU_HAND_SMOOTH;

    // ---- 飞行能力 2 级（SpaceJoy 对 EA 的扩展）----
    private static boolean flightLevelTwo = DEFAULT_FLIGHT_LEVEL_TWO;

    // ---- 近战辅助瞄准（移植自 BetterCombat 的命中几何）----
    private static boolean meleeAssist = DEFAULT_MELEE_ASSIST;
    private static int meleeAssistAngle = DEFAULT_MELEE_ASSIST_ANGLE;
    private static int meleeAssistRange = DEFAULT_MELEE_ASSIST_RANGE;
    private static boolean meleeAssistThruWalls = false;
    private static boolean meleeAssistFollowPunchy = DEFAULT_MELEE_ASSIST_FOLLOW_PUNCHY;
    private static boolean meleeAssistAllMobs = DEFAULT_MELEE_ASSIST_ALL_MOBS;


    private SpaceJoyConfig() {
    }

    public static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = path();
        if (!Files.isRegularFile(path)) {
            // 第一次运行就把默认值落盘，玩家能直接看到有哪些开关，不用先进游戏开界面。
            save();
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            enabled = readBool(root, "enabled", enabled);
            debugLog = readBool(root, "debugLog", debugLog);
            polymerRecipeFix = readBool(root, "polymerRecipeFix", polymerRecipeFix);
            taczConcurrencyFix = readBool(root, "taczConcurrencyFix", taczConcurrencyFix);
            jadeAbilityDisplay = readBool(root, "jadeAbilityDisplay", jadeAbilityDisplay);
            mobLabel = readBool(root, "mobLabel", mobLabel);
            mobLabelDistance = clampMobLabelDistance(readInt(root, "mobLabelDistance", mobLabelDistance));
            irisDimensionShaders = readBool(root, "irisDimensionShaders", irisDimensionShaders);
            eliteAbilityDrop = readBool(root, "eliteAbilityDrop", eliteAbilityDrop);
            eliteAbilityMinRarity = readString(root, "eliteAbilityMinRarity", eliteAbilityMinRarity);
            offhandTorchGuard = readBool(root, "offhandTorchGuard", offhandTorchGuard);
            offhandTorchKeepCount = clampKeep(readInt(root, "offhandTorchKeepCount", offhandTorchKeepCount));
            freeCamera = readBool(root, "freeCamera", freeCamera);
            freeCameraPlayerInputs = readBool(root, "freeCameraPlayerInputs", freeCameraPlayerInputs);
            freeCameraShowHands = readBool(root, "freeCameraShowHands", freeCameraShowHands);
            freeCameraShowHotbar = readBool(root, "freeCameraShowHotbar", freeCameraShowHotbar);
            freeCameraShowStatusBars = readBool(root, "freeCameraShowStatusBars", freeCameraShowStatusBars);
            permanentSprint = readBool(root, "permanentSprint", permanentSprint);
            angelBlock = readBool(root, "angelBlock", angelBlock);
            angelBlockPlacementDistance = clampDistance(readInt(root, "angelBlockPlacementDistance", angelBlockPlacementDistance));
            autoSwitchElytra = readBool(root, "autoSwitchElytra", autoSwitchElytra);
            customInventoryGuiScale = readBool(root, "customInventoryGuiScale", customInventoryGuiScale);
            customInventoryScale = clampScale(readInt(root, "customInventoryScale", customInventoryScale));
            spectatorTeleport = readBool(root, "spectatorTeleport", spectatorTeleport);
            recipeBookScroll = readBool(root, "recipeBookScroll", recipeBookScroll);
            chatHistory = readBool(root, "chatHistory", chatHistory);
            chatHistoryLength = clampChatHistory(readInt(root, "chatHistoryLength", chatHistoryLength));
            hideProgressToasts = readBool(root, "hideProgressToasts", hideProgressToasts);
            hideSystemToasts = readBool(root, "hideSystemToasts", hideSystemToasts);
            hideProjectEArmor = readBool(root, "hideProjectEArmor", hideProjectEArmor);
            unboundCreateRecipeFix = readBool(root, "unboundCreateRecipeFix", unboundCreateRecipeFix);
            unboundEmc = readBool(root, "unboundEmc", unboundEmc);
            createEmc = readBool(root, "createEmc", createEmc);
            taczAmmoEmc = readBool(root, "taczAmmoEmc", taczAmmoEmc);
            taczAmmoStackOverride = readBool(root, "taczAmmoStackOverride", taczAmmoStackOverride);
            taczAmmoStackSize = clampAmmoStackSize(readInt(root, "taczAmmoStackSize", taczAmmoStackSize));
            abilityTotemStackSize = clampAbilityTotemStackSize(readInt(root, "abilityTotemStackSize", abilityTotemStackSize));
            experienceBottleEmc = readBool(root, "experienceBottleEmc", experienceBottleEmc);
            experienceBottleEmcPerXp = clampExperienceBottleEmcPerXp(readInt(root, "experienceBottleEmcPerXp", experienceBottleEmcPerXp));
            createEntryNullGuard = readBool(root, "createEntryNullGuard", createEntryNullGuard);
            sodiumNvidiaWorkaroundRemoval = readBool(root, "sodiumNvidiaWorkaroundRemoval", sodiumNvidiaWorkaroundRemoval);
            punchyBlacklistPrune = readBool(root, "punchyBlacklistPrune", punchyBlacklistPrune);
            punchyGgtuHandSmooth = readBool(root, "punchyGgtuHandSmooth", punchyGgtuHandSmooth);
            flightLevelTwo = readBool(root, "flightLevelTwo", flightLevelTwo);
            meleeAssist = readBool(root, "meleeAssist", meleeAssist);
            meleeAssistAngle = clampMeleeAngle(readInt(root, "meleeAssistAngle", meleeAssistAngle));
            meleeAssistRange = clampMeleeRange(readInt(root, "meleeAssistRange", meleeAssistRange));
            meleeAssistThruWalls = readBool(root, "meleeAssistThruWalls", meleeAssistThruWalls);
            meleeAssistFollowPunchy = readBool(root, "meleeAssistFollowPunchy", meleeAssistFollowPunchy);
            meleeAssistAllMobs = readBool(root, "meleeAssistAllMobs", meleeAssistAllMobs);

        } catch (Exception e) {
            // 配置文件坏了就退回默认值，不要让模组起不来。
            SpaceJoyMod.LOGGER.warn("spacejoy-mod config unreadable, using defaults", e);
        }
    }

    public static void save() {
        ensureLoaded();
        JsonObject root = new JsonObject();
        root.addProperty("enabled", enabled);
        root.addProperty("debugLog", debugLog);
        root.addProperty("polymerRecipeFix", polymerRecipeFix);
        root.addProperty("taczConcurrencyFix", taczConcurrencyFix);
        root.addProperty("jadeAbilityDisplay", jadeAbilityDisplay);
        root.addProperty("mobLabel", mobLabel);
        root.addProperty("mobLabelDistance", mobLabelDistance);
        root.addProperty("irisDimensionShaders", irisDimensionShaders);
        root.addProperty("eliteAbilityDrop", eliteAbilityDrop);
        root.addProperty("eliteAbilityMinRarity", eliteAbilityMinRarity);
        root.addProperty("offhandTorchGuard", offhandTorchGuard);
        root.addProperty("offhandTorchKeepCount", offhandTorchKeepCount);
        root.addProperty("freeCamera", freeCamera);
        root.addProperty("freeCameraPlayerInputs", freeCameraPlayerInputs);
        root.addProperty("freeCameraShowHands", freeCameraShowHands);
        root.addProperty("freeCameraShowHotbar", freeCameraShowHotbar);
        root.addProperty("freeCameraShowStatusBars", freeCameraShowStatusBars);
        root.addProperty("permanentSprint", permanentSprint);
        root.addProperty("angelBlock", angelBlock);
        root.addProperty("angelBlockPlacementDistance", angelBlockPlacementDistance);
        root.addProperty("autoSwitchElytra", autoSwitchElytra);
        root.addProperty("customInventoryGuiScale", customInventoryGuiScale);
        root.addProperty("customInventoryScale", customInventoryScale);
        root.addProperty("spectatorTeleport", spectatorTeleport);
        root.addProperty("recipeBookScroll", recipeBookScroll);
        root.addProperty("chatHistory", chatHistory);
        root.addProperty("chatHistoryLength", chatHistoryLength);
        root.addProperty("hideProgressToasts", hideProgressToasts);
        root.addProperty("hideSystemToasts", hideSystemToasts);
        root.addProperty("hideProjectEArmor", hideProjectEArmor);
        root.addProperty("unboundCreateRecipeFix", unboundCreateRecipeFix);
        root.addProperty("unboundEmc", unboundEmc);
        root.addProperty("createEmc", createEmc);
        root.addProperty("taczAmmoEmc", taczAmmoEmc);
        root.addProperty("taczAmmoStackOverride", taczAmmoStackOverride);
        root.addProperty("taczAmmoStackSize", taczAmmoStackSize);
        root.addProperty("abilityTotemStackSize", abilityTotemStackSize);
        root.addProperty("experienceBottleEmc", experienceBottleEmc);
        root.addProperty("experienceBottleEmcPerXp", experienceBottleEmcPerXp);
        root.addProperty("createEntryNullGuard", createEntryNullGuard);
        root.addProperty("sodiumNvidiaWorkaroundRemoval", sodiumNvidiaWorkaroundRemoval);
        root.addProperty("punchyBlacklistPrune", punchyBlacklistPrune);
        root.addProperty("punchyGgtuHandSmooth", punchyGgtuHandSmooth);
        root.addProperty("flightLevelTwo", flightLevelTwo);
        root.addProperty("meleeAssist", meleeAssist);
        root.addProperty("meleeAssistAngle", meleeAssistAngle);
        root.addProperty("meleeAssistRange", meleeAssistRange);
        root.addProperty("meleeAssistThruWalls", meleeAssistThruWalls);
        root.addProperty("meleeAssistFollowPunchy", meleeAssistFollowPunchy);
        root.addProperty("meleeAssistAllMobs", meleeAssistAllMobs);

        try {
            Files.createDirectories(path().getParent());
            Files.writeString(path(), GSON.toJson(root));
        } catch (Exception e) {
            SpaceJoyMod.LOGGER.warn("failed to save spacejoy-mod config", e);
        }
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    private static boolean readBool(JsonObject root, String key, boolean fallback) {
        return root.has(key) && root.get(key).isJsonPrimitive() ? root.get(key).getAsBoolean() : fallback;
    }

    private static String readString(JsonObject root, String key, String fallback) {
        return root.has(key) && root.get(key).isJsonPrimitive() ? root.get(key).getAsString() : fallback;
    }

    private static int readInt(JsonObject root, String key, int fallback) {
        if (!root.has(key) || !root.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return root.get(key).getAsInt();
        } catch (RuntimeException e) {
            // 手改成 "abc" 之类的就退回默认值，不让整个配置读失败。
            return fallback;
        }
    }

    /**
     * 保留数夹到合法区间。
     *
     * <p>-1 是「永远保留」的哨兵值，原样放过；其它负数一律当成 -1；
     * 正数夹到 0（等于不保留）到 {@link #MAX_TORCH_KEEP} 之间。
     */
    private static int clampKeep(int value) {
        if (value < 0) {
            return TORCH_KEEP_ALWAYS;
        }
        return Math.min(MAX_TORCH_KEEP, value);
    }

    /** 浮空放置距离夹到 1~5 格，和 tweakeroo 的取值范围一致。 */
    private static int clampDistance(int value) {
        return Math.max(MIN_ANGEL_BLOCK_DISTANCE, Math.min(MAX_ANGEL_BLOCK_DISTANCE, value));
    }

    private static int clampMeleeAngle(int value) {
        return Math.max(MIN_MELEE_ASSIST_ANGLE, Math.min(MAX_MELEE_ASSIST_ANGLE, value));
    }

    private static int clampMeleeRange(int value) {
        return Math.max(MIN_MELEE_ASSIST_RANGE, Math.min(MAX_MELEE_ASSIST_RANGE, value));
    }

    /** 背包缩放夹到 1~10。 */
    private static int clampScale(int value) {
        return Math.max(MIN_INVENTORY_SCALE, Math.min(MAX_INVENTORY_SCALE, value));
    }

    /** 标签距离夹到 4~64 格，手改成 0 或 500 也不会把标签彻底关掉或撑到没有意义。 */
    private static int clampMobLabelDistance(int value) {
        return Math.max(MIN_MOB_LABEL_DISTANCE, Math.min(MAX_MOB_LABEL_DISTANCE, value));
    }

    /** 聊天记录上限夹到 100~16384，手改成 0 或负数也不会把记录清空。 */
    private static int clampChatHistory(int value) {
        return Math.max(MIN_CHAT_HISTORY_LENGTH, Math.min(MAX_CHAT_HISTORY_LENGTH, value));
    }

    /** 弹药堆叠夹到 1~99：上限是原版 {@code max_stack_size} codec 的硬上限，超了会序列化失败。 */
    private static int clampAmmoStackSize(int value) {
        return Math.max(MIN_TACZ_AMMO_STACK_SIZE, Math.min(MAX_TACZ_AMMO_STACK_SIZE, value));
    }

    /** 图腾堆叠上限夹到 1~99：同时受原版 codec 硬上限约束。 */
    private static int clampAbilityTotemStackSize(int value) {
        return Math.max(MIN_ABILITY_TOTEM_STACK_SIZE, Math.min(MAX_ABILITY_TOTEM_STACK_SIZE, value));
    }

    private static int clampExperienceBottleEmcPerXp(int value) {
        return Math.max(MIN_EXPERIENCE_BOTTLE_EMC_PER_XP, Math.min(MAX_EXPERIENCE_BOTTLE_EMC_PER_XP, value));
    }

    private static void ensureLoaded() {
        load();
    }

    /** 总开关：关掉后所有修复和功能都不介入。 */
    public static boolean isEnabled() {
        ensureLoaded();
        return enabled;
    }

    public static void setEnabled(boolean value) {
        ensureLoaded();
        enabled = value;
    }

    /** 日志开关：关掉后模组自己不再打 INFO 日志。 */
    public static boolean isDebugLog() {
        ensureLoaded();
        return debugLog;
    }

    public static void setDebugLog(boolean value) {
        ensureLoaded();
        debugLog = value;
    }

    /** 修复：polymer ingredient 编解码在无包上下文时退回原版编码。 */
    public static boolean isPolymerRecipeFix() {
        ensureLoaded();
        return polymerRecipeFix;
    }

    public static void setPolymerRecipeFix(boolean value) {
        ensureLoaded();
        polymerRecipeFix = value;
    }

    /**
     * 修复：TaCZ 的 {@code DataHolder.dataMap} 由裸 {@code HashMap} 换成 {@code ConcurrentHashMap}，
     * 避免服务端 tick 线程与实体 NBT 读写线程撞车时抛 {@code ConcurrentModificationException} 崩游戏。
     *
     * <p>只跟 {@code isEnabled()} 取与 —— 不硬绑 TaCZ 是否安装：混入本身由
     * {@code SpaceJoyMixinPlugin} 按 {@code isModLoaded("tacz")} 把关，没装时这段代码根本不进 JVM。
     */
    public static boolean isTaczConcurrencyFix() {
        ensureLoaded();
        return taczConcurrencyFix;
    }

    public static void setTaczConcurrencyFix(boolean value) {
        ensureLoaded();
        taczConcurrencyFix = value;
    }

    /** 功能：Jade 里显示生物可掉落的能力。 */
    public static boolean isJadeAbilityDisplay() {
        ensureLoaded();
        return jadeAbilityDisplay;
    }

    public static void setJadeAbilityDisplay(boolean value) {
        ensureLoaded();
        jadeAbilityDisplay = value;
    }

    /** 功能：给带能力掉落的生物加头顶标签（走原版命名牌通道，不用发光描边）。 */
    public static boolean isMobLabel() {
        ensureLoaded();
        return mobLabel;
    }

    public static void setMobLabel(boolean value) {
        ensureLoaded();
        mobLabel = value;
    }

    /** 头顶标签的可见距离（格），默认 10 —— 和原版名字下方那一行一致。 */
    public static int getMobLabelDistance() {
        ensureLoaded();
        return mobLabelDistance;
    }

    public static void setMobLabelDistance(int value) {
        ensureLoaded();
        mobLabelDistance = clampMobLabelDistance(value);
    }

    /** 功能：Iris 按维度切换光影包。 */
    public static boolean isIrisDimensionShaders() {
        ensureLoaded();
        return irisDimensionShaders;
    }

    public static void setIrisDimensionShaders(boolean value) {
        ensureLoaded();
        irisDimensionShaders = value;
    }

    /** 功能：BuffMobs 精英生物必掉一个高稀有度能力图腾。 */
    public static boolean isEliteAbilityDrop() {
        ensureLoaded();
        return eliteAbilityDrop;
    }

    public static void setEliteAbilityDrop(boolean value) {
        ensureLoaded();
        eliteAbilityDrop = value;
    }

    /** 副手火把保护：副手火把数量降到保留数就不再从副手放置。 */
    public static boolean isOffhandTorchGuard() {
        ensureLoaded();
        return offhandTorchGuard;
    }

    public static void setOffhandTorchGuard(boolean value) {
        ensureLoaded();
        offhandTorchGuard = value;
    }

    /** 副手至少要留下的火把数；0 表示不保留（等于关掉这条限制）。 */
    public static int getOffhandTorchKeepCount() {
        ensureLoaded();
        return offhandTorchKeepCount;
    }

    public static void setOffhandTorchKeepCount(int value) {
        ensureLoaded();
        offhandTorchKeepCount = clampKeep(value);
    }

    /** 精英掉落的最低稀有度，存名字（COMMON / UNCOMMON / RARE / EPIC），读的时候再解析。 */
    public static String getEliteAbilityMinRarityName() {
        ensureLoaded();
        return eliteAbilityMinRarity;
    }

    public static void setEliteAbilityMinRarityName(String value) {
        ensureLoaded();
        eliteAbilityMinRarity = value == null ? "RARE" : value;
    }

    /**
     * 精英掉落的最低稀有度。
     *
     * <p>配置文件是手改得动的，所以这里容错：认不出来的名字退回 RARE，不抛异常。
     */
    public static net.minecraft.world.item.Rarity getEliteAbilityMinRarity() {
        ensureLoaded();
        for (net.minecraft.world.item.Rarity rarity : net.minecraft.world.item.Rarity.values()) {
            if (rarity.name().equalsIgnoreCase(eliteAbilityMinRarity)) {
                return rarity;
            }
        }
        return net.minecraft.world.item.Rarity.RARE;
    }

    // ---- 自由相机 ----

    public static boolean isFreeCamera() {
        ensureLoaded();
        return enabled && freeCamera;
    }

    public static void setFreeCamera(boolean value) {
        ensureLoaded();
        freeCamera = value;
    }

    public static boolean isFreeCameraPlayerInputs() {
        ensureLoaded();
        return freeCameraPlayerInputs;
    }

    public static void setFreeCameraPlayerInputs(boolean value) {
        ensureLoaded();
        freeCameraPlayerInputs = value;
    }

    public static boolean isFreeCameraShowHands() {
        ensureLoaded();
        return freeCameraShowHands;
    }

    public static void setFreeCameraShowHands(boolean value) {
        ensureLoaded();
        freeCameraShowHands = value;
    }

    public static boolean isFreeCameraShowHotbar() {
        ensureLoaded();
        return freeCameraShowHotbar;
    }

    public static void setFreeCameraShowHotbar(boolean value) {
        ensureLoaded();
        freeCameraShowHotbar = value;
    }

    public static boolean isFreeCameraShowStatusBars() {
        ensureLoaded();
        return freeCameraShowStatusBars;
    }

    public static void setFreeCameraShowStatusBars(boolean value) {
        ensureLoaded();
        freeCameraShowStatusBars = value;
    }

    // ---- 其它 tweak ----

    public static boolean isPermanentSprint() {
        ensureLoaded();
        return enabled && permanentSprint;
    }

    public static void setPermanentSprint(boolean value) {
        ensureLoaded();
        permanentSprint = value;
    }

    public static boolean isAngelBlock() {
        ensureLoaded();
        return enabled && angelBlock;
    }

    public static void setAngelBlock(boolean value) {
        ensureLoaded();
        angelBlock = value;
    }

    public static int getAngelBlockPlacementDistance() {
        ensureLoaded();
        return angelBlockPlacementDistance;
    }

    public static void setAngelBlockPlacementDistance(int value) {
        ensureLoaded();
        angelBlockPlacementDistance = clampDistance(value);
    }

    public static boolean isAutoSwitchElytra() {
        ensureLoaded();
        return enabled && autoSwitchElytra;
    }

    public static void setAutoSwitchElytra(boolean value) {
        ensureLoaded();
        autoSwitchElytra = value;
    }

    public static boolean isCustomInventoryGuiScale() {
        ensureLoaded();
        return enabled && customInventoryGuiScale;
    }

    public static void setCustomInventoryGuiScale(boolean value) {
        ensureLoaded();
        customInventoryGuiScale = value;
    }

    public static int getCustomInventoryScale() {
        ensureLoaded();
        return customInventoryScale;
    }

    public static void setCustomInventoryScale(int value) {
        ensureLoaded();
        customInventoryScale = clampScale(value);
    }

    public static boolean isSpectatorTeleport() {
        ensureLoaded();
        return enabled && spectatorTeleport;
    }

    public static void setSpectatorTeleport(boolean value) {
        ensureLoaded();
        spectatorTeleport = value;
    }

    /** 功能：在配方书区域滚轮翻页。 */
    public static boolean isRecipeBookScroll() {
        ensureLoaded();
        return enabled && recipeBookScroll;
    }

    public static void setRecipeBookScroll(boolean value) {
        ensureLoaded();
        recipeBookScroll = value;
    }

    /** 功能：把聊天记录（聊天框里的历史消息 + 输入框的上键历史）上限从 100 条放宽。 */
    public static boolean isChatHistory() {
        ensureLoaded();
        return enabled && chatHistory;
    }

    public static void setChatHistory(boolean value) {
        ensureLoaded();
        chatHistory = value;
    }

    /** 功能：屏蔽右上角的进度达成与解锁新配方通知。 */
    public static boolean isHideProgressToasts() {
        ensureLoaded();
        return enabled && hideProgressToasts;
    }

    public static void setHideProgressToasts(boolean value) {
        ensureLoaded();
        hideProgressToasts = value;
    }

    /** 功能：屏蔽右上角的系统提示与新手引导通知。 */
    public static boolean isHideSystemToasts() {
        ensureLoaded();
        return enabled && hideSystemToasts;
    }

    public static void setHideSystemToasts(boolean value) {
        ensureLoaded();
        hideSystemToasts = value;
    }

    /** 聊天记录上限。混入只在 {@link #isChatHistory()} 为真时才用它。 */
    public static int getChatHistoryLength() {
        ensureLoaded();
        return clampChatHistory(chatHistoryLength);
    }

    public static void setChatHistoryLength(int value) {
        ensureLoaded();
        chatHistoryLength = clampChatHistory(value);
    }

    /**
     * 功能：不渲染 ProjectEF 的盔甲。
     *
     * <p>纯客户端，只影响自己看到的画面，不改装备槽里的东西，也不影响减伤计算。
     * 判定按物品命名空间是否为 {@code projecte}，其它模组的盔甲不受影响。
     */
    /**
     * Unbound 的 Create 兼容配方字段修复。
     *
     * <p>和别的功能不同，这个**故意不串 {@code enabled}**：{@code enabled} 是「全部功能总开关」，
     * 而这条修的是「存档进不去」，属于最基础的可用性。玩家关掉总开关想图个清静，
     * 结果存档打不开就本末倒置了。要关请单独关这一项。
     */
    public static boolean isUnboundCreateRecipeFix() {
        ensureLoaded();
        return unboundCreateRecipeFix;
    }

    public static void setUnboundCreateRecipeFix(boolean value) {
        ensureLoaded();
        unboundCreateRecipeFix = value;
    }

    /** 给 Unbound 补 EMC 种子值（需要 ProjectEF）。 */
    public static boolean isUnboundEmc() {
        ensureLoaded();
        return enabled && unboundEmc;
    }

    public static void setUnboundEmc(boolean value) {
        ensureLoaded();
        unboundEmc = value;
    }

    /** 给 Create 补 EMC 种子值（需要 ProjectEF）。 */
    public static boolean isCreateEmc() {
        ensureLoaded();
        return enabled && createEmc;
    }

    public static void setCreateEmc(boolean value) {
        ensureLoaded();
        createEmc = value;
    }

    /**
     * 是否给 TaCZ 弹药按型号加 EMC。
     *
     * <p>同时受总开关 {@code enabled} 约束：关掉总开关等于模组不介入。
     */
    public static boolean isTaczAmmoEmc() {
        ensureLoaded();
        return enabled && taczAmmoEmc;
    }

    public static void setTaczAmmoEmc(boolean value) {
        ensureLoaded();
        taczAmmoEmc = value;
    }

    /** 是否接管 TaCZ 弹药堆叠上限。同样受总开关约束。 */
    public static boolean isTaczAmmoStackOverride() {
        ensureLoaded();
        return enabled && taczAmmoStackOverride;
    }

    public static void setTaczAmmoStackOverride(boolean value) {
        ensureLoaded();
        taczAmmoStackOverride = value;
    }

    /** 弹药堆叠上限（已夹在 1~99）。关掉接管时这个值不会被用到。 */
    public static int getTaczAmmoStackSize() {
        ensureLoaded();
        return taczAmmoStackSize;
    }

    public static void setTaczAmmoStackSize(int value) {
        ensureLoaded();
        taczAmmoStackSize = clampAmmoStackSize(value);
    }

    /** 能力图腾的堆叠上限（已夹在 1~99）。设 1 等于关掉堆叠。 */
    public static int getAbilityTotemStackSize() {
        ensureLoaded();
        return abilityTotemStackSize;
    }

    public static void setAbilityTotemStackSize(int value) {
        ensureLoaded();
        abilityTotemStackSize = clampAbilityTotemStackSize(value);
    }

    /**
     * 能力经验瓶是否有 EMC。
     *
     * <p>串 {@code enabled} 总开关：总开关一关，整个 ProjectEF 补值都不该生效。
     * 关掉后经验瓶在转换桌里没有 EMC，既换不进去也换不出来。
     */
    public static boolean isExperienceBottleEmc() {
        ensureLoaded();
        return enabled && experienceBottleEmc;
    }

    public static void setExperienceBottleEmc(boolean value) {
        ensureLoaded();
        experienceBottleEmc = value;
    }

    /** 经验瓶的兑换比例：1 点经验值多少 EMC（已夹在 1~200）。 */
    public static int getExperienceBottleEmcPerXp() {
        ensureLoaded();
        return experienceBottleEmcPerXp;
    }

    public static void setExperienceBottleEmcPerXp(int value) {
        ensureLoaded();
        experienceBottleEmcPerXp = clampExperienceBottleEmcPerXp(value);
    }

    /**
     * Create 同步数据 NPE 防护。
     *
     * <p>和 Unbound 配方修复一样<b>不串 {@code enabled}</b>：这是崩溃级修复，
     * 玩家关总开关想图清静，不该换来随机崩游戏。
     */
    public static boolean isCreateEntryNullGuard() {
        ensureLoaded();
        return createEntryNullGuard;
    }

    public static void setCreateEntryNullGuard(boolean value) {
        ensureLoaded();
        createEntryNullGuard = value;
    }

    public static boolean isHideProjectEArmor() {
        ensureLoaded();
        return enabled && hideProjectEArmor;
    }

    public static void setHideProjectEArmor(boolean value) {
        ensureLoaded();
        hideProjectEArmor = value;
    }

    /** 摘除 Sodium 的 NVIDIA workaround。性能实验而非崩溃修复，串 {@code enabled}。 */
    public static boolean isSodiumNvidiaWorkaroundRemoval() {
        ensureLoaded();
        return enabled && sodiumNvidiaWorkaroundRemoval;
    }

    public static void setSodiumNvidiaWorkaroundRemoval(boolean value) {
        ensureLoaded();
        sodiumNvidiaWorkaroundRemoval = value;
    }

    /** 剔除 Punchy 黑名单里未安装模组的条目。性能优化而非崩溃修复，串 {@code enabled}。 */
    public static boolean isPunchyBlacklistPrune() {
        ensureLoaded();
        return enabled && punchyBlacklistPrune;
    }

    public static void setPunchyBlacklistPrune(boolean value) {
        ensureLoaded();
        punchyBlacklistPrune = value;
    }

    /** 把 Punchy 的手臂姿态转给 GGTU 做手部插帧。纯客户端渲染功能，串 {@code enabled}。 */
    public static boolean isPunchyGgtuHandSmooth() {
        ensureLoaded();
        return enabled && punchyGgtuHandSmooth;
    }

    public static void setPunchyGgtuHandSmooth(boolean value) {
        ensureLoaded();
        punchyGgtuHandSmooth = value;
    }

    /**
     * 飞行能力升到 2 级以及配套效果是否启用。串 {@code enabled}，默认开。
     *
     * <p>关掉之后 EA 的飞行退回原样（上限 1 级），抗击退、挖掘惩罚、长按升空、缓降滑翔都不再生效。
     * 已经在身上的 2 级不会掉级，但等级比较会失败，所以那几样立刻停用。
     */
    public static boolean isFlightLevelTwo() {
        ensureLoaded();
        return enabled && flightLevelTwo;
    }

    public static void setFlightLevelTwo(boolean value) {
        ensureLoaded();
        flightLevelTwo = value;
    }

    /** 近战辅助瞄准：准星没对准怪也能打到挥击范围内的目标。串 {@code enabled}，默认关。 */
    public static boolean isMeleeAssist() {
        ensureLoaded();
        return enabled && meleeAssist;
    }

    public static void setMeleeAssist(boolean value) {
        ensureLoaded();
        meleeAssist = value;
    }

    public static int getMeleeAssistAngle() {
        ensureLoaded();
        return meleeAssistAngle;
    }

    public static void setMeleeAssistAngle(int value) {
        ensureLoaded();
        meleeAssistAngle = clampMeleeAngle(value);
    }

    public static int getMeleeAssistRange() {
        ensureLoaded();
        return meleeAssistRange;
    }

    public static void setMeleeAssistRange(int value) {
        ensureLoaded();
        meleeAssistRange = clampMeleeRange(value);
    }

    public static boolean isMeleeAssistThruWalls() {
        ensureLoaded();
        return enabled && meleeAssist && meleeAssistThruWalls;
    }

    public static void setMeleeAssistThruWalls(boolean value) {
        ensureLoaded();
        meleeAssistThruWalls = value;
    }

    /** 按 Punchy Moves 的攻击动画名选拼击形状。串 {@code enabled} 和近战辅助瞄准，默认开。 */
    public static boolean isMeleeAssistFollowPunchy() {
        ensureLoaded();
        return enabled && meleeAssist && meleeAssistFollowPunchy;
    }

    public static void setMeleeAssistFollowPunchy(boolean value) {
        ensureLoaded();
        meleeAssistFollowPunchy = value;
    }

    /** 对所有可攻击生物生效（不只是怪物）。串 {@code enabled} 和近战辅助瞄准，默认关。 */
    public static boolean isMeleeAssistAllMobs() {
        ensureLoaded();
        return enabled && meleeAssist && meleeAssistAllMobs;
    }

    public static void setMeleeAssistAllMobs(boolean value) {
        ensureLoaded();
        meleeAssistAllMobs = value;
    }
}
