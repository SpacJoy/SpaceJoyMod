<!-- @format -->

# CHANGELOG

***

# V0.23.1 (2026-11-18)

**修正 0.23.0 的力场光影修复：改用拦截 assign 而不是改写 final 字段**\
Full Changelog (相对于 0.23.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.0...v0.23.1](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.0...v0.23.1)

## 🐛 修复 0.23.0 的实现错误

- **0.23.0 的做法跑不通**：那一版反射改写 `RenderCompat.PROGRAMS`，运行时抛
  `IllegalAccessException: Can not set static final java.util.Map field ... PROGRAMS to java.util.HashMap`。
  那个字段是 `static final`，`setAccessible(true)` 只绕访问权限、**绕不过 final**，
  现代 JVM 不允许反射改写 final 静态字段
- **改为拦截下游**：`RenderCompat.assign(Identifier, Object, Program)` 是 Unbound 唯一
  「把自定义管线交给 Iris」的出口。在它的 HEAD 对 `field_glow` / `field_tint` 直接取消，
  效果等价于登记成 `Program.NONE`（不映射、走原版渲染），但不碰任何 final 状态
- 这比改表更干净：`built(...)` 里往 `ASSIGNED` 登记那一步照常发生，
  Unbound 自己的逻辑不会察觉异常

## ℹ️ 根因回顾（与 0.23.0 相同，结论未变）

- 日志里 `Found fine program match for unbound:pipeline/field_glow: ENTITIES_EYES_TRANS`
  不是错误，`fine` 是 Iris `findBestMatch` 里**最高**一档，说明 shader 选对了
- 真问题是**混合状态叠加**：`field_glow` 自带 `BlendMode.LIGHTNING` 加色混合，
  Iris 的 `entities_eyes_trans` 又自带一层混合与 alpha 处理，两层作用于同一段顶点数据，
  加色被放大就炸成彩虹条纹

<!-- @format -->

# CHANGELOG

***
