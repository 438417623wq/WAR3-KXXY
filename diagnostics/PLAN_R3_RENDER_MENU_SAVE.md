# R3 合并方案：渲染遗留 + 菜单/任务/存档收口

> **执行更新（2026-12-02 第二批，仍未 complete）**：源码已冻结并定版
> `dist/war3-native-0.3.0-dev.apk`（SHA-256 `ef172a2d…b2f4e4e`），dist / debug APK / 真机已装包三处哈希一致。
> 本批状态：
> - **B 渲染**：桌面（换图 NightElfX03）与真机各一次 ≥6000 tick 帧缓冲非全黑（RGB 0..255，画面人工核对）；
>   桌面 RenderDoc 抓帧成功（单帧 .rdc + 缩略图）；**draw call 归因、真机抓帧、同机位误差未取证**。
> - **C 任务**：F9 打开/再按关闭/ESC 关闭/面板期间暂停/完成态灰化/未完成对照均已实测；
>   **闪烁 5 s 复原、分页、失败态、F10 互斥未取证**（原因见 `r3/RESULTS-20261202-02.md` §4）。
> - **D 存档**：真机新档含 `units[].teamColor`（分布 12/3/15/1/9），`force-stop` 后主菜单装载
>   `LOAD_OK`+`RESTORE_COMPARE_OK`，读档画面地形/队伍色正常；**旧档兼容、损坏档、无档空态未复测**。
> - **E 设置**：`showTouchToolbar` 已实测（关闭后触控层消失、跨重启生效、可恢复）；其余四项未取证；
>   并发现**局内选项-游戏性页在 2400×1080 上文字重叠/裁切**。
> - **F 回归**：当前源码 53/53（classpath `4b7c73ce…`，与旧批 `4da43dc4…` 不同，非重跑）；真机 5 图 300 tick 全过；
>   10 轮进出图功能通过，但**堆 271→455 MB，旧版约 184 MB，资源判据未通过**。
>
> 最新证据索引：`r3/RESULTS-20261202-02.md`（本批汇总）、`r3/STATUS-20261202-03.md`、
> `r3/F/artifact-20261202-02.json`。以下状态表为最初待办基线；新增进度以执行记录为准，历史证据不覆盖。

日期：2026-12-01。工程：`E:\deepseek-harness\WAR3\warsmash`。验收素材：`E:\deepseek-harness\WAR3\war3data`（**只读，不修改**）。

本文把两条线的欠账合成一份可执行方案：

- **渲染线**（0.2.3-dev 之前）：`diagnostics/CAMPAIGN_CRASH_ROOT_CAUSES_R2.md`、`ANDROID_NATIVE_DELIVERY.md`「仍然存在的限制」1–10 条。
- **菜单线**（0.2.4–0.2.6-dev）：`diagnostics/MENU_OPTIONS_SAVE_IMPLEMENTATION.md` 第一至六节，模块 1/2 已完成，模块 3 部分完成，模块 4/5 未开始。

已完成的**不再重做**，本文只写缺口、顺序、验收判据与证据要求。

---

## 〇、红线（沿用，不得放宽）

| # | 约束 | 说明 |
|---|---|---|
| 1 | 不改 `war3data` | 只读素材；任何"改素材让它看起来对"的做法一律禁止 |
| 2 | 不改写历史证据 | 旧批次日志/截图只增不改；新结论必须写清是哪个二进制、哪次运行 |
| 3 | 不用可见替代资源掩盖缺失 | 缺贴图就报缺失并留日志，不许塞一张"看起来像"的图 |
| 4 | 不靠吞异常/跳过 native 刷通过率 | 空句柄语义要按原版对齐（原版是空操作，不是"不执行脚本"） |
| 5 | 未验证一律写"未验证" | 包括"桌面已跑通""真机无问题"这类顺手话 |
| 6 | 每个结论必须可追溯 | 指向具体日志文件 + 行号，或具体截图 |

---

## 一、当前基线（只列有证据的）

### 1.1 已验证

