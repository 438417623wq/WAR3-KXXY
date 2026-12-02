# 安卓原生开发版交付记录：R3 / 0.3.0-dev 进行中

2026-12-02 第二批：源码已冻结，`dist/war3-native-0.3.0-dev.apk`（19,144,644 B / SHA-256 `ef172a2dee60253e8180b66bc106771336b5e4358bcc15d4910c02563b2f4e4e`）
与 `android-debug.apk`、真机 2d77a485 已装 base.apk **三处哈希一致**。该二进制上已完成：53 图 300 tick 回归 53/53、
桌面与真机各一次 ≥6000 tick 非全黑、真机 5 图 300 tick、真机存档新档→冷启动→主菜单装载（含 `teamColor` 字段）、
10 轮进出图、桌面 RenderDoc 抓帧（单帧 .rdc）。

仍未通过：真机 RenderDoc 与同机位误差、任务闪烁复原/分页/失败态/F10 互斥、四项设置开关、
真机 6 章从菜单点入、旧档与损坏档兼容、十轮内存增长（本版 271→455 MB，旧版 ~184 MB）。

- 本轮全部观测与判据：`diagnostics/r3/RESULTS-20261202-02.md`。
- 二进制与回归身份：`diagnostics/r3/F/artifact-20261202-02.json`。
- 任务/存档范围与限制：`diagnostics/r3/D/PROGRESS-20261202-01.md`。
- 渲染调查：`diagnostics/r3/B/INVESTIGATION-20261202-01.md`。
- 诊断开关与复现：`diagnostics/DIAG_SWITCHES.md`。
- 统一二进制 53 图批测：`diagnostics/r3/F/campaign-53-20261202-02/summary.json`（completed 53 / passed 53）。

跨进程读档已恢复世界光照与队伍色；`JASS 运行句柄`（本轮实测 813 个未恢复，含 rect 310 / trigger 218 / sound 100）
与脚本线程、计时器仍未恢复，UI 与日志均明确提示，不能称完整存档兼容。
最终 APK 身份以 `artifact-20261202-02.json` 为准，旧 build-28 中间版已移入 `dist/superseded/`，未删除。

---

# 历史：安卓原生开发版 0.2.3-dev：交付与真机验证

日期：2026-12-01。工程基于 Warsmash（Warcraft III 开源重实现），以 Android Java/ARM64 + LibGDX GLES3 运行，不执行 War3.exe，不依赖 Wine、Box64 或 Winlator。

## 本版结论

0.2.3-dev 解决了**除第一章以外其它战役进入即闪退**的问题：桌面全量 53 张 TFT 战役图 300 tick 回归 **53/53 通过、`FATAL EXCEPTION` / `Exception in thread` 命中 0**；真机验收的 5 张图（恐怖之潮第一/二章、血精灵第一章、不死族第一章、兽族第一章）全部进入运行态，`FATAL EXCEPTION` 计数 0。

这是**开发里程碑**，不是完整兼容性或正式发布验收。下列内容仍未完成并被明确标注：小地图/迷雾揭示范围、跨关战役缓存、GPU 帧级验证、真实音频、精确内存峰值、707 图矩阵。

## 本版修复内容

