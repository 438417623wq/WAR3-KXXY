# 菜单 / 选项 / 任务(F9) / 存档 实施方案执行记录

> 2026-12-02 R3 更新：任务模型/21 native/F9、WSM1 容器、世界与 JASS 标量/数组快照、主菜单/局内存读面板、Android 命名键盘与设置播放/相机/触控接线已实现。桌面与 Android 多轮构建通过。真机局内 SAVE_OK/LOAD_OK 与中文 F9 已有截图；跨进程读档的光照缺口正在修正复测。部分运行句柄、活动线程和计时器尚未恢复，剧情续接可能不完整。
>
> 最新证据：`r3/D/PROGRESS-20261202-01.md`、`r3/F/DEVICE-20261202-01.md`、`r3/E/IMPLEMENTATION-20261202-01.md`。下文为原 0.2.3–0.2.6 的历史阶段记录，其“未开始”描述不代表 R3 当前代码状态，也不能用历史通过结果冒充 R3 验收。

> 基线：`0.2.3-dev`（versionCode 5，战役 53/53 桌面通过）
> 本文只记录**已跑通并留下证据**的部分；未做的项在第五节明确列出，不写"已支持"。

---

## 一、总体进度

| 阶段 | 内容 | 状态 |
| :--- | :--- | :--- |
| 1 | `GameSettings` 持久化（音乐默认开启）+ 局内 F10 菜单闭环 | **已完成并验证** |
| 2 | 共享选项面板（声音 / 游戏性 / 图像），主菜单与局内共用 | **已完成并验证** |
| 3 | 任务系统 `CQuest` + JASS Quest native + 任务(F9) 对话框 | 未开始 |
| 4 | 存档引擎 `SaveGameManager`（.wsm）+ 保存 / 读取面板 | 未开始 |
| 5 | Android 触控与软键盘、全链路回归 | 部分（阶段 1/2 的回归已跑） |

---

## 二、阶段 1：统一配置与 F10 菜单

### 2.1 `GameSettings`（新增）

`core/src/com/etheller/warsmash/util/GameSettings.java`

- 单例 + LibGDX `Preferences("warsmash_settings")`：Android 落 `SharedPreferences`，桌面落用户配置目录。
- 字段与默认值：`enableMusic=true`（**音乐默认开启**）、`enableSound=true`、`musicVolume=0.7`、`sfxVolume=1.0`、`enableUnitSpeech`、`enableAmbientSound`、`alwaysShowHealthBars=true`、`showFps=true`、`hotkeyMode=1`、`cameraScrollSpeed=1.0`、`enableLighting`、`enableDynamicShadows`、`particleDetail=2`、`showTouchToolbar`。
- 事务模型：`snapshot()` / `apply()` / `revert()` / `resetDefaults()`，配合选项面板的「确定 / 取消（含 ESC）」。
- `pushToEngine()` 把值写回 `WarsmashConstants`（`ENABLE_MUSIC`、`SHOW_FPS`、`INPUT_HOTKEY_MODE`、`MODEL_DETAIL_PARTICLE_FACTOR` 及其 INVERSE 等）。

> `particleDetail` 默认取 **2（高 = 1.5x）** 而不是方案里的 1（中）：`1.5f` 是引擎原本的常量值，改成 1.0 会让所有已验收截图里的粒子密度下降，属于可见的视觉回退。选项里低 / 中 / 高分别对应 0.5 / 1.0 / 1.5。

### 2.2 音乐默认开启的落地

- `WarsmashConstants.ENABLE_MUSIC` 默认值由 `false` 改为 `true`。
- `loadConstants()` **不再**从 ini 读 `EnableMusic`（避免 `EnableMusic=0` 把它顶掉），改为由 `GameSettings` 单一来源写入。
- `AndroidLauncher` 里写死的 `EnableMusic=0` 已移除；`create()` 第一步调用 `GameSettings.get()`。
- 桌面 `DesktopLauncher` 在 `postRunnable` 内（Gdx 就绪后）调用 `GameSettings.get()`。
- `MenuUI.playMusic()` 新建音轨时按 `musicVolume` 设初始音量。
- Android 音效播放统一乘 `sfxVolume`，`enableSound=false` 时静音。
- 局内 `MusicPlayerLibGDX.setVolume()` 通过 `GameSettings.Listener` 实时跟随（0..127 标度）。

### 2.3 F10 菜单闭环

