# 诊断开关清单（R3）

本清单描述当前源码已存在的开关。所有诊断默认关闭；缺失资源、GL 错误、构建失败等错误报告不受开关控制。JVM 参数须置于 `-cp`/主类之前。Android 仅对 `BuildConfig.DEBUG` 提供下表对应 intent 入口；未列出的 JVM 属性没有自动 intent 映射。

| 属性（`-D` 后名称） | 默认值 | 作用 | 输出位置 / 约束 |
| --- | --- | --- | --- |
| `warsmash.diag.jassTrace` | 空（关闭） | `all` / `*` 或函数名子串 / thread id，打印 native、参数、trigger 全局名、sleep 入队与唤醒、每 100 tick 队列 | `[War3Jass]` / `[War3JassSleep]` / `[War3JassQueue]` |
| `warsmash.diag.jassTraceStmt` | `false` | 逐解释器指令及源行 trace；可配合 jassTrace 过滤 | `[War3JassStmt]`；输出量大 |
| `warsmash.diag.frameTicks` | 空（关闭） | 逗号分隔绝对模拟 tick，抓帧和 GL 状态、逐 scene 中心像素、相机矩阵、draw calls | `diag/frames/`；启用 GLProfiler，像素读取会同步 GPU，需另做无探针长跑 |
| `warsmash.diag.openQuestDialogAtTick` | `-1`（关闭） | 指定 tick 走真实 F9 入口 | `QUEST_DIALOG_OPENED` |
| `warsmash.diag.questScreenshot` | `false` | F9 探针打开后第 4 帧截图退出 | `diag/maps/quests.png` |
| `warsmash.diag.destroyAtTick` | `-1`（关闭） | 在 tick 杀死 destroyGlobal 指定可破坏物，触发原地图死亡事件 | 明确为受控事件实验，非自然游玩 |
| `warsmash.diag.destroyGlobal` | 空 | 可破坏物 JASS 全局名，必须与 destroyAtTick 同用 | `DESTRUCTABLE_KILLED` |
| `warsmash.diag.saveRoundTripAtTick` | `-1`（关闭） | 指定 tick 走真实 save/load，写 `Save/r3-diagnostic.wsm` | `SAVE_OK` / `LOAD_OK` / `SAVE_ROUNDTRIP_RETURNED`；受控诊断 |
| `warsmash.diag.audio` | `false` | 语音关闭时记录跳过播放 | `[War3Audio] SPEECH_SKIPPED` |
| `warsmash.diag.startup` | `false` | `System.nanoTime` 启动计时：MenuUI、MapListContainer、各 listfile 来源与地图条目；选项布局尺寸 | 引擎 `Logs/*.out.log`，前缀 `War3Diag[T]` / `War3Diag` |
| `warsmash.diag.openMainMenuOptions` | `false` | 菜单可见后 2 秒打开选项，5 秒写截图并退出 | `diag/maps/menu-options.png`；`MAIN_MENU_OPTIONS_SCREENSHOT_SAVED` |
| `warsmash.diag.openEscMenuAtTick` | `-1`（关闭） | 达到指定模拟 tick 打开 F10 菜单 | `ESC_MENU_OPENED tick=…` |
| `warsmash.diag.openOptionsPanel` | `false` | 与上一开关配合，打开局内选项 | 布局 UI；单独设置不会自动开菜单 |
| `warsmash.diag.optionsPage` | 空（不跳页） | 值 `sound` / `video` / `gameplay`，显示选项时直达指定页 | 菜单/局内选项；不独立打开 UI |
| `warsmash.diag.escMenuScreenshot` | `false` | 探针自动开菜单后第 4 渲染帧截图并退出 | `diag/maps/escmenu.png`；暂停时 tick 不推进，故按帧计数 |
| `warsmash.diag.dumpOptionsFrames` | `false` | 输出选项控件树 | 引擎日志；建立选项时输出 |
| `warsmash.diag.probe` | `false` | 每 300 tick 输出相机/光照/迷雾等只读状态 | `[War3Probe]` 引擎日志 |
| `warsmash.diag.fog` | `false` | Fog modifier 调用参数与缓冲写入诊断 | `[War3FogDiag]` 引擎日志 |
| `warsmash.diag.traceGlobal` | 未设置（关闭） | 跟踪全局变量赋值；`*` / 空字符串表示全部，否则逗号分隔名称子串 | `[War3Global]` 引擎日志；不可用 `false` 表示关闭，须移除属性 |
| `warsmash.diag.shaders` | `false` | 保存成功 shader 编译的输入/转换后源码；失败编译始终留证据 | `diag/shaders/<hash>/`；Android debug intent `--ez dumpShaders true` |
| `warsmash.diag.texture` | 空（关闭） | 移动端指定纹理解码诊断 | `diag/textures/`；Android debug intent `--es dumpTexture <filter>` |
| `warsmash.diag.heap` | `false` | Android MAP_READY 后调用 `android.os.Debug.dumpHprofData` | `diag/map-ready.hprof`；debug intent `--ez heapDump true` |

