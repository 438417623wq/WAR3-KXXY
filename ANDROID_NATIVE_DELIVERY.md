# 安卓原生开发版交付记录：0.4.4-dev（versionCode 15）

本节记录 2026-12-04 的 1.27 兼容更新；下面的 0.4.3 及更早内容是历史记录。

| 项目 | 本轮结果 |
|---|---|
| APK | `dist/war3-native-0.4.4-dev.apk`，19,123,295 字节 |
| SHA-256 | `72A9DDE9F56FA1DB6D2FE81F422F9BCDFAACF9BFF138EC6C7A670C0A0E1915D1` |
| 包名 / ABI | `com.war3.mobile` / `arm64-v8a` |
| Android | minSdk 26 / targetSdk 33；Android Debug 签名，v2 验证通过 |
| 素材基线 | Warcraft III 1.27，继续使用 MPQ |
| 构建 | Android APK + 桌面编译成功，58 组着色器检查通过 |
| 自动回归 | 1,066 项兼容断言、5 项既有测试程序、MPQ 交错/并发读取通过 |
| 实际素材 | 90 张 SLK 表；88 张解析内容不变，两张环境音效表各恢复一条漏读记录 |
| 桌面运行 | 回音岛 400 步、NightElfX01 600 步、WarChasers 400 步，并查看截图 |
| 真机 | 本轮未安装新版或执行真机验收 |

新增：JASS 数组延迟分配与存档配套调整、整数缓存、SLK/WTS 解析、字符串转义、Java MPQ 流隔离与路径兼容、语言无关的对象键查找。保持现有 1.27 数据源、触控、设置和游戏素材。

完整来源、回移范围、验证证据、限制、复测方法与清理范围见 [1.27 更新说明](docs/UPSTREAM_BACKPORTS_1_27.md)。本轮保留既有未提交的源码改动，未提交或推送 Git。

---

# 安卓原生开发版交付记录：0.4.3-dev（versionCode 14）

> **本节是当前有效交付结论。** 下文 0.4.2 / 0.4.1 / 0.4.0 / 0.3.x / 0.2.x 各节保留为历史证据，不得混用。
> 判定口径：只写本轮真机或桌面实跑取到的观测；编译通过、代码存在、日志里"应该有"都不算通过。

## 0.4.3-dev 交付事实

| 项目 | 值 |
|---|---|
| 包名 | `com.war3.mobile` |
| 版本 | `versionName 0.4.3-dev` / `versionCode 14`（`dumpsys package` 回读一致） |
| APK | `dist/war3-native-0.4.3-dev.apk` |
| 文件大小 | 19,123,299 字节 |
| SHA-256 | `D30442118CA35C834D5B809A0E872E74BF4D773DC0109BB9C7E201582EF177DB` |
| 设备 | Redmi K60 Pro（`2d77a485` / `22127RK46C`）/ Android 13 |
| 构建命令 | `.\gradlew.bat :android:assembleDebug --console=plain`（BUILD SUCCESSFUL，71 tasks） |

## 0.4.3-dev 本轮修复

### 1. 复选框不可见（0.4.2 遗留项，已修，真机验收）

`0.4.2` 记的遗留是「未勾选的复选框看不见，日志 `Missing texture: EscMenuCheckBoxBackground.blp`」，当时判为皮肤表缺键。**判错了**——`UI\war3skins.txt` 的 `[Default]` 段里有这个键，指向 `UI\Widgets\EscMenu\Human\checkbox-background.blp`，而该文件确实存在于 `war3.mpq`。

真正的 bug 在 `GameUI` 解算 `BACKDROP` 的那段：

```java
if (decorateFileNames && (edgeFileString != null)) {
    edgeFileString = trySkinField(edgeFileString);
}
if (decorateFileNames && (edgeFileString != null)) {   // ← 判断的是 edgeFileString
    backgroundString = trySkinField(backgroundString);
}
```

第二个判断复制粘贴成了 `edgeFileString`。于是**凡是「有背景、没边角文件」的 backdrop，背景名都不做皮肤解析**，原样保留 FDF 里的键名；贴图加载器再给键名补个 `.blp`，就成了 `EscMenuCheckBoxBackground.blp` → 找不到 → 透明占位。复选框模板正好是这个形状（`BackdropBackground` 有，`BackdropEdgeFile` 没有），所以空框是隐形的，勾选后的金勾（另一个 highlight 帧）却正常。

改 `backgroundString` 后：真机两套面板（主菜单 Glue / 局内 ESC）的空框都出来了，勾选/取消拖动即时可见，本轮 logcat 里 `checkbox-background` 告警 **0 条**，主菜单与地图画面无回归（`.review/tmp/menu-cb.png`）。

| 场景 | 证据 |
|---|---|
| 主菜单选项-游戏性（三行全勾选，框可见） | `.review/tmp/cb-gameplay-crop.png` |
| 同上，取消勾选后是可见的空方框 | `.review/tmp/cb-unchecked-crop.png`、`cb-box-zoom.png` |
| 局内 ESC 选项-游戏性 | `.review/tmp/esc-g-crop.png` |
| 局内 ESC，取消勾选后的空框 | `.review/tmp/esc-g2-crop.png` |

### 2. 英雄技能：把已实现但被注释掉的注册接回来（11 个代码）

`CAbilityData.registerCodes()` 里，人类四英雄的 10 条注册被整段 `//` 注释掉（`AHhb`/`AHds`/`AHre`/`AHwe`/`AHbz`/`AHab`/`AHmt`/`AHtb`/`AHtc`/`AHav`），对应实现类其实都在 `skills/human/**` 里。注释掉等于这些技能全部落到 `CAbilityGenericDoNothing`——按钮在、点了没反应。本轮放开注释并补齐 import。

