<!-- @format -->

# CHANGELOG

***

# V0.34.0 (2026-11-29)

**配置页提示写详细并分行；图腾回收比例上限收到 200%**

Full Changelog (相对于 0.33.1): [v0.33.1...v0.34.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.33.1...v0.34.0)

## 🛠️ 配置页文案

- **提示补细节**：0.33.0 为了压长度把成因、条件砍掉了，这次按「开着会怎样、什么时候触发、谁受影响、默认值和范围、多久生效、需要什么前置」补回来。62 条提示全部重写，数值项都写了默认值与可调范围。
- **按句换行**：一个意思一行，中文每行不超过三十来个字，鼠标放上去不会横向铺出屏幕。单句能说清的条目保持一行。
- **中英同步**：zh_cn 与 en_us 一一对应。
- **验证**：打开模组设置，看「通用 → 调试日志」「游戏性 → 战斗 → 近战辅助瞄准」「服务端 → 路径点接管范围」，提示应分行显示，且不再出现一行拉到底的情况。

## 🛠️ 图腾回收

- **上限 200%**：图腾回收比例滑块最高从 1000% 收到 200%。旧配置里写过更高值的，载入时会被夹回 200%。
- **验证**：服务端配置里拖「图腾回收比例」，滑块最大值应显示 200%。

***

# V0.33.1 (2026-11-29)