`MeleeUI` 里原先 7 个按钮 `setEnabled(false)`，现在：

| 按钮 | 状态 | 行为 |
| :--- | :--- | :--- |
| 暂停游戏 / 继续游戏 | 启用 | `War3MapViewer.gamePaused` 切换，按钮文本同步，屏幕提示「游戏已暂停 / 已继续」 |
| 保存游戏 | 禁用 | 等阶段 4 |
| 读取游戏 | 禁用 | 等阶段 4 |
| 选项 | 启用 | 打开共享选项面板（阶段 2） |
| 提示 | 启用 | `TipsPanel` |
| 帮助 | 启用 | `HelpPanel` |
| 结束游戏 → 重新开始 | 启用 | `WarsmashGdxMapScreen.restartMap()`：dispose 当前 viewer + 走菜单加载流程重载同一张图 |
| 返回游戏 | 启用 | 关闭菜单并解除自动暂停 |

导航：

- `F10` 开关菜单；`ESC` 在子面板逐级返回（确认退出 → 结束游戏 → 主面板 → 关闭；选项页 → 页签列表 → 关闭）。
- 菜单或任务面板打开时 `war3MapViewer.setMenuAutoPaused(true)`，关闭时解除；手动暂停与菜单暂停用**两个独立标志**，避免关菜单时误解除手动暂停。
- 暂停期间 `War3MapViewer.update()` 跳过 `simulation.update()` 并把 `updateTime` 清零（否则恢复后会瞬间补跑一大段 tick）；渲染与动画照常。

### 2.4 证据

- F10 菜单 7 个按钮全部正确渲染、可点击状态与上表一致：
  `diagnostics/campaign-crash/escmenu-small.png`
- 桌面跑法（可复现）：
  ```
  -Dwarsmash.diag.openEscMenuAtTick=100
  -Dwarsmash.diag.escMenuScreenshot=true
  ```
  第 4 帧后写 `diag/maps/escmenu.png` 并退出（tick 快照机制在暂停后会冻结，不能用于此场景）。

---

## 三、阶段 2：共享选项面板

### 3.1 复用原版 FDF

`UI\FrameDef\UI\EscMenuOptionsPanel.fdf` 本来就在官方 `FrameDef.toc` 里（与 `EscMenuSaveGamePanel`、`QuestDialog`、`GameSaveSplashDialog` 同在），**不需要往 `Compat127.fdf` 补帧**。

`OptionsPanelController` 用 `createFrame("EscMenuOptionsPanel", host, 0, 0)` 实例化，再把控件接到 `GameSettings`。

### 3.2 交互模型（与原版一致）

页签栏 `OptionsPanel` 与三个内容页是**互斥**的，不是叠加：

- 进入选项 → 显示页签列表（游戏性 / 图像 / 声音 / 网络）
- 点某一项 → 隐藏页签栏，显示对应页
- `ESC` → 从页回到页签栏；再 `ESC` → 关闭并回滚未保存改动
- 「确定」落盘并生效，「取消」/`Previous` 回滚快照

### 3.3 已接线的控件（真实生效）

| 页 | 控件 | 绑定 |
| :--- | :--- | :--- |
| 声音 | 声效开关 `SoundCheckBox` | `enableSound` |
| 声音 | 声效音量 `SoundVolumeSlider` | `sfxVolume`（Android 播放时乘系数） |
| 声音 | 音乐开关 `MusicCheckBox` | `enableMusic` |
| 声音 | 音乐音量 `MusicVolumeSlider` | `musicVolume`（局内 `MusicPlayer.setVolume` 实时） |
| 声音 | 单位回应 `UnitCheckBox` | `enableUnitSpeech` |
| 声音 | 环境效果 `EnviroCheckBox` | `enableAmbientSound` |
| 游戏性 | 是否始终显示生命值条 `HealthBarsCheckBox` | `alwaysShowHealthBars` |
| 游戏性 | 鼠标滚动 / 键盘滚动 `*ScrollSlider` | `cameraScrollSpeed`（0.25x–2.5x 映射） |
| 图像 | 粒子效果 `EscOptionsParticlesMenu` | `particleDetail` → `MODEL_DETAIL_PARTICLE_FACTOR`（每帧读取，实时） |

### 3.4 明确禁用（留灰但不假装可用）

