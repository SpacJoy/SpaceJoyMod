<!-- @format -->

# CHANGELOG

***

# V0.23.7 (2026-11-18)

**修掉一条一直存在的 mod json 非法条目 —— 它让 mixin 配置没能完整加载**\
Full Changelog (相对于 0.23.6): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.6...v0.23.7](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.23.6...v0.23.7)

## 🐛 根因

日志里一直有这条，我之前漏看了：

```
The mod "spacejoy_mod" contains invalid entries in its mod json:
- Unsupported root entry "projecte:recipe_type_mappers" at line 41 column 33
```

**Fabric 的 mod json 顶层 key 不允许带冒号**。这个 key 是给 ProjectEF 的
`AnnotationHelper` 读的，而它用的是 `FabricLoader` 的 `getCustomValue(key)` ——
读的正是 `fabric.mod.json` 的 `custom` 段，所以正确位置在 `custom` 里，不是顶层。

这条错误**从 0.22 加入 EMC 兼容时就已经存在**，一直让整个 mod json 非法。

## 为什么这解释了前面几版的行为飘忽

- 0.23.3：`[unbound-field]` 日志正常出现（拦截生效）
- 0.23.6：完全没有任何 `[unbound-field]` / `[unbound-oit]` 日志

配置完全相同、代码只多了一个混入，行为却完全不同 —— 因为 mod json 解析失败会影响
`mixins` 数组的处理，具体加载到哪一步是不确定的。

**顺带说明：EMC 映射器（`projecte:recipe_type_mappers`）很可能也一直没生效过** ——
那个 key 从来没被 Fabric 接受过。

## ✅ 修复

把它从顶层挪进 `custom` 段：

```json
"custom": {
  "projecte:recipe_type_mappers": [
    "net.spacejoy.mod.compat.emc.SpaceJoyRecipeTypeMapper"
  ]
}
```

<!-- @format -->

# CHANGELOG

***
