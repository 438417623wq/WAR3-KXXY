# 战役闪退根因清单（0.2.2-dev 修复轮）

日期：2026-12-01。工程：`E:\deepseek-harness\WAR3\warsmash`。验收素材：`E:\deepseek-harness\WAR3\war3data`（只读，未修改）。

本文只记录**有日志/脚本证据**的崩溃根因与对应修复。桌面批测工具：`diagnostics/campaign-crash/run_campaign_batch.py`，每图跑到 300 tick 后强制截图退出（`-Dwarsmash.probe.snapshotTicks=300 -Dwarsmash.probe.exitAtSnapshot=true`，Storm MPQ 后端）。

## 回归轮次

| 轮次    | 输出目录                      | 结果                   | 说明                                        |
| ----- | ------------------------- | -------------------- | ----------------------------------------- |
| 修复前基线 | `batch/`                  | 29 PASS / 24 CRASH   | 已修复的 `Preloader()` 重放问题之后的批次              |
| r2    | `batch-r2/`               | 43 PASS / 10 CRASH   | 加入触发器内联执行（`Trigger.java`）与 `ForGroup` 快照后 |
| r3–r6 | `batch-r3/` … `batch-r6/` | 逐项复测失败图              | 每修一类根因即复测                                 |
| final | `batch-final/`            | 见该目录 `results.jsonl` | 最终二进制，全量 53 图                             |

## 根因 1：触发器 action 被排队而非内联执行（r2 之前，约占 24 个 CRASH）

- 现象：`Cannot invoke "...CUnit.setPaused(boolean)" because "unit" is null`，栈顶为 `PauseUnitBJ(Scripts\Blizzard.j:3589)` → `Trig_Intro_Setup_Actions` / `Trig_Intro_Cinematic_Q`。
- 根因：`jassparser` 的 `Trigger.JassThreadActionFunc` 把 action 作为**独立线程排队**，`ConditionalTriggerExecute` 立即返回。地图初始化是按嵌套顺序依赖的：`Init_02_Units` → `Load_Heroes` → 过场队列。action 被排队后过场先跑，英雄尚未创建，于是 `udg_*` 仍是 null。
- 修复：`jassparser/src/com/etheller/interpreter/ast/scope/trigger/Trigger.java` 改为同步运行到 action 完成（与原生 `TriggerExecute` 语义一致），仅当 action 主动休眠（`TriggerSleepAction`）才回到队列。
- 附带修复：`ForGroup` 遍历时复制快照（`Jass2.java`），消除 `ConcurrentModificationException`。

## 根因 2：原生函数对空句柄不容错（r2 的 10 个 CRASH，全部属于此类）

War3 原生函数对**空句柄是合法输入**：`PauseUnit(null, false)`、`SetItemPosition(null, x, y)`、`DestructableRestoreLife(null, ...)` 在原版里都是空操作，`GetWidgetX(null)` 返回 0。本移植版多处直接解引用，把"地图脚本合法传入 null"变成 Java NPE。

这不是"吞异常"：地图脚本自己就会显式把变量置空。证据（`Maps\FrozenThrone\Campaign\OrcX03a.w3x` 的 `war3map.j`，第 2539 行起）：

```jass
function Trig_Cinematics_Prep_Heroes_Actions takes nothing returns nothing
    if ( Trig_Cinematics_Prep_Heroes_Func002C() ) then
        set udg_CinematicRexxar = udg_Rexxar
        ...
    else
        set udg_CinematicRexxar = null      // 英雄不在场时，脚本主动置空
    endif
    ...
endfunction
```

紧接着第 2610 行：`call PauseUnitBJ( false, udg_CinematicRexxar )`。原版对这个组合不做任何事；我们则抛 NPE。