`移动声音`、`字幕`、`3D音效`、`环绕音响`、`高级工具提示`、`子组顺序修改键`、`启动队形移动开关`、`游戏速度`、`网络`（1.27 新增）、`光线`、`单位阴影`、`闭塞`、`亮度`。

其中 `光线 / 单位阴影` 是**故意**不接的：本渲染器始终应用昼夜光照与阴影 pass，关掉会让画面明显变暗或变差（此前"整体黑屏"就是这条链上的问题），因此不提供会破坏画面的开关。

### 3.5 三个页面的实测截图

- 页签列表：`diagnostics/campaign-crash/menu-options-small.png`（主菜单）
- 声音页：`diagnostics/campaign-crash/opt-sound-crop.png`
- 图像页：`diagnostics/campaign-crash/opt-video-crop.png`
- 游戏性页：`diagnostics/campaign-crash/opt-gameplay-crop.png`

复现：
```
-Dwarsmash.diag.openEscMenuAtTick=100 -Dwarsmash.diag.openOptionsPanel=true \
-Dwarsmash.diag.optionsPage=sound|video|gameplay -Dwarsmash.diag.escMenuScreenshot=true
```

### 3.6 踩到的两个坑（已修）

1. **`createFrame` 不会把帧挂到父节点**：必须显式 `parent.add(frame)`，否则帧有尺寸、`isVisible()==true` 却永远不渲染。
2. **隐藏父帧不足以隐藏子帧**：本 UI 工具包的 `render()` 只检查自身 `visible`，而页面容器的子帧是平铺的，必须递归隐藏（`setVisibleRecursive`）。另外运行时（1.27 MPQ）的 FDF 比提取版多一个 `NetworkPanel`，它就是"声音页上叠着网络延迟文字"的来源，已通过 `hidePermanently` 排除。

---

## 四、回归

- `NightElfX01.w3x` 跑满 300 tick：`SNAPSHOT_300` 命中 1 次，`Exception in thread` / `FATAL` 命中 0。
- `(2)EchoIsles.w3x` 对局态：F10 菜单、三个选项页、页面切换均正常渲染。
- 主菜单：选项面板打开后主菜单按钮正确隐藏（`MenuState.OPTIONS`）。

---

## 五、未做（不声称支持）

1. **任务(F9)**：`CQuest` 数据模型与全部 Quest native 均未实现，顶部任务按钮仍 `setEnabled(false)`。`QuestDialog.fdf` 已在 FDF 中，可直接复用。
2. **存档 / 读档**：`SaveGameManager`、`.wsm` 格式、`EscMenuSaveGamePanel` 接线、主菜单「读取存档」入口全部未做，两个按钮保持禁用。
3. **音效分类开关**：`enableUnitSpeech` / `enableAmbientSound` 只落到设置对象，尚未在各 `UnitSound` / 环境音轨播放点做过滤。
4. **镜头滚动速度**只写进设置，`GameCameraManager` 尚未读取该系数。
5. **Android 触控辅助栏开关**未接 `RtsControls`；软键盘存档命名未做（依赖阶段 4）。
6. 阶段 1/2 只在桌面验证，**真机未复测**（菜单/选项/暂停）。APK 已重新构建，待装到 `2d77a485` 走一遍。

---

## 六、阶段 2 修正：主菜单改用 Glue 版 OptionsMenu（真机反馈）

### 6.1 问题

首版把局内的 `EscMenuOptionsPanel` 塞进一个居中 host 复用到主菜单，真机截图显示页签按钮"浮"在场景中间、没有面板底衬，与零售版主菜单（右侧挂链面板内是页签、右下角独立面板是确定/取消）完全不符。

根因是**用错 FDF**：主菜单有自己的一套布局 `UI\FrameDef\Glue\OptionsMenu.fdf`，帧名为 `OptionsMenu` / `GameplayBackdrop` / `GameplayButton` / `OKButton` / `CancelButton`，页签常驻、页面在左侧、没有 Previous 按钮。它同样在 `UI\FrameDef\FrameDef.toc` 里，`loadTOCFile` 之后即可 `createFrame`。

### 6.2 改动

1. `OptionsPanelController` 重构为**按 Schema 驱动**：
   - `Schema.ESC`（局内，`EscMenuOptionsPanel`，页签与页面互斥、有 Previous）
   - `Schema.GLUE`（主菜单，`OptionsMenu`，页签常驻、OK/Cancel 在右下）
   - 每套 Schema 描述帧名、需要永久隐藏的帧、以及需要回填的只读文本。