| # | 缺陷 | 根因 | 影响面 | 取证 |
|---|---|---|---|---|
| 1 | 战役进入后闪退（约占 24 张图） | `jassparser` 的 `Trigger` 把 action 作为独立线程排队，`ConditionalTriggerExecute` 立即返回，地图初始化与过场触发错序，英雄尚未创建就被 `PauseUnit` | 通用 | `diagnostics/CAMPAIGN_CRASH_ROOT_CAUSES_R2.md` §1 |
| 2 | 原生函数对空句柄不容错（10 张图） | `PauseUnit(null)`、`SetItemPosition(null)`、`SetItemInvulnerable(null)`、`DestructableRestoreLife(null)`、`SetPlayerAlliance(null,…)`、`GetWidgetX/Y(null)` 等直接解引用。原版这些调用是空操作/返回 0；地图脚本自己就会把变量置 null 再传进来 | 通用 | 同上 §2（含 `OrcX03a` 脚本原文证据） |
| 3 | 电梯房间初始化崩溃 | `CreateDeadDestructable` 在 `common.j` 有声明但引擎未注册，解释器兜底返回 null，`Blizzard.j:3926` 随后对 null 调用 `DestructableRestoreLife`；副作用是电梯路径阻断物根本没有生成 | 不死族第 7 章系列 | 同上 §3 |
| 4 | 过场头像崩溃 | `RenderUnitType.getRequiredAnimationNames()` 为 null 时被解引用；`CinematicPortrait` 把 null 的 `EnumSet` 直接 `addAll` | 通用（多张战役图都有无数据记录的 portrait id） | 同上 §4 |
| 5 | `war3map.w3d` 扩展记录误判 | 依据文件类型而非首字母启发式判定 extended 布局 | 自定义对象数据 | `War3ObjectDataChangeset.isExtendedKind/explicitKind` |
| 6 | 悬崖贴图索引越界 | `Terrain.updateCliffMeshes` 对 `cliffTextures` 索引做范围校验并回退 | 通用 | `Terrain.java` 629-660 |
| 7 | 战役菜单非地图项 | `MenuUI` 对指向 `.mdl` 等非地图资产的章节项做拦截，不再送入地图加载器 | 战役菜单 | `MenuUI.isPlayableMapFilename` |
| 8 | `ForGroup` 并发修改 | 遍历前复制快照 | 通用 | `Jass2.java` |

## 交付物

- APK：`dist/war3-native-0.2.3-dev.apk`（与 `android/build/outputs/apk/debug/android-debug.apk` 同一文件）
- 包名：`com.war3.mobile`；版本：`0.2.3-dev`（**versionCode 5**），调试签名
- 文件大小：18,893,428 字节
- SHA-256：`0100d4a916b0b6002c5b47ed0c8598ff1b2314736566969d83693676c2f63cc3`
- 原生库仅 arm64-v8a；APK 内不含 MPQ，新设备必须先跑部署脚本
- 构建命令：`.\gradlew.bat :android:assembleDebug :desktop:exportRuntimeClasspath --console=plain`（需显式 `ANDROID_HOME`）
- dex 内含本版修复（已用 `grep -a CreateDeadDestructable classes*.dex` 校验命中 `classes14.dex`）

> 历史版本 `0.2.0-dev`(2)、`0.2.1-dev`(3) 与 `0.2.2-dev`(4) 的证据不得与本版混用。

## 桌面全量回归（53 张 TFT 战役图）

工具：`diagnostics/campaign-crash/run_campaign_batch.py`，Storm MPQ 后端，每图跑到 300 tick 强制截图退出。输出目录可用 `BATCH_OUT` 指定，避免覆盖历史证据。

| 轮次 | 目录 | 结果 |
|---|---|---|
| 修复前基线 | `batch/` | 29 PASS / 24 CRASH |
| r2（加入触发器内联与 `ForGroup` 快照） | `batch-r2/` | 43 PASS / 10 CRASH |
| 逐项复测 | `batch-r3/` … `batch-r6/` | 定位并修复上述 2/3/4 类根因 |
| **final（最终二进制）** | **`batch-final/`** | **53 PASS / 0 CRASH** |

`batch-final/` 自检：53 个 `.log` 中 `FATAL EXCEPTION` 命中 0 个、`Exception in thread` 命中 0 个、`OutOfMemoryError` 命中 0 个；53 张 `.png` 全部生成；53 份日志全部含 `SNAPSHOT_300`。

## 真机验证（Redmi K60 Pro / `2d77a485` / Adreno 740 / Android 13）

安装：`adb -s 2d77a485 install -r dist/war3-native-0.2.3-dev.apk` → `Success`；`dumpsys package` 确认 `versionCode=5` / `versionName=0.2.3-dev`。

| 验收项 | 进入方式 | 结果 | 证据 |
|---|---|---|---|
| 恐怖之潮 第一章 `NightElfX01` | UI：单人模式 → 战役 → 恐怖之潮 → 第一章 | 运行到 `tick=4006`、`units=134`、`fps=106`，`FATAL EXCEPTION` 0 | `dev-logcat-01.txt`、`44-ingame-023.png`、`45-ingame-later-023.png`、`46-ingame-023.png` |
| 恐怖之潮 第二章 `NightElfX02` | `am start -e map …` | `tick=544`、`units=215`、`fps=88`，`FATAL` 0 | `dev-log-NightElfX02.txt`、`dev-NightElfX02.png` |
| 血精灵 第一章 `HumanX01` | `am start -e map …` | `tick=535`、`units=199`、`fps=86`，`FATAL` 0 | `dev-log-HumanX01.txt`、`dev-HumanX01.png` |
| 不死族 第一章 `UndeadX01` | `am start -e map …` | `tick=418`、`units=323`、`fps=111`，`FATAL` 0 | `dev-log-UndeadX01.txt`、`dev-UndeadX01.png` |
| 兽族 第一章 `OrcX01` | `am start -e map …` | `tick=1256`、`units=555`、`fps=64`，`FATAL` 0 | `dev-log-OrcX01.txt`、`dev-OrcX01.png` |