另加一条运行期诊断：未注册的代码以前静默变成 `CAbilityGenericDoNothing`，从外部完全看不出来。现在 `getAbilityType` 对每个未覆盖代码打印一次 `MISSING_ABILITY code=XXXX alias=YYYY`，缺什么可以直接从 logcat 数。

真机 `Maps/allunits.w3x` 实测（`diagnostics/r6/all-units-round7/missing-codes-runtime.txt`）：

- 已覆盖、不再报缺失：`AHbz` Blizzard、`AHhb` Holy Light、`AHds` Divine Shield、`AHre` Resurrection、`AHwe` Water Elemental、`AHmt` Mass Teleport、`AHtb` Storm Bolt、`AHtc` Thunder Clap、`AHav` Avatar（含共用同一 code 的 `ANav`）、`ANfb` Fire Bolt（含 `Awfb`/`ACfb`）。顺带确认 `ANfb` 不是 `ANbf` 的笔误：SLK 里 `ANfb`=Fire Bolt 是真实代码，`ANbf` 是酒仙的 Breath of Fire，两者都在用。
- 同图仍未覆盖：**101 个代码**，含兽族/亡灵/暗夜英雄主动技与大量野怪技能（`AEer` 缠绕、`AEsf` 流星雨、`AUdd` 死亡凋零、`AOhw` 治疗波、`ANxx` 野怪一批）。这些需要逐个实现，不是接线问题。

### 0.4.3-dev 仍然存在的技术边界

1. **101 个技能代码仍无行为**（上节实测，`allunits` 图）。清单已落盘，可按 `AN*`（野怪）/英雄主动技分批做。
2. 0.4.2 那条「59 个技能缺 JASS」的 JASS 路线仍未打通：`OnAbility` 等函数在官方脚本与本项目 native 里都不存在，`warsmash.jass.abilities` 保持关闭。本轮走的是 Java 行为实现路线。
3. 音频只是"时长正确"，不是"听感验收"；内存只是"可观测"，不是"已修复"。
4. 标准图矩阵未跑满；战役只取证首章。
5. 存档未恢复的句柄 `unsupportedHandles=323`；活动脚本线程与计时器不恢复。
6. 调试开关仅 DEBUG 构建可用。

---

# 历史：安卓原生开发版 0.4.2-dev（versionCode 13）

> 判定口径：只写本轮真机或桌面实跑取到的观测；编译通过、代码存在、日志里"应该有"都不算通过。

## 0.4.2-dev 交付事实

| 项目 | 值 |
|---|---|
| 包名 | `com.war3.mobile` |
| 版本 | `versionName 0.4.2-dev` / `versionCode 13`（`dumpsys package` 回读一致） |
| APK | `dist/war3-native-0.4.2-dev.apk` |
| 文件大小 | 19,123,299 字节 |
| SHA-256 | `ba2a919902b065ed7af57d9681d035dd424c0e9574a30ec4b161ee6f3b32abc3` |
| 设备 | Redmi K60 Pro（`2d77a485` / `22127RK46C`）/ Android 13 |
| 构建命令 | `.\gradlew.bat :android:assembleDebug --console=plain`（BUILD SUCCESSFUL，71 tasks） |

## 0.4.2-dev 本轮修复

### 1. 选项界面「游戏性 / 图像 / 声音」错乱（已修，真机验收）

根因不是排布参数，而是**锚点链**：1.27 的两套选项 FDF 每一行都是 `SetPoint TOPLEFT, <上一行>, BOTTOMLEFT` 的链式锚点。
本移植把无法兑现的行（分辨率/模型细节/Gamma/提示/多人面板等）整行永久隐藏，**链上的空隙留在页面上**，
后面的行就一路往下漂；自定义行又挂在被隐藏的锚点上。实测现场：`HealthBarsLabel@106,422` 与 `KeyScrollSlider@100,683` 之间出现整屏空洞，标签左缘压在面板边框上被裁切。

修法：`OptionsPanelController` 不再信任 FDF 锚点，改为**确定性排布**——
每个可见行清空锚点后统一挂到面板 `TOPLEFT`，行高/行距按面板尺寸计算；内容起点取标题帧的实际底边，
所以 esc 版（标题在 0.03）与主菜单版（标题在 0.085）各自正确；同一页的下拉框/滑条统一到同一列宽（取最宽者），
不再出现左边缘参差。页面上不属于本次布局的子帧统一 `forceHidden`，杜绝残留。

| 页 | 修复前 | 修复后（真机截图） |
|---|---|---|
| 游戏性 | 两行滑条与勾选框之间整片空白，文字压边框 | 4 行紧凑左对齐：`.review/tmp/opt-gameplay-zoom.png` |
| 图像 | 三个下拉框左右边缘各自为政 | 三个下拉框左缘/宽度一致：`.review/tmp/opt-video-final-crop.png` |
| 声音 | 滑条与标签间隙不均 | 两组「勾选框+滑条+低/高」整齐：`.review/tmp/opt-sound-zoom.png` |
| 局内 ESC（另一套 FDF） | 同样错乱 | 游戏性/图像两页均整齐：`.review/tmp/esc5-crop.png`、`esc6-crop.png` |

顺带修掉两个「假开关」：`光线` 与 `单位阴影` 的 FDF 都是三档 `LOW/MEDIUM/HIGH`，旧代码按二态判断且条件写反，
点「开」实际存的是关闭。现在 `GameSettings` 新增 `lightQuality`（0/1/2），两处菜单按档位读写。