**配置页提示文案按句换行：13 条长提示在句子之间断行**\`

Full Changelog (相对于 0.33.0): [v0.33.0...v0.33.1](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.33.0...v0.33.1)

## 🛠️ 配置页文案

- **长提示按句换行**：0.33.0 把提示压短之后，仍有 13 条是「一句话讲效果、一句话讲条件」的两段式，挤在一行里铺得很宽。现在在两句之间插入换行，一行一个意思；中文单句本身就很短的条目不动。
- **中英同步**：zh_cn 与 en_us 的同 13 条一起改。
- **验证**：打开模组设置，把鼠标放到「游戏性 → 战斗 → 近战辅助瞄准」上，提示应分成上下两行。

***

# V0.33.0 (2026-11-29)

**配置页提示文案压缩：13 条过长的鼠标悬停提示改短**

Full Changelog (相对于 0.32.1): [v0.32.1...v0.33.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.32.1...v0.33.0)

## 🛠️ 配置页文案

- **过长的提示改短**：鼠标悬停在配置项上的提示有 13 条超过 55 字，最长的 123 字，在配置页里会铺满大半屏。现在全部压到 73 字以内，只留「开着会怎样」和必要的生效条件，成因、版本号、原理这类细节砍掉（CHANGELOG 里都有）。
- **中英同步**：zh_cn 与 en_us 的同 13 条一起改。
- **验证**：打开模组设置，把鼠标放到「兼容 → 性能 → 移除 Sodium N 卡单线程限制」等条目上，提示应是两三行以内。

***

# V0.32.1 (2026-11-29)

**修复 0.32.0 语言文件末尾多一个逗号，导致整个游戏的语言全部加载失败**

Full Changelog (相对于 0.32.0): [v0.32.0...v0.32.1](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.32.0...v0.32.1)

## 🐛 修复

- **语言文件末尾多逗号**：0.32.0 清理兼容页的废弃翻译键时，把 `zh_cn.json` 和 `en_us.json` 最后一行末尾的逗号留下了。游戏的 Gson 是严格模式，拒绝尾逗号，于是两个语言文件一起解析失败（日志里是 `Unable to load languages: [en_us, zh_cn]`），主菜单全是裸键和英文。现在去掉逗号，并把校验换成严格 JSON 解析（之前的 PowerShell `ConvertFrom-Json` 容忍尾逗号，放过了这个错误）。
- **验证**：启动游戏，主菜单和 Mod Menu 按钮恢复中文；日志里不再有 `Unable to load languages`。

***

# V0.32.0 (2026-11-29)

**配置页：通用、玩法、兼容三页按用途重新分组**
Full Changelog (相对于 0.31.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.31.0...v0.32.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.31.0...v0.32.0)

## 🛠️ 配置页布局

- **通用页**：总开关和调试日志原来裸放在页首，现在收进「模组」小节，和界面、配方书、聊天三节对齐。
- **玩法页**：副手火把保留两项原来混在「生物信息」里，挪到「装备」小节，和鞘翅自动切换放一起；「生物信息」改名「永恒能力」，因为这一节三项都依赖永恒能力。
- **兼容页**：原来「模组修复」一个标题下平铺 12 项，现在按用途拆成「渲染」「性能」「物品与配方」三个默认折叠的组；每组只在装了对应前置模组时才出现，没装的整个组不显示。
- **兼容页**：精英联动、图腾回收两节改成前置齐了才出现；页面底部那 9 条「没装 xx」的灰色提示全部去掉——组不显示比满页灰字干净。
- **兼容页**：`section.fix` 和 10 个不再引用的 `missing.*` 语言键已删除；`missing.iris`（光影页还在用）和 `missing.need`（置灰提示行）保留。

验证：打开模组设置，通用页第一行是「模组」小节；玩法页「装备」小节里有副手火把；兼容页只剩装了的模组对应的折叠组，展开后各项功能照旧。

***

# V0.31.0 (2026-11-29)

**配置页：「游戏性」页里折叠的两组（自由相机、战斗）挪到页首**\
Full Changelog (相对于 0.30.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.30.0...v0.31.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.30.0...v0.31.0)

## 🛠️ 配置页布局

- **折叠组置顶**：「游戏性」页现在的顺序是「自由相机（折叠）→ 战斗（折叠）→ 移动 → 建造 → 外观」。之前自由相机夹在移动前面、战斗排在外观后面，想调近战辅助瞄准得先滚过一屏小开关。
- **为什么**：折叠组是这一页里项最多、最像个「大项」的东西，放在页首一眼能看见它在这页；三个平铺小节每个只有一两项，排在后面不碍事。
- **验证**：打开配置页切到「游戏性」，第一行应是折叠的「自由相机」，第二行是折叠的「战斗」，再往下才是移动、建造、外观。

# V0.30.0 (2026-11-29)

**配置页：近战辅助瞄准的六项合并为默认折叠的一组，缩短「游戏性」页**\
Full Changelog (相对于 0.29.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.29.0...v0.30.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.29.0...v0.30.0)

## 🛠️ 配置页布局

- **背景**：近战辅助瞄准一路加到六项（开关、角度、范围、穿墙、跟 Punchy、对全部生物），「游戏性」页被撑得很长。
  自由相机那组早就用默认折叠的子分类收着，这里照样处理。
- **做法**：`buildCombat` 从「小标题 + 六个平铺条目」改成 `startSubCategory(...).setExpanded(false)`，六项全部挪进去。
  规则定为：一个项目的配置项超过 3 个就折叠，3 个以内照旧平铺（建造 2 项、移动 1 项不动）。
- **验证**：编译通过；进游戏打开配置页，「游戏性」页只多出一行「战斗」，点开后才展开六项。

***

# V0.29.0 (2026-11-29)

**近战辅助瞄准：新增「对所有生物生效」开关**\
Full Changelog (相对于 0.28.1): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.28.1...v0.29.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.28.1...v0.29.0)

## ✨ 对所有生物生效

- **背景**：近战辅助瞄准默认只打怪物和正盯着玩家的生物，这是为了准星没对准时也不误伤宠物、村民。
  但有时候就是想一刀扫羊圈、清鸡舍，这时「防误伤」反而碍事。
- **做法**：`MeleeTargetFinder.Parameters` 加 `targetAllMobs`，`coarsePass` 里开着时跳过敌对关系过滤，
  只保留「能被攻击 + 不是自己 + 不是自己骑着的坐骑」。配置键 `meleeAssistAllMobs`，默认关，
  界面在「游戏性 → 战斗」页，串总开关和近战辅助瞄准。
- **验证**：编译通过；进游戏开着开关，拿剑对着牛/羊/村民准星偏一点左键能打中；关掉后它们不再被锁定。

***

# V0.28.1 (2026-11-29)

**修复近战辅助瞄准对剑、斧等常规武器完全不生效**\
Full Changelog (相对于 0.28.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.28.0...v0.28.1](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.28.0...v0.28.1)

## 🐛 修复

- **近战辅助瞄准开着也打不到人**：之前把「近战武器」定义成「带 `minecraft:weapon` 组件、且每次攻击耐久消耗大于 1」，
  但 26.3 里这个组件只挂在重锤和三叉戟上，而且耐久消耗都是 1；剑、斧这些常规武器根本没有这个组件。
  结果判定对所有物品都不成立，辅助瞄准从不触发，Punchy Moves 联动也就没机会跑。
- **现在的判定**：物品装在主手时的攻击伤害高于空手（1.0）就算近战武器。剑、斧、重锤、三叉戟和模组武器都能过，
  镐、铲、锄的攻击伤害和空手一样是 1，仍然不会被当成武器。
- **验证**：编译通过；进游戏开着近战辅助瞄准，持剑准星偏离怪物也能打中，持镐则不会抢目标。

***

# V0.28.0 (2026-11-29)

**近战辅助瞄准：按 Punchy Moves 正在播的攻击动画选拼击形状**\
Full Changelog (相对于 0.27.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.27.0...v0.28.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.27.0...v0.28.0)

## ✨ 按 Punchy Moves 动作选拼击形状

- **背景**：0.27.0 的近战辅助瞄准只会用「横扫带」一种形状，竖劈门板、直刺方盒虽然写了，但没有调用方。
  空悦想按 Punchy Moves 正在播的动作来选：矛/三叉戟突刺就该是窄而深的直刺盒，斧/锤下劈就该是竖劈带。
- **做法**：Punchy Moves 是闭源模组，公开接口 `AnimationIntent.query` 只能答「特殊动作 / 基础移动」，
  分不出横扫还是突刺；当前动画片段藏在 `LocomotionController` 的私有攻击层里。所以新类
  `PunchyMoveShape` 全程走反射（不引它的类、不加编译期依赖）：读 `PlayerAnimationEngine.PLAYERS` →
  玩家状态 → `controller` → `swordAttack / spearAttack / tridentAttack / toolSwing / punch` 各层的 `clip`，
  取到动画名后按关键字分类：`spear / trident / lunge / stab / thrust` → 直刺盒，
  `axe / mace / hammer / chop / overhead / slam / vertical` → 竖劈带，其余 → 横扫带。
- **时序**：Punchy Moves 在 `Minecraft.startAttack` 里只是登记一次主手动作，动画片段要等它自己的 tick
  才开始播，所以攻击瞬间读到的是**上一刀**的动画名。按武器类别选拼击形状时这个偏差不要紧
  （同一把武器的动画名前缀一样），第一刀读不到片段，直接用默认横扫带。
- **回退**：没装 Punchy Moves、反射链任何一环断掉（类名/字段名改了）、当前没有攻击片段 —— 一律退回横扫带，
  不抛异常、不刷日志，游戏不会因此崩溃。配置界面在未安装时把开关置灰。
- **开关**：`meleeAssistFollowPunchy`，默认开，串总开关和近战辅助瞄准。配置「游戏性 → 战斗」页。
- **验证**：编译通过；进游戏开着近战辅助瞄准，持矛/三叉戟时准星偏离目标也能直刺命中，持斧时竖劈范围变大、
  横向变窄；关掉本开关后所有武器都回到横扫带。

***

# V0.27.0 (2026-11-29)

**近战辅助瞄准：准星不用压在怪身上也能打到挥击范围内的目标**\
Full Changelog (相对于 0.26.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.26.0...v0.27.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.26.0...v0.27.0)

## ✨ 近战辅助瞄准

- **背景**：原版近战只认准星正对着的那一个实体，准星偏一点就挥空，还要吃 10 tick 的 `missTime` 惩罚。
  BetterCombat 的做法是拿武器形状（横扫带、竖劈门板、直刺方盒）当碰撞盒，配合扇形角度、距离和遮挡判定，
  把挥击范围内的敌对实体全部找出来，根本不看准星。
- **做法**：`feature/melee/` 下按算法思路重写了这套命中几何（带方向的碰撞盒 + 分离轴相交测试、扇形角度、
  距离用「点到碰撞箱」而非中心点、方块遮挡射线），**没有复制 BetterCombat 源码**（它是 All Rights Reserved）。
  挂载点是 `Minecraft.startAttack` 的 HEAD：开着功能、主手是近战武器、准星没压在实体上时，
  算出最靠近视线的目标，把 `hitResult` 临时换成它再走原版流程 —— 攻击包、挥手动画、蓄力都是原版那一套，
  服务端看到的和普通攻击没区别。准星已经压在实体上时完全不插手。
- **不误伤**：非准星目标只放行「怪物」和「正把玩家当攻击目标的生物」，宠物、村民、队友一律不碰；
  准星压在方块上且正在挖掘时也不抢。
- **开关**：默认关。配置「游戏性 → 战斗」页：总开关、角度（30~360 度，默认 120）、距离（2~6 格，默认 3）、
  隔墙锁定（默认关）。运行时随时可改，不用重启。
- **范围说明**：这次只移植了命中几何。BetterCombat 的长按连击、前摇、服务端多目标包都没有搬，
  所以还是「点一下打一下」，没有任何服务端校验方面的变化。
- **验证**：编译通过；进游戏开着功能，准星偏离僵尸半个身位左键能打中；准星压在村民/牛身上左键照常（原版行为）；关掉功能恢复原版。

***

# V0.26.0 (2026-11-28)

**清理 Punchy 黑名单里属于未安装模组的失效条目**\
Full Changelog (相对于 0.25.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.25.0...v0.26.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.25.0...v0.26.0)

## ✨ Punchy 黑名单剪枝

- **背景**：Punchy 的物品黑名单有 137 条，其中 70 条属于整合包没装的模组（superbwarfare、cgs、
  lrtactical、powergrid、createdieselgenerators、simulated、exposure），永远匹配不到任何物品。
  但 `findBlacklistMatch` 每帧都把整张表线性扫一遍、双持时主副手各扫一次，命中的条目还要再查
  一次 map。这些死条目纯属白烧 CPU，而渲染线程本来就是这台机器的瓶颈。
- **做法**：混入 `PunchyConfig.sanitize` 的 HEAD，在 Punchy 自己的归一化/去重之前，按条目的命名空间
  过滤掉宿主未安装的条目；`minecraft` 恒视为已安装，带通配符的条目一律保留（宁可少删不可误删）。
  删除后 Punchy 自己会重建 `blacklistApplyDualHanded`，孤儿键自动消失。
- **开关**：`punchyBlacklistPrune`，默认开；配置界面在「修复」页，Punchy 未安装时置灰。
  关掉即恢复 Punchy 原行为。重启游戏生效。

***

# V0.25.0 (2026-11-28)

**摘除 Sodium 的 NVIDIA 线程优化屏蔽；TaCZ 弹药按型号计 EMC、堆叠可接管；Xaero 路径点按维度登记**\
Full Changelog (相对于 0.24.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.24.0...v0.25.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.24.0...v0.25.0)

## ✨ Sodium NVIDIA workaround 摘除

- **背景**：Sodium 只要检测到 NVIDIA 卡就无条件启用 `NVIDIA_THREADED_OPTIMIZATIONS_BROKEN`，
  用 `GL_DEBUG_OUTPUT_SYNCHRONOUS` 强制驱动单线程提交 GL 命令，还伪装进程命令行让驱动
  套用 Minecraft 负优化档案。它防的崩溃 bug（sodium#1486）只存在于 526.47 ≤ 驱动 < 536.23，
  新驱动早已修复，这层限制在渲染线程 CPU 吃紧的整合包里是白付的帧率代价。
- **做法**：两个混入分别让 `Workarounds.isWorkaroundEnabled` 对该项返回 false（挡住
  GL_DEBUG_OUTPUT_SYNCHRONOUS），并取消 `NvidiaWorkarounds.applyEnvironmentChanges`
  （不做命令行伪装）。其它 workaround（AMD / Intel）一律不碰。
- **开关**：配置「模组修复」页新增「摘除 Sodium 的 NVIDIA 线程优化屏蔽」，默认开；
  关掉即回退 Sodium 原行为。重启游戏生效。没装 Sodium 时置灰并说明。
- **性质**：性能实验，不保证提速；出现画面异常或崩溃就关掉回退。

## ✨ TaCZ 弹药：按型号计 EMC + 堆叠上限接管

- **按型号计 EMC**：旧的统一 32 写死值删掉，改由配方映射器读 GunSmithTable 配方逐型号
  计价，贵的弹药 EMC 就高，便宜的就低；配方里缺材料时跳过该配方，防止算出 0 成本。
- **堆叠上限**：默认接管为 99 发/格（原版 16 太小），可在配置里调 1~99；关掉接管即回
  TaCZ 原行为。上限 99 是原版 `max_stack_size` 数据组件的硬限制，再大存不进物品。
- **开关**：配置「模组修复」页新增「弹药按型号计 EMC」「接管弹药堆叠上限」「弹药堆叠
  上限」三条，没装对应前置时置灰。

## ✨ Xaero 路径点：按维度登记 + 接管范围可配

- **维度隔离**：同坐标不同维度的路径点不再互相误命中；登记键带上维度，旧记录按「任意
  维度」兼容。`/sjwp` 优先当前维度，跨维度直接传送过去，目标维度未加载会明确报错。
- **接管 Xaero 自带传送**：接管开启时小地图路径点的传送按钮走 `/sjwp`（只改内存里的
  命令模板，不动 Xaero 磁盘配置）。
- **范围开关**：新增「路径点功能范围」：从不 / 仅多人游戏 / 总是（默认仅多人）。关闭
  接管时普通玩家不再登记/传送，单人游戏或 OP 仍可用。

***

# V0.24.0 (2026-11-27)

**能力图腾可以换成经验瓶：图腾单独放进工作台，按 EA 的经验折算生成一瓶可投掷的经验**\
Full Changelog (相对于 0.23.8): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.8...v0.24.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.8...v0.24.0)

## ✨ 图腾 → 经验瓶

- **合成方式**：一张能力图腾**单独**放进工作台即可回收，和 EA 自己的回收配方同一套手感。
  放别的材料在旁边不会误触。
- **经验口径**：直接用 EA 的 `getExperience`（`xpPerLevelScaled × level`），也就是玩家在
  EA 界面里退回能力能拿到的那个数，不做另一套换算。
- **转换比例可配**：服务端配置里的百分比，默认 100%（等价回收），范围 1%~1000%。
- **为什么要有自己的瓶子**：原版经验瓶不存经验量，投掷时固定给 3~11 点，比例没有落脚点。
  这里注册了 `spacejoy_mod:ability_experience_bottle`，经验量存在自定义数据组件里，
  右键当场开瓶发经验球，音效与统计沿用原版。
- **界面**：ModMenu 配置页「图腾回收」小节，开关 + 比例滑块；没装 EA 时置灰并说明原因。

## 🛠️ 其它

- 0 经验的图腾（没写能力数据）不产生合成结果，避免刷出空瓶子。

***

# V0.23.8 (2026-11-18)

**回退全部光影修复（OIT 方向也无效），问题另行排查**\
Full Changelog (相对于 0.23.7): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.7...v0.23.8](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.7...v0.23.8)

## ⏪ 回退

撤掉 0.23.0 ~ 0.23.7 期间所有 Unbound 光影相关的修复代码：

- `UnboundFieldPipelineCompat` / `UnboundFieldPipelineMixin`（拦 `RenderCompat.built`，跳过 7 条发光管线）
- `UnboundOitCompat` / `UnboundOitMixin`（关掉 OIT，改走普通透明）
- 对应的两个开关、界面条目、语言键、mixin 配置

保留：Unbound Create 兼容配方修复、Create 同步数据 NPE 防护、EMC 兼容（含 TaCZ 子弹）。

## 📝 保留的重要修正

**0.23.7 的 `fabric.mod.json` 修复保留** —— 那条 `Unsupported root entry "projecte:recipe_type_mappers"`
是真实存在的错误（顶层 key 不允许带冒号），已挪进 `custom` 段。它可能影响到 EMC 映射器能否加载。

## 🔍 后续排查方向（尚未验证）

查到一个**不需要改模组**的验证手段：**MC 26.3 的 OIT 有调试开关 `F3 + X`**。
如果游戏里按 `F3 + X` 关掉 OIT 后花屏消失，就能确认 OIT 是元凶；如果没变化，说明
OIT 假设也不成立，得换方向。这比继续改代码快得多。

来源：<https://syntaxmine.com/articles/oit-transparency-minecraft-26-3>

<!-- @format -->

# CHANGELOG

***
