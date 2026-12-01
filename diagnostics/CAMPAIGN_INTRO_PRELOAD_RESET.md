# 战役地图进入崩溃：Preloader 重放全局初始化

日期：2026-12-01。范围：单人模式 → 战役 → 恐怖之潮 → 第一章（`Maps\FrozenThrone\Campaign\NightElfX01.w3x`，存于 `War3xLocal.mpq`）。症状：点击章节后在「载入中」阶段/进入后闪退，桌面与安卓表现一致。

![](assets/image-20261201-174121-11c3b509.jpg)

## 结论

`Preloader("Scripts\\NightElfX01.pld")` 在**已经运行中的** JASS 程序上再次执行了 `JassProgram.initialize()`。该方法会重放自动生成的 `{init-globals}` 函数，把**所有全局变量**重新赋值为 `globals` 块里的声明默认值。于是：

1. `main` → `InitBlizzard()` → `InitBlizzardGlobals()` 建好 `bj_FORCE_PLAYER[0..15]`；
2. `InitGlobals()` 把 `udg_APG1_Player = bj_FORCE_PLAYER[0]`（有效 force）；
3. 开场触发器第 3545 行 `Preloader(...)` → 全局初始化重放 → `udg_APG1_Player` 变回 typed null；
4. 第 3550 行 `CinematicModeBJ(true, udg_APG1_Player)` → `CinematicModeExBJ` 的 `IsPlayerInForce(GetLocalPlayer(), forForce)` 对 null 调 `List.contains` → 线程异常 → GL 线程 FATAL → 闪退。

## 证据链

| 观测               | 手段                                       | 结果                                                                                                                                                |
| ---------------- | ---------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| 崩溃栈              | 桌面 `-loadfile` + 安卓 logcat               | 完全一致：`CinematicModeExBJ(Blizzard.j:6526)` ← `CinematicModeBJ(6565)` ← `Trig_Intro_Cinematic_Q_Actions(war3map.j:3550)`，根因 `List.contains` on null |
| 实际使用的 Blizzard.j | 从三个 MPQ 各 dump 一份比对行号                    | 是 `war3patch.mpq` 的版本（`CinematicModeExBJ` 在 6501，`CinematicModeBJ` 在 6564），栈中 6565 正是其函数体                                                         |
| 传参来源             | `NightElfX01.war3map.j:760`              | `set udg_APG1_Player = bj_FORCE_PLAYER[0]`                                                                                                        |
| force 是否创建       | `CreateForce` 计数器                        | `createForceCalls=17`（16 槽 + 全玩家），说明 `InitBlizzardGlobals` 确实跑过                                                                                   |
| 数组读写是否同实例        | `ArrayJassValue` set/get 探针              | 同一实例，17 次 get 全部非 null                                                                                                                            |
| 全局是否被写对          | `GlobalAssignmentInstruction` 探针（id=899） | 四次写入：`null, null, force:[CPlayer@…], null` —— **正确赋值后又被写回 null**                                                                                  |
| 谁重置的             | `JassProgram.initialize` 调用栈             | 同一 scope@528671255 被 `Jass2.doPreloadScript` 二次 `initialize()`                                                                                    |

日志：`desktop-run/run6.log`（byName 与 id）、`run7.log`（四次 gassign）、`run8.log`（两次 initialize 调用栈）、`run9.log`（修复后）、`logcat-campaign-ok.txt`（真机）。

## 修复

- `JassProgram.initialize()` 拆成 `initialize()` / `initialize(boolean runGlobalsInitializer)`；只有冷启动才重放全局初始化。
- `Jass2.doPreloadScript` 改用 `initialize(false)`：预加载脚本只定义新解析到的函数，不动运行中的全局状态。
- `GlobalScope` 增加 `getGlobalsSectionCount()`；若预加载脚本自带 `globals` 块，打印明确告警（这种值不会被初始化，不静默放过）。
- `IsPlayerInForce` 对 null force 返回 false 并**只告警一次**（原版语义容错），不再让整条线程崩掉。

这是通用修复，不是给某张图打补丁：任何使用 `Preloader()` 的战役/自定义地图都会踩到同一路径。

## 验证

- 桌面：`RUN_300_TICKS`，退出码 0，无 JassException（`run9.log`）。
- 真机（2d77a485，APK versionCode 3 / 0.2.1-dev，PID 10604）：完整菜单路径点击后进入，`MAP_RUNNING frames=15000 tick=3675 units=134 fps≈91`，`FATAL EXCEPTION` 计数 0。

## 未闭环

- **开场画面极暗**：地面几乎全黑，而单位、可破坏物、火焰粒子正常。该图自带 `SetTerrainFogExBJ(0, 600, 3500, 0, 15, 50, 75)`，但雾色参数按 0–1 语义传入 15/50/75 会被钳到近白，与「黑」不符，因此**不能断言是雾导致**。地形光照依赖 `SetDayNightModels` 的 DNC 模型，尚未验证 DNCAshenvale 地形光照是否真正生效。需与桌面同机位、与原版对比后再定性。
- 图内缺失 HD 树木贴图（`ReplaceableTextures\AshenvaleTree\*_diffuse/normal/orm.dds` 共 16 个）、`Shadows\none.blp`、`_.mdx`：1.27 素材本就没有这些 Reforged 资源，属既有现象。
- `abilities_main` 线程缺失告警仍存在（本图无该函数，无害），与其他地图一致。