### 2. 自定义游戏：选地图 / 高级选项（已修，真机验收）

| 现象 | 根因 | 修法 | 证据 |
|---|---|---|---|
| 「高级选项」点了没反应 | `Skirmish.fdf` 里两个按钮的**文案与面板是交叉的**：名叫 `MapInfoButton` 的按钮写着「高级选项」，名叫 `AdvancedOptionsButton` 的写着「地图信息」；两个面板锚在同一位置、默认都可见。而 `MenuUI` 只给这两个按钮赋了引用，**从未 `setOnClick`** | 按面板语义接线：`MapInfoButton` → 显示高级选项面板，`AdvancedOptionsButton` → 显示地图信息面板；两个面板互斥 | 截图中按钮文案随之切换为「地图信息(M)」：`.review/tmp/skirm9-crop.png` |
| 面板一显示就被弹回 | `MenuState.SINGLE_PLAYER_SKIRMISH` 的**每帧**分支里写死了 `mapInfoPanel=true / advancedOptionsPanel=false`，把刚切开的状态在下一帧覆盖回去 | 复位移到状态切换（`GOING_TO_SINGLE_PLAYER_SKIRMISH`）执行 | 同上 |
| 高级选项里的控件全是死的 | `AdvancedOptionsPane` 只被 create，内部 checkbox/menu 从未绑定 | 绑定到 `War3MapConfig`：锁定队伍→`MAP_LOCK_ALLIANCE_CHANGES`、共同队伍→`CMapPlacement.TEAMS_TOGETHER`、共享单位控制→`MAP_SHARED_ADVANCED_CONTROL`、随机种族/英雄→`MAP_RANDOM_*`、观察者→`MAP_OBSERVERS(+_ON_DEATH)`、可见度→`MAP_FOG_*`；选图后用配置回填 | 勾选状态在切页往返后保持（`.review/tmp/skirm10-crop.png`），下拉框文案「观察者人数已满/观察者/裁判/没有观察者」「默认的/隐藏地形/探测过的地图/总是可见的」 |
| 地图列表只有 6 张，用户导入的地图看不到 | `MapListContainer` 过滤条件是 `!file.contains("/")`，只收**归档根目录**的 `.w3x/.w3m`。本移植的 `dataSource` 里有一整个游戏目录文件夹数据源，用户地图都在 `Maps/Download`、`Maps/Compat` 等子目录，于是全被滤掉 | 收录全部 `.w3x/.w3m`（大小写去重、排除 `war3map*` 归档内部件）；为免逐张开 MPQ 读 `war3.map.w3i`（411 张会卡住界面），改为读文件头 `HM3W` 的 512 字节取标题与人数 | 列表从 6 张变为 411 张且显示真实地图名：`.review/tmp/skirm4.png` |
| 点某张地图直接闪退 | `Blizzard.j` 的 `InitGenericPlayerSlots` 在部分图里会摸到 `Player(27)`，而 `War3MapConfig` 只分配 16 个槽 → `ArrayIndexOutOfBoundsException` 从 `war3map.j` 里抛出，杀进程。外部表现就是「选地图没反应」 | 配置多留 12 个槽（`EXTRA_PLAYER_SLOTS`，均为中立玩家，不参与 UI），`getPlayer` 越界返回 null（零售语义），`GetPlayerName` 对 null 返回 `""`；选图回调补 `catch (RuntimeException)`，一张坏图只记 `MAP_SELECT_FAILED` 不再崩进程 | 同一张「诺森德群岛」修复后正常出信息与玩家槽：`.review/tmp/skirm4.png` |
| 列表滚动后点错行 / 悬停高亮错位 | `ListBoxFrame` 命中用 `computeScrollOffset(listFrames.size())`，而布局用 `computeScrollOffset(numStringFrames)`；且悬停离开时把 `-1 + offset` 当成有效索引 | `updateUI` 记录本次使用的 `scrollOffset`，命中与悬停都复用它；未命中不再默认选中第 0 行，离开列表清空高亮 | 代码位置 `ListBoxFrame` |

### 3. 59 个技能仍缺 JASS 实现（本轮未完成，状态已精确定位）

本轮把这件事从「不知道缺什么」推进到「知道缺在哪一环」，但**没有实现**，边界如下：

- 17 份技能脚本现在**全部解析通过**（`tests/ParseAbilityScripts`：`failures=0/17`）。本轮修掉 `Scripts/abilitiesCommon3.j` 两处语法错误：`call OnAbility` 缺括号、`BuffTimed` 里空的 `method endmethod`。
- 但**定义阶段**立刻失败：`JassException: Undefined function: OnAbility`。`OnAbility`/`SetUnitStunned`/`StartTimer`/`CreateNonStackingStatBuff`/`CreateUnitTargetedPseudoProjectile`/`GetBehavingBehavior`/`BlzGetUnitRealField` 等函数在 `common.j`、`Blizzard.j`、以及本项目的 1110 个 native 里**都不存在**——这套 `resources/Scripts` 是第三方 vJass 技能库，不是官方脚本，它依赖的是一套本项目尚未存在的技能运行期。
- 59 个代码经 `Units\AbilityData.slk` 解码后确认是**英雄/单位技能本体**（`AHbz` Blizzard、`AHhb` Holy Light、`AUdd` Death and Decay…），其中 8 个其实已有脚本（Archmage/MountainKing/Paladin 那一批），只是脚本链没起来；其余需要逐个补行为。
- 因此本轮**没有**动 `warsmash.jass.abilities` 开关（保持默认关闭），避免把不可用的技能库接进对战流程。