| 项 | 结论 | 证据 |
|---|---|---|
| 53 张 TFT 战役图 300 tick | 53 PASS / 0 CRASH，`FATAL EXCEPTION`/`Exception in thread`/`OOM` 各 0 | `diagnostics/campaign-crash/batch-final/` |
| 真机 5 张图进入运行态 | tick/units/fps 均上报，`FATAL` 0 | `ANDROID_NATIVE_DELIVERY.md` 真机表 |
| 主菜单 → 选项（Glue 布局） | 页签在右侧面板、确定/取消在右下，三页可切 | `dev-025-glue-tabs.png` 等 |
| 局内 F10/ESC 菜单 | 7 按钮渲染与禁用态正确，ESC 逐级返回，暂停冻结模拟 | `dev-025-ingame-menu3.png` |
| 设置持久化 | `shared_prefs/warsmash_settings.xml` 14 键，`enableMusic=true` | `run-as` 导出 |
| 双端编译 | `:desktop:classes` + `:android:assembleDebug` 通过 | 构建日志 |

### 1.2 基线不一致（必须先修）

| 项 | 现状 |
|---|---|
| 版本号 | `android/build.gradle` 已改为 `versionCode 9` / `0.3.0-dev`（2026-12-01 23:54）；但 `dist/` 里仍是 `0.2.3/0.2.4/0.2.5/0.2.6-dev`，**旧包文件名与新版本号不对应**，需重新打包并统一命名 |
| 桌面验证链路 | 见 1.3，目前不可用 |

### 1.3 本轮新测：桌面启动的两条独立故障（关键路径）

用 `probe.ini` + `desktop-run/cp.txt` 实跑，两种后端各有一种死法：

| 后端 | 现象 | 证据 |
|---|---|---|
| 默认（纯 Java MPQ） | `MenuUI.main` → `MapListContainer.<init>` → `CompoundDataSource.getMergedListfile` → `mpq.compression.DecompressionException: sector explode exception`（`ArchivedFileStream.read:106` → `PKExploder`）。**启动即抛，桌面完全不可用** | `desktop-run/opt-video7.log:35-52` |
| storm（`-Dwarsmash.mpq.backend=storm` + PATH 含 llvm-mingw bin） | 能过 `(listfile)`、TOC 加载成功（`FrameDef.toc 73 行`、`SmashFrameDef.toc 5 行`），随后在 `MapListContainer` 扫描阶段**长时间无输出**（90 s / 120 s 两次均未出菜单、也未打印 `War3Diag`），进程存活至 timeout | `desktop-run/probe-storm-now.log`（37 行）、`probe-storm-menu.log` |

对照：**22:37 那次桌面主菜单是成功的**（`desktop-run/menu-options3.log:46` 有 `MAIN_MENU_OPTIONS_SCREENSHOT_SAVED`）。说明不是"桌面根本不行"，而是当前 ini/后端组合下的路径退化。

> 结论：桌面目前**不能**作为主菜单/选项的验证环境。而本方案 B1/B2 依赖桌面 tick 探针，所以 A 阶段必须先把桌面恢复到可用，否则后续所有渲染项只能靠真机盲试，成本会放大到不可接受。

---

## 二、未完成项总账

编号规则：`R`＝渲染线，`M`＝菜单/任务/存档线。状态：`TODO` / `PARTIAL` / `BLOCKED`（需先决策）/ `WONTFIX`（明确不做）。

### 2.1 渲染线（上一轮欠账）

