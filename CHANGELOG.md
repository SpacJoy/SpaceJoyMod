<!-- @format -->

# CHANGELOG

***

# V0.23.4 (2026-11-18)

**回退 Unbound 力场光影修复（三次尝试都无效，不含错误代码）**\
Full Changelog (相对于 0.23.3): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.3...v0.23.4](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.3...v0.23.4)

## ⏪ 回退

- **0.23.0 到 0.23.3 的力场光影修复整体撤掉**。那四版分别卡在：
  1. `0.23.0` 反射改写 `RenderCompat.PROGRAMS` → `IllegalAccessException`（该字段是 `static final`）
  2. `0.23.1` 改拦 `assign` → `InvalidInjectionException`（`RenderCompat$Program` 类型编译期拿不到，只能写 `Object`，描述符对不上）
  3. `0.23.2` 改回拦 `built` → 注入成功但无效果
  4. `0.23.3` 去掉前置条件 → 日志确认拦截生效（`跳过 pipeline/field_glow 的光影映射`），**画面仍然花屏**
- 保留正确的东西：Unbound Create 兼容配方修复、Create 同步数据 NPE 防护、EMC 兼容（含 TaCZ 子弹）全部不受影响

## 🔍 学到的（供后续再查时参考）

- **`Found fine program match` 不是"最佳匹配"**。Iris `ShaderKey.findBestMatch` 的档位从高到低是
  `perfect`（program + format + alphaTest 全中）> `okay`（program + format）>
  `fine`（**只有 program，顶点格式对不上**）> `*decent*`（仅 program）。
  `field_glow` / `field_tint` 拿到 `fine`，说明 **Iris 给它们配的 entity shader 顶点格式和
  Unbound 的 `DefaultVertexFormat.ENTITY` 不一致** —— 这才是花屏形态是"放射状错位"的原因
- **跳过 Unbound 自己的 `assign` 没用**：Iris 有 `findBestMatch` 兜底，没人主动登记时它照样会
  自动挑一个"差不多"的 shader 套上
- **真正的着力点应该是 Iris 侧**：`net.irisshaders.iris.pipeline.programs.ShaderKey.findBestMatch`
  是 `public static`，可以在那里对 `unbound:pipeline/field_*` 返回 null / 不套 shader，
  让它走原版管线。这条还没试过
- **`FieldCanvas.usable()` 在开光影时返回 false**，Unbound 自己就放弃了那条批量路径；
  花屏的是 `FieldPainter.submit()` 里走 `Draw.custom(PoseStack, RenderType, Geometry)` 的那条

<!-- @format -->

# CHANGELOG

***