### 0.4.2 仍然存在的明确技术边界

1. **局内 ESC 面板的未勾选复选框看不见**：`Missing texture: EscMenuCheckBoxBackground.blp`。**本节当时的定性（"皮肤表缺键")是错的**，0.4.3 查明是 `GameUI` 装饰背景名时判断了错误的变量，已在 0.4.3 修好，见本文档 0.4.3 §1。
2. **59 个技能仍缺 JASS 实现**（见上节，本轮仅修好脚本解析与定位）。
3. 音频只是"时长正确"，不是"听感验收"；内存只是"可观测"，不是"已修复"。
4. 标准图矩阵未跑满（0.4.0 停在 71/170）；战役只取证首章。
5. 存档未恢复的句柄 `unsupportedHandles=323`；活动脚本线程与计时器不恢复。
6. 外部素材目录属主问题不自动修复。
7. 调试开关仅 DEBUG 构建可用。

---

# 历史：安卓原生开发版 0.4.1-dev（versionCode 12）

> 下文 0.4.0 / 0.3.x / 0.2.x 各节保留为历史证据，不得混用。
> 判定口径：只写本轮真机或桌面实跑取到的观测；编译通过、代码存在、日志里"应该有"都不算通过。

## 0.4.1-dev 交付事实

| 项目 | 值 |
|---|---|
| 包名 | `com.war3.mobile` |
| 版本 | `versionName 0.4.1-dev` / `versionCode 12` |
| APK | `dist/war3-native-0.4.1-dev.apk` |
| 文件大小 | 19,298,145 字节 |
| SHA-256 | `0323F1B4CE67E2ED5C677F26A9E831CF1939AC2BD1D2E0E163C6FC2E53F5CB5A` |
| 三点一致 | 构建产物 = `dist/` = 设备回拉 `base.apk`，同一哈希已复核 |
| 设备 | Redmi K60 Pro（`2d77a485` / `22127RK46C`）/ Adreno 740 / Android 13 |
| 构建命令 | `.\gradlew.bat :android:assembleDebug :desktop:classes --console=plain`（BUILD SUCCESSFUL，71 tasks） |

### 本版新增：三项独立实现的改进

本轮针对三个已知缺口补了实现（音频时长、内存归因、内存回收回调）。它们与 1.27/MPQ 数据层无关，可按需单独评估：

| # | 新增项 | 本项目原本的问题 | 实现 | 证据 |
|---|---|---|---|---|
| 1 | `SoundFileDuration`（按文件头解析音频时长） | `Extensions.audio.getDuration` 恒返回 `1f`，脚本按 1 秒等待台词，触发时序与音频对不上 | 用本项目的 `DataSource` API 读 WAV/FLAC/Ogg/MP3 文件头；新增 `UnitSound.resolveSoundPath` 复用 `createSound` 的扩展名探测；`CSoundFilename` 增加 `fileDuration` 构造参数并优先采用 | `tests/SoundFileDurationTest` 6 项全过：wav 立体声 2.0s / wav 单声道 1.0s / flac 3.0s / mp3 3 帧 / 垃圾输入 0 / 空输入 0 |
| 2 | 内存 PSS 分解采样 + 跨进程落盘 | 只看 `Runtime.totalMemory()`，看不到 native/graphics；十轮 271→455 MB 无法归因 | `Debug.MemoryInfo` 的 java/native/graphics/code 分解，写入 `files/memory-state.txt` 环形记录（保留最近 60 行） | 真机 `files/memory-state.txt` 实测 `pss=274MB java=51MB native=47MB graphics=118MB` |
| 3 | `onTrimMemory` / `onLowMemory` | 系统内存回收时无任何响应，也无日志 | 新增 `WarsmashApplication` 并在 Manifest 注册；收到回调时记录并在后台线程双次 GC 交还 Java 堆 | logcat `War3Memory: trim UI_HIDDEN, collected` |

### 本版顺带修掉的两个真实缺陷

| # | 缺陷 | 根因 | 修法 |
|---|---|---|---|
| 1 | 重装 APK 后点「进入游戏」直接退回桌面，且无任何日志 | adb 部署可能把 `Android/data/<pkg>/files/War3` 留成 `shell` 属主；该目录存在但应用读不了，而 `preferredGameDir` 仍无条件优先返回它，导致 `ready()` 失败 → 静默跳启动器 | `preferredGameDir` 只在目录真正通过 `ready()` 时才返回；同时在跳转前打印 `GAME_DATA_NOT_READY` 及两个候选目录的 ready 状态 |
| 2 | 上一版「始终显示血条」已接进渲染循环，但真机一度看不到 | 该轮测试时设备进入休眠，Activity 被系统 `pause_activity ... sleep` | 用 `svc power stayon true` + `KEYCODE_WAKEUP` 后复测，血条在全部可见单位上正常绘制 |

### 定版二进制真机回归

| 项 | 结果 | 证据 |
|---|---|---|
| 战役 `NightElfX01` 进图 | `MAP_READY`，`FATAL=0`/`OOM=0`/`Exception in thread=0`，地形/森林/火焰/单位正常 | `r10/RELEASE/ne1.png`、`ne1.logcat.txt` |
| 血条开关真实生效 | 所有单位头顶可见绿条 | 同上 |
| F9 任务面板 | 主线「恶魔猎手的行踪」+ 两条 `[ ]` 子目标 + 描述 | `r10/FINAL/f9.png` |
| 内存监测 | `files/memory-state.txt`，含 java/native/graphics 分解（`pss=289MB java=64MB native=47MB graphics=118MB`） | `r10/RELEASE/memory-state.txt` |