| ID | 缺口 | 现状与证据 | 状态 |
|---|---|---|---|
| R1 | 迷雾/小地图揭示范围不足 | `CreateFogModifierRadiusLoc` 全程 0 次调用；`fogCounts=visible 94 / fogged 715 / masked 11704`（共 12513 格）；全程仅 1 次 `FogModifierStart`（初始化整图 MASKED）。脚本停点未定位 | TODO（最高优先） |
| R2 | 桌面 tick 4500 后整屏全黑 | tick 700/1200/3000 帧缓冲 RGB extrema `(0,255)` 正常，4500/6000 为 `(0,0)`；相机、`terrainLightCount`、`fogCounts` 不变；真机 tick≈4000 正常，未复现 | TODO |
| R3 | 过场淡入淡出完全未实现 | `SetCineFilterTexture/TexMapFlags/StartUV/EndUV/StartColor/EndColor/Duration`、`DisplayCineFilter` 每图各 4–6 次 "no native implementation" | TODO |
| R4 | `ShowDestructable` 未实现 | 单图命中 228 次；脚本对可破坏物显隐不生效 | TODO |
| R5 | 夜精灵技能无法学习 | `NIGHTELF Ability is not yet programmed, unable to learn!`；过场 `SelectHeroSkill` 无效 | TODO |
| R6 | 跨关战役缓存未实现 | `InitGameCache`/`StoreUnit`/`RestoreUnit` 未注册；NightElfX07/X08 的 Tyrande 与其 6 件物品必然缺失 | WONTFIX（本方案不做，见 §八） |
| R7 | 玩家槽 16 vs 原版 24 | `Player(16..23)` 返回 null；24 人图 `ArrayIndexOutOfBounds length=16 index=27` | BLOCKED（需原版语义证据） |
| R8 | GPU 帧级验证未做 | RenderDoc 1.47 已下载未抓帧；桌面↔真机同机位对比未做 | TODO |
| R9 | 真实音频未验收 | `Extensions.audio.getDuration` 固定返回 1f；3D 定位/音量/音高未验证；AudioCache 内容哈希版未装入 APK | TODO |
| R10 | 内存/矩阵验收未做 | 精确堆峰值、4v4 满编 10 轮、707 图矩阵、统一版本 ≥95% | TODO（独立轨道） |
| R11 | 桌面验证链路不可用 | 见 §1.3 | TODO（本阶段第一优先） |
| R12 | 主菜单选项文字对比度低 | 暗金字压亮雪景；零售版此处有全屏压暗 | TODO（低优先） |

### 2.2 菜单/任务/存档线（本轮欠账）

| ID | 缺口 | 现状 | 状态 |
|---|---|---|---|
| M1 | `enableUnitSpeech` 未落到实际播放点 | 只存了值，没有过滤 | TODO |
| M2 | `enableAmbientSound` 未落到实际播放点 | 同上 | TODO |
| M3 | `cameraScrollSpeed` 未接相机 | 滑块能拖动并落盘，但不影响滚动速度 | TODO |
| M4 | `showTouchToolbar` 未接触控栏 | 值为 `true`，`RtsControls` 不读 | TODO |
| M5 | `hotkeyMode` 语义未验证 | 值可写，实际分支未核对 | TODO |
| M6 | 任务系统（F9）整体缺失 | `Jass2` 中 `CreateQuest`/`QuestSetTitle`/`FlashQuestDialogButton` 注册数 **0**；`questsButton` 在 `MeleeUI.java:618` 写死 `setEnabled(false)` | TODO |
| M7 | 存档引擎整体缺失 | 无 `SaveGameManager`/`SaveHeader`；`saveGameButton`/`loadGameButton` 仍 disabled | TODO |
| M8 | 主菜单「读取存档」无空态处理 | `LoadSavedButton` 已启用，无存档时的表现未验证 | TODO |
| M9 | 存档命名无软键盘 | Android 需 `setOnscreenKeyboardVisible` + `EditBox` 接线 | TODO |
| M10 | 真机全链路未回归 | 只验证过第一章"从菜单点进"，其余 4 张用 `map` intent 直装；暂停/继续、帮助、提示、重新开始未逐项真机验证 | TODO |
| M11 | 交付文档未更新 | `ANDROID_NATIVE_DELIVERY.md` 停在 0.2.3；`MENU_OPTIONS_SAVE_IMPLEMENTATION.md` 未含 0.2.6 之后变更 | TODO |

---

## 三、排序原则

1. **先修验证能力，再修缺陷**。R11 是其他所有项的乘数：桌面不能跑，B 阶段每一项都要靠真机截图猜，单次迭代从 2 分钟变 10 分钟。
2. **可见性缺陷优先于功能**。R1（迷雾）决定"玩家能不能看见地图"，比任务面板更影响可玩性判断；R2（全黑）同理。
3. **任务在存档之前**。存档 L2 要序列化任务状态，先有 `CQuest` 才有东西可存。
4. **设置接线可以穿插**。E 阶段互不依赖，可填空档，但必须在 F 之前完成，否则验收表里那些开关仍然是"存了不用"。
5. **每阶段结束必须留下可复现命令**，不允许"我记得当时跑通了"。

---

