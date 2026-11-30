package net.spacejoy.mod.config;

import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import me.shedaniel.clothconfig2.impl.builders.SubCategoryBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Rarity;
import net.spacejoy.mod.CompatFlags;
import net.spacejoy.mod.feature.punchy.PunchyBlacklistPruneStats;
import net.spacejoy.mod.network.SpaceJoyClientNetwork;
import net.spacejoy.mod.config.SpaceJoyServerConfig;
import net.spacejoy.mod.irisdim.IrisDimClient;
import net.spacejoy.mod.irisdim.client.DimensionSwitchController;
import net.spacejoy.mod.irisdim.client.gui.ConfigScreen;
import net.spacejoy.mod.irisdim.config.ModSettings;
import net.spacejoy.mod.irisdim.config.ModConfig;

/**
 * ModMenu 里的配置界面，用 Cloth Config 的现成模板。
 *
 * <p>按用途分成六个标签页：通用 / 玩法 / 快捷键 / 兼容 / 服务端 / 维度光影。
 *
 * <p><b>缺依赖就置灰</b>：某个功能需要的前置没装时，对应的开关会被设成不可编辑而不是直接隐藏，
 * 这样玩家能看到「有这么个功能、为什么用不了」，而不是对着一个空页面猜。页面本身也保留，
 * 只是里面所有开关都置灰；理由写在每项说明的最后一行。
 */
@Environment(EnvType.CLIENT)
public final class SpaceJoyConfigScreen {
    private static final String K = "spacejoy_mod.config.";
    private static final int WARN_COLOR = 0xFFAA00;

    private SpaceJoyConfigScreen() {
    }

    /** 当前由本类打开的那个界面（用来在权限变化时原地重建）。 */
    private static Screen openScreen;
    /** 它的父界面：重建时复用，否则关掉会掉进一个空界面。 */
    private static Screen openParent;
    /** 有「权限变了」待处理：重建要等界面重新成为当前界面才做，见 tickRefresh()。 */
    private static boolean refreshPending;

    public static Screen create(Screen parent) {
        boolean ea = CompatFlags.EA_LOADED;
        boolean jade = CompatFlags.JADE_LOADED;
        boolean iris = CompatFlags.IRIS_LOADED;

        // 上一次的「权限变了」待办到这里作废：界面已经重建，旧的待办只会造成一次多余重建。
        // 新界面开头本来就主动要一份最新快照（下面这行），状态一定是最新的。
        refreshPending = false;

        // 服务端只在进服时推一次 OP 状态，被 /op、/deop 改过之后客户端不知道，
        // 所以每次打开界面都主动要一份最新快照（单人不用问，本地就是权威）。
        SpaceJoyClientNetwork.requestStatus();

        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable(K + "title"))
                // 记住这次建出来的界面实例，权限变化时好原地重建（见 refreshIfOpen）。
                .setAfterInitConsumer(screen -> {
                    openScreen = screen;
                    openParent = parent;
                })
                .setSavingRunnable(() -> {
                    SpaceJoyConfig.save();
                    net.spacejoy.mod.client.ClientMobLabel.clearCache();
                    saveIrisSettings();
                });
        ConfigEntryBuilder eb = builder.entryBuilder();

        // 六个标签页。快捷键单独占一页：它改的是原版 KeyMapping（和「选项 → 控制 → 按键绑定」
        // 是同一份数据），语义上不属于「模组设置」，混在通用页里既容易误触也不好找。
        //   - 通用：总开关、日志、界面与聊天这类纯显示偏好
        //   - 玩法：移动/建造/外观/装备/旁观这些真正改操作的开关
        //   - 快捷键：本模组按键的改绑与重置
        //   - 兼容：模组之间的修复与联动，都带「前置没装就置灰」的判定
        //   - 服务端：专用服务器上才生效的那份，非 OP 整页置灰
        //   - 维度光影：自带规则编辑器，且前置缺失时整页内容都会消失，单独留着
        ConfigCategory general = builder.getOrCreateCategory(Component.translatable(K + "tab.general"));
        buildGeneral(general, eb);

        ConfigCategory gameplay = builder.getOrCreateCategory(Component.translatable(K + "tab.gameplay"));
        // 折叠组置顶，平铺小节排后面：见 buildFreeCameraGroup 的说明。
        gameplay.addEntry(buildFreeCameraGroup(eb).build());
        buildCombat(gameplay, eb);
        buildTweaks(gameplay, eb);
        buildFeatures(gameplay, eb, ea, jade);

        buildKeys(builder.getOrCreateCategory(Component.translatable(K + "tab.keys")), eb);

        ConfigCategory compat = builder.getOrCreateCategory(Component.translatable(K + "tab.compat"));
        buildFixes(compat, eb);
        buildIntegration(compat, eb, ea);

        buildServer(builder.getOrCreateCategory(Component.translatable(K + "tab.server")), eb);
        buildIris(builder.getOrCreateCategory(Component.translatable(K + "tab.iris")), eb, iris, parent);