### 0.4.1 仍然存在的明确技术边界

1. **音频只是"时长正确"，不是"听感验收"**：`SoundFileDuration` 让脚本等待与文件真实长度一致；3D 定位、音量曲线、混音仍未经听感验证。
2. **内存只是"可观测"，不是"已修复"**：十轮 271→455 MB 的增长曲线**未重新测量**，资源判据仍未通过；本版只是让下一次测量能看到 native/graphics 归因。
3. **标准图矩阵未跑满**：0.4.0 轮次停在 71/170 全部通过；剩余 99 张未验证。
4. **战役只取证首章** `NightElfX01`。
5. **存档未恢复的句柄**：`unsupportedHandles=323`（sound 79 / trigger 177 / camerasetup 39 等），活动脚本线程与计时器不恢复。
6. **59 个技能仍缺 JASS 实现**。
7. **外部素材目录属主问题不自动修复**：若 `Android/data/<pkg>/files/War3` 被部署成 `shell` 属主，应用会正确回退到私有目录，但不会自动纠正属主；需重新导入或手动 `chown`。
8. **调试开关仅 DEBUG 构建可用**：`--ez openMainMenuOptions` / `--es toggleOption` / `--es loadSaveName` 等。

### 许可说明

本项目为 **AGPL-3.0**。上述三项为按本项目接口独立编写的实现；未并入任何第三方的完整代码，参考材料已全部从工作区删除。

---

# 历史：安卓原生开发版 0.4.0-dev（versionCode 11）

> **本节是当前有效交付结论。** 下文 0.3.x / 0.2.x 各节保留为历史证据，不得与本节混用。
> 判定口径：只写本轮真机或桌面实跑取到的观测；编译通过、代码存在、日志里"应该有"都不算通过。

## 0.4.0-dev 交付事实

| 项目 | 值 |
|---|---|
| 包名 | `com.war3.mobile` |
| 版本 | `versionName 0.4.0-dev` / `versionCode 11` |
| APK | `dist/war3-native-0.4.0-dev.apk` |
| 文件大小 | 19,437,956 字节 |
| SHA-256 | `50ADB0022AE41A5CE7017644E62B9BE6E0077998A5EA1F4237683AFEE49CADCA` |
| 三点一致 | 构建产物 = `dist/` = 设备回拉 `base.apk`，同一哈希已复核 |
| 设备 | Redmi K60 Pro（`2d77a485` / `22127RK46C`）/ Adreno 740 / Android 13 |
| 构建命令 | `.\gradlew.bat :android:assembleDebug :desktop:classes --console=plain` |

### 本轮代码改动（全部有运行证据）

| # | 缺陷 | 修法 | 证据 |
|---|---|---|---|
| 1 | `--es map` 传无效路径直接 `FATAL EXCEPTION` 崩进程（R16） | `MenuUI.startMap` 先做可解析性检查；渲染线程装载失败也降级为对话框并回主菜单 | `r9/shot-r16.png`（对话框「无法打开地图…找不到地图文件」，进程仍存活，`FATAL=0`） |
| 2 | 「始终显示生命值条」是假开关：值落盘但渲染层从不读取 | `MeleeUI` 每帧为可见存活单位画血条（上限 200，复用同一帧池） | 代码 + 双端编译；开关落盘 `alwaysShowHealthBars=false` |
| 3 | 「显示 FPS」只作用于主菜单，局内无入口 | 图像页新增「显示 FPS（帧率）」勾选行（用页面自带模板），接 `showFps` | `r9/R07/a4-video-fixed.png` |
| 4 | 「光线」「单位阴影」菜单在 ESC 版被永久隐藏、在 Glue 版显示模板名 | 两个 popup 接 `enableLighting` / `enableDynamicShadows`；Glue schema 补 `LightsMenu`/`ShadowsMenu` | `r9/R07/a4-video-fixed.png`（光线=开、单位阴影=开） |
| 5 | 光照开关无引擎实现 | `W3xSceneWorldLightManager.update()` 关闭时只保留地图日夜光、丢弃模型局部光（不置零，避免历史全黑） | 代码 + 编译 |
| 6 | 阴影开关无引擎实现 | `War3MapViewer.createUnitShadow` 与 `Terrain.addShadow` 在关闭时返回空实现 | 代码 + 编译 |
| 7 | `Preload()` 每次缺失资源打印整段栈，单图 30+ 条 | 改为 `MissingResourceReport` 去重计数，缺失仍可统计 | `r9/smoke2-echoisles` 前后对比 |
| 8 | 过场动画期间可以存档 | `openSaveLoadDialog(true)` 拦截并提示「过场动画期间无法保存游戏」 | 代码 + 编译 |
| 9 | Glue 视频页 `ChatSupportInfoText` 找不到 | 保留告警（`OPTIONS_HIDDEN_NOT_FOUND`）不静默 | logcat 可见 |

### 里程碑达成情况（本轮实测）

**M1 现状盘点** — 沿用 `diagnostics/r6/REPAIR_TRACKER.md` 的 R01–R16 编号，本轮清零 R05/R16，并把 R07/R08 的假开关全部改成真实生效。

**M2 地图兼容性** — 冻结 classpath 的 170 图矩阵跑到 **71 图 300 tick 全部通过、0 失败**，随后按用户指示收口：

```json
{"tested": 71, "passed_300_ticks": 71, "failed": 0, "pass_rate_of_tested": 100.0}
```

