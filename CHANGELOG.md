<!-- @format -->

# CHANGELOG

***

# V0.23.6 (2026-11-18)

**换方向修光影花屏：问题在 OIT 透明通道，不在 Iris 映射**\
Full Changelog (相对于 0.23.5): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.5...v0.23.6](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.5...v0.23.6)

## 🔍 之前为什么一直修不好

前四版都在改 **Iris 的 shader 映射**（`built` / `assign` / `PROGRAMS`），但诊断日志证明：
41 条 unbound 管线都正常走完了 `built`，`field_glow`/`field_tint` 也被成功拦下，
**7 条 `fine` 匹配全部消失** —— 可画面照样花。

因为 **Iris 映射根本不是这条路径**。真正的原因是 MC 26.3 的 `RenderSetup` 里有两套独立管线：

```java
final RenderPipeline pipeline;        // 普通管线，Iris 会劫持
final OitPipelineSet oitPipelineSet;  // OIT 管线集，Iris 完全不碰
```

**全包搜索确认 Iris 没有任何 OIT 适配**（`OitPipelineSet`/`OitStage` 只在 sodium 区块渲染和
粒子引擎的 mixin 里各出现一次，与此无关）。而 Unbound 的特效全都挂了 OIT：
`field_glow`→`OIT_ENERGY_SWIRL`、`field_tint`→`OIT_EYES`，`ray_*`/`boss_beam_*` 同理。

OIT 的 accumulate 阶段会往多个渲染目标写数据，光影包接管帧缓冲后不知道这些附加目标存在，
读到的是未初始化内容 —— 就是屏幕上那些彩色放射条纹。

## ✅ 这个假设能解释所有现象

- **特定角度才出现**：OIT 依赖 depth bounds 阶段，视角变了深度关系就变
- **拿在手上稳定出现**：手持渲染走独立 pass，OIT 状态固定
- **外太空/其他星球正常**：那些维度没有光影生效，OIT 按原版跑
- **换任何光影包都一样**：与具体包无关，是通用冲突

## ✨ 修法

在 `RenderKind.Builder#build()` 的 HEAD 把 `oit` 字段改成 `Oit.NONE`。
`NONE` 在 `build()` 里走 `default` 分支（不调 `setOitPipelines`），产出的 `RenderType`
天然是「无 OIT」的普通透明类型。

选这个注入点的理由：它是所有自定义 `RenderType` 的唯一出口（力场/射线/光束/天空全走它），
一处覆盖全部；签名 `()Lnet/minecraft/client/renderer/rendertype/RenderType;`
不含任何 Unbound 类型，不会有之前 `RenderCompat$Program` 那种描述符对不上的问题。

## 🛠️ 顺带

- `UnboundFieldPipelineCompat` 的诊断日志收回 `debug` 级别（之前为了排查提到了 `info`，会刷屏）
- OIT 修复的日志保留 `info`，方便下次确认它有没有生效

<!-- @format -->

# CHANGELOG

***