| #  | 崩溃点（native）                                                                                       | 触发地图                                | 修复位置                                                   |
| -- | ------------------------------------------------------------------------------------------------- | ----------------------------------- | ------------------------------------------------------ |
| 1  | `PauseUnit(null)`                                                                                 | OrcX02, OrcX02_02, OrcX03a, OrcX03b | `Jass2.java` `createNative("PauseUnit")`               |
| 2  | `SetItemPosition(null)`                                                                           | NightElfX07, NightElfX08, OrcX02_03 | `Jass2.java` `createNative("SetItemPosition")`         |
| 3  | `SetItemInvulnerable(null)`                                                                       | UndeadX07b                          | `Jass2.java` `createNative("SetItemInvulnerable")`     |
| 4  | `DestructableRestoreLife(null)`                                                                   | UndeadX07a                          | `Jass2.java` `createNative("DestructableRestoreLife")` |
| 5  | `SetPlayerAlliance(null, ...)`（`Player(16..23)` 为 null）                                           | UndeadX07c                          | `Jass2.java` `createNative("SetPlayerAlliance")`       |
| 6  | `GetWidgetX/Y(null)`、`GetDestructableX/Y(null)`                                                   | UndeadX07c                          | `Jass2.java` 同名 native                                 |
| 7  | `GetItemX/GetItemY(null)`                                                                         | 预防性                                 | `Jass2.java` 同名 native                                 |
| 8  | `KillDestructable(null)`、`RemoveDestructable(null)`、`SetItemDropOnDeath/Droppable/Pawnable(null)` | 预防性                                 | `Jass2.java` 同名 native                                 |
| 9  | `SetDestructableAnimation` 的 render peer 为 null                                                   | UndeadX07c                          | `Jass2.java`                                           |
| 10 | `SetItemInvulnerableBJ` 传入 `UnitItemInSlot` 的空结果                                                  | UndeadX07b                          | 同 3                                                    |

统一写法沿用仓库既有约定（`Jass2.nullable(...)` + 显式空值分支，全仓已有 500+ 处在用）。

## 根因 3：缺失 native `CreateDeadDestructable`

- 现象：`UndeadX07a` 的电梯房间初始化崩溃在 `DestructableRestoreLife`。
- 日志证据：`batch-r2/UndeadX07a.log:3051`
  ```
  Call to native function that was declared but had no native implementation: CreateDeadDestructable
  ```
- 链路：`common.j` 声明了该函数，引擎未注册，解释器兜底返回 null → `Blizzard.j:3909` 认为"已创建"→ `Blizzard.j:3926` `DestructableRestoreLife(blocker, ...)` 收到 null。副作用是**电梯路径阻断物根本没有生成**（不是纯粹的画面问题）。
- 修复：`Jass2.java` 注册 `CreateDeadDestructable` 与 `CreateDeadDestructableZ`，复用 `CSimulation.createDestructable/createDestructableZ`，创建后 `setLife(..., 0f)`。

## 根因 4：过场头像数据为空（2 处，都在 `MeleeUI`）

| 崩溃点                                                        | 栈                                                                            | 修复                                                                 |
| ---------------------------------------------------------- | ---------------------------------------------------------------------------- | ------------------------------------------------------------------ |
| `RenderUnitType.getRequiredAnimationNames()` 为 null 时仍被解引用 | `MeleeUI.setCinematicScene` → `CinematicPortrait.setCinematicTalkingHead`    | `setCinematicScene` 里两处取值都按 null 处理                                |
| `EnumSet.addAll(null)`                                     | `CinematicPortrait.update` / `talk`（`recycleSet.addAll(this.secondaryTags)`） | `setCinematicTalkingHead` 赋值时把 null 归一为空 `EnumSet`，`talk()` 再加一层判空 |

- 触发地图：OrcX02_03。
- 语义：过场对话指定了一个本构建没有数据记录的 portrait id（多张战役图都有）。原版本应只显示字幕、不显示头像。

## 未修复的相关限制（不得算作已验收）