## 四、阶段 A：验证地基与基线（0.5 天）

### A1 桌面启动三态定性（阻塞项）

目的：给出"桌面到底能不能用"的确定结论，而不是靠 timeout 猜。

做法：
1. 在 `MenuUI.main` 与 `MapListContainer.<init>` 前后加计时日志（`War3Diag[T]` 前缀 + `System.nanoTime`），打印 listfile 行数、地图条目数、每条耗时。
2. 对默认后端：`MpqDataSource.getListfile` 的 `DecompressionException` **不吞**，改为"该 MPQ 的 listfile 不可用"并继续合并其余 MPQ（有日志、有降级说明）。判据：不因单个 patch 的 listfile 失败导致整个菜单不可用。
3. 对 storm 后端：确认 90 s 无输出是"扫描慢"还是"读阻塞"。若是慢，加进度日志并缓存扫描结果到 `files/cache/maplist.json`（带 mtime 失效）。
4. 验收：**桌面 60 s 内出主菜单并截图成功**（`-Dwarsmash.diag.openMainMenuOptions` 能打印 `MAIN_MENU_OPTIONS_SCREENSHOT_SAVED`），默认后端与 storm 至少一条路径达成。

风险：若两条路都不可修，则退化为"桌面只做局内探针"（`-loadfile` 直载，绕过菜单），B1/B2 改用局内探针 + 真机双证据。**这条退化路径必须写进结论，不能悄悄跳过。**

### A2 版本号与产物规范

- `versionCode 9` / `versionName '0.3.0-dev'`（0.2.4–0.2.6 三个 APK 未改版本号，统一从 0.3.0 重新计数，避免与历史证据混淆）。
- `dist/` 命名固定 `war3-native-<version>.apk`，并记录 SHA-256 与字节数。
- 验收：`dumpsys package com.war3.mobile | grep version` 与文件名一致。

### A3 诊断开关清单化

把散落的 `-Dwarsmash.diag.*` 收成一张表（名称/作用/默认值/输出路径），写进 `diagnostics/DIAG_SWITCHES.md`，默认全部关闭。判据：正常构建启动时不再有任何 diag 输出。

---

## 五、阶段 B：渲染收口（2.5 天）

### B1 迷雾揭示停止点（0.5 天，最高优先）

现象已定位到"脚本没走到"，不是"UI 画错"。所以要做的是**找到那条语句**。

手段（按成本递增，逐级上）：
1. `Jass2` 现有 native 调用日志已能打印"未实现"，但对**已实现**的 native 不打印。加 opt-in 日志 `-Dwarsmash.diag.jassTrace=<threadName|all>`，输出：线程 id、触发器名、函数名、关键参数摘要。
2. `jassparser` 语句级 trace：在 `Trigger` 的 action 执行循环里按语句序号打点（`-Dwarsmash.diag.jassTraceStmt`）。
3. `TriggerSleepAction` 队列快照：打印等待中线程数、各自剩余等待时间、当前 `simulation` tick。**这条最关键**——若线程卡在 sleep 且队列不推进，症状与"之后无任何输出、无异常"完全吻合。

待证伪假设（每条都要有独立判据）：

| # | 假设 | 判据 |
|---|---|---|
| H1 | 线程在 `TriggerSleepAction` 后未恢复（时间基准错，或被暂停/过场冻结） | 队列快照显示该线程长期等待且剩余时间不减 |
| H2 | `CreateFogModifier` 返回 null，`BJ` 的 null 检查静默 return | trace 显示进入了 `CreateFogModifierRadiusLocBJ` 但无 `FogModifierStart` |
| H3 | 该 trigger 挂在计时器事件上，队列未被 `update` 推进 | 同一 tick 内其余计时器 trigger 也不触发 |
| H4 | 语句抛异常被解释器吞掉（无栈） | 在 interpreter catch 处加日志后复现出栈 |

验收：`radiusCalls ≥ 1`、`fogModifiers` 非空、`visible` 格数随 3000 半径显著增加（给出前后 `fogCounts` 数值对比），主视图与小地图均可见。证据：修复前后同一 tick 的 fog 探针输出 + 截图。

### B2 tick 4500 全屏黑（0.75 天）

