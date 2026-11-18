<!-- @format -->

# CHANGELOG

***

# V0.21.0 (2026-11-18)

**修复 Unbound 的 Create 兼容配方失配导致进不去存档，并让 ProjectEF 能给 Unbound / Create / TaCZ 的物品算 EMC**\
Full Changelog (相对于 0.20.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.20.0...v0.21.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.20.0...v0.21.0)

## 🐛 修复 Unbound 的 Create 兼容配方

- **症状**：进存档时卡在加载，日志里 74 条 `Errors in element unbound:compat/create/...`，最终 `Failed to load registries due to errors`
- **根因**：Unbound 的 JiJ 内嵌包 `unbound_pack.jar` 里，74 个 Create 兼容配方把单数 `ingredient` 写成了复数数组 `ingredients`。Create 的 `CrushingRecipe` / `MillingRecipe` codec 只认单数（对照 Create 本体 `data/create/recipe/crushing/` 全是单数），于是整张 `minecraft:recipe` 注册表加载失败
- **修在运行时而不是改 jar**：配方全在 98 MB 的内嵌包里，改 jar 意味着每次 Unbound 更新都要重打一遍。这里挂在 `RegistryLoadTask$PendingRegistration#loadFromResource` 的 RETURN 上，**只在解析失败时**改写重试——Create 里 `compacting` / `mixing` 和原版 `crafting_shapeless` 本来就用复数，无脑改写会把它们改坏，所以「失败后才补救」是这条修复不误伤正常配方的唯一保证
- 补上 buffmobs 4.0.2 的 API 变动编译错误（`passiveAggressionEnraged` 在新版被移除）

## ✨ 补全 EMC

- **能自动算的一律不写死**：ProjectEF 的 EMC 是从配方反推的图计算，但它只认原版的 crafting / smelting / stonecutting / smithing。Create 的 `create:crushing` / `milling` / `cutting` / `pressing` / `splashing` / `haunting` / `sandpaper_polishing` 和 Unbound 的 `unbound:crushing` / `zero_g_forging` 是它们自己的 Recipe 实现，一条都扫不到。新增 `SpaceJoyRecipeTypeMapper` 实现 ProjectEF 的 `IRecipeTypeMapper`，把「这条配方怎么读」教给它，剩下的图传播交给它自己算——上游改一个矿石的价，下游自动跟着变
- **只给真正推不出来的补种子值**：Unbound 2240 个物品里 1042 个靠原版配方就能拿到值，Create 693 个里 1011 个出现在配方产物中。剩下既没配方、也不是矿石/原料 tag 成员的才需要种子值：Unbound 37 项（宝石、特殊粉尘、原料），Create 18 项（锌矿、粗碎矿石、巧克力桶等），TaCZ 4 项
- **种子值有据可依**：Unbound 按 `placed_feature` 的生成 count 映射稀有度（越稀有价值越高），并对齐 ProjectEF 原版基准（铁 256 / 金 2048 / 钻石 8192）；原料取对应锭的 1/1.5，粉取原料的 1/2（对应 `unbound:crushing` 的 1 原料 → 2 粉）
- **明确排除不该给值的**：工具、集装箱、创造专属（`creative_*` / `handheld_worldshaper`）、战利品盒（`rare_*_package`）、合成中间物（`incomplete_*`）一律不加——给战利品盒定价等于变成刷 EMC 的机器
- **走数据包而不是 `custom_emc.json`**：后者是玩家自己的存档级配置，模组往里塞东西会让玩家分不清哪些是手改的。数据包随 jar 分发、更新时不会被覆盖

## ⚠️ TaCZ 的子弹是结构限制

- 子弹是**一个物品**（`tacz:ammo`）+ 数据组件区分型号，枪同理（`tacz:modern_kinetic_gun`）。ProjectEF 按物品给值，同一物品不可能有多个 EMC，所以只能给这个统一物品一个代表值。这不是实现偷懒，是 TaCZ 的数据结构决定的

## 🛠️ 构建

- 编译期新增 `projecte-api.jar`（145 KB，只有 api 包）与 `forgeconfigapiport.jar`：ProjectEF 的 `AnnotationHelper` 用 `asSubclass` 校验，不实现接口直接 `ClassCastException`，所以这条不能用反射绕开
- 两个新开关都在「兼容」页，缺 ProjectEF 时置灰并给出说明

# V0.20.0 (2026-11-12)
