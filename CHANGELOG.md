<!-- @format -->

# CHANGELOG

***

# V0.23.5 (2026-11-18)

**重做 Unbound 光影修复：这次拦全 7 条管线（上版只拦了 2 条）**\
Full Changelog (相对于 0.23.4): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.4...v0.23.5](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.4...v0.23.5)

## 🐛 找到上版失败的真正原因

- **0.23.3 只拦了 `field_glow` / `field_tint` 两条**，但 Unbound 映射到 `EMISSIVE_ENTITIES` 的管线**共 7 条**：
  `boss_beam_glow` / `boss_beam_body` / `boss_beam_shade`、`ray_glow` / `ray_body`、`field_glow` / `field_tint`
  （反汇编 `RenderCompat` 静态块逐条核对）
- 漏掉的那批正是画面里最刺眼的：**`ray_*` 是飞船射线、`boss_beam_*` 是光束** —— 用户看到"拿在手上冒粉紫线条"就是它们
- 日志佐证：0.23.3 那次 `field_*` 的 `fine` 匹配确实消失了（拦截生效），但 `ray_glow` / `ray_body` /
  `boss_beam_*` 还在照常报 `Found fine program match`

## 🔍 关于 `fine` 档的正确理解（之前判断反了）

`ShaderKey.findBestMatch` 的档位从高到低：
`perfect`（program + format + alphaTest）> `okay`（program + format）>
**`fine`（只有 program，顶点格式对不上）** > `*decent*`（仅 program）

所以 `fine` **不是"很好"，而是"格式不匹配、只能硬套"**。同一次日志里 `space_sky` 报 `okay`（格式对）画面正常，
只有那 7 条报 `fine` —— 这就是花屏与正常的分界线。

## ✨ 修法

- 在 `RenderCompat.built(Identifier, Object)` 的 HEAD 拦，命中 7 条之一的就 `ci.cancel()`
- 为什么不用 `assign`：它的第三个参数是 `RenderCompat$Program`，本工程编译期拿不到该类型，
  只能写 `Object`，而 Mixin 要求参数类型精确匹配（0.23.1 就是这么失败的）
- 为什么去掉"是否开光影"的判断：`RenderCompat.shaders()` 的语义是"装了光影模组没"而非
  "此刻有包在用"，误判会直接让修复失效（0.23.2）。删掉无害 —— 没开光影时 `built` 内部本来就会跳过

<!-- @format -->

# CHANGELOG

***