2. 帧解析改为**在本面板子树内按名查找**（`findInTree`），不再走全局 `nameToFrame`：两套 FDF 存在同名帧（`GameplayPanel`/`SoundCheckBox`/`SoundVolumeSlider`…），全局表只保留最后 inflate 的那一份，跨布局必然拿错控件。
3. `MenuUI` 主菜单选项：删除居中 host，直接 `createFrame("OptionsMenu", rootFrame)` 全屏铺开，`OptionsPanelController.GLUE`。
4. 按运行时真实帧清单补齐隐藏项（用一次性 dump 得到，见 6.4）：`SpellFilterBackdrop/SpellFilterLabel`（1.27 新增的"魔法效果"行）、`AutosaveReplay*`、`CustomKeys*`、`FormationToggle*`、`Subgroup*`、`GamePortLabel`、`Provider*` 等。
5. 顺带修正：`AmbientCheckBox`（环境音效）→ `enableAmbientSound`（原来错绑到 `EnviroCheckBox`/环境效果）；主菜单游戏性页把 `HealthBarsCheckBox`（是否始终显示生命值条）接上 `alwaysShowHealthBars`。
6. `ESC` 语义修正：过场动画播放中仍为"跳过过场"，否则**打开游戏菜单**（真机触控栏只有 ESC、没有 F10，否则手机上进不去菜单）。

### 6.3 真机证据（Redmi K60 Pro / `2d77a485`）

APK：`dist/war3-native-0.2.6-dev.apk`，SHA-256 `55fa82b4760548ad6f4b3fe0971b9f922c084796eebae981e417fcaff7c50ec2`

| 场景 | 截图 |
| --- | --- |
| 主菜单 → 选项（页签在右侧面板内、确定/取消在右下） | `diagnostics/campaign-crash/dev-025-glue-tabs.png` |
| 声音页 | `dev-025-glue-sound2.png` / 最终版 `dev-026-sound.png` |
| 图像页（仅"粒子效果：高"，无模板名、无空值） | `dev-025-glue-video2.png` |
| 游戏性页（鼠标/键盘滚动 + 生命值条） | `dev-025-glue-gameplay.png` |
| 局内 ESC 菜单（暂停/保存/读取/选项/帮助/提示/重新开始/返回） | `dev-025-ingame-menu3.png` |
| 局内选项页签 → 声音页（背景深色、文字清晰） | `dev-025-ingame-options.png` / `dev-025-ingame-sound-crop.png` |
| 点确定返回主菜单、点取消返回 ESC 菜单 | `dev-025-after-ok.png` / `dev-025-after-cancel.png` |

设置落盘（`run-as com.war3.mobile cat shared_prefs/warsmash_settings.xml`）：14 个键齐全，`enableMusic=true`。
logcat：`FATAL` / `Exception in thread` 命中 **0**。

### 6.4 坐标方法论（重要，避免再次点错）

真机点击坐标与渲染坐标不是一套。实测该机：

- `screencap` 帧缓冲 **2400x1080**，而 GL 表面 **2310x1080** → `input tap` 的 x 比 LibGDX 收到的 x 大 **90**；y 一致。
- `uiViewport` 为 FitViewport（world 1440x1080，screenX 435），命中判定用 world 坐标（**y 轴向上**）。
- 因此 `input tap (X, Y)` 命中的世界点 ≈ `(X-90-435, 1080-Y)`。

用 `War3Touch` 日志（`MENU_DOWN/MENU_UP … hit=<帧名>`）可以一眼确认点击到底落在哪个帧上，比反复截图试错快得多。

### 6.5 视觉遗留（未修，不声称已修）

主菜单选项页的文字是 FDF 的暗金色（`StandardInfoTextTemplate` 0.99/0.827/0.0705），在明亮的雪地场景上对比度偏低——零售版这里有一层全屏压暗。局内 esc 面板自带深色底，所以同一套控件在局内很清晰。要做需要给菜单界面加一层全屏半透明遮罩，属未完成项。

### 6.6 桌面验证受阻（新发现，未修）

