<!-- @format -->

# CHANGELOG

***

# V0.23.0 (2026-11-18)

**修 Unbound 力场在开光影时炸成彩虹条纹，并恢复 TaCZ 子弹的 EMC**\
Full Changelog (相对于 0.22.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.22.0...v0.23.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.22.0...v0.23.0)

## 🐛 修复 Unbound 力场在光影下花屏

- **症状**：开光影后，飞船力场光柱（拿在手上或放在地上远处看）炸成粉紫/绿色放射状条纹并伴随白爆；关掉光影完全正常
- **根因**：Unbound 的 `field_glow` 用 `BlendMode.LIGHTNING`（加色混合）+ `ALPHA_CUTOUT=0.02`，`field_tint` 用 `ALPHA_CUTOUT=0.004`。它把这两条登记成 `Program.EMISSIVE_ENTITIES`，光影下由 Iris 的 `ShaderKey.findBestMatch` 解析成 `ENTITIES_EYES_TRANS`
- **日志里的 `Found fine program match` 不是错误**：`fine` 是 `findBestMatch` 里**最高**一档（program + vertexFormat + alphaTest 三项全中），说明 shader 选对了。问题是状态冲突——Iris 的 `entities_eyes_trans` 自带混合与 alpha 处理，而 Unbound 管线声明里已经带了 `LIGHTNING` 加色混合，**两层混合叠加**就炸了
- **修法**：光影下把这两条管线改成 `Program.NONE`（不做 Iris 映射、走原版管线）。**这不是自创用法**——Unbound 自己就把 `NONE` 用在 `sky_canvas_behind`、`anomaly_sky_behind`、`field_glow_stored`、`field_tint_stored`、`cloud_veil` 上，都是「宁可不要光影效果也不要渲染错」的场合
- **实现细节**：`RenderCompat.PROGRAMS` 是 `Map.ofEntries` 建的**不可变** map，直接 `put` 会抛 `UnsupportedOperationException`，所以反射取出整个字段、复制成 `HashMap`、改完再整体写回。注入点选 `RenderCompat.built` 的 HEAD——那时静态块一定已跑完
- **代价**：光影下力场不再受光影包光照/泛光影响，显示 Unbound 自己的发光效果。相比糊成彩虹，这是明显更好的结果

## 🔧 恢复 TaCZ 子弹的 EMC

- TaCZ 的配方里**根本没有子弹这一项**（只有弹药盒、工作台、靶子这些），所以 ProjectEF 完全推不出来，不给种子值的话子弹会永远「无来源」
- 只给 `tacz:ammo` 一个代表值（32）。**枪、配件、工作台刻意不给**：它们同样是「一个物品 + 组件区分型号」，一旦给了值，任何一把枪都能换成任何另一把，会彻底破坏枪械获取难度

## ℹ️ 关于 ComplementaryUnbound 加载失败

- `ComplementaryUnbound_r5.9.3` 加载失败是**光影包自身的问题**：`deferred1.fsh` 编译报 `undefined variable "scm"/"samples"`，与当前 Iris 版本不兼容
- 这条**无法从模组侧修复**，需要等光影包更新或换用其它光影包。日志里的完整报错已确认是 `ShaderCompileException`，不是映射缺失

<!-- @format -->

# CHANGELOG

***