- 5 张图的 `logcat` 中 `java.lang.*` 命中均为**良性**资源缺失告警（HD 树木 DDS、`Shadows\none.blp`、`UI\TipStrings.txt`、若干 mp3），与 0.2.1 记录的 1.27 素材缺失同源，不计为崩溃。
- 只有第一章是通过**战役 UI 点击**进入的；其余 4 张用启动器的 `map` intent 直接装载。二者的区别是前者还走了战役菜单与章节列表，后者跳过了菜单。**"从菜单点进每一章"的完整路径只在第一章实测过**。

## 画面现状（已定性部分）

- **地形渲染正常**：桌面与真机的第一章、血精灵第一章、兽族第一章截图里，地面、树木、水面、建筑、单位、火焰粒子均正常，不再是早期那种整体全黑。
- **战役过场期间底部控制台按设计隐藏**，此时下部为黑属正常（`updateInterfaceVisibility(false)`），不是渲染缺陷。早期把这一段当成"小地图全黑"的测量已作废。
- 进入游戏态后（桌面 3000 tick 截图）命令栏、英雄头像与属性、资源栏均正常渲染。

## 仍然存在的限制（不得当作已验收）

1. **小地图/迷雾揭示范围不足（未修）**：地图脚本 `Trig_Harbor_Cleanup` 里的 `CreateFogModifierRadiusLocBJ(true, AP1, FOG_OF_WAR_VISIBLE, …, 3000)` 从未被执行到——探针在 tick 1256/3234/3831/4730/6256 上 `fogModifiers` 始终为空，全程只有 1 次 `FogModifierStart`（初始化整图 MASKED 的那次）。结果是主视图与小地图只显示单位视野（`visible≈94` 格 / 共 12513 格），于是"小地图几乎全黑"。脚本在该动作之前的最后一条可观测输出是 `SelectGroupBJ` 的 `Selecting a unit at …`，之后无异常、无后续输出，**停止点尚未定位**。
2. **桌面在 tick 4500 之后整屏全黑（未修）**：tick 3000 截图正常（控制台、头像、地形齐全），tick 4500 的帧缓冲全通道为 0；期间相机坐标、`terrainLightCount`、`fogCounts` 均无变化，日志无异常。真机同图在 tick 4000 仍正常出图，未复现，但同一时间窗可疑，需 RenderDoc 抓帧跟进。
3. **过场淡入淡出完全未实现**：`SetCineFilter*` 与 `DisplayCineFilter` 全部缺失（日志中每张图各命中 4–6 次 "no native implementation"），因此 `CinematicFadeBJ` 不产生任何效果。
4. **跨关战役缓存未实现**：`InitGameCache` / `StoreUnit` / `RestoreUnit` 未注册。NightElfX07/X08 的 Tyrande 必然缺失，其 6 件携带物品也不会摆放——这两张图现在不崩溃，但内容缺失是真实差异。
5. **玩家槽 16 vs 原版 24**：`bj_MAX_PLAYER_SLOTS=24`，`Player(16..23)` 返回 null，已按"跳过该对"处理；依赖 17–24 号槽的地图仍会缺内容。
6. **`ShowDestructable` 未实现**（单图命中 228 次）：脚本对可破坏物的显隐不会生效。
7. **英雄技能学习提示 "NIGHTELF Ability is not yet programmed, unable to learn!"**：夜精灵技能未接线，过场里的 `SelectHeroSkill` 无效。
8. **GPU 帧级验证未做**：RenderDoc 1.47 可用但本版未抓帧；桌面↔手机同机位对比未做。
9. **真实音频未验收**：`Extensions.audio.getDuration` 仍返回固定 1f；3D 定位/音量/音高未验证。
10. **精确堆峰值未测**，707 图矩阵与统一版本 95% 通过率未计算，外接键鼠/暂停恢复/联机/性能发热未验收。

