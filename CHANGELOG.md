<!-- @format -->

# CHANGELOG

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