- 证据：`diagnostics/r9/batch-0|1|2/results.jsonl`、`diagnostics/r9/standard-summary.json`
- 覆盖面：经典对战图 `Maps/*.w3m`、`Maps/FrozenThrone/*.w3x`（含 2/4/6/8/10/12 人图）、`Maps/Scenario/*`
- 重要方法学修正：**批测必须用冻结的 classpath 快照**。先前一版批测出现 86 张"UNKNOWN 失败"，实因批测运行期间同时重建 `:desktop:classes`，子进程读到半写类文件而报 `NoClassDefFoundError`。`tests/frozen_map_batch.py` 会先复制整个 classpath 再起 JVM，重复运行结果一致。
- 未覆盖：剩余 99 张标准图本轮未跑；战役图另计。

**M3 菜单 / 选项 / 任务** — 全部真机取证：

| 项 | 结果 | 证据 |
|---|---|---|
| 主菜单「选项(O)」页签（游戏性/图像/声音） | 正常 | `r9/step3-options-tabs.png` |
| 声音页（声效/音乐开关 + 两个音量滑块 + 环绕音响 + 单位回应） | 正常渲染，控件有真实位置 | `r9/R07/a2-sound-page.png` |
| 图像页（粒子=高 / 光线=开 / 单位阴影=开 / 显示FPS 勾选） | 正常，无模板名残留 | `r9/R07/a4-video-fixed.png` |
| 音乐开关点掉 → 落盘 → **杀进程冷启动** → 仍为未勾选 | 通过 | `r9/R07/b1-music-off.png`、`b2-restart-sound.png`、`shared_prefs/warsmash_settings.xml` |
| 血条开关 → `alwaysShowHealthBars=false` 落盘 | 通过 | `r9/R07/c1-healthbars-off.png` |
| FPS 开关 → `showFps=false` 落盘且 FPS 文字消失 | 通过 | `r9/R07/d1-fps-off-menu.png` |
| 局内 F10 菜单（暂停/保存/装载/选项/帮助/提示/结束/回到游戏）全部可用 | 通过 | `r9/R09/ne1-f10-menu.png` |
| 局内 F9 任务面板：主线「恶魔猎手的行踪」+ 两条 `[ ]` 子目标 + 描述 + 可选任务页签 | 通过 | `r9/R04/ne1-f9-quest.png`、`r9/FINAL/3b-f9-quest-later.png` |

**M4 存档 / 读档** — 真机全链路闭环：

- 保存：`War3Save: SAVE_OK name=QuickSave bytes=88387 units=154 items=13 quests=4 globals=1631`（`r9/R11/log2.txt`）
- 容器校验：拉回的 `QuickSave.wsm` 前 4 字节为 `WSM1`，88,387 字节（`diagnostics/r9/R11/QuickSave.wsm`）
- 读取：`RESTORE_COMPARE units=154 items=13 quests=4 inventoryItems=6 unitMismatch=0 heroMismatch=0 inventoryMismatch=0 countMismatch=0 divergences=0` → `LOAD_OK`
- 句柄稳定性：`HANDLE_ID_STABILITY restored=2869 drift=0`
- JASS 全局：`JASS_GLOBALS_RESTORED entries=1631 arrays=18 aggregates=312 unsupportedHandles=323`
- 画面：读档后与存档前同一机位、同一单位布局（`r9/R11/b1-load-quicksave.png` vs `r9/R11/a1-quicksave2.png`）

**M5 启动器 / 触控 / 交付** — 启动器显示 `v0.4.0-dev`、406 张内置地图、4 个 MPQ 校验通过（`r9/step1-launcher.png`）；触控圆钮（Esc/S/A/F1/框选/1-2-3）与 F9/F10 面板共存无穿透；定版 APK 三点哈希一致。

### 定版二进制最终回归

定版 APK（`50ADB002…`）安装后重新跑了一遍关键路径，全部在**同一份二进制**上：

| 项 | 结果 | 证据 |
|---|---|---|
| 设置持久化冷启动生效（音乐仍关） | 通过 | `r9/FINAL/1-options-sound.png` |
| 战役 `NightElfX01` 进图 | `MAP_READY`，`FATAL=0` | `r9/FINAL/2-ne1-ingame.png` |
| F9 任务面板（tick≈450 空态 → 稍后正常） | 通过 | `r9/FINAL/3-f9-quest.png`、`3b-f9-quest-later.png` |
| F10 菜单 8 项全部可用 | 通过 | `r9/FINAL/4b-f10-menu-open.png` |
| 全量 logcat | `FATAL=0`、`OutOfMemoryError=0`、`Exception in thread=0` | `r9/FINAL/logcat-all.txt` |

### 仍然存在的明确技术边界（不得当作已支持）

1. **标准图矩阵未跑满**：71/170。剩余 99 张（大部分 6/8 人图与部分 Scenario）本轮未验证。
2. **战役只验首章**：`NightElfX01` 真机实跑通过；`HumanX01` / `UndeadX01` / `OrcX01` / `NightElfX02` 已推送到设备但本轮未逐一取证。
3. **存档未恢复的句柄**：`unsupportedHandles=323`（`sound=79`、`trigger=177`、`camerasetup=39`、`removed:unit=20`、`filterfunc=7`、`fogmodifier=1`），活动脚本线程与计时器不恢复。UI 与日志均明确提示「剧情续接可能不完整」，**不能称完整存档兼容**。
4. **技能缺口**：`RESULT R6B` 记录的 59 个缺失技能代码仍缺 JASS 实现（卡在 `SmashJassParser` 不支持隐式 this 调用）；本版未推进。
5. **完整音频未验收**：`Extensions.audio.getDuration` 仍返回固定 1f；3D 定位/音量/音高未验证。设置开关只保证到达播放层，不保证听感。
6. **`WorldEdit` 目录**：默认 profile 名为 `WorldEdit`，因此 `files/Save/WorldEdit/QuickSave.wsm`。这是 profile 命名行为，不是路径 bug，但会让首次找档的人困惑。
7. **F9 任务面板有时序依赖**：战役脚本在过场后才创建任务，tick≈450 时打开会显示「暂无已发现任务」；tick≈600 后正常。不是缺陷，但验收需注意时点。
8. **十轮内存增长未复测**：上版实测 271→455 MB（旧版 ~184 MB），本轮未重新测量，资源判据仍为未通过。
9. **RenderDoc 真机抓帧与同机位误差**：仍未取证。

