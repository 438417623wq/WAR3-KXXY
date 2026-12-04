# Warsmash Android 开发版 0.5.0

本工程把 Warsmash 开源引擎移植到 Android，读取已有 Warcraft III 1.27 素材。它不执行 Windows 游戏二进制，不依赖 Wine / Box64 / Winlator。

**当前版本 `0.5.0-rts-dev`（versionCode 16），素材基线为 1.27。**

本轮用 Warsmash 上游 RTS 触屏覆盖层（`rts-overlay-src-0.5.138`，upstream PR #82）**替换了原来的自制悬浮球**：
旧 `com.war3.mobile.controls`（`ControlOverlayManager` / `FloatingHubView` / `HubDrawerPanel` / `ControlOverlayView` / `LayoutEditorView`）
整包删除，改为 `com.etheller.warsmash.input.touch`（逻辑，27 个类）+ `com.etheller.warsmash.android.Rts*`（视图，12 个类）+ `RtsOverlayHost` 接线。
真机已验收悬浮球、控制台面板、按键层、单指平移、双指缩放、长按框选、HUD 点击。详见 [交付说明](ANDROID_NATIVE_DELIVERY.md) 的 `0.5.0-rts-dev` 一节。

以下 0.4.4 及更早段落为历史验证记录。

0.4.4 是选择性兼容修复与内存优化；构建、自动回归和三张地图桌面运行已验证。详见 [更新说明](docs/UPSTREAM_BACKPORTS_1_27.md)。

以下 0.2.1 段落为历史验证记录。

在历史 0.2.1 版本上已验证：主菜单初始化、回音岛标准地图加载并连续推进（3000 帧 / tick 762 / 107 单位 / 约 114 fps）、触屏选中与右键移动、同进程多轮进退图不增长、音频文件按内容哈希落盘、**战役地图进入（恐怖之潮第一章 NightElfX01，15000 帧 / 149→134 单位）**。**不能据此声称**完整战役、自定义地图全兼容、电脑 AI、原版联机、真实可听音频或 GPU 画面等价已完成验收。

0.2.1 相对 0.2.0 的实质改动：修复 `Preloader()` 导致战役地图闪退（重放全局初始化把所有 `udg_*` 重置为 null），详见 `diagnostics/CAMPAIGN_INTRO_PRELOAD_RESET.md`。

## 构建

环境：JDK 21、Android SDK 35、Build Tools 35.0.0、NDK 27.2.12479018、CMake 3.31.6。Gradle Wrapper 8.9，Android Gradle Plugin 8.5.2。

必须显式设置 `ANDROID_HOME`，否则连 desktop 任务也会报 SDK location not found。

```powershell
cd E:\deepseek-harness\WAR3\WAR3-KXXY
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :android:assembleDebug :desktop:exportRuntimeClasspath --console=plain
```

`:android:preBuild` 依赖 `:desktop:validateShaders`，着色器离线校验器（glslang 16.6.0）缺失会直接构建失败，不会静默跳过。

输出：`android/build/outputs/apk/debug/android-debug.apk`，调试签名，包名 `com.war3.mobile`，仅 arm64-v8a。APK 不含暴雪 MPQ 素材。

## 本工作区部署

```powershell
powershell -ExecutionPolicy Bypass -File .\deploy-android.ps1 -Serial 2d77a485 -GameDirectory ..\war3data -Maps melee
```

脚本安装 APK，经 ADB 暂存到 `/data/local/tmp` 后以应用 UID 落入私有目录，逐项校验 SHA-256，免 root。原游戏目录只读，不会被修改。

应用素材路径：`/data/user/0/com.war3.mobile/files/War3/`，需要四个 MPQ：

- `war3.mpq`
- `War3x.mpq`
- `War3xLocal.mpq`
- `war3patch.mpq`

四个 MPQ（含 patch）统一经 StormLib 9.41 JNI 只读打开，不再依赖单独提取的 `patch127.mpq`。**注意**：patch 的 listfile 能读出（31,933 字节 / 468 行）不等于索引健康，482/483 列名无法独立解析，只有 408 个 patch 资源能靠基座名交叉解析。不要对外宣称 patch 索引正常。

## 启动与日志标记

正常打开应用进入主菜单。也可用 intent 直启地图：

```powershell
adb -s 2d77a485 shell am force-stop com.war3.mobile
adb -s 2d77a485 shell am start -n com.war3.mobile/.AndroidLauncher --es map Maps/EchoIsles.w3x
```

日志标记（`War3Native` tag）：

- `MENU_READY renderer=...`：菜单初始化结束
- `MAP_REQUESTED <path>`：仅代表发起地图加载
- `MAP_READY`：地图界面与 JASS 主入口完成初始化
- `MAP_RUNNING frames=... tick=... units=... fps=...`：帧与模拟持续推进

标记不等于可玩性验收，仍需看画面与实际操作。

## 工程结构

- `core` / `desktop`：上游引擎及桌面验证入口。
- `mobile-core`：构建时把 `core/src` 转译成 Android 适配源码（`preparePortable`），`mobile-image` 作为其源码目录一并编译。
- `mobile-image`：可移植像素缓冲、BLP1/TGA 解码、纯 Java baseline JPEG、GLES 着色器转换、CRC32C、`AudioCache` / `MobileAudio` 音频桥接。
- `android`：Android 入口、横屏 GLES3 宿主、`MapPicker`、`RtsControls`、`GameStorage`。
- `native`：StormLib JNI（只读 MPQ）。
- `tests`：批测、证据复核与各类独立校验脚本。

## 已知限制（v0.2 如实口径）

- **GPU 帧级验证未做**：RenderDoc 已就位但从未抓帧，桌面↔手机同机位对比也没有。
- **真实音频未验收**：声音文件已按内容哈希落盘并能播放，但 `Extensions.audio` 的时长仍返回固定 1 秒，3D 空间定位与音量/音高未实现，是否可听未经人工确认。
- **精确堆峰值未测**：现有内存数字来自轮询采样，不是精确峰值，也没有 4v4 满编场景。
- **10 轮循环只覆盖回音岛**：大地图与 4v4 未做。
- **外部存储迁移未接线**：`GameStorage.java` 已存在但无引用，仍只读 `getFilesDir()/War3`。
- **707 图运行矩阵未完成**，统一版本的 95% 标准图通过率**尚未得出**；历史证据存在多构建混合与一次并发写入事故，不能混合求通过率。
- 触屏顶栏提供“右键:关”、地图、A、停止/S、F1、Esc 五个按钮，其余输入沿用引擎；战斗与胜负流程未验收。
- **战役开场画面偏暗未定性**：恐怖之潮第一章能进入并运行，但地面几乎全黑（单位、可破坏物、粒子正常）。该图自带浓雾设置且依赖 DNC 地形光照，尚不能判断是雾、光照模型还是地形着色器的问题。
- 部分自定义地图仍会在空句柄、空模型、玩家槽越界（16 槽 vs 原版 24）等路径失败，属未修兼容问题。

## 证据

- 本版冒烟证据：`diagnostics/v0.2-baseline/`（菜单/地图截图、logcat）
- 交付说明与版本信息：`ANDROID_NATIVE_DELIVERY.md`
- 接手状态与剩余工作：`../WAR3_ANDROID_NATIVE_HANDOVER.md`、权威计划 `../WAR3_ANDROID_NATIVE_PLAN_V4.md`

源码基于 https://github.com/Retera/WarsmashModEngine ，遵循其 AGPL-3.0 及依赖许可证，见 LICENSE。原版素材单独保留，仅用于本机验证。
