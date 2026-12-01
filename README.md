# WAR3-KXXY — 魔兽争霸 III 安卓原生启动器

《魔兽争霸 III：冰封王座》**安卓原生移植**的启动器（launcher）层源码。

不执行 `War3.exe`，不依赖 Wine / Box64 / Winlator。启动器负责初始化 Android 运行环境、
装载 MPQ 数据源、配置 LibGDX GLES3 上下文、安装引擎扩展点，然后把控制权交给引擎的
主菜单（`WarsmashGdxMenuScreen`）。

> 上游引擎基于开源重实现 [Warsmash](https://github.com/Retera/WarsmashModEngine)（Java + LibGDX）。
> 本仓库**只包含启动器层**。

---

## 本仓库包含 / 不包含

| 包含 | 说明 |
|---|---|
| `android/src/main/java/com/war3/mobile/` | 启动器 4 个类 |
| `android/src/main/AndroidManifest.xml` | 单 Activity、横屏、GLES 3.0 必需 |
| `android/build.gradle` | `:android` 模块构建脚本 |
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
        ├── AndroidLauncher.java   # 入口 Activity，串联全部初始化
        ├── RtsControls.java       # 触控辅助层（虚拟按键 / ESC 等）
        ├── MapPicker.java         # 地图选择对话框
        └── GameStorage.java       # 存储目录解析（应用私有目录）
```

---

## 四个类各自做什么

### `AndroidLauncher`

`AndroidApplication` 子类，`onCreate` 里按顺序完成：

1. 校验应用私有目录 `files/War3/` 下四个 MPQ 是否存在，缺失即抛出可读错误（`缺少游戏素材: …`）。
2. 把 APK 内 `assets/` 递归解到 `files/engine/`（引擎运行期要按文件路径访问的资源）。
3. 用字符串拼出一份 ini（`[DataSources]` 6 个数据源 + `[Emulator]`），交给 `WarsmashConstants.loadConstants`。
4. 先调 `GameSettings.get()` —— 让持久化的音量/音乐/画面设置在任何 screen 构造之前就写进
   `WarsmashConstants`，避免"设置只在下次启动生效"。
5. 配置 `AndroidApplicationConfiguration`（`useGL30` / 沉浸模式 / 关闭加速度计与罗盘）。
6. `initialize(...)` 内：设 `warsmash.mpq.backend=storm`（走 StormLib JNI 读 MPQ，而非常规 Java 解析器）、
   安装扩展点、创建主菜单、必要时直接按 intent 的 `map` 参数进图。
7. 安装触控层 `RtsControls`，并 `FLAG_KEEP_SCREEN_ON`。
8. 任一步抛异常 → 降级为一个 `TextView` 错误页，把异常文本直接显示给用户，而不是白屏闪退。

`dispatchTouchEvent` 里先给 `RtsControls` 拦截，未消费才下发给 LibGDX。

### `RtsControls`

浮在 GLSurfaceView 之上的 Android 原生视图层（不是 LibGDX 舞台），用于 RTS 在手机上必需的
辅助操作：虚拟按键、滚动、ESC 等。以 `Rect` 命中判定决定是否拦截触摸。

### `MapPicker`

基于 `AlertDialog` 的地图浏览器：递归扫描应用私有地图目录，列出 `.w3x` / `.w3m`，
选中后交给 `WarsmashGdxMenuScreen` 装载。

### `GameStorage`

解析并创建应用私有存储目录（`getFilesDir()`），提供统一入口，避免历史上
"shell 建的目录 app 进程无权限读"的坑。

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

必须自备**正版**《魔兽争霸 III：冰封王座》1.27 数据文件，放到应用私有目录：

```
/data/data/com.war3.mobile/files/War3/
├── war3.mpq
├── War3x.mpq
├── War3xLocal.mpq
└── war3patch.mpq
```

缺失时启动器不会崩溃，会显示"原生引擎初始化失败 / 缺少游戏素材"错误页。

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
```

---

## 已知限制（如实记录）

- 本仓库**单独不可编译**：缺 `mobile-core`、`core`、`native` 等同级模块。
- 音频仍是简化实现：`getDuration` 固定返回 `1f`，3D 定位/音高未做完整实现；
  音量受 `GameSettings` 的 `sfxVolume` 缩放，未开启音效时按 0 播放。
- `wireframeExtension` 为空实现（GLES 没有稳定的线框模式）。
- 只支持 `arm64-v8a`，无 32 位与模拟器 ABI。
- 游戏素材、地图、渲染结果均不在仓库内，因此仓库内**没有任何画面证据**。

---

## 许可

AGPL-3.0，见 [LICENSE](LICENSE)。上游引擎为 Warsmash（AGPL-3.0），
本仓库为其安卓原生移植的启动器层衍生物，同样以 AGPL-3.0 发布。

本项目不包含、也不分发任何暴雪娱乐的版权素材；使用需自备正版游戏文件。
