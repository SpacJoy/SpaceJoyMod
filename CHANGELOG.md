<!-- @format -->

# CHANGELOG

***

# V0.22.0 (2026-11-18)

**修 Create 的掉落物空指针崩溃，补全 Unbound 建筑方块的 EMC，并移除 TaCZ 的 EMC 种子值**\
Full Changelog (相对于 0.21.0): [https://github.com/SpacJoy/SpaceJoyMod/compare/v0.21.0...v0.22.0](https://github.com/SpacJoy/SpaceJoyMod/compare/v0.21.0...v0.22.0)

## 🐛 修复 Create 掉落物崩溃

- **症状**：创造模式物品栏翻到 Unbound 页签时游戏崩，崩溃报告 `Ticking entity` + `NullPointerException: Cannot invoke "EntityDataAccessor.id()" because "accessor" is null`，实体是**一只鸡**，正在掉羽毛
- **根因**：Create 的 `MixinEntity#captureDrops` 包了 `Entity#spawnAtLocation`，对掉落物品的实体无条件调 `CRUSH_DROP.get(this)` / `CAPTURE_DROPS.get(this)`。但 `Entry#get` 内部的 `get` 字段初值是 null，**只在 `Entry#add` 被调用后才赋值**，而 `add` 只在该实体构建自己的 SynchedEntityData 时才走。原版的鸡不在 Create 的注册表里 → 字段永远是 null → NPE
- **为什么看起来像翻物品栏引起**：创造模式物品栏会让大量实体区块保持加载并 tick，鸡刚好在此时下蛋/掉羽毛。真正触发的是**任意实体的掉落时机**，与物品栏没有因果关系
- **修法**：在 `get` 的 HEAD 判空，未初始化时返回该条目自己的默认值。**不能返回 null**——调用方紧接着把返回值当 `Boolean` 拆箱，返回 null 只是把一个 NPE 换成另一个。返回默认值后 `CRUSH_DROP.get(e)` 得 `false`、`CAPTURE_DROPS.get(e)` 得 `Optional.empty()`，语义正好等于「这个实体没有采集需求」

## ✨ 补全 Unbound 建筑方块的 EMC

- **637 个方块拿到了值**：这些地牢/星球结构方块既没有配方、也只掉自己，ProjectEF 的配方图完全推不出来
- **按后缀族定价**：一个地牢的 9 个变体材质相同，共享同一个基准——bricks/tiles/pillar 64、cracked/loose/fragile 48、lamp 96、crystal 512。植物类压到 8（原版花是 16），外星冰 16（原版冰 1、蓝冰 9）
- **矿石方块刻意排除**：ProjectEF 的 `OreBlacklistMapper` 会把 `c:ores` 里的东西全部置 0，在那里塞种子值等于白写（还会让人误以为生效了）

## 🛠️ 移除 TaCZ 的 EMC

- 按用户要求不再给 TaCZ 任何 EMC 值。子弹是**一个物品**（`tacz:ammo`）+ 数据组件区分型号，ProjectEF 按物品给值，同一物品不可能有多个 EMC——给一个「代表值」既不准也没有意义，任何一颗子弹都能换成那个价

<!-- @format -->

# CHANGELOG

***
