# WAR3-KXXY — 魔兽争霸 III 安卓原生启动器

《魔兽争霸 III：冰封王座》**安卓原生移植**的启动器（launcher）层源码。

不执行 `War3.exe`，不依赖 Wine / Box64 / Winlator。启动器负责初始化 Android 运行环境、
装载 MPQ 数据源、配置 LibGDX GLES3 上下文、安装引擎扩展点，然后把控制权交给引擎的
主菜单（`WarsmashGdxMenuScreen`）。

> 上游引擎基于开源重实现 [Warsmash](https://github.com/Retera/WarsmashModEngine)（Java + LibGDX）。
> 本仓库**只包含启动器层**。

---

## 当前形态

启动器已经不是一个直接跳进游戏的 Activity，而是两级结构：

```
LauncherActivity（启动壳：资源就绪检查 / 资源包导入导出 / 地图中心 / 存储管理）
        │  点「进入游戏」，或自动直连
        ▼
AndroidLauncher（引擎入口：MPQ 校验 → 引擎初始化 → 主菜单 → 触控层挂载）
        │
        ▼
WarsmashGdxMenuScreen / WarsmashGdxMapScreen（对局内，浮层控件接管触控）
```

对局中的触控不再依赖引擎的鼠标模拟，而是由 `controls/` 这一层原生浮层**接管逻辑指针**，
再把换算后的坐标与按键事件注入引擎（详见下文「触控系统」与「引擎侧契约」）。

| 指标 | 值 |
|---|---|
| 启动器层文件 | 16 个 Java 类 |
| 启动器层代码量 | 约 7,000 行 |
| 入口 Activity | `LauncherActivity`（`.AndroidLauncher` 为引擎入口，仍可被直接启动） |
| 触控模式 | 滑屏直触 / 触控板 / 摇杆辅助 |

---

## 本仓库包含 / 不包含

| 包含 | 说明 |
|---|---|
| `android/src/main/java/com/war3/mobile/*.java` | 启动壳、引擎入口、存储、地图、资源包收发，共 6 个类 |
| `android/src/main/java/com/war3/mobile/controls/` | 触控浮层、方案存储、布局编辑器，共 10 个类 |
| `android/src/main/AndroidManifest.xml` | 单进程双 Activity、横屏、GLES 3.0 必需 |
| `android/build.gradle` | `:android` 模块构建脚本 |
| `docs/` | 操控系统的设计与实测记录（V5 设计稿 / V6 修复 / V7 手感调节） |
| `LICENSE` | AGPL-3.0（继承上游） |

| 不包含 | 原因 |
|---|---|
| 引擎源码（`core` / `jassparser` / `fdfparser` / `shared` / `mobile-core` / `desktop`） | 本仓库只放启动器；引擎为独立工程 |
| 原生库源码与 JNI（`native/`，StormLib + `storm_jni.cpp`） | 同上，随引擎工程发布 |
| 游戏素材（`war3.mpq` / `War3x.mpq` / `War3xLocal.mpq` / `war3patch.mpq`、地图、模型贴图） | 暴雪版权数据，不随源码分发 |

---

## 目录结构

```
android/
├── build.gradle
└── src/main/
    ├── AndroidManifest.xml
    └── java/com/war3/mobile/
        ├── LauncherActivity.java          # 启动壳：四个分页 + 资源包收发
        ├── AndroidLauncher.java           # 引擎入口 Activity
        ├── GameStorage.java               # 存储根目录、核心包清点、最近记录、清理
        ├── MapCatalog.java                # 地图扫描与分类（标题 / 人数 / 来源）
        ├── MapPicker.java                 # 旧版地图选择对话框（兼容保留）
        ├── ResourcePackageImporter.java   # ZIP 资源包导入
        ├── ResourcePackageExporter.java   # 选择性打包导出
        └── controls/                      # 触控层
            ├── ControlMode.java           # 三种操控模式枚举
            ├── ControlProfile.java        # 一套方案的完整数据模型
            ├── ControlButton.java         # 单个虚拟按键（动作 / 触发 / 形状 / 位置）
            ├── ControlProfileStore.java   # 方案持久化（内置 + 用户，JSON）
            ├── ControlOverlayView.java    # 浮层本体：按键绘制与命中
            ├── TouchInputRouter.java      # 触摸 → 引擎事件注入
            ├── ControlOverlayManager.java # 生命周期、抽屉、编辑器、缩放联动
            ├── FloatingHubView.java       # 可拖拽 / 停靠的悬浮球
            ├── HubDrawerPanel.java        # 抽屉面板（模式 / 方案 / 布局 / 手感）
            └── LayoutEditorView.java      # 布局编辑器（拖动缩放按键）

docs/
├── WAR3_ANDROID_CONTROLS_V5_HANDOVER.md   # 操控系统设计稿与方案取舍
├── WAR3_ANDROID_CONTROLS_V6_FIXES.md      # 真机实测后的三个硬伤修复
└── WAR3_ANDROID_CONTROLS_V7_TUNING.md     # 三个手感滑块的落地记录
```

---

## 各类职责

### `LauncherActivity` — 启动壳

纯 Android 原生界面（无 LibGDX），深色金色风格，左侧栏常驻资源状态：

- 「核心资源已就绪 (n/4)」与主按钮（`▶ 进入游戏` / `📥 先导入资源`）。
- 四个分页：
  - **主页**：快速开玩、最近游玩、常用操作入口。
  - **地图中心**：按类别浏览全部地图（战役 / 对战 / 自定义 / 外部导入），右侧看详情（标题、人数、
    大小、时间、版本徽章）并直接启动；官方内置地图标记为受保护，不可删除。
  - **传输**：一键导入 ZIP 资源包、导出备份包，两个方向都带前置校验。
  - **存储**：核心包逐项清点、可用空间、清理临时文件 / 外部地图 / 自定义素材、重置游戏数据。
- **直连逻辑** `shouldBypassToGame()`：当 4 个核心 MPQ 齐备，且满足「用户开启了自动直连」
  或 intent 带了调试参数（`map` / `glProfile` / `dumpShaders` / `stormProbe` / `heapDump` /
  `lifecycleCycles`）时，直接 `forwardToGame()` 跳过界面，保持 `adb` 调试脚本行为不变。
- 透传 intent：转交引擎入口时保留原有 extras，只剥掉 `stay_in_launcher` 与 `initial_tab`；
  并从地图中心带出 `map` 相对路径，同时写入最近游玩记录。

调试用 intent 参数：

| extra | 作用 |
|---|---|
| `--es stay_in_launcher true` | 即使资源就绪也停在启动壳（默认会直连游戏） |
| `--ei initial_tab <0..3>` | 指定打开的分页：0 主页 / 1 地图中心 / 2 传输 / 3 存储 |

### `AndroidLauncher` — 引擎入口

`AndroidApplication` 子类，`onCreate` 里按顺序完成：

1. 校验应用私有目录下四个 MPQ 是否存在，缺失即抛出可读错误（`缺少游戏素材: …`）。
2. 把 APK 内 `assets/` 递归解到 `files/engine/`（引擎运行期要按文件路径访问的资源）。
3. 用字符串拼出一份 ini（`[DataSources]` 6 个数据源 + `[Emulator]`），交给 `WarsmashConstants.loadConstants`。
4. 先调 `GameSettings.get()` —— 让持久化的音量/音乐/画面设置在任何 screen 构造之前就写进
   `WarsmashConstants`，避免"设置只在下次启动生效"。
5. 配置 `AndroidApplicationConfiguration`（`useGL30` / 沉浸模式 / 关闭加速度计与罗盘）。
6. `initialize(...)` 内：设 `warsmash.mpq.backend=storm`（走 StormLib JNI 读 MPQ，而非常规 Java 解析器）、
   安装扩展点、创建主菜单、必要时直接按 intent 的 `map` 参数进图。
7. 解析调试开关（GL 错误追踪、着色器导出、纹理导出、MPQ 探测、堆快照、生命周期循环）。
8. 安装触控层 `ControlOverlayManager`，并 `FLAG_KEEP_SCREEN_ON`。
9. 任一步抛异常 → 降级为一个 `TextView` 错误页，把异常文本直接显示给用户，而不是白屏闪退。

### `GameStorage` — 存储与清点

- 目录解析：优先外部私有目录（`getExternalFilesDir`），回退到旧版 `getFilesDir()/War3`，
  统一入口避免历史上"shell 建的目录 app 进程无权限读"的坑。
- `CORE` 四个核心包的定义与中文标签，`canonicalCoreName()` 做大小写归一
  （`War3x.mpq` / `war3x.mpq` 视为同一个）。
- `inspect()` 产出 `StorageReport`：逐项存在性、已就绪计数、可用空间。
- 最近游玩记录（滚动上限）、自动直连开关。
- 清理动作：临时文件、外部导入地图、自定义素材、重置游戏数据，均返回处理数量。
- 子目录入口：`savesDir` / `controlsDir` / `externalMapsDir`。

### `MapCatalog` — 地图扫描

- 递归扫描地图目录，产出 `MapEntry`：相对路径、文件名、解析后的标题、类别、是否外部导入、
  是否资料片、最大人数、大小、修改时间、是否最近玩过。
- `classify()` 按路径归类（战役 / 对战 / 自定义 / 外部）；`isExternalRelativePath()` 判定来源。
- 标题清洗：剥掉 `|cAARRGGBB` / `|r` 颜色标签，从 `(4)EchoIsles` 这类前缀取人数，输出 `versionBadge()`。

### `MapPicker` — 旧版选择器

基于 `AlertDialog` 的地图浏览器，扫描 `.w3x` / `.w3m` 后交给 `WarsmashGdxMenuScreen`。
已被启动壳的地图中心取代，保留用于兼容与快速调试。

### `ResourcePackageImporter` / `ResourcePackageExporter` — 资源包收发

- **导入**：读 ZIP，自动剥离多余的外层目录、把 MPQ 文件名大小写规范化、过滤 `.exe` / `.dll`
  等无用文件，按内容分派到核心包 / 地图 / 自定义素材目录，完成即可直接开玩。
- **导出**：自由勾选要打包的内容（存档、触控键位方案、外部导入地图、自定义模型材质、
  完整核心 MPQ），生成一个 ZIP 供换机或分享。

### `controls/` — 触控层

见下一节。

---

## 触控系统

设计动机与踩坑记录见 `docs/` 下三份文档。实现要点：

### 三种操控模式（`ControlMode`）

| 模式 | id | 行为 |
|---|---|---|
| 滑屏直触 | `RTS_PAN_DIRECT` | 点哪打哪，单指拖屏移镜头。默认模式 |
| 触控板 | `TRACKPAD` | 手指当鼠标，相对移动逻辑指针 |
| 摇杆辅助 | `JOYSTICK` | 屏幕角落摇杆连续推拉镜头 |

### 虚拟指针

覆盖层对**每一个** `MotionEvent` 都消费，因此 libGDX 的 `AndroidInput` 收不到触摸，
`Gdx.input.getX()/getY()` 会恒为 `0,0`，光标、悬停高亮、边缘滚屏、技能预览会全部错位。
解决办法是把"逻辑鼠标位置"外置：覆盖层在 DOWN / MOVE / UP 时把触点换算成引擎坐标写进
`com.etheller.warsmash.util.VirtualPointer`，引擎侧改读它。进入对局时先置屏幕中央，
离开时 `clear()` 交还真实指针。

### 手势与按键

- 单指拖拽 → 平移镜头，灵敏度按 `profile.pan.sensitivity` 缩放；可选惯性滑行（RTS 场景默认关）。
- 双指捏合 → 引擎预设档位缩放；双指右击、三指 ESC 可开关。
- 静止按住 `boxHoldMs`（默认 260 ms）→ 进入框选；松手提交选择框。
- 虚拟按键动作：`KEY` / `MOUSE_BUTTON_TOGGLE` / `MOUSE_RIGHT_ONCE` / `BOX_SELECT` / `CAMERA_JOYSTICK`；
  触发方式：`TAP` / `HOLD` / `TOGGLE` / `COMBO`；形状：圆 / 胶囊 / 圆角矩形。

### 抽屉与编辑器

悬浮球可拖动并停靠边缘（记住边与纵向比例），点开抽屉，四个区块：

1. **操控模式** — 三选一，即时切换。
2. **操控方案 · 点击即切换** — 内置三套（`builtin_rts` / `builtin_campaign` / `builtin_trackpad`）
   加用户方案，支持复制、重命名、删除、恢复内置。
3. **按键布局** — 进入 `LayoutEditorView` 直接拖动 / 缩放按键，保存即生效。
4. **手感调节 · 拖动即时生效** — 三个滑块：

| 滑块 | 范围 | 步长 | 默认 | 落点 |
|---|---|---|---|---|
| 滑屏速度 | 0.40× ~ 2.00× | 0.05 | 1.00× | `profile.pan.sensitivity` |
| 框选长按 | 120 ~ 800 ms | 10 ms | 260 ms | `profile.gestures.boxHoldMs` |
| 视野缩放 | 0.60× ~ 1.80× | 0.02 | 1.00× | `profile.camera.zoom` → `GameCameraManager.zoomScale` |

拖动过程中**不落盘、不重建面板**（否则 SeekBar 会被销毁重建、手指还在屏上滑块就回弹），
松手时才 `saveProfileQuiet()` 写入。

### 方案持久化

`ControlProfileStore` 以 JSON 存方案（`SCHEMA_VERSION = 1`），维护一个 `index`（当前激活 id +
方案列表）。`ControlProfile.sanitize()` 对所有字段做范围钳制，保证外部改坏的 JSON 也能安全加载。

---

## 引擎侧契约

启动器层引用以下引擎成员，**引擎工程需要保持这些签名**，否则本目录无法编译（这也正是
本仓库单独不可构建的原因）：

| 引擎侧成员 | 用途 |
|---|---|
| `com.etheller.warsmash.WarsmashGdxMultiScreenGame` / `WarsmashGdxMenuScreen` | 引擎入口与主菜单；`startMap(path)` 直接进图 |
| `WarsmashGdxMapScreen` | 对局 screen，触控层在其上挂载 |
| `com.etheller.warsmash.util.VirtualPointer` | 逻辑指针坐标（`getX` / `getY` / 写入 / `clear`），`MeleeUI` 读它摆放光标 |
| `camera.GameCameraManager.queueZoomScale(float)` / `getZoomScale()` | 连续视野缩放倍率，经 `applyAtRate` 平滑推拉；读档时复位为 1 |
| `com.etheller.warsmash.util.GameSettings` | 持久化画面 / 音量设置，screen 构造前读取 |
| `datasources.StormProbe.inspect(path)` | MPQ 探测报告 |
| `RenderDiagnostics.glError(...)` | GL 错误追踪回调 |
| `save.SaveGameManager` 等 | 存档读写，导出备份时按 `GameStorage.savesDir()` 取目录 |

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

### 放回工程

`build.gradle` 依赖同级的引擎模块与资源目录，因此本目录需要作为 `:android` 模块
放回多模块工程中：

```
<project>/
├── settings.gradle        # include 'android'
├── core/assets/           # 引擎资产
├── resources/             # 引擎资源
├── native/CMakeLists.txt  # StormLib JNI
├── mobile-core/           # 引擎的 Android 适配层
└── android/               # ← 本仓库内容
```

命令：

```bash
./gradlew :android:assembleDebug
```

产物：`android/build/outputs/apk/debug/android-debug.apk`

---

## 运行前提

必须自备**正版**《魔兽争霸 III：冰封王座》1.27 数据文件。推荐用启动壳的「传输 → 一键导入
ZIP 资源包」，它会自动剥外层目录、规范 MPQ 大小写并放到正确位置；手工部署则放到应用私有目录：

```
/data/data/com.war3.mobile/files/War3/
├── war3.mpq
├── War3x.mpq
├── War3xLocal.mpq
└── war3patch.mpq
```

缺失时启动器不会崩溃：启动壳提示「缺少核心包 (n/4)」并引导到导入页，引擎入口则显示
「原生引擎初始化失败 / 缺少游戏素材」错误页。

---

## 调试用 intent 参数（仅 Debug 构建）

```bash
# 直接进图
adb shell am start -n com.war3.mobile/.AndroidLauncher \
  --es map '/data/user/0/com.war3.mobile/files/War3/Maps/FrozenThrone/(2)EchoIsles.w3x'

# 打开 GL 错误追踪
--ez glProfile true
# 导出着色器源码与编译日志
--ez dumpShaders true
# 按路径子串导出解码后的纹理
--es dumpTexture <substring>
# 探测 MPQ（StormLib 读 listfile 等）
--ez stormProbe true
# 堆快照
--ez heapDump true
# 生命周期循环测试（0..10，需同时给 map）
--ei lifecycleCycles 10 --es map <path>
# 停在启动壳 / 指定分页
--ez stay_in_launcher true --ei initial_tab 2
```

> 带调试参数启动会被启动壳的 `shouldBypassToGame()` 识别并原样透传给引擎入口，
> 因此 `adb` 脚本无需改成 `.LauncherActivity`。

---

## 已知限制（如实记录）

- 本仓库**单独不可编译**：缺 `mobile-core`、`core`、`native` 等同级模块与上表的引擎成员。
- 音频仍是简化实现：`getDuration` 固定返回 `1f`，3D 定位/音高未做完整实现；
  音量受 `GameSettings` 的 `sfxVolume` 缩放，未开启音效时按 0 播放。
- `wireframeExtension` 为空实现（GLES 没有稳定的线框模式）。
- 只支持 `arm64-v8a`，无 32 位与模拟器 ABI。
- 游戏素材、地图、渲染结果均不在仓库内，因此仓库内**没有任何画面证据**。
- 触控层是为直触式 RTS 设计的；`TRACKPAD` / `JOYSTICK` 两种模式为可选旁路，实测覆盖度不如默认模式。

---

## 文档

| 文档 | 内容 |
|---|---|
| [`docs/WAR3_ANDROID_CONTROLS_V5_HANDOVER.md`](docs/WAR3_ANDROID_CONTROLS_V5_HANDOVER.md) | 操控系统设计稿：方案对比、为何放弃相对光标、整体蓝图 |
| [`docs/WAR3_ANDROID_CONTROLS_V6_FIXES.md`](docs/WAR3_ANDROID_CONTROLS_V6_FIXES.md) | 真机实测后的三个硬伤：光标钉在左上角、短按框选失效、长按误判，含根因与修复 |
| [`docs/WAR3_ANDROID_CONTROLS_V7_TUNING.md`](docs/WAR3_ANDROID_CONTROLS_V7_TUNING.md) | 三个手感滑块的落地记录：为什么不用普通 SeekBar、连续缩放如何与捏合叠加 |

---

## 许可

AGPL-3.0，见 [LICENSE](LICENSE)。上游引擎为 Warsmash（AGPL-3.0），
本仓库为其安卓原生移植的启动器层衍生物，同样以 AGPL-3.0 发布。

本项目不包含、也不分发任何暴雪娱乐的版权素材；使用需自备正版游戏文件。