`probe.ini` 的 4 个 MPQ 里，`war3patch.mpq` 的 `(listfile)` 用仓库自带的纯 Java MPQ 解析器会稳定抛 `DecompressionException: sector explode exception`（`PKExploder: distance pointing before output`），该异常发生在 `MenuUI` 构造 → `MapListContainer` → `CompoundDataSource.getMergedListfile`，导致**桌面主菜单整条链路无法启动**。隔离测试（`diagnostics/campaign-crash/desktop-run/ListProbe.java`）结果：war3 / War3x / War3xLocal 的 listfile 可读（10682 / 5841 / 1133 行），war3patch 必失败。

Android 侧不受影响，因为 `AndroidLauncher` 强制 `warsmash.mpq.backend=storm`（StormLib 读 listfile 正常）。桌面改用 storm 后端时，同一位置会挂起（`war3mpq.dll` 加载成功、`getListfile` 不返回），尚未定位。**在修好之前，桌面无法作为主菜单/选项的验证环境，相关结论以真机为准。**

## 七、阶段 3 状态补记（2026-12-02 第二批）

本节的"通过"均以定版二进制 `ef172a2d…`（`r3/F/artifact-20261202-02.json`）为准，
证据目录见每条末尾；判定标准与未取证原因详见 `r3/RESULTS-20261202-02.md`。

### 7.1 任务（C）

| 项 | 状态 | 证据 |
|---|---|---|
| F9 打开、4 条任务 | 通过 | `r3/C/ne1-quest-completed-20261202-06`（`QUEST_DIALOG_OPENED tick=2600 quests=4`） |
| 完成态灰化（`[x]` + 灰色标题） | 通过 | 同上，配合 `QuestSetCompleted(true)` |
| 未完成对照（`[ ]`） | 通过 | `r3/C/ne1-quest-baseline-20261202-07` |
| F9 再按关闭 / ESC 关闭 | 通过 | `r3/C/ne1-quest-f9close-20261202-11`、`-esckey-20261202-12`（均 `keySent=true` 且快照随后到达） |
| 面板期间暂停 | 通过 | `r3/C/ne1-quest-f10mutex-20261202-08`：2600 打开后 2620 在 480 s 内不可达 |
| 闪烁 5 s 复原 | 部分 | native 调用 3 次可查；像素级振荡未取到（触发落在过场遮罩期，HUD 不绘制） |
| 分页 | 未取证 | `PAGE_SIZE=3`，NE1 为 2 主 + 2 可选，无第二页可翻 |
| 失败态 | 未取证 | 已抽取的 4 份 JASS 中 `QuestSetFailed` 为 0 次调用 |
| F10 互斥 | 未取证 | 因暂停导致 `openEscMenuAtTick` 不可达，未产出对照截图；代码路径存在不等于观测 |

### 7.2 存档（D）— 真机跨进程队伍色闭环

- 新档：`SAVE_OK bytes=49744 units=272 items=40 quests=4 globals=1813`。
- 字段核对：`units[].teamColor` 存在且分布 `{12:171, 3:83, 15:6, 1:6, 9:6}`；header `engineVersion=0.3.0-dev`、
  `formatVersion=1`、`mapSha256` 与素材一致。
- 跨进程：`force-stop` → 主菜单 → 单人 → 装载存档 → `RESTORE_COMPARE_OK` + `LOAD_OK`，
  读档后截图地形/树木/迷雾/蓝色队伍色齐全。
- `JASS_GLOBALS_RESTORED entries=1813 arrays=19 unsupportedHandles=813`，
  类型分布 `rect=310, trigger=218, sound=100, camerasetup=56, group=42, location=39, force=18,
  removed:unit=10, timer=9, filterfunc=7, fogmodifier=4`，`timersAndSleepingThreadsCleared=true`。
- 未做：旧档（无 `teamColor`）默认值、损坏档提示、主菜单无档空态复测。

### 7.3 设置（E）

- `showTouchToolbar` 通过：主菜单选项→游戏性取消勾选 → `shared_prefs` 写 `false` → 强杀重启进图
  悬浮圆钮全部消失、HUD 仍在；勾回后回到 `true`。证据 `r3/E/touch-toolbar-20261202-01/`。
- 其余四项（单位语音、环境音、滚动倍率、热键模式）未取证。
- **新缺陷**：局内 F10→选项→游戏性页在 2400×1080 上文字重叠、`确定/取消` 与内容行相压，
  且"显示触控工具栏"被裁出可视区（`step9-ingame-gameplay.png`）；主菜单同名页面正常。
  同一设置在两个入口的可达性不一致。