        return builder.build();
    }

    /**
     * 权限状态变了（<code>/op</code>、<code>/deop</code>）之后重建配置界面。
     *
     * <p>Cloth Config 的条目在 build 时就把能不能编辑定死了，运行时没法改回来，
     * 所以整页重建最省事。重建延到「这个界面重新成为当前界面」的那一刻才做：
     * 玩家如果正点进子页面（比如维度光影规则编辑器），就先记一笔，别把他弹回来。
     */
    public static void tickRefresh() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || openScreen == null) {
            return;
        }
        if (client.gui.screen() == null) {
            // 界面已经关掉了（退回游戏里）。清掉引用，连「权限变了」的待办一起清：
            // 界面都没了，重建就没有意义，留着只会在下次打开时造成一次多余重建。
            openScreen = null;
            openParent = null;
            refreshPending = false;
            return;
        }
        if (!refreshPending) {
            return;
        }
        if (client.gui.screen() != openScreen) {
            // 还在子页面里，等回来再重建。
            return;
        }
        rebuild();
    }

    /** 收到「权限变了」时调用，把重建排到下一次 tick。 */
    public static void markRefreshPending() {
        refreshPending = true;
    }

    private static void rebuild() {
        refreshPending = false;
        Screen parent = openParent;
        // 先清空再建，避免 setAfterInitConsumer 递归指着新实例。
        openScreen = null;
        openParent = null;
        Minecraft.getInstance().setScreenAndShow(create(parent));
    }

    // -------------------------------------------------------------------------------------
    // 通用
    // -------------------------------------------------------------------------------------

    /**
     * 模组总开关、日志，以及所有「显示层」的偏好。
     *
     * <p>缩放、翻页、聊天记录上限这些只影响画多大、能翻多少，跟玩法无关，
     * 所以放在通用页而不是操作增强页 —— 那边留移动、建造这类真·操作项。
     * 这几项都纯客户端，不依赖任何前置模组，所以一律不置灰。
     */
    private static void buildGeneral(ConfigCategory category, ConfigEntryBuilder eb) {
        category.addEntry(section(eb, K + "section.mod"));
        category.addEntry(toggle(eb, K + "enabled", SpaceJoyConfig.isEnabled(),
                SpaceJoyConfig.DEFAULT_ENABLED,
                SpaceJoyConfig::setEnabled, K + "enabled.tip"));
        category.addEntry(toggle(eb, K + "debugLog", SpaceJoyConfig.isDebugLog(),
                SpaceJoyConfig.DEFAULT_DEBUG_LOG,
                SpaceJoyConfig::setDebugLog, K + "debugLog.tip"));

        // ---- 界面缩放 ----
        category.addEntry(section(eb, K + "section.interface"));
        category.addEntry(toggle(eb, K + "customInventoryGuiScale", SpaceJoyConfig.isCustomInventoryGuiScale(),
                SpaceJoyConfig.DEFAULT_CUSTOM_INVENTORY_GUI_SCALE,
                SpaceJoyConfig::setCustomInventoryGuiScale, K + "customInventoryGuiScale.tip"));
        category.addEntry(eb.startIntSlider(
                        Component.translatable(K + "customInventoryScale"),
                        SpaceJoyConfig.getCustomInventoryScale(),
                        SpaceJoyConfig.MIN_INVENTORY_SCALE, SpaceJoyConfig.MAX_INVENTORY_SCALE)
                .setDefaultValue(SpaceJoyConfig.DEFAULT_INVENTORY_SCALE)
                .setTextGetter(v -> Component.translatable(K + "customInventoryScale.value", v))
                .setSaveConsumer(SpaceJoyConfig::setCustomInventoryScale)
                .setTooltip(Component.translatable(K + "customInventoryScale.tip"))
                .build());

        // ---- 配方书 ----
        category.addEntry(section(eb, K + "section.recipeBook"));
        category.addEntry(toggle(eb, K + "recipeBookScroll", SpaceJoyConfig.isRecipeBookScroll(),
                SpaceJoyConfig.DEFAULT_RECIPE_BOOK_SCROLL,
                SpaceJoyConfig::setRecipeBookScroll, K + "recipeBookScroll.tip"));

        // ---- 聊天 ----
        category.addEntry(section(eb, K + "section.chat"));
        category.addEntry(toggle(eb, K + "chatHistory", SpaceJoyConfig.isChatHistory(),
                SpaceJoyConfig.DEFAULT_CHAT_HISTORY,
                SpaceJoyConfig::setChatHistory, K + "chatHistory.tip"));
        // 100 到 16384 跨度太大，滑块上一格就是一百多条，所以和保留数一样用输入框。
        category.addEntry(eb.startIntField(
                        Component.translatable(K + "chatHistoryLength"),
                        SpaceJoyConfig.getChatHistoryLength())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_CHAT_HISTORY_LENGTH)
                .setMin(SpaceJoyConfig.MIN_CHAT_HISTORY_LENGTH)
                .setMax(SpaceJoyConfig.MAX_CHAT_HISTORY_LENGTH)
                .setSaveConsumer(SpaceJoyConfig::setChatHistoryLength)
                .setTooltip(Component.translatable(K + "chatHistoryLength.tip"))
                .build());

        // ---- 通知 ----
        category.addEntry(section(eb, K + "section.notification"));
        category.addEntry(toggle(eb, K + "hideProgressToasts", SpaceJoyConfig.isHideProgressToasts(),
                SpaceJoyConfig.DEFAULT_HIDE_PROGRESS_TOASTS,
                SpaceJoyConfig::setHideProgressToasts, K + "hideProgressToasts.tip"));
        category.addEntry(toggle(eb, K + "hideSystemToasts", SpaceJoyConfig.isHideSystemToasts(),
                SpaceJoyConfig.DEFAULT_HIDE_SYSTEM_TOASTS,
                SpaceJoyConfig::setHideSystemToasts, K + "hideSystemToasts.tip"));
    }

    // -------------------------------------------------------------------------------------
    // 修复
    // -------------------------------------------------------------------------------------

    private static void buildFixes(ConfigCategory category, ConfigEntryBuilder eb) {
        // 按「修的是哪一类问题」分三组，而不是按前置模组：TaCZ 的并发修复和弹药堆叠
        // 一个是性能一个是数值，塞进同一个「TaCZ」组里反而更难找。每组只在至少装了一个
        // 相关前置时才出现，默认折叠；一个前置都没装的组整组不显示，不再在页尾堆
        // 「没装 XX」的提示 —— 看不到比看到一行灰字干净。
        boolean polymer = CompatFlags.POLYMER_LOADED;
        boolean tacz = CompatFlags.TACZ_LOADED;
        boolean buffmobs = CompatFlags.BUFFMOBS_LOADED;
        boolean unbound = CompatFlags.UNBOUND_LOADED;
        boolean create = CompatFlags.CREATE_LOADED;
        boolean sodium = CompatFlags.SODIUM_LOADED;
        boolean punchy = CompatFlags.PUNCHY_LOADED;
        boolean ggtu = CompatFlags.GGTU_LOADED;
        boolean projecte = CompatFlags.PROJECTE_LOADED;
        boolean canEdit = SpaceJoyServerConfig.canEdit();

        // ---- 渲染 ----
        SubCategoryBuilder rendering = eb.startSubCategory(Component.translatable(K + "section.compat.rendering"))
                .setExpanded(false);
        if (sodium) {
            rendering.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "sodiumNvidiaWorkaroundRemoval"),
                            SpaceJoyConfig.isSodiumNvidiaWorkaroundRemoval())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_SODIUM_NVIDIA_WORKAROUND_REMOVAL)
                    .setSaveConsumer(SpaceJoyConfig::setSodiumNvidiaWorkaroundRemoval)
                    .setTooltip(Component.translatable(K + "sodiumNvidiaWorkaroundRemoval.tip"))
                    .build(), sodium));
        }
        if (punchy && ggtu) {
            // Punchy 的手臂姿态转给 GGTU 做手部插帧：没有 GGTU 就无从转，没有 Punchy 就没有东西可转。
            rendering.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "punchyGgtuHandSmooth"),
                            SpaceJoyConfig.isPunchyGgtuHandSmooth())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_PUNCHY_GGTU_HAND_SMOOTH)
                    .setSaveConsumer(SpaceJoyConfig::setPunchyGgtuHandSmooth)
                    .setTooltip(Component.translatable(K + "punchyGgtuHandSmooth.tip"))
                    .build(), punchy && ggtu));
        }
        if (!rendering.isEmpty()) {
            category.addEntry(rendering.build());
        }

        // ---- 性能 ----
        SubCategoryBuilder performance = eb.startSubCategory(Component.translatable(K + "section.compat.performance"))
                .setExpanded(false);
        if (buffmobs) {
            // BuffMobs 状态表裁剪：开关 + 上限 + 触发倍数是一组，单独看没意义，所以紧挨着放。
            // 三项都写服务端配置并广播，所以同样要按 canEdit 置灰。
            performance.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "buffMobsStateGuard"),
                            SpaceJoyServerConfig.isBuffMobsStateGuard())
                    .setDefaultValue(SpaceJoyServerConfig.DEFAULT_BUFF_MOBS_STATE_GUARD)
                    .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("buffMobsStateGuard", String.valueOf(v)))
                    .setTooltip(Component.translatable(K + "buffMobsStateGuard.tip"))
                    .build(), buffmobs && canEdit));
            performance.add(gate(eb.startIntSlider(
                            Component.translatable(K + "buffMobsStateLimit"),
                            SpaceJoyServerConfig.getBuffMobsStateLimit(),
                            SpaceJoyServerConfig.MIN_BUFF_MOBS_STATE_LIMIT,
                            SpaceJoyServerConfig.MAX_BUFF_MOBS_STATE_LIMIT)
                    .setDefaultValue(SpaceJoyServerConfig.DEFAULT_BUFF_MOBS_STATE_LIMIT)
                    .setTextGetter(v -> Component.translatable(K + "buffMobsStateLimit.value", v))
                    .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("buffMobsStateLimit", String.valueOf(v)))
                    .setTooltip(Component.translatable(K + "buffMobsStateLimit.tip"))
                    .build(), buffmobs && canEdit));
            // 范围只有 1~16，滑块最直观：拖到 1 就是一过上限就裁（旧行为）。
            performance.add(gate(eb.startIntSlider(
                            Component.translatable(K + "buffMobsStateTrimFactor"),
                            SpaceJoyServerConfig.getBuffMobsStateTrimFactor(),
                            SpaceJoyServerConfig.MIN_BUFF_MOBS_STATE_TRIM_FACTOR,
                            SpaceJoyServerConfig.MAX_BUFF_MOBS_STATE_TRIM_FACTOR)
                    .setDefaultValue(SpaceJoyServerConfig.DEFAULT_BUFF_MOBS_STATE_TRIM_FACTOR)
                    .setTextGetter(v -> Component.translatable(K + "buffMobsStateTrimFactor.value", v))
                    .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("buffMobsStateTrimFactor", String.valueOf(v)))
                    .setTooltip(Component.translatable(K + "buffMobsStateTrimFactor.tip"))
                    .build(), buffmobs && canEdit));
        }
        if (punchy) {
            // Punchy 黑名单剪枝：去掉未安装模组的死条目，省每帧的线性扫描。
            performance.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "punchyBlacklistPrune"),
                            SpaceJoyConfig.isPunchyBlacklistPrune())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_PUNCHY_BLACKLIST_PRUNE)
                    .setSaveConsumer(SpaceJoyConfig::setPunchyBlacklistPrune)
                    .setTooltip(punchyPruneTip())
                    .build(), punchy));
        }
        if (tacz) {
            performance.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "taczConcurrencyFix"),
                            SpaceJoyServerConfig.isTaczConcurrencyFix())
                    .setDefaultValue(SpaceJoyServerConfig.DEFAULT_TACZ_CONCURRENCY_FIX)
                    .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("taczConcurrencyFix", String.valueOf(v)))
                    .setTooltip(Component.translatable(K + "taczConcurrencyFix.tip"))
                    .build(), tacz && canEdit));
        }
        if (polymer) {
            performance.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "polymerRecipeFix"),
                            SpaceJoyServerConfig.isPolymerRecipeFix())
                    .setDefaultValue(SpaceJoyServerConfig.DEFAULT_POLYMER_RECIPE_FIX)
                    .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("polymerRecipeFix", String.valueOf(v)))
                    .setTooltip(Component.translatable(K + "polymerRecipeFix.tip"))
                    .build(), polymer && canEdit));
        }
        if (!performance.isEmpty()) {
            category.addEntry(performance.build());
        }

        // ---- 物品与配方 ----
        SubCategoryBuilder items = eb.startSubCategory(Component.translatable(K + "section.compat.items"))
                .setExpanded(false);
        // Unbound 的 Create 兼容配方修复。只要求装了 Unbound 就显示：
        // 混入确实要两者都在才激活，但只看 Unbound，装了 Create 的人不用翻两层才找到它。
        if (unbound) {
            items.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "unboundCreateRecipeFix"),
                            SpaceJoyConfig.isUnboundCreateRecipeFix())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_UNBOUND_CREATE_RECIPE_FIX)
                    .setSaveConsumer(SpaceJoyConfig::setUnboundCreateRecipeFix)
                    .setTooltip(tooltip(K + "unboundCreateRecipeFix.tip", create, "Create"))
                    .build(), unbound));
        }
        if (create) {
            // Create 同步数据 NPE 防护：掉落物品时对未注册的实体调 get 会崩。
            items.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "createEntryNullGuard"),
                            SpaceJoyConfig.isCreateEntryNullGuard())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_CREATE_ENTRY_NULL_GUARD)
                    .setSaveConsumer(SpaceJoyConfig::setCreateEntryNullGuard)
                    .setTooltip(Component.translatable(K + "createEntryNullGuard.tip"))
                    .build(), create));
        }
        if (projecte) {
            // EMC 种子值：Unbound / Create 各一条，对应模组没装时那条默认关、也置灰。
            items.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "unboundEmc"),
                            SpaceJoyConfig.isUnboundEmc())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_UNBOUND_EMC)
                    .setSaveConsumer(SpaceJoyConfig::setUnboundEmc)
                    .setTooltip(tooltip(K + "unboundEmc.tip", unbound, "Unbound"))
                    .build(), projecte && unbound));
            items.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "createEmc"),
                            SpaceJoyConfig.isCreateEmc())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_CREATE_EMC)
                    .setSaveConsumer(SpaceJoyConfig::setCreateEmc)
                    .setTooltip(tooltip(K + "createEmc.tip", create, "Create"))
                    .build(), projecte && create));
            // TaCZ 弹药 EMC：单独一条，想让子弹一文不值时只关这个。
            if (tacz) {
                items.add(gate(eb.startBooleanToggle(
                                Component.translatable(K + "taczAmmoEmc"),
                                SpaceJoyConfig.isTaczAmmoEmc())
                        .setDefaultValue(SpaceJoyConfig.DEFAULT_TACZ_AMMO_EMC)
                        .setSaveConsumer(SpaceJoyConfig::setTaczAmmoEmc)
                        .setTooltip(Component.translatable(K + "taczAmmoEmc.tip"))
                        .build(), projecte && tacz));
            }
        }
        if (tacz) {
            // TaCZ 弹药堆叠上限：接管枪包里那个 clamp 之后的最终值。
            items.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "taczAmmoStackOverride"),
                            SpaceJoyConfig.isTaczAmmoStackOverride())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_TACZ_AMMO_STACK_OVERRIDE)
                    .setSaveConsumer(SpaceJoyConfig::setTaczAmmoStackOverride)
                    .setTooltip(Component.translatable(K + "taczAmmoStackOverride.tip"))
                    .build(), tacz));
            items.add(gate(eb.startIntSlider(
                            Component.translatable(K + "taczAmmoStackSize"),
                            SpaceJoyConfig.getTaczAmmoStackSize(),
                            SpaceJoyConfig.MIN_TACZ_AMMO_STACK_SIZE, SpaceJoyConfig.MAX_TACZ_AMMO_STACK_SIZE)
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_TACZ_AMMO_STACK_SIZE)
                    .setTextGetter(v -> Component.translatable(K + "taczAmmoStackSize.value", v))
                    .setSaveConsumer(SpaceJoyConfig::setTaczAmmoStackSize)
                    .setTooltip(Component.translatable(K + "taczAmmoStackSize.tip"))
                    .build(), tacz));
        }
        if (!items.isEmpty()) {
            category.addEntry(items.build());
        }
    }

    // -------------------------------------------------------------------------------------
    // 操作增强（移植自 tweakeroo）
    // -------------------------------------------------------------------------------------

    /**
     * 「游戏性」页里平铺的三节：移动、建造、外观。
     *
     * <p>每节只有一两项，用一行小标题分隔就够了，不套折叠：为了看一眼设置还得先点开一次，
     * 多一层没有意义的操作。超过三项的（自由相机、战斗）走 {@link #buildFreeCameraGroup}
     * 那种默认折叠的组，并且排在页首。
     *
     * <p>全部是模组自己实现的，不依赖 MaLiLib，所以这里一项都不置灰 —— 没装 MaLiLib 也照常能用。
     */
    private static void buildTweaks(ConfigCategory category, ConfigEntryBuilder eb) {
        // ---- 移动 ----
        category.addEntry(section(eb, K + "section.movement"));
        category.addEntry(toggle(eb, K + "permanentSprint", SpaceJoyConfig.isPermanentSprint(),
                SpaceJoyConfig.DEFAULT_PERMANENT_SPRINT,
                SpaceJoyConfig::setPermanentSprint, K + "permanentSprint.tip"));

        // ---- 建造 ----
        category.addEntry(section(eb, K + "section.building"));
        category.addEntry(toggle(eb, K + "angelBlock", SpaceJoyConfig.isAngelBlock(),
                SpaceJoyConfig.DEFAULT_ANGEL_BLOCK,
                SpaceJoyConfig::setAngelBlock, K + "angelBlock.tip"));
        category.addEntry(eb.startIntSlider(
                        Component.translatable(K + "angelBlockPlacementDistance"),
                        SpaceJoyConfig.getAngelBlockPlacementDistance(),
                        SpaceJoyConfig.MIN_ANGEL_BLOCK_DISTANCE, SpaceJoyConfig.MAX_ANGEL_BLOCK_DISTANCE)
                .setDefaultValue(SpaceJoyConfig.DEFAULT_ANGEL_BLOCK_DISTANCE)
                .setTextGetter(v -> Component.translatable(K + "angelBlockPlacementDistance.value", v))
                .setSaveConsumer(SpaceJoyConfig::setAngelBlockPlacementDistance)
                .setTooltip(Component.translatable(K + "angelBlockPlacementDistance.tip"))
                .build());

        // ---- 外观 ----
        category.addEntry(section(eb, K + "section.appearance"));
        // 纯客户端渲染开关，不引用 ProjectEF 的类，所以没装那个模组也不置灰：
        // 打开后只是没有任何物品会被这条规则命中，不会出错。
        category.addEntry(toggle(eb, K + "hideProjectEArmor",
                SpaceJoyConfig.isHideProjectEArmor(),
                SpaceJoyConfig.DEFAULT_HIDE_PROJECTE_ARMOR,
                SpaceJoyConfig::setHideProjectEArmor, K + "hideProjectEArmor.tip"));
    }

    /**
     * 自由相机折叠组。排在「游戏性」页最顶上：折叠组是整页里最显眼的「大项」，
     * 放在页首一眼就能看到它在这里，不必先滚过一屏平铺的小开关。
     */
    private static SubCategoryBuilder buildFreeCameraGroup(ConfigEntryBuilder eb) {
        SubCategoryBuilder camera = eb.startSubCategory(Component.translatable(K + "section.freeCamera"))
                .setExpanded(false);
        // 走 setState 而不是直接写配置：这样在游戏里拨这个开关会立刻建/拆相机，也会弹提示，
        // 和快捷键那条路径完全一致。
        camera.add(toggle(eb, K + "freeCamera", SpaceJoyConfig.isFreeCamera(),
                SpaceJoyConfig.DEFAULT_FREE_CAMERA,
                net.spacejoy.mod.feature.freecam.SpaceJoyFreeCamera::setState, K + "freeCamera.tip"));
        camera.add(toggle(eb, K + "freeCameraPlayerInputs", SpaceJoyConfig.isFreeCameraPlayerInputs(),
                SpaceJoyConfig.DEFAULT_FREE_CAMERA_PLAYER_INPUTS,
                SpaceJoyConfig::setFreeCameraPlayerInputs, K + "freeCameraPlayerInputs.tip"));
        camera.add(toggle(eb, K + "freeCameraShowHands", SpaceJoyConfig.isFreeCameraShowHands(),
                SpaceJoyConfig.DEFAULT_FREE_CAMERA_SHOW_HANDS,
                SpaceJoyConfig::setFreeCameraShowHands, K + "freeCameraShowHands.tip"));
        camera.add(toggle(eb, K + "freeCameraShowHotbar", SpaceJoyConfig.isFreeCameraShowHotbar(),
                SpaceJoyConfig.DEFAULT_FREE_CAMERA_SHOW_HOTBAR,
                SpaceJoyConfig::setFreeCameraShowHotbar, K + "freeCameraShowHotbar.tip"));
        camera.add(toggle(eb, K + "freeCameraShowStatusBars", SpaceJoyConfig.isFreeCameraShowStatusBars(),
                SpaceJoyConfig.DEFAULT_FREE_CAMERA_SHOW_STATUS_BARS,
                SpaceJoyConfig::setFreeCameraShowStatusBars, K + "freeCameraShowStatusBars.tip"));
        return camera;
    }

    private static void buildCombat(ConfigCategory category, ConfigEntryBuilder eb) {
        // 六项都归到近战辅助瞄准名下，和自由相机一样默认折叠，免得「游戏性」页被撑得太长。
        SubCategoryBuilder melee = eb.startSubCategory(Component.translatable(K + "section.combat"))
                .setExpanded(false);
        melee.add(toggle(eb, K + "meleeAssist",
                SpaceJoyConfig.isMeleeAssist(),
                SpaceJoyConfig.DEFAULT_MELEE_ASSIST,
                SpaceJoyConfig::setMeleeAssist, K + "meleeAssist.tip"));
        melee.add(eb.startIntSlider(
                        Component.translatable(K + "meleeAssistAngle"),
                        SpaceJoyConfig.getMeleeAssistAngle(),
                        SpaceJoyConfig.MIN_MELEE_ASSIST_ANGLE, SpaceJoyConfig.MAX_MELEE_ASSIST_ANGLE)
                .setDefaultValue(SpaceJoyConfig.DEFAULT_MELEE_ASSIST_ANGLE)
                .setTextGetter(v -> Component.translatable(K + "meleeAssistAngle.value", v))
                .setSaveConsumer(SpaceJoyConfig::setMeleeAssistAngle)
                .setTooltip(Component.translatable(K + "meleeAssistAngle.tip"))
                .build());
        melee.add(eb.startIntSlider(
                        Component.translatable(K + "meleeAssistRange"),
                        SpaceJoyConfig.getMeleeAssistRange(),
                        SpaceJoyConfig.MIN_MELEE_ASSIST_RANGE, SpaceJoyConfig.MAX_MELEE_ASSIST_RANGE)
                .setDefaultValue(SpaceJoyConfig.DEFAULT_MELEE_ASSIST_RANGE)
                .setTextGetter(v -> Component.translatable(K + "meleeAssistRange.value", v))
                .setSaveConsumer(SpaceJoyConfig::setMeleeAssistRange)
                .setTooltip(Component.translatable(K + "meleeAssistRange.tip"))
                .build());
        melee.add(toggle(eb, K + "meleeAssistThruWalls",
                SpaceJoyConfig.isMeleeAssistThruWalls(),
                false,
                SpaceJoyConfig::setMeleeAssistThruWalls, K + "meleeAssistThruWalls.tip"));
        // 按 Punchy Moves 的攻击动画选拼击形状：它没有公开接口，只能反射读私有字段，所以没装时置灰。
        boolean punchyMoves = CompatFlags.PUNCHY_MOVES_LOADED;
        melee.add(gate(eb.startBooleanToggle(
                        Component.translatable(K + "meleeAssistFollowPunchy"),
                        SpaceJoyConfig.isMeleeAssistFollowPunchy())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_MELEE_ASSIST_FOLLOW_PUNCHY)
                .setSaveConsumer(SpaceJoyConfig::setMeleeAssistFollowPunchy)
                .setTooltip(tooltip(K + "meleeAssistFollowPunchy.tip", punchyMoves, "Punchy Moves"))
                .build(), punchyMoves));
        melee.add(toggle(eb, K + "meleeAssistAllMobs",
                SpaceJoyConfig.isMeleeAssistAllMobs(),
                SpaceJoyConfig.DEFAULT_MELEE_ASSIST_ALL_MOBS,
                SpaceJoyConfig::setMeleeAssistAllMobs, K + "meleeAssistAllMobs.tip"));
        category.addEntry(melee.build());
    }

    /** 分区小标题：只做视觉分隔，不加折叠。 */
    private static AbstractConfigListEntry section(ConfigEntryBuilder eb, String key) {
        return eb.startTextDescription(Component.translatable(key).withStyle(ChatFormatting.BOLD)).build();
    }

    // -------------------------------------------------------------------------------------
    // 快捷键
    // -------------------------------------------------------------------------------------

    /**
     * 本模组按键的改绑页。
     *
     * <p>改动写回的是原版 {@link net.minecraft.client.KeyMapping}，所以和「选项 → 控制 → 按键绑定」
     * 里那一份是同一套数据，两边随便改哪边都同步；保存时一并写进 {@code options.txt}。
     *
     * <p>单独占一页之后不再需要分区小标题 —— 整页都是快捷键，标题只会重复一遍页签名字。
     * 顶部的说明压成一句：这里和原版按键界面共用同一份数据，改哪个都一样。
     */
    private static void buildKeys(ConfigCategory category, ConfigEntryBuilder eb) {
        category.addEntry(note(eb, K + "keys.hint"));

        java.util.List<net.minecraft.client.KeyMapping> mappings =
                net.spacejoy.mod.client.SpaceJoyKeys.allMappings();
        // 每一项都留一份引用：页尾的「恢复默认」要把它们的新值直接写回条目。
        java.util.List<me.shedaniel.clothconfig2.gui.entries.KeyCodeEntry> fields =
                new java.util.ArrayList<>();
        for (net.minecraft.client.KeyMapping mapping : mappings) {
            if (mapping == null) {
                continue;
            }
            me.shedaniel.clothconfig2.gui.entries.KeyCodeEntry entry = eb.startKeyCodeField(
                            Component.translatable(mapping.getName()), mapping.key)
                    // 原版 KeyMapping 不支持组合键，开了只会存下一个用不上的值。
                    .setAllowModifiers(false)
                    .setKeySaveConsumer(key -> net.spacejoy.mod.client.SpaceJoyKeys.applyKey(mapping, key))
                    .setDefaultValue(mapping.getDefaultKey())
                    .build();
            fields.add(entry);
            category.addEntry(entry);
        }

        // 全局重置：几项一起改错时不用逐个点回来。放在页尾，和上面每一项自己的「重置」按钮
        // 不冲突 —— Cloth 那个只还原单项，这个把三项一起恢复默认。
        //
        // 用「点击即执行」的条目而不是布尔开关：它是一次性动作，做成开关会留下一个
        // 永远显示为「开」的状态。
        //
        // 恢复后原地把新值写回每个输入框，不重建界面：重建会顺带丢掉其它页还没保存的改动，
        // 而「恢复默认键位」不该有这种副作用。
        category.addEntry(new ScreenLinkEntry(
                Component.translatable(K + "keys.resetAll"),
                Component.translatable(K + "keys.resetAll.button"),
                () -> resetAllKeys(mappings, fields),
                Component.translatable(K + "keys.resetAll.tip")));
    }

    /** 把所有按键恢复默认，并刷新页面上的输入框。见 {@code buildKeys} 里的说明。 */
    private static void resetAllKeys(java.util.List<net.minecraft.client.KeyMapping> mappings,
                                     java.util.List<me.shedaniel.clothconfig2.gui.entries.KeyCodeEntry> fields) {
        net.spacejoy.mod.client.SpaceJoyKeys.resetAllToDefault();
        for (int i = 0; i < mappings.size() && i < fields.size(); i++) {
            net.minecraft.client.KeyMapping mapping = mappings.get(i);
            if (mapping == null) {
                continue;
            }
            fields.get(i).setValue(me.shedaniel.clothconfig2.api.ModifierKeyCode.of(
                    mapping.getDefaultKey(), me.shedaniel.clothconfig2.api.Modifier.none()));
        }
    }

    // -------------------------------------------------------------------------------------
    // 功能
    // -------------------------------------------------------------------------------------

    private static void buildFeatures(ConfigCategory category, ConfigEntryBuilder eb,
                                      boolean ea, boolean jade) {
        // ---- 永恒能力 ----
        category.addEntry(section(eb, K + "section.mobInfo"));
        boolean jadeOk = jade && ea;
        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "jadeAbilityDisplay"),
                        SpaceJoyConfig.isJadeAbilityDisplay())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_JADE_ABILITY_DISPLAY)
                .setSaveConsumer(SpaceJoyConfig::setJadeAbilityDisplay)
                .setTooltip(tooltip(K + "jadeAbilityDisplay.tip", jadeOk, "Jade + Everlasting Abilities"))
                .build(), jadeOk));

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "mobLabel"),
                        SpaceJoyConfig.isMobLabel())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_MOB_LABEL)
                .setSaveConsumer(v -> {
                    SpaceJoyConfig.setMobLabel(v);
                    // 打开时顺手把 EA 自己那套会画错的粒子压掉；关掉时不用管，它本来就是关的。
                    if (v && ea) {
                        net.spacejoy.mod.compat.EACompat.suppressEntityParticles();
                    }
                })
                .setTooltip(tooltip(K + "mobLabel.tip", ea, "Everlasting Abilities"))
                .build(), ea));

        // 距离用滑块而不是输入框：4~64 之间 61 个整数，慢拖能停在任意值上。
        // 放在开关下面而不是塞进开关的 tooltip，改距离时不用先想清楚开关在哪。
        category.addEntry(gate(eb.startIntSlider(
                        Component.translatable(K + "mobLabelDistance"),
                        SpaceJoyConfig.getMobLabelDistance(),
                        SpaceJoyConfig.MIN_MOB_LABEL_DISTANCE,
                        SpaceJoyConfig.MAX_MOB_LABEL_DISTANCE)
                .setDefaultValue(SpaceJoyConfig.DEFAULT_MOB_LABEL_DISTANCE)
                .setTextGetter(v -> Component.translatable(K + "mobLabelDistance.value", v))
                .setSaveConsumer(SpaceJoyConfig::setMobLabelDistance)
                .setTooltip(tooltip(K + "mobLabelDistance.tip", ea, "Everlasting Abilities"))
                .build(), ea));

        // 飞行 2 级：抬上限 + 免滞空挖掘惩罚 + 长按升空 + 抗击退，四件事绑一个开关。
        // 拆开给四个开关只会让「关一半」变成半残状态，所以这里只给一个。
        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "flightLevelTwo"),
                        SpaceJoyConfig.isFlightLevelTwo())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_FLIGHT_LEVEL_TWO)
                .setSaveConsumer(SpaceJoyConfig::setFlightLevelTwo)
                .setTooltip(tooltip(K + "flightLevelTwo.tip", ea, "Everlasting Abilities"))
                .build(), ea));

        // ---- 装备 ----
        category.addEntry(section(eb, K + "section.equipment"));
        category.addEntry(toggle(eb, K + "autoSwitchElytra", SpaceJoyConfig.isAutoSwitchElytra(),
                SpaceJoyConfig.DEFAULT_AUTO_SWITCH_ELYTRA,
                SpaceJoyConfig::setAutoSwitchElytra, K + "autoSwitchElytra.tip"));

        // 副手火把保留：不依赖任何前置模组，原版火把就能用，所以不置灰。
        category.addEntry(eb.startBooleanToggle(
                        Component.translatable(K + "offhandTorchGuard"),
                        SpaceJoyConfig.isOffhandTorchGuard())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_OFFHAND_TORCH_GUARD)
                .setSaveConsumer(SpaceJoyConfig::setOffhandTorchGuard)
                .setTooltip(Component.translatable(K + "offhandTorchGuard.tip"))
                .build());
        // 用输入框而不是滑块：-1（永远保留）到 16 之间是 18 个整数，滑块拖动很难停在 -1 上。
        category.addEntry(eb.startIntField(
                        Component.translatable(K + "offhandTorchKeepCount"),
                        SpaceJoyConfig.getOffhandTorchKeepCount())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_TORCH_KEEP)
                .setMin(SpaceJoyConfig.MIN_TORCH_KEEP)
                .setMax(SpaceJoyConfig.MAX_TORCH_KEEP)
                .setSaveConsumer(SpaceJoyConfig::setOffhandTorchKeepCount)
                .setTooltip(Component.translatable(K + "offhandTorchKeepCount.tip"))
                .build());

        // ---- 旁观 ----
        category.addEntry(section(eb, K + "section.spectator"));
        category.addEntry(toggle(eb, K + "spectatorTeleport", SpaceJoyConfig.isSpectatorTeleport(),
                SpaceJoyConfig.DEFAULT_SPECTATOR_TELEPORT,
                SpaceJoyConfig::setSpectatorTeleport, K + "spectatorTeleport.tip"));
    }

    // -------------------------------------------------------------------------------------
    // 联动
    // -------------------------------------------------------------------------------------

    /**
     * BuffMobs 精英 × Everlasting Abilities：精英死时必掉一个高稀有度能力图腾。
     *
     * <p>两个前置都要：没有 BuffMobs 就没有「精英」这个身份可判断，没有 EA 就没有能力图腾可掉。
     * 缺任意一个这一节整个不出现，不再用置灰加提示占着页面。
     */
    private static void buildIntegration(ConfigCategory category, ConfigEntryBuilder eb, boolean ea) {
        boolean buffMobs = CompatFlags.BUFFMOBS_LOADED;
        boolean ok = ea && buffMobs;

        if (ea && buffMobs) {
            // 上面是「修别人的 bug」，这里是「两个模组配合起来的玩法」，合并成一页后要分开。
            category.addEntry(section(eb, K + "section.elite"));
            category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "eliteAbilityDrop"),
                        SpaceJoyServerConfig.isEliteAbilityDrop())
                .setDefaultValue(SpaceJoyServerConfig.DEFAULT_ELITE_ABILITY_DROP)
                .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("eliteAbilityDrop", String.valueOf(v)))
                .setTooltip(tooltip(K + "eliteAbilityDrop.tip", ok, "BuffMobs + Everlasting Abilities"))
                .build(), ok && SpaceJoyServerConfig.canEdit()));

            category.addEntry(gate(eb.startEnumSelector(
                        Component.translatable(K + "eliteAbilityMinRarity"),
                        Rarity.class, SpaceJoyServerConfig.getEliteAbilityMinRarity())
                .setDefaultValue(Rarity.RARE)
                .setEnumNameProvider(v -> Component.translatable(
                        K + "eliteAbilityMinRarity." + ((Enum<?>) v).name()))
                .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("eliteAbilityMinRarity", ((Enum<?>) v).name()))
                .setTooltip(tooltip(K + "eliteAbilityMinRarity.tip", ok, "BuffMobs + Everlasting Abilities"))
                .build(), ok && SpaceJoyServerConfig.canEdit()));
        }

        // 图腾回收与经验瓶：一条玩法链（图腾 → 经验瓶 → 转换桌），所以合成一组默认折叠。
        // 五项挤在同一块里，摊开会让兼容页长出半屏。
        boolean projecte = CompatFlags.PROJECTE_LOADED;
        if (ea || projecte) {
            SubCategoryBuilder totem = eb.startSubCategory(Component.translatable(K + "section.totemBottle"))
                    .setExpanded(false);
            if (ea) {
                boolean canEdit = SpaceJoyServerConfig.canEdit();
                totem.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "totemBottle"),
                            SpaceJoyServerConfig.isTotemBottle())
                    .setDefaultValue(SpaceJoyServerConfig.DEFAULT_TOTEM_BOTTLE)
                    .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("totemBottle", String.valueOf(v)))
                    .setTooltip(Component.translatable(K + "totemBottle.tip"))
                    .build(), canEdit));

                totem.add(gate(eb.startIntSlider(
                            Component.translatable(K + "totemBottleRatioPercent"),
                            SpaceJoyServerConfig.getTotemBottleRatioPercent(),
                            SpaceJoyServerConfig.MIN_TOTEM_BOTTLE_RATIO_PERCENT,
                            SpaceJoyServerConfig.MAX_TOTEM_BOTTLE_RATIO_PERCENT)
                    .setDefaultValue(SpaceJoyServerConfig.DEFAULT_TOTEM_BOTTLE_RATIO_PERCENT)
                    .setTextGetter(v -> Component.translatable(K + "totemBottleRatioPercent.value", v))
                    .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("totemBottleRatioPercent", String.valueOf(v)))
                    .setTooltip(Component.translatable(K + "totemBottleRatioPercent.tip"))
                    .build(), canEdit));

                // 图腾堆叠上限：物品的默认组件只在启动时设一次，所以这项必须重启游戏才生效。
                totem.add(gate(eb.startIntSlider(
                            Component.translatable(K + "abilityTotemStackSize"),
                            SpaceJoyConfig.getAbilityTotemStackSize(),
                            SpaceJoyConfig.MIN_ABILITY_TOTEM_STACK_SIZE,
                            SpaceJoyConfig.MAX_ABILITY_TOTEM_STACK_SIZE)
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_ABILITY_TOTEM_STACK_SIZE)
                    .setTextGetter(v -> Component.translatable(K + "abilityTotemStackSize.value", v))
                    .setSaveConsumer(SpaceJoyConfig::setAbilityTotemStackSize)
                    .setTooltip(Component.translatable(K + "abilityTotemStackSize.tip"))
                    .build(), ea));
            }
            // 经验瓶的 EMC 是这条链的末端：图腾换成瓶子之后，瓶子在转换桌里值多少。
            if (projecte) {
                totem.add(gate(eb.startBooleanToggle(
                            Component.translatable(K + "experienceBottleEmc"),
                            SpaceJoyConfig.isExperienceBottleEmc())
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_EXPERIENCE_BOTTLE_EMC)
                    .setSaveConsumer(SpaceJoyConfig::setExperienceBottleEmc)
                    .setTooltip(Component.translatable(K + "experienceBottleEmc.tip"))
                    .build(), projecte));
                totem.add(gate(eb.startIntSlider(
                            Component.translatable(K + "experienceBottleEmcPerXp"),
                            SpaceJoyConfig.getExperienceBottleEmcPerXp(),
                            SpaceJoyConfig.MIN_EXPERIENCE_BOTTLE_EMC_PER_XP,
                            SpaceJoyConfig.MAX_EXPERIENCE_BOTTLE_EMC_PER_XP)
                    .setDefaultValue(SpaceJoyConfig.DEFAULT_EXPERIENCE_BOTTLE_EMC_PER_XP)
                    .setTextGetter(v -> Component.translatable(K + "experienceBottleEmcPerXp.value", v))
                    .setSaveConsumer(SpaceJoyConfig::setExperienceBottleEmcPerXp)
                    .setTooltip(Component.translatable(K + "experienceBottleEmcPerXp.tip"))
                    .build(), projecte));
            }
            if (!totem.isEmpty()) {
                category.addEntry(totem.build());
            }
        }
    }

    // -------------------------------------------------------------------------------------
    // 服务端（新增第 8 页）
    // -------------------------------------------------------------------------------------

    /**
     * 服务端权威设置：这些开关改的是「专用服务器上真正生效的那份」。
     * 非 OP 玩家进来时界面整页置灰（只是显示），服务端收 C2S 时还会用 PlayerList.isOp 重新鉴权。
     */
    private static void buildServer(ConfigCategory category, ConfigEntryBuilder eb) {
        boolean canEdit = SpaceJoyServerConfig.canEdit();
        category.addEntry(note(eb, K + "server.hint"));
        if (!canEdit) {
            category.addEntry(note(eb, K + "server.notOp"));
        }
        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "waypointTeleport"),
                        SpaceJoyServerConfig.isWaypointEnabled())
                .setDefaultValue(SpaceJoyServerConfig.DEFAULT_WAYPOINT_ENABLED)
                .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("waypointEnabled", String.valueOf(v)))
                .setTooltip(Component.translatable(K + "waypointTeleport.tip"))
                .build(), canEdit));
        // 接管范围：默认只在多人接管，单人交还给 Xaero（= 恢复原版行为）。
        category.addEntry(gate(eb.startEnumSelector(
                        Component.translatable(K + "waypointScope"),
                        SpaceJoyServerConfig.WaypointScope.class,
                        SpaceJoyServerConfig.getWaypointScope())
                .setDefaultValue(SpaceJoyServerConfig.DEFAULT_WAYPOINT_SCOPE)
                .setEnumNameProvider(v -> Component.translatable(
                        K + "waypointScope." + ((Enum<?>) v).name()))
                .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig("waypointScope", ((Enum<?>) v).name()))
                .setTooltip(Component.translatable(K + "waypointScope.tip"))
                .build(), canEdit));
        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "quietDisconnectEncodeError"),
                        SpaceJoyServerConfig.isQuietDisconnectEncodeError())
                .setDefaultValue(SpaceJoyServerConfig.DEFAULT_QUIET_DISCONNECT_ENCODE_ERROR)
                .setSaveConsumer(v -> SpaceJoyClientNetwork.sendConfig(
                        "quietDisconnectEncodeError", String.valueOf(v)))
                .setTooltip(Component.translatable(K + "quietDisconnectEncodeError.tip"))
                .build(), canEdit));
    }

    // -------------------------------------------------------------------------------------
    // 维度光影
    // -------------------------------------------------------------------------------------

    private static void buildIris(ConfigCategory category, ConfigEntryBuilder eb, boolean iris, Screen parent) {
        // 整个维度光影只有这一个总开关：它同时写模组自己的 spacejoy-mod.json 和规则文件里的
        // settings.enabled。早先这里是两个开关（「按维度切换光影」+「启用维度光影规则」），
        // 描述方向不同但做的是同一件事，所以合并了。
        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "irisDimensionShaders"),
                        SpaceJoyConfig.isIrisDimensionShaders())
                .setDefaultValue(SpaceJoyConfig.DEFAULT_IRIS_DIMENSION_SHADERS)
                .setSaveConsumer(v -> {
                    SpaceJoyConfig.setIrisDimensionShaders(v);
                    DimensionSwitchController controller = IrisDimClient.controller();
                    if (controller != null) {
                        controller.config().settings.enabled = v;
                    }
                })
                .setTooltip(tooltip(K + "irisDimensionShaders.tip", iris, "Iris"))
                .build(), iris));

        // 规则编辑器是一个自绘界面（左列表 + 右详情面板 + 行内勾选框），Cloth 的条目拼不出来，
        // 所以这里只留一个入口按钮，点进去就是原来的规则编辑页。Iris 缺失时按钮置灰。
        category.addEntry(gate(new ScreenLinkEntry(
                Component.translatable(K + "iris.editRules"),
                Component.translatable(K + "iris.editRules.button"),
                () -> openRuleEditor(parent)), iris));

        if (!iris) {
            category.addEntry(note(eb, K + "missing.iris"));
            return;
        }

        DimensionSwitchController controller = IrisDimClient.controller();
        if (controller == null) {
            category.addEntry(note(eb, K + "missing.iris"));
            return;
        }

        ModSettings settings = controller.config().settings;
        // 默认值直接取一个刚构造出来的实例：ModSettings 的默认值就写在字段初始化里，
        // 这样界面的「重置」按钮永远不会和真正的默认值对不上，也不用再维护一份常量。
        ModSettings defaults = new ModSettings();
        boolean on = iris;

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "iris.applyOnWorldEnter"), settings.applyOnWorldEnter)
                .setDefaultValue(defaults.applyOnWorldEnter)
                .setSaveConsumer(v -> settings.applyOnWorldEnter = v)
                .setTooltip(tooltip(K + "iris.applyOnWorldEnter.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "iris.applyOnDimensionChange"), settings.applyOnDimensionChange)
                .setDefaultValue(defaults.applyOnDimensionChange)
                .setSaveConsumer(v -> settings.applyOnDimensionChange = v)
                .setTooltip(tooltip(K + "iris.applyOnDimensionChange.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "iris.applyDuringLevelLoading"), settings.applyDuringLevelLoading)
                .setDefaultValue(defaults.applyDuringLevelLoading)
                .setSaveConsumer(v -> settings.applyDuringLevelLoading = v)
                .setTooltip(tooltip(K + "iris.applyDuringLevelLoading.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "iris.restoreOnWorldExit"), settings.restoreOnWorldExit)
                .setDefaultValue(defaults.restoreOnWorldExit)
                .setSaveConsumer(v -> settings.restoreOnWorldExit = v)
                .setTooltip(tooltip(K + "iris.restoreOnWorldExit.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "iris.reloadOnlyWhenChanged"), settings.reloadOnlyWhenChanged)
                .setDefaultValue(defaults.reloadOnlyWhenChanged)
                .setSaveConsumer(v -> settings.reloadOnlyWhenChanged = v)
                .setTooltip(tooltip(K + "iris.reloadOnlyWhenChanged.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "iris.trackDiscoveredDimensions"),
                        settings.trackDiscoveredDimensions)
                .setDefaultValue(defaults.trackDiscoveredDimensions)
                .setSaveConsumer(v -> settings.trackDiscoveredDimensions = v)
                .setTooltip(tooltip(K + "iris.trackDiscoveredDimensions.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startBooleanToggle(
                        Component.translatable(K + "iris.announceInChat"), settings.announceInChat)
                .setDefaultValue(defaults.announceInChat)
                .setSaveConsumer(v -> settings.announceInChat = v)
                .setTooltip(tooltip(K + "iris.announceInChat.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startIntSlider(
                        Component.translatable(K + "iris.announceDurationTicks"), settings.announceDurationTicks,
                        ModSettings.MIN_ANNOUNCE_TICKS, ModSettings.MAX_ANNOUNCE_TICKS)
                .setDefaultValue(ModSettings.DEFAULT_ANNOUNCE_TICKS)
                .setTextGetter(v -> Component.translatable(K + "iris.ticks", v))
                .setSaveConsumer(v -> settings.announceDurationTicks = v)
                .setTooltip(tooltip(K + "iris.announceDurationTicks.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startIntSlider(
                        Component.translatable(K + "iris.applyDelayTicks"), settings.applyDelayTicks,
                        ModSettings.MIN_DELAY_TICKS, ModSettings.MAX_DELAY_TICKS)
                .setDefaultValue(0)
                .setTextGetter(v -> Component.translatable(K + "iris.ticks", v))
                .setSaveConsumer(v -> settings.applyDelayTicks = v)
                .setTooltip(tooltip(K + "iris.applyDelayTicks.tip", on, "Iris"))
                .build(), on));

        category.addEntry(gate(eb.startEnumSelector(
                        Component.translatable(K + "iris.missingPackPolicy"),
                        ModSettings.MissingPackPolicy.class, settings.policy())
                .setDefaultValue(ModSettings.MissingPackPolicy.SKIP_AND_WARN)
                .setEnumNameProvider(v -> Component.translatable(K + "iris.policy." + ((Enum<?>) v).name()))
                .setSaveConsumer(v -> settings.missingPackPolicy = v.name())
                .setTooltip(tooltip(K + "iris.missingPackPolicy.tip", on, "Iris"))
                .build(), on));
    }

    /** 打开规则编辑器；父界面取「当前正在显示的这个 Cloth 界面」，返回时回到原处。 */
    private static void openRuleEditor(Screen fallbackParent) {
        DimensionSwitchController controller = IrisDimClient.controller();
        if (controller == null || !CompatFlags.IRIS_LOADED) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        Screen current = client.gui.screen();
        client.setScreenAndShow(new ConfigScreen(controller, current == null ? fallbackParent : current));
    }

    // -------------------------------------------------------------------------------------
    // 保存
    // -------------------------------------------------------------------------------------

    /**
     * 把界面上改到的维度光影设置写回 {@code config/spacejoy-mod/irisdim/config.json}。
     *
     * <p>规则列表只在文件里编辑，界面不碰它，所以这里只落盘 settings，保留原 rules 不动。
     */
    private static void saveIrisSettings() {
        DimensionSwitchController controller = IrisDimClient.controller();
        if (controller == null || !CompatFlags.IRIS_LOADED) {
            return;
        }
        try {
            ModConfig current = controller.config();
            current.validate();
            controller.saveConfig(current);
        } catch (RuntimeException e) {
            net.spacejoy.mod.SpaceJoyMod.LOGGER.warn("failed to save dimension shader settings", e);
        }
    }

    // -------------------------------------------------------------------------------------
    // 小工具
    // -------------------------------------------------------------------------------------

    private static AbstractConfigListEntry toggle(ConfigEntryBuilder eb, String key, boolean value,
                                                  boolean defaultValue,
                                                  java.util.function.Consumer<Boolean> setter, String tipKey) {
        return eb.startBooleanToggle(Component.translatable(key), value)
                // 这里必须是该项真正的默认值：Cloth 的重置按钮是拿「当前值」和它比对来决定灰不灰的，
                // 写死 true 的话，默认关闭的项会反过来在「是」的时候变灰。
                .setDefaultValue(defaultValue)
                .setSaveConsumer(setter)
                .setTooltip(Component.translatable(tipKey))
                .build();
    }

    /** 依赖缺失时把开关置灰，让它看起来「有但用不了」。 */
    private static <T extends AbstractConfigListEntry<?>> T gate(T entry, boolean available) {
        if (!available) {
            entry.setEditable(false);
        }
        return entry;
    }

    /** 正常说明 + （缺失时）最后补一行缺什么。 */
    private static Component[] tooltip(String tipKey, boolean available, String requirement) {
        if (available) {
            return new Component[]{Component.translatable(tipKey)};
        }
        return new Component[]{
                Component.translatable(tipKey),
                Component.translatable(K + "missing.need", requirement).withColor(WARN_COLOR)
        };
    }

    private static AbstractConfigListEntry note(ConfigEntryBuilder eb, String key) {
        return eb.startTextDescription(Component.translatable(key).withColor(WARN_COLOR)).build();
    }

    /**
     * Punchy 黑名单剪枝的说明：扫过就把「多少条里剔掉多少条」摊给玩家看，没扫过就退回不带数字的版本。
     *
     * <p>数字来自 {@link PunchyBlacklistPruneStats}，是这次启动 Punchy 载入配置时真实扫到的量；
     * 开关关着时它永远是空的，此时说具体数字反而是假的。
     */
    private static Component[] punchyPruneTip() {
        if (!PunchyBlacklistPruneStats.hasRecord()) {
            return new Component[]{Component.translatable(K + "punchyBlacklistPrune.tip")};
        }
        return new Component[]{Component.translatable(K + "punchyBlacklistPrune.tip.scanned",
                PunchyBlacklistPruneStats.getScanned(),
                PunchyBlacklistPruneStats.getPruned(),
                PunchyBlacklistPruneStats.getKept())};
    }
}
