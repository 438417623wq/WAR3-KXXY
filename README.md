# WAR3-KXXY — 魔兽争霸 III 安卓原生移植

《魔兽争霸 III：冰封王座》的**安卓原生移植**工程：一个可直接在手机上跑起来、不经过 Wine /
Box64 / Winlator 的完整实现。

仓库包含两部分，且只有这两部分：

| 部分 | 说明 |
|---|---|
| **引擎** | 上游开源重实现 [Warsmash](https://github.com/Retera/WarsmashModEngine)（Java + LibGDX）的移植分支，含本项目为其补齐的存档、任务、电影滤镜与移动端适配钩子 |
| **启动器** | `android/` 模块。启动壳、存储与地图管理、资源包收发、原生触控浮层 |

> 不执行 `War3.exe`。启动器直接装载 MPQ 数据源、初始化 GLES3 上下文，
> 然后把控制权交给引擎的主菜单，全程走原生代码路径。

**版本**：`0.5.2-visuals-dev`（versionCode 18），使用 Warcraft III 1.27 MPQ 素材。

本版修复自定义游戏可见度、血条遮挡菜单及封面黑块。三张地图、五个可见度运行场景验证通过，已安装到手机复核封面、开局和菜单。详见 [0.5.2 修复说明](docs/CUSTOM_GAME_VISUAL_FIXES_0_5_2.md) 与 [Android 说明](README_ANDROID.md)。完整通关和全部地图兼容不在本轮验收范围；此前 0.4.4 更新见 [1.27 兼容更新说明](docs/UPSTREAM_BACKPORTS_1_27.md)。

---

## 现在能做什么

| 能力 | 状态 |
|---|---|
| 原生启动、进主菜单、选地图开局 | 可用 |
| 触控操作（点哪打哪 / 拖屏移镜头 / 框选 / 虚拟按键） | 可用，三种操控模式 |
| 画面设置、音量设置、设置持久化 | 可用 |
| 存档 / 读档（WSM1 容器） | 可用 |
| 任务面板、任务原生函数 | 可用 |
| 电影滤镜（淡入淡出、过场） | 可用 |
| 资源包导入 / 导出（ZIP） | 可用 |
| 音频 | 已解析 WAV/FLAC/Ogg/MP3 时长；3D 定位、音高与听感仍未完整验收 |
| 线框模式 | **空实现**（GLES 无稳定线框） |
| ABI | **仅 `arm64-v8a`** |

---

## 仓库结构

```
android/          启动器层（本项目的安卓外壳）
core/             引擎核心：渲染、模拟、UI、FDF、JASS 绑定、存档
jassparser/       JASS 解析与解释
fdfparser/        FDF 界面描述解析
shared/           引擎与工具共享代码
mobile-core/      引擎的 Android 适配层
desktop/          桌面端入口（同一引擎的调试与对照环境）
native/           StormLib + storm_jni.cpp（MPQ 读取）
resources/        引擎资源
tests/            引擎侧用例与诊断 / 回放脚本
diagnostics/      各轮诊断的开关说明与结论（原始抓取产物不入库）
docs/             操控层设计记录与上游文档
```

引擎与启动器的分工是单向的：**启动器依赖引擎，引擎不认识启动器**。两者的唯一接触面是
几处平台钩子（见下文「引擎侧契约」）。

---

## 启动器层

`android/src/main/java/com/war3/mobile/` 共 16 个类、约 7,000 行，分三层：

```
LauncherActivity（启动壳：资源就绪检查 / 资源包导入导出 / 地图中心 / 存储管理）
        │  点「进入游戏」，或自动直连
        ▼
AndroidLauncher（引擎入口：MPQ 校验 → 引擎初始化 → 主菜单 → 触控层挂载）
        │
        ▼
WarsmashGdxMenuScreen / WarsmashGdxMapScreen（对局内，浮层控件接管触控）
```

| 类 | 职责 |
|---|---|
| `LauncherActivity` | 启动壳。四个分页：主页 / 地图中心 / 传输 / 存储；核心包 `n/4` 状态、最近游玩、自动直连判定 |
| `AndroidLauncher` | 引擎入口。MPQ 校验 → 解包 assets → 拼 ini → 读设置 → 配置 GLES3 → 建主菜单 → 挂触控层；异常降级为可读错误页 |
| `GameStorage` | 存储根目录解析、四个核心包清点与大小写归一、可用空间、最近记录、自动直连开关、各类清理与重置 |
| `MapCatalog` | 地图扫描与分类，清洗 `\|cAARRGGBB` 颜色标签，从 `(4)EchoIsles` 解析人数，标记外部导入与资料片 |
| `MapPicker` | 旧版地图对话框，保留用于兼容与快速调试 |
| `ResourcePackageImporter` | ZIP 导入：剥外层目录、规范 MPQ 大小写、过滤 exe/dll |
| `ResourcePackageExporter` | 选择性导出：存档 / 键位方案 / 外部地图 / 自定义素材 / 核心 MPQ |
| `controls/`（10 类） | 触控浮层：模式、方案、命中、事件注入、悬浮球与抽屉、布局编辑器 |

### 启动壳的分页

- **主页** — 快速开玩、最近游玩、常用入口。
- **地图中心** — 按类别浏览（战役 / 对战 / 自定义 / 外部导入），右侧看详情并直接启动；
  官方内置地图受保护不可删。
- **传输** — 一键导入 ZIP 资源包、导出备份包，双向带前置校验。
- **存储** — 核心包逐项清点、可用空间、清理临时文件 / 外部地图 / 自定义素材、重置游戏数据。

`shouldBypassToGame()`：核心 MPQ 齐备且（开启了自动直连 或 intent 带调试参数）时直接跳过界面，
保证 `adb` 调试脚本行为不变；转交引擎时保留原有 extras，只剥掉 `stay_in_launcher` 与 `initial_tab`。

### 触控系统

对局中不依赖引擎的鼠标模拟，而是由原生浮层**接管逻辑指针**，再把换算后的坐标与按键注入引擎。

三种模式（`ControlMode`）：

| 模式 | id | 行为 |
|---|---|---|
| 滑屏直触 | `RTS_PAN_DIRECT` | 点哪打哪，单指拖屏移镜头。默认 |
| 触控板 | `TRACKPAD` | 手指当鼠标，相对移动逻辑指针 |
| 摇杆辅助 | `JOYSTICK` | 角落摇杆连续推拉镜头 |

手势与按键：单指拖拽平移（灵敏度可调，可选惯性滑行），双指捏合走引擎档位缩放，双指右击、
三指 ESC 可开关，静止按住 `boxHoldMs` 进入框选。按键动作 `KEY` / `MOUSE_BUTTON_TOGGLE` /
`MOUSE_RIGHT_ONCE` / `BOX_SELECT` / `CAMERA_JOYSTICK`，触发 `TAP` / `HOLD` / `TOGGLE` / `COMBO`。

抽屉四块：操控模式、操控方案（内置三套 + 用户方案，支持复制 / 改名 / 删除 / 恢复）、按键布局
（`LayoutEditorView` 直接拖动缩放）、手感调节（三个滑块，拖动即时生效）：

| 滑块 | 范围 | 步长 | 默认 | 落点 |
|---|---|---|---|---|
| 滑屏速度 | 0.40× ~ 2.00× | 0.05 | 1.00× | `profile.pan.sensitivity` |
| 框选长按 | 120 ~ 800 ms | 10 ms | 260 ms | `profile.gestures.boxHoldMs` |
| 视野缩放 | 0.60× ~ 1.80× | 0.02 | 1.00× | `profile.camera.zoom` → `GameCameraManager.zoomScale` |

拖动过程中不落盘、不重建面板（否则 SeekBar 会被销毁重建、手指还在屏上滑块就弹回），
松手才 `saveProfileQuiet()` 写入。方案以 JSON 持久化，`sanitize()` 对全部字段做范围钳制，
外部改坏的 JSON 也能安全加载。

---

## 引擎侧改动

在上游基础上的主要增补，按主题分类。

### 存档（`core/.../save/`）

`WSM1` 容器：固定前缀 + 有界未压缩目录头 + GZIP(UTF-8 JSON) 快照。世界快照的捕获与恢复覆盖
单位、可破坏物、玩家与 JASS 全局变量表；配套 `SaveLoadDialogController` /
`LoadSavedGameScreenController` 两个界面控制器。

### 任务与电影

- `simulation/quests/CQuest`、`CQuestItem` 与 `QuestNatives`：补齐任务原生函数，
  空 handle 按 no-op 语义处理，owner 被销毁后对子项的写入失效。
- `viewer5/.../CineFilter` 与 `CineFilterNatives`：电影滤镜按模拟时间推进，
  模态暂停时冻结淡入淡出，不再受帧率影响。

### 移动端适配钩子

| 钩子 | 作用 |
|---|---|
| `util/VirtualPointer` | 让平台浮层拥有"逻辑鼠标位置"。浮层消费了所有 `MotionEvent`，libGDX 收不到触摸、`Gdx.input` 恒为 (0,0)，光标会钉在左上角，悬停高亮 / 拾取 / 边缘滚屏 / 技能预览连带错位 |
| `GameCameraManager.queueZoomScale()` / `getZoomScale()` | 连续缩放倍率，经 `applyAtRate` 平滑推拉，与捏合档位可叠加，读档复位为 1 |
| `util/NativeTextInput` | 单行文本输入平台钩子。桌面仍用 FDF 输入框，安卓装一个原生对话框实现以支持中文输入法 |
| `util/AudioSettings` | 各音频后端之前的统一策略，只跟踪仍在播放的循环声道 |
| `util/StatefulRandom` | `java.util.Random` 的 48 位 LCG，但状态可显式导出，便于存档与回放 |
| `util/FrameDiagnostics` | 可选逐帧证据采集，关闭时不安装任何 GL 拦截器 |

### 对局与界面

`MeleeUI`、`MenuUI`、`OptionsPanelController`、`MusicPlayer` / `MusicPlayerLibGDX`、`GameUI`、
`SimpleButtonFrame`、两个 `WarsmashGdx*Screen`；模拟侧的 `CSimulation` / `CUnit` / `CPlayer` /
`CDestructable` / `HandleIdAllocator` / `CAbilityHero` / 迷雾修饰器 / `CHashtable` /
`CTimerSleepAction` / `CSoundFilename`；渲染侧的 `War3MapViewer`、`rendersim` 三个类、
`UnitSound` / `AudioBufferSource`；`jassparser` 的 `GlobalScope` / `NativeJassFunction` /
`Trigger` 与新增的 `debug/JassDiagnostics`。

---

## 引擎侧契约

启动器依赖以下引擎成员，**改名或改签名会直接编译失败**：

| 成员 | 用途 |
|---|---|
| `WarsmashGdxMultiScreenGame` / `WarsmashGdxMenuScreen` | 引擎入口与主菜单，`startMap(path)` 直接进图 |
| `WarsmashGdxMapScreen` | 对局 screen，触控层在其上挂载 |
| `util.VirtualPointer` | 逻辑指针坐标（`getX` / `getY` / 写入 / `clear`），`MeleeUI` 读它摆放光标 |
| `camera.GameCameraManager.queueZoomScale(float)` / `getZoomScale()` | 连续缩放倍率 |
| `util.GameSettings` | 持久化画面 / 音量设置，screen 构造前读取 |
| `datasources.StormProbe.inspect(path)` | MPQ 探测报告 |
| `RenderDiagnostics.glError(...)` | GL 错误追踪回调 |
| `save.SaveGameManager` 等 | 存档读写，目录由 `GameStorage.savesDir()` 决定 |

---

## 构建

### 前提

| 项 | 版本 |
|---|---|
| JDK | 21 |
| Android SDK | compileSdk 35 / minSdk 26 / targetSdk 33 |
| Android NDK | 27.2.12479018 |
| CMake | 3.31.6 |
| Gradle | 8.9（AGP 8.5.2） |
| 设备 ABI | 仅 `arm64-v8a` |

模块（`settings.gradle`）：`desktop`、`core`、`server`、`shared`、`fdfparser`、`jassparser`、
`mobile-core`、`android`。

### 命令

```bash
# 安卓
./gradlew :android:assembleDebug
# 产物：android/build/outputs/apk/debug/android-debug.apk

# 桌面（同一引擎，用来对照问题是否与平台相关）
./gradlew :desktop:run
```

---

## 运行前提

必须自备**正版**《魔兽争霸 III：冰封王座》1.27 数据文件。安卓上推荐用启动壳的
「传输 → 一键导入 ZIP 资源包」，它会自动剥外层目录、规范 MPQ 大小写并放到正确位置；
手工部署则放到应用私有目录：

```
/data/data/com.war3.mobile/files/War3/
├── war3.mpq
├── War3x.mpq
├── War3xLocal.mpq
└── war3patch.mpq
```

缺失时启动器不会崩溃：启动壳提示「缺少核心包 (n/4)」并引导到导入页，引擎入口显示
「原生引擎初始化失败 / 缺少游戏素材」错误页。

---

## 调试

启动壳与引擎入口都接受以下 intent 参数（仅 Debug 构建生效）：

| 参数 | 作用 |
|---|---|
| `--es map <path>` | 直接进指定地图 |
| `--ez glProfile true` | GL 错误追踪 |
| `--ez dumpShaders true` | 导出着色器源码与编译日志 |
| `--es dumpTexture <substr>` | 按路径子串导出解码后的纹理 |
| `--ez stormProbe true` | StormLib 探测 MPQ（读 listfile 等） |
| `--ez heapDump true` | 堆快照 |
| `--ei lifecycleCycles <0..10>` | 生命周期循环测试（需同时给 map） |
| `--ez stay_in_launcher true` | 即使资源就绪也停在启动壳 |
| `--ei initial_tab <0..3>` | 指定分页：0 主页 / 1 地图中心 / 2 传输 / 3 存储 |

```bash
adb shell am start -n com.war3.mobile/.LauncherActivity \
  --es map '/data/user/0/com.war3.mobile/files/War3/Maps/FrozenThrone/(2)EchoIsles.w3x'
```

`tests/` 下另有 r3 系列脚本（批处理、抓帧、截图、RenderDoc），对应产物落在 `diagnostics/`。

---

## 文档

| 文档 | 内容 |
|---|---|
| [`docs/WAR3_ANDROID_CONTROLS_V5_HANDOVER.md`](docs/WAR3_ANDROID_CONTROLS_V5_HANDOVER.md) | 操控系统设计稿：方案对比、为何放弃相对光标 |
| [`docs/WAR3_ANDROID_CONTROLS_V6_FIXES.md`](docs/WAR3_ANDROID_CONTROLS_V6_FIXES.md) | 真机实测三个硬伤：光标钉在左上角、短按框选失效、长按误判，含根因与修复 |
| [`docs/WAR3_ANDROID_CONTROLS_V7_TUNING.md`](docs/WAR3_ANDROID_CONTROLS_V7_TUNING.md) | 三个手感滑块：为什么不用普通 SeekBar、连续缩放如何与捏合叠加 |
| [`docs/UPSTREAM_WARSMASH_README.md`](docs/UPSTREAM_WARSMASH_README.md) | 上游 Warsmash 原始 README（ini 配置、构建方式等） |
| [`diagnostics/DIAG_SWITCHES.md`](diagnostics/DIAG_SWITCHES.md) | 诊断开关总表 |
| `diagnostics/r3/*.md` | R3 各轮的 STATUS / RESULTS / HANDOFF 记录 |

`diagnostics/` 只保留结论文件：设备抓取与 APK 解包产物（单轮可达 1.5 GB，含数千
`.class` / `.jar` / `.vert` / `.frag`）已由 `.gitignore` 排除，可用 `tests/` 下脚本重跑重建。

---

## 已知限制（如实记录）

- **音频**仍是简化实现：`getDuration` 固定返回 `1f`，3D 定位 / 音高未做完整实现；
  音量受 `GameSettings` 的 `sfxVolume` 缩放，未开启音效时按 0 播放。
- `wireframeExtension` 为空实现。
- 只支持 `arm64-v8a`，无 32 位与模拟器 ABI。
- 游戏素材、地图、渲染结果均不在仓库内，因此仓库内**没有任何画面证据**。
- 触控层是为直触式 RTS 设计的；`TRACKPAD` / `JOYSTICK` 两种模式为可选旁路，
  实测覆盖度不如默认模式。
- 引擎对上游的移植以"能跑通战役与对战"为目标，部分冷门 JASS 原生函数仍可能缺失。

---

## 许可

AGPL-3.0，见 [LICENSE](LICENSE)。上游引擎为 Warsmash（作者 Retera 等，AGPL-3.0），
本仓库是其安卓原生移植的衍生物，同样以 AGPL-3.0 发布。

本项目不包含、也不分发任何暴雪娱乐的版权素材；使用需自备正版游戏文件。