相关运行探针（不使用 `diag` 前缀）：

| 属性 | 默认值 | 作用 / 输出 |
| --- | --- | --- |
| `warsmash.probe.exitAfter300` | `false` | 桌面 1280×720 窗口；目标 tick ≤300 时截图并退出 |
| `warsmash.probe.exitAtSnapshot` | `false` | 桌面 1280×720 窗口，目标 snapshot 后截图并退出 |
| `warsmash.probe.snapshotTicks` | `300` | 显式设置才视为启用快照诊断；配合退出开关写 `diag/maps/probe.png`。未设置时里程碑仍记录，完整 STATE 诊断不打印 |
| `warsmash.probe.cycles` | `0`（关闭） | 循环进出图次数；`diag/lifecycle/cycles.jsonl`；Android debug intent `lifecycleCycles` |
| `warsmash.probe.map` | `Maps/FrozenThrone/(2)EchoIsles.w3x` | 循环加载目标；Android 使用 `map` intent，启用循环必须明确指定地图 |
| `warsmash.mpq.backend` | 未设置（Java MPQ） | `storm` 选择 StormLib；这是后端选择而非诊断。Android 固定 storm |

## 交互式验收脚本（2026-12-02 新增）

开关之外，有两类验收必须"真的按键/真的抓帧"，用下列脚本完成；两者都会先冻结 classpath，
输出目录必须尚不存在。

| 脚本 | 用途 | 判据 |
| --- | --- | --- |
| `tests/r3_desktop_keyprobe.ps1` | 用 `warsmash.diag.openQuestDialogAtTick` 打开 F9，再向游戏窗口注入**真实按键**（F9/ESC）或鼠标点击（`-Key NONE -ClickSeconds/-ClickX/-ClickY`） | `result.json` 的 `keySent` 与 `markerPresent`：按键生效 → 模拟解除暂停 → 快照标记出现；未生效 → 超时无标记 |
| `tests/r3_renderdoc_capture.ps1` | 用 `renderdoccmd capture` 起游戏，窗口就绪后在 `-HotkeyAtSeconds` 触发 F12，收 `.rdc` | 目录内出现 `*.rdc` 且 `thumb.png` 为真实帧 |

已知坑：`Start-Process -ArgumentList` 不会给含空格的参数加引号；`cygpath -w` 对相对路径原样返回；
`renderdoccmd` 不接受 `capture` 之后的 `--`；游戏日志被进程独占写锁，读取须用 `FileShare.ReadWrite`。

## 复现与证据规则

从项目根目录运行 `tests/r3_desktop_probe.ps1`。输出目录必须尚不存在，防止覆盖任何已有批次。启动器使用自身直接写入的 `Logs/`；不要用 `Start-Process -RedirectStandardOutput/-RedirectStandardError` 加同步等待来判断扫描是否挂起。本轮线程栈证明该方式可能阻塞渲染线程的日志写入，造成假 timeout。

```powershell
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :desktop:classes :core:jar :shared:jar :fdfparser:jar :jassparser:jar --offline --console=plain
.\tests\r3_desktop_probe.ps1 -OutputDirectory diagnostics/r3/A/menu-java-next -Backend java
.\tests\r3_desktop_probe.ps1 -OutputDirectory diagnostics/r3/A/menu-storm-next -Backend storm
# 局内 300 tick（关闭默认主菜单选项探针）：
.\tests\r3_desktop_probe.ps1 -OutputDirectory diagnostics/r3/B/ne1-next -Backend storm `
    -Map 'Maps\FrozenThrone\Campaign\NightElfX01.w3x' -Properties @('warsmash.diag.probe=true') -TimeoutSeconds 180
```

该脚本保留 JVM 退出码、耗时、命令和 classpath 归档哈希。必须进一步核对 screenshot/snapshot 成功标记与异常；仅进程退出不能判 PASS。工作目录下的 `diag/` 路径均为本批次独立目录；Android 的路径相对于应用私有 files 目录。

本文件随后随 B/C/D 诊断开关实现同步更新，尚未实现的计划项不列作可用功能。