## 下一步（按优先级）

1. 定位 `Trig_Harbor_Cleanup` 在 `SelectGroupBJ` 之后停止的原因（在 JASS 线程上加语句级追踪），修好后小地图与主视图的揭示范围即恢复。
2. 桌面 tick 4500 全黑：用 RenderDoc 抓帧对比 3000/4500 的 draw call 与 GL 状态。
3. 实现 `SetCineFilter*` / `DisplayCineFilter`，让过场淡入淡出与黑场过渡可见。
4. 实现 game cache 三件套，打通第 7/8 章内容。
5. 补 `ShowDestructable`、夜精灵技能。
6. 再跑一次全量 53 图与 707 图矩阵，出统一版本通过率。

---

## 0.3.1-dev 真机记录（2026-12-02 / R6 第二轮）

本节只覆盖 `versionCode 10 / versionName 0.3.1-dev` 这一次构建，上文 0.2.x 的结论不因此作废，也不能被本节替代。

- 构建：`:desktop:classes :android:assembleDebug` → `BUILD SUCCESSFUL`（71 tasks）
- APK：`dist/war3-native-0.3.1-dev.apk`，19,090,519 B，
  SHA-256 `4F1061BE4F82F5DE09229218B55DF7B6C0BD057945C55C4EBD0AA939D04E16BA`
- 三点一致：构建产物 = `dist/` = 设备回拉的 `base.apk`（同一哈希）
- APK 内 `assets/abilityBehaviors/*.json` = 15
- 设备：Redmi K60 Pro（`ro.serialno=2d77a485`、型号 `22127RK46C`）/ Adreno 740 / Android 13 / 无线 `192.168.1.2:5555`

真机实测（`am start -n com.war3.mobile/.AndroidLauncher --es map Maps/allunits.w3x`）：

| 项目 | 结果 |
|---|---|
| 阶段 | `REQUESTED → MPQ_OPEN → W3I_PARSED → CONFIG_ENTRY_RETURNED → W3E_PARSED → WPM_PARSED → OBJECT_DATA_PARSED → DOO_PARSED → MAIN_INITIALIZED → RUN_300_TICKS → SNAPSHOT_300` |
| `FATAL EXCEPTION` | 0 |
| `Exception in thread` | 0 |
| `OutOfMemoryError` | 0 |
| `no native implementation` | 0 |
| 画面 | 地形/水面、资源栏、命令栏、小地图、触控层均渲染，`FPS 49`（`diagnostics/r6/device/shot-allunits.png`） |

本轮同时修掉的问题：技能配置改由 DataSource 枚举（`CONFIG_FILES 15/15`）、`(listfile)` 损坏扇区导致的加载中断、
config 阶段 `CreateTimer`/`CreateGroup` 缺失。

**未验收**：技能实际效果（缺失的 59 个技能代码仍无实现）、其余对战图与战役章节、存档、内存多轮、设置项。

### 真机环境约束（新增，必须遵守）

1. 重装 APK 后 `MANAGE_EXTERNAL_STORAGE` 退回 `default`，`/sdcard/War3` 直读会失败（`StormLib cannot open archive … error=13`）。
   当前绕过方式：把地图放进应用私有目录 `files/War3/Maps/`（`adb shell run-as com.war3.mobile cp` 从 `/data/local/tmp` 复制）。
2. `adb push` 到 `/data/local/tmp` 若报 `remote fchown failed`，改用「先 push 到 `/sdcard/Android/data/com.war3.mobile/files/`，
   再由 shell 复制到 `/data/local/tmp`，最后 `run-as … cp`」的三段路径。
3. Git Bash 会把 `--es map /sdcard/...` 改写成 Windows 路径，必须加 `MSYS_NO_PATHCONV=1` 或用 `//sdcard/...`。
4. **`--es map` 传入不存在的路径会直接 `FATAL EXCEPTION` 崩进程**（R16），排查时容易被误判为渲染问题。

### 本轮新增待办

- R16：无效 `map` 参数应当降级为提示而非崩溃。
- R01 剩余项：59 个技能缺 JASS 实现，需先让 `SmashJassParser` 支持隐式 this `.method()` 调用，
  并让 `JassProgram.initialize(false)` 能只重放新增的 globals 段。