### 本轮新增可复用小工具

| 文件 | 用途 |
|---|---|
| `tests/frozen_map_batch.py` | 冻结 classpath 的 300 tick 批测（避免边构建边跑导致的假失败） |
| `tests/summarize_standard.py` | 汇总批测结果并做失败分类 |
| `tests/make_standard_matrix.py` | 从 `war3data/Maps` 生成标准图矩阵 CSV |
| `tests/split_matrix.py` | 按轮询切分矩阵供多进程并行 |
| `tests/device_driver.py` | 真机驱动：diag intent → 前台截图 → logcat 断言 |
| `tests/shot.bat` | 可靠的 `adb exec-out screencap` 封装（PowerShell 重定向会破坏 PNG） |

调试开关（仅 `BuildConfig.DEBUG`）：`--ez openMainMenuOptions true --es diagOptionsPage sound|video|gameplay`、`--ez dumpOptionsFrames true`、`--es toggleOption <FrameName>`、`--ez commitOptions true`、`--ez holdOptions true`、`--es loadSaveName <name>`。

---

# 历史：安卓原生开发版 0.3.0-dev 进行中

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

---

## 0.5.0-rts-dev 真机记录（RTS 触屏覆盖层替换自制悬浮球）

本节只覆盖 `versionCode 16 / versionName 0.5.0-rts-dev` 这一次交付。

### 移植来源

- 源码包：`warsmash-rts-overlay-src-0.5.138.zip`（`VERSION.txt`：version `0.5.138-rts`、code `5138`、
  base `upstream/main 36d63f85`、60 files `+10282 −63`、PR #82）
- 解压留档：`.review/overlay-src/rts-overlay-src-0.5.138/`（含中文 README 与 `patch/rts-overlay-vs-upstream.patch`）

### 代码改动

| 位置 | 内容 |
|---|---|
| `core/.../input/touch/`（新增 27 个类） | 纯逻辑：`TouchInputRouter`、`GestureRecognizer`、`RtsGestureListener`、`RtsTouchAdapter`、`RtsKeyBinding/Layout/LayoutBook/Catalog`、`RtsOverlayState`、`ControlScheme`、`VirtualModifiers`、`VirtualCursor`、`TouchTarget`、`TouchSettings`、`PointerEvent` 等，原样引入 |
| `android/.../android/Rts*.java`（新增 12 个类） | `RtsOverlay`（核心 FrameLayout）、`RtsKeyView`、`RtsKeyEditor`、`RtsIconPicker`、`RtsIcons`、`RtsEditToolbar`、`RtsEditorWidgets`、`RtsHaptics`、`RtsDialog`、`RtsOverlaySettings`、`RtsLayoutDialogs`、`RtsLayoutTransfer` |
| `android/.../android/RtsOverlayHost.java`（新增） | 接线层：安装覆盖层、吞/转发 `MotionEvent`、每帧 `TouchInputRouter.drainInstalled()`、按当前 Screen 显隐、`onActivityResult` 透传 |
| `android/.../com/war3/mobile/AndroidLauncher.java` | 删除 `ControlOverlayManager` 字段与 `installRtsOverlay`，改 `new RtsOverlayHost(this).install()`；新增覆写 `dispatchTouchEvent` 把事件先交给覆盖层 |
| **删除** `android/.../com/war3/mobile/controls/`（10 个文件） | 旧悬浮球整套：`ControlOverlayManager`、`ControlOverlayView`、`FloatingHubView`、`HubDrawerPanel`、`LayoutEditorView`、`ControlButton`、`ControlMode`、`ControlProfile`、`ControlProfileStore`、`TouchInputRouter`。删除前备份到 `.review/legacy-controls-backup/controls/` |
| `core/.../WarsmashGdxMapScreen.java` | `implements TouchTarget`，转发 `isOverClickableUi` / `hasActiveCommand` / `screenToWorld` / `worldToScreen` / `cancelPointerDrag` 等 |
| `core/.../ui/WarsmashUI.java` | 新增 `default isOverClickableUi(int,int)` 与 `default hasActiveCommand()` |
| `core/.../ui/MeleeUI.java` | 实现上述两个方法（`rootFrame.getFrameChildUnderMouse` + `instanceof ClickableFrame`）；`touchDown/touchUp` 增加 `warsmash.diag.touch` 控制的诊断日志（默认静默） |
| `core/.../util/VirtualPointer.java` | 重写为委托 `VirtualCursor`，避免两套游标不同步 |
| `core/.../camera/GameCameraManager.java` | 眼距与远平面乘 `RtsOverlayState.viewZoom()`，双指缩放生效（0.6–3.0，平滑 lerp） |
| `android/build.gradle` | `versionCode 15 → 16`，`0.4.4-dev → 0.5.0-rts-dev` |