手段：
1. tick 步进抓帧：4200/4300/4400/4500/4600，每帧写 PNG（复用 `ScreenUtils.getFrameBufferPixmap`，注意 `FLIP_TOP_BOTTOM|FLIP_LEFT_RIGHT`）。
2. 每帧 GL 状态快照：绑定 program、viewport、`GL_SCISSOR_TEST` 开关与 box、blend、depth test、cull、绑定 FBO、`glClearColor`、draw call 计数、当前 screen 尺寸。
3. 二分：找出"最后一个非全黑帧"到"第一个全黑帧"之间新增/消失的 draw call 与状态位。

假设与判据：

| # | 假设 | 判据 |
|---|---|---|
| H1 | scissor 泄漏（某面板隐藏时未 disable） | 全黑帧 `GL_SCISSOR_TEST`=true 且 box 为空/零面积 |
| H2 | 某 render 路径早退（cinematic/loading 标志置位） | 全黑帧 draw call 计数骤降 |
| H3 | 全屏不透明 quad 覆盖（黑色 backdrop） | 存在覆盖全屏的 quad 且颜色为 0 |
| H4 | 相机矩阵 NaN/退化 | 矩阵或视锥数值异常 |
| H5 | UI viewport 尺寸错误导致铺满黑底 | viewport 与 screen 尺寸不一致且绑定黑色纹理 |

验收：6000 tick 帧缓冲 extrema 非 `(0,0)`；给出 3000 与 4500 的 draw call diff 表。真机同图长跑 ≥6000 tick 复测。

### B3 过场淡入淡出（0.75 天）

实现：8 个 native（`SetCineFilterTexture/TexMapFlags/StartUV/EndUV/StartColor/EndColor/Duration/DisplayCineFilter`）+ 一个全屏 quad pass，位置在 3D 之后、UI 之前。

要点：
- 状态机：`texturePath/texMapFlags/startUV/endUV/startColor/endColor/duration/elapsed/displaying`。
- 渲染：alpha 混合，颜色 `startColor→endColor` 线性插值，UV `startUV→endUV` 插值，`duration` 到点后停在 `endColor`。
- 纹理缺失：**回退纯色 quad 并打 `[War3Missing]`**，不用别的贴图冒充。
- `DisplayCineFilter(false)` 立即停止。

验收：`NightElfX01` 开场黑场可见（截图为证）；CineFilter 相关 "no native implementation" 归零；不影响 F10 菜单（菜单期间该 pass 不叠加异常黑）。

### B4 `ShowDestructable` + 夜精灵技能（0.5 天）

- `ShowDestructable(handle, boolean)`：接可破坏物渲染可见性（与 `Destructable` 的 render peer 绑定），并在 `IsDestructableVisible` 类查询上保持一致。
- 夜精灵技能：`SelectHeroSkill`/`UnitAddAbility` 走到 `AbilityData` 查表失败的位置，补齐 NIGHTELF 技能 id 映射或明确记录"该技能未实现"（不许静默返回成功）。

验收：单图 `ShowDestructable` 生效（截图前后对比）；过场 `SelectHeroSkill` 不再输出 "not yet programmed"（或输出具体缺失技能 id）。

### B5 GPU 抓帧与同机位对比（并入 B2/B3 的证据链，0.25 天）

RenderDoc 1.47 对桌面 LWJGL 抓一帧（tick 3000）、对真机抓一帧；产出 draw call 归因（地形/单位/粒子/UI 各占多少）。桌面↔真机同机位用 `tests/compare_screenshots.py`，报告误差指标。**这一项是"画面一致性"的唯一硬证据**，不能再用肉眼"看起来差不多"代替。

### B6 菜单亮底对比度（0.25 天，低优先）

给 Glue 菜单/选项加一层全屏半透明遮罩（仅菜单态显示，不影响局内面板）。判据：文字与背景对比度提升，截图对比；不得让遮罩盖住按钮本身。

---

## 六、阶段 C：任务系统与 F9（1.5 天）

### C1 数据模型

`CQuest`：`title/description/iconPath/required/completed/discovered/failed/enabled` + `List<CQuestItem>`。
`CQuestItem`：`description/completed`。
挂载点：`CSimulation` 持 `List<CQuest>`，`Jass2` 的 quest handle ↔ `CQuest` 映射沿用现有 handle 表风格。