- **跨关战役缓存（game cache）未实现**：`InitGameCache` / `StoreUnit` / `RestoreUnit` 未注册。NightElfX07/X08 的 `RestoreUnitLocFacingAngleBJ("Tyrande","FinalX", ...)` 必然返回 null，因此**第 7/8 章的 Tyrande 不会出现，其携带的 6 件物品也不会被摆放**。现在这些图不再崩溃，但内容缺失是真实存在的差异。
- **玩家槽 16 vs 原版 24**：`bj_MAX_PLAYER_SLOTS` 为 24，`Player(16..23)` 在本构建返回 null。已按"跳过该对"处理，但依赖 17–24 号槽的地图仍会缺内容。
- 上述两条已写入 `ANDROID_NATIVE_DELIVERY.md` 的限制清单。


## 补充：本轮新发现但未修复的画面问题（2026-12-01 晚）

### 小地图/主视图揭示范围不足

- 探针（`-Dwarsmash.diag.fog -Dwarsmash.diag.probe`）在 `NightElfX01` 的 tick 1256 / 3234 / 3831 / 4730 / 6256 上一致输出：
  `fogCounts=visible=94,fogged=715,masked=11704`（总计 12513 格）、`fogModifiers=beforeUnits=0 afterUnits=0 []`、`radiusCalls=0`。
- 为定位而加的 `[War3FogDiag]` 探针（同时打印 `CreateFogModifierRadiusLoc` 与 `FogModifierStart`）在 3831 tick 内只输出 **1 行**：初始化整图 MASKED 的那次 `FogModifierStart`。**`CreateFogModifierRadiusLoc` 一次都没有被调用**。
- 该调用位于 `war3map.j` 的 `Trig_Harbor_Cleanup_Actions`（`CreateFogModifierRadiusLocBJ(true, udg_AP1_Player, FOG_OF_WAR_VISIBLE, GetRectCenter(gg_rct_Visibility_Harbor01), 3000.00)`）。同一函数此前的 `SelectGroupBJ` 已产生 `Selecting a unit at …` 输出，说明函数确实执行过；之后再无任何输出、也无异常栈。
- 结论：**小地图"几乎全黑"的直接原因是迷雾数据本身几乎全为 MASKED**，而不是 UI 绘制坏了。绘制链路本身是通的：`war3mapMap.blp` 经 `ImageIO` 解码为 256×256、亮像素 73.09%（`MinimapAlphaProbe` / `MinimapBlpProbe`），小地图上的单位图标按坐标正确落点。桌面近战图 `(2)EchoIsles.w3x` 的对局态截图里同样能看到"控制台 + 小地图 + 单位图标"，只是同样被迷雾覆盖。

### 桌面 tick 4500 之后整屏全黑

| tick | 帧缓冲 RGB extrema | 相机 | 备注 |
|---|---|---|---|
| 700 | (0,255) 全通道 | (-2839,-6452) → 后移至 (2041,-7739) | 正常 |
| 1200 | (0,255) | (2041,-7739,1525) | 正常，过场字幕 |
| 3000 | (0,255) | 同上 | 正常，**控制台已显示**、英雄头像与属性可见 |
| 4500 | (0,0) 全 0 | 同上 | 全黑 |
| 6000 | (0,0) 全 0 | 同上 | 全黑 |

期间 `terrainLightCount`、`fogCounts`、`camera` 均未变化，日志无异常。真机同一张图在 tick≈4000 仍能正常出图（`46-ingame-023.png`），未复现；但时间窗接近，需要在真机上继续观察更长时间。

### 过场淡入淡出无效

日志统计（单图 6000 tick）：`SetCineFilterTexture/TexMapFlags/StartUV/EndUV/StartColor/EndColor/Duration` 各 4 次、`DisplayCineFilter` 6 次命中 "Call to native function that was declared but had no native implementation"，即 `CinematicFadeBJ` 在本引擎里完全是空操作。
