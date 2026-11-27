<!-- @format -->

# CHANGELOG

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