### C2 native 注册清单（缺一不可）

`CreateQuest`、`QuestSetTitle`、`QuestSetDescription`、`QuestSetIconPath`、`QuestSetRequired`、`QuestSetCompleted`、`QuestSetDiscovered`、`QuestSetFailed`、`QuestSetEnabled`、`QuestCreateItem`、`QuestItemSetDescription`、`QuestItemSetCompleted`、`IsQuestCompleted`、`IsQuestDiscovered`、`IsQuestFailed`、`IsQuestRequired`、`IsQuestEnabled`、`IsQuestItemCompleted`、`FlashQuestDialogButton`、`ForceQuestDialogUpdate`、`DestroyQuest`。

验收：注册后 `common.j` 里这些函数不再命中 "declared but had no native implementation"。

### C3 `QuestDialog` UI 接线

运行时实测帧名（来自 `_fdf/UI/FrameDef/UI/QuestDialog.fdf`，TOC 第 58 行已收录）：
`QuestDialog`、`QuestTitleValue`、`QuestSubtitleValue`、`QuestMainTitle`、`QuestMainContainer`、`QuestOptionalTitle`、`QuestOptionalContainer`、`QuestDetailsTitle`、`QuestItemListContainer`、`QuestAcceptButton`、`QuestAcceptButtonText`、`QuestListItem`、`QuestListItemComplete`、`QuestListItemTitle`、`QuestItemListItem`、`QuestItemListItemTitle`。

关键风险（必须先解决再动手）：`QuestListItem` / `QuestItemListItem` 是**模板帧**，渲染多条需要多实例，而 `GameUI.nameToFrame` 以名字为键——同名多实例会互相覆盖。方案：**不注册到全局名表**，用 `createFrame` 拿到实例后自行持有 `List<UIFrame>` 引用，只做一次布局。这一点在 0.2.4 的选项面板上已经踩过一次（两套 FDF 同名帧互相覆盖），必须提前规避。

### C4 任务按钮

`MeleeUI.java:618` 的 `questsButton.setEnabled(false)` 改为启用并接 `openQuestDialog()`；`FlashQuestDialogButton` 用定时器改 backdrop alpha 实现闪烁（N 秒后复原）。

### C5 交互约定

- `F9` 开关任务面板；`ESC` 关闭面板并返回游戏。
- **面板打开时暂停模拟**：沿用本方案既有约定（移动端面板遮挡视野），并在文档中标注**与原版差异**（原版任务面板不暂停）。这是有意选择，不是遗漏。
- 与 F10 菜单互斥：打开任务面板时关闭 esc 菜单，反之亦然。

验收：战役第一章 F9 显示标题/主线/可选任务/已完成勾选；`QuestSetCompleted` 后条目变灰；`FlashQuestDialogButton` 让按钮闪烁 N 秒后复原；关闭后面板消失、模拟恢复。

---

## 七、阶段 D：存档引擎 `.wsm`（3 天）

### D1 容器格式

- 文件：`Save/<name>.wsm`；内容：`magic "WSM1"` + `uint16 formatVersion` + `uint32 未压缩长度` + `uint32 CRC32` + **GZIP(UTF-8 JSON)**。
- 头部可解析区（`SaveHeader`）：版本、地图路径、地图 SHA-256、玩家名、游戏时间、存档时间、条目计数——用于主菜单列表**不加载全文**即可显示。
- 原子写：先写 `*.wsm.tmp` → `fsync` → `rename`；断电只丢新档，不毁旧档。

### D2 快照内容（逐层，缺一层就会"存了读不回"）

| 层 | 内容 |
|---|---|
| L1 会话 | 地图路径与 SHA、`GameSettings` 快照、相机位置/朝向/距离、游戏时间、RNG 状态 |
| L2 世界 | 玩家（资源/种族/队伍/同盟）、单位（类型 id、所属、坐标、朝向、生命/魔法、物品栏槽位、命令、已学技能与等级）、地面物品、可破坏物（生命/死亡态/动画）、迷雾（`visible/fogged/masked` 或 modifier 列表）、**任务（来自 C）** |
| L3 JASS 全局 | 全局变量表按类型序列化 |