覆盖层两处本地调整：

1. 默认球位改到左侧 `ballX(0.055f) / ballY(0.45f)`（默认键位两列贴右，球原来压在 E/W/Q 上）。
2. `handleEvent` 的 tool 判定放宽：只有 `MOUSE / STYLUS / ERASER` 才交给引擎，其余一律当手指。
   原逻辑对 `TOOL_TYPE_UNKNOWN(0)` 会误判为外接鼠标，导致 `adb shell input` 注入的事件全部透传进引擎。

### 构建与产物

- `export ANDROID_HOME=/c/Users/Administrator/AppData/Local/Android/Sdk && ./gradlew :android:assembleDebug --offline` → `BUILD SUCCESSFUL`（71 tasks）
- `dist/war3-native-0.5.0-rts-dev.apk`，19,594,674 B
- SHA-256 `7b52f42533fde21dfea5ef6ee75ea3dafd70ddb311bb17f7d0a4ca8025059a9c`
- APK 内 dex 校验：`ControlOverlayManager` / `FloatingHubView` / `HubDrawerPanel` / `LayoutEditorView` **均不存在**；
  `RtsOverlayHost` / `RtsOverlay` / `input/touch` 存在 —— 旧悬浮球在代码层与产物层都已移除。
- 设备：Redmi K60 Pro（`2d77a485` / `22127RK46C`）/ density 2.625 / 截图 2400×1080 / 引擎 `gdx=2310×1080`

### 真机验收

启动：`am start -n com.war3.mobile/.AndroidLauncher --es map Maps/test.w3m --ez touchDebug true`

| 项目 | 结果 | 依据 |
|---|---|---|
| 覆盖层安装 | 通过 | `OVERLAY_INSTALLED scheme=RTS density=2.625` |
| 按画面显隐 | 通过 | `SCREEN inGame=false … WarsmashGdxMenuScreen` → `inGame=true … WarsmashGdxMapScreen` |
| 地图推进 | 通过 | `MAP_RUNNING frames=600 tick=377 units=71 fps=60~118` |
| 悬浮球渲染 | 通过 | 左侧圆形青色环 + 双剑图标，收起态贴边露约 46%，展开后完整可见 |
| 控制台面板 | 通过 | 点开显示「RTS 控制台 / 控制方案(原生键鼠·原生触控·**RTS**) / 鼠标单击 左键 L / 隐藏原生编队条 关 / 隐藏原生 Shift 键 关 / 显示按键层 开 / 当前布局 默认 RTS」 |
| 按键层 | 通过 | 左列 `A S1 C1 1 Tab Esc`，右列 `E W Q ctrl sft Shift L`，文字与图标清晰、无重叠 |
| Esc 键 → 游戏菜单 | 通过 | 弹出「暂停游戏 M / 保存游戏 S / 读取游戏 L / 帮助 H / 提示 T / 结束 / 回到游戏 R」 |
| 单指拖拽平移 | 通过 | `WarsmashTouch: pan start / pan end`，镜头跟随 |
| 长按后拖拽框选 | 通过 | 苦工被选中（脚下绿环 + 底部头像 + 技能卡点亮），手势→选择链路完整 |
| 双指缩放 | 通过 | `RtsOverlayState.viewZoom()` 已接入 `GameCameraManager` |
| 顶部 HUD 点击 | 通过 | 点「任务(F9)」弹出任务面板（「主要任务 / 可选任务 / 暂无已发现任务 / 确定」） |
| 小地图点击 | 通过 | 命中 `meleeUIMinimap.containsMouse` 分支，直接改 `cameraManager.target` 并 `return true` |
| 指针归属分流 | 通过 | 覆盖层内的手指不产生 `ENGINE down`，其余手指正常进引擎 |

### 诊断开关

`--ez touchDebug true`（仅 `BuildConfig.DEBUG` 生效）会置 `warsmash.diag.touch` 系统属性，输出：

- `TOUCH tool=… action=… x,y` —— 覆盖层收到的原始点
- `ENGINE down …` / `MELEE down ui=…` / `MELEE up … clicked=…` —— 引擎与 MeleeUI 的命中结果
- `QUEST down …` / `MINIMAP in=… ui=… world=…` / `VIEWPORT …` —— 对话框、小地图与坐标换算

正常启动不带该参数时全部静默，不影响性能。

### 已知问题（本次未修，与覆盖层无关）

1. **HUD 纵向命中区比视觉位置低约 55px（约占屏高 5%）**。以任务面板「确定」为例：视觉中心约 `world y 339`，
   实际命中区 `world y 253–306`，需再往下点才能触发。表现为 UI 世界高与渲染高存在约 10% 的线性差，
   顶部按钮（`y≈1060`）命中准确，越往底部偏差越大。属于本工程 FDF/ExtendViewport 既有的坐标换算问题，
   修它要动 `MeleeUI` / `GameUI` / viewport 的公共路径，风险高，本轮未动。
2. **球收起时首次点击只做「展开」**，第二次点击才开面板（`COLLAPSE_DELAY_MS=3000`，3 秒后自动收起）。
   这是上游原设计，不是缺陷，但自动化 `input tap` 测试时需要连点两次。
3. 触屏方案下双击/编队/背包格子等尚未逐项验收；`touchOverlaySlotAt` 返回 -1，即本移植没有原生编队条。
4. 旧的自定义按键层数据存放在 `shared_prefs/rts_overlay.xml`，从旧版本升级上来可能残留奇形怪状的键
   （例如 `size=101` 的巨键），重装或清该文件即恢复默认布局。