### D3 L3 的已知难点与降级方案（必须写清）

`jassparser` 目前**未暴露**全局变量表给引擎侧（`Jass2` 只有 native 与 handle 映射）。因此 L3 有两种结局：

- 可行：暴露 `GlobalVariable` 名称→值表 + 类型信息，按 `integer/real/boolean/string` 直接写，`handle` 走 id 映射。
- 不可行：**只做 L2**，并在读档后明确"JASS 全局未恢复，剧情进度可能丢失"，写进 UI 提示与文档。禁止用"看起来正常"掩盖。

handle 映射覆盖范围：`unit/item/destructable/quest` 必须存；`group/trigger/timer/region/rect/sound` 若无法还原，读档后置空并记账（日志列出未还原句柄数量），不得静默当 0。

### D4 入口

| 入口 | 说明 |
|---|---|
| 主菜单「读取存档」 | `LoadSavedButton` 已启用；无存档时显示空态提示，不崩 |
| 局内 F10「保存游戏」 | 启用 `saveGameButton`，`EscMenuSaveGamePanel` + `EditBox` 命名 |
| 局内 F10「读取游戏」 | 启用 `loadGameButton`，列表来自 `SaveHeader` |

### D5 禁止保存的时机

过场动画进行中、地图未初始化完成、多人模式。判据：点击后给出明确提示（"过场动画中无法保存"），而不是静默失败。

### D6 Android 细节

- 落盘 `Gdx.files.local("Save/")`（Android → 应用私有目录，避免历史上"shell 建目录 app 读不到"的坑）。
- 命名 `EditBox` 聚焦时 `Gdx.input.setOnscreenKeyboardVisible(true)`，失焦隐藏；输入过滤非法文件名字符。

### D7 验收

存档 → 退回主菜单 → 读取 → 对比：单位数量/位置、英雄等级与技能、物品栏、任务状态、迷雾、相机。日志必须打印 `SAVE_OK bytes=… units=… items=… quests=…` / `LOAD_OK` 同结构；损坏文件给出友好错误且不崩。

---

## 八、阶段 E：设置接线补齐（0.75 天）

| 设置 | 落点 | 判据 |
|---|---|---|
| `enableUnitSpeech` | 单位语音/回应播放点 | 关闭后点单位无语音，日志有 `SPEECH_SKIPPED` |
| `enableAmbientSound` | 环境音播放点 | 关闭后无环境音 |
| `cameraScrollSpeed` | `GameCameraManager` 滚动速度（0.25–2.5） | 滑块两端手感可辨，且落盘后重启仍生效 |
| `showTouchToolbar` | `RtsControls` 显隐 | 关闭后触控栏消失，仍可用手势操作 |
| `hotkeyMode` | 统一读取 `WarsmashConstants.INPUT_HOTKEY_MODE` 的分支 | 1/2 两种模式在 UI 上分别可见差异（若语义未确认，先记录"未验证"） |

原则：**开关必须改变可观测行为**，否则从 UI 移除，不留"能点但没用"的项。

---

## 九、阶段 F：回归与交付（1.5 天）

| 项 | 判据 |
|---|---|
| 桌面 53 图 300 tick | 53/53，`FATAL`/`Exception in thread`/`OOM` 各 0，输出到新目录（不覆盖 `batch-final/`） |
| 真机 5 图 + 至少 6 章从菜单点入 | 覆盖 4 个种族；`FATAL` 0 |
| 菜单全链路 | 主菜单选项三页 → 确定/取消；局内 F10 → 暂停/帮助/提示/重新开始 → 保存 → 读档 |
| 任务 | 第一/二章 F9 面板内容正确 |
| 存档 | 存→退→读，D7 对比项全一致 |
| 稳定性 | 10 轮进出图、单 PID、堆采样记录（非峰值） |
| 产物 | APK SHA-256、字节数、`dumpsys` 版本号、logcat 摘要 |

文档更新：`ANDROID_NATIVE_DELIVERY.md`（升到 0.3.0）、`MENU_OPTIONS_SAVE_IMPLEMENTATION.md`（补 C/D 阶段）、`DIAG_SWITCHES.md`、本文件状态列。

---

## 十、总验收矩阵

| 能力 | 达标判据 | 手段 |
|---|---|---|
| 进入任意 TFT 战役不闪退 | 53 图 300 tick 全通过 | 桌面批测 |
| 能看见地图 | 迷雾可见格数 > 单位视野范围 | fog 探针 + 截图 |
| 长时间对局不黑屏 | 6000 tick 帧缓冲非全黑 | 帧抓取 + extrema |
| 过场可读 | 黑场/淡入可见 | 截图 + native 日志 |
| 菜单可用 | 三页切换、确定落盘、取消回滚 | 真机截图 + prefs |
| 任务可读 | 标题/描述/条件/勾选正确 | 真机截图 |
| 存档可用 | 存读后世界一致 | 结构对比日志 |
| 设置真实生效 | 每项改变可观测行为 | 逐项开关测试 |

---

## 十一、明确不做 / 仍不达标

| 项 | 为什么不并入本方案 |
|---|---|
| 跨关战役缓存（`InitGameCache`/`StoreUnit`/`RestoreUnit`） | 工作量大且涉及战役专属数据结构；不影响"能否进图/能否看见"；单列后续轨道。NightElfX07/X08 的 Tyrande 缺失是**真实差异**，不得算作已修 |
| 玩家槽 16 → 24 | 需先取得原版越界语义证据（返回 null 还是钳制），否则改动会把"崩溃"变成"静默错位"，比现在更糟 |
| 707 图矩阵与统一版本 ≥95% | 独立验收轨道，需长时间批跑；本方案的 F 阶段只跑 53 图 + 标准图抽检 |
| 真实音频完整验收（3D 定位/音高/`getDuration`） | 依赖音频后端改造，非本轮范围；当前仍为"播放桩" |
| 外部存储迁移（`GameStorage`） | 与菜单/任务/存档无依赖；且历史上"shell 建目录 app 不可读"未解决前不建议动 |

---

## 十二、风险登记

| # | 风险 | 影响 | 缓解 |
|---|---|---|---|
| 1 | A1 两条桌面路径都修不通 | B1/B2 只能真机盲试，工期 ×2 | 设定 0.5 天硬上限，超时即走"局内探针 + 真机"退化路径并记录 |
| 2 | `jassparser` 不暴露全局变量表 | 存档 L3 只能降级为 L2 | D3 已写降级方案；先做 L2 让功能闭环，L3 作为增强 |
| 3 | `QuestListItem` 多实例同名覆盖 | 任务列表只显示最后一条 | C3 已定"不注册全局名表、自持引用"，并在实现首日验证 |
| 4 | R2 黑屏在桌面复现、真机不复现 | 无法判断是否真缺陷 | 以桌面 draw call diff 定性；真机长跑 ≥6000 tick 作为交叉证据 |
| 5 | R1 停点由"脚本数据问题"导致（地图本身在不满足条件时不执行） | 修改方向错误 | H2/H3/H4 判据必须逐条排除后才动引擎代码 |
| 6 | storm 下地图列表扫描过慢 | 每轮验证多等数分钟 | A1 加缓存（带 mtime 失效） |

---

## 十三、排期

| 阶段 | 内容 | 估时 |
|---|---|---|
| A | 验证地基（桌面三态、版本号、诊断清单） | 0.5 天 |
| B | 渲染收口（迷雾、全黑、CineFilter、ShowDestructable、GPU 抓帧、遮罩） | 2.5 天 |
| C | 任务系统 F9 | 1.5 天 |
| D | 存档引擎 `.wsm` | 3 天 |
| E | 设置接线补齐 | 0.75 天 |
| F | 回归与交付 | 1.5 天 |
| **合计** | | **≈9.75 天** |

依赖关系：`A → B`（硬依赖）；`C → D`（存档要序列化任务）；`E` 可穿插；`F` 最后。

---

## 十四、证据落盘规范

- 目录：`diagnostics/r3/<阶段>/`，文件名 `<项>-<日期>-<序号>.{log,png,json}`。
- 不覆盖任何历史文件；同一项多次尝试用序号递增。
- 每条"已修复"必须能回答三个问题：**哪个二进制**（APK 名 + SHA）、**哪次运行**（日志文件 + 行号）、**判据是什么**（数值或截图）。
