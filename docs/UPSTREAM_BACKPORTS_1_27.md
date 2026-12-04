# 1.27 兼容更新：0.4.4-dev

日期：2026-12-04。仍使用 Warcraft III 1.27 的 MPQ 素材，Android 包名 `com.war3.mobile`，versionCode 15，arm64-v8a，最低 Android 8.0（API 26）。

## 参考范围与来源

本轮对照 `nikoltu/W3AndroidEngine` 的默认分支快照：

- 仓库：https://github.com/nikoltu/W3AndroidEngine
- 提交：`36d63f85d187e968aaa3aa5978041926f1294aeb`，提交标题 `v0.5.132`。
- 提交日期：2026-12-02 15:06:48 +02:00。
- 上游 README 指明使用 1.31 及以上素材；不把其整套数据加载或资源配置迁入本项目。
- 此次是有选择的源码回移和本地适配，并非合并整个仓库或复制其 APK。

上游与本项目均包含 GNU AGPL v3 许可文件。沿用根目录 `LICENSE`，保留原有作者注释；下列来源记录随源码交付。参考仓库的独立副本在交付时删除，许可与来源记录保留。

## 已写入的改动

| 改动 | 用户可见作用 | 1.27 适配与边界 |
|---|---|---|
| JASS 数组按需增长 | 减少声明大量空数组时的内存占用 | 借鉴 `ArrayJassValue` 的延迟分配；保留本分支 32,768 上限、越界报错及带类型的 null；不引入上游句柄回收器或越界静默语义 |
| 存档数组清理与遍历 | 读档不会为每个空数组重新分配全部槽位 | 本地适配 `JassGlobalSnapshot`，只遍历已分配槽位；读取前清空旧内容，保留存档格式 |
| 常用 JASS 整数缓存 | 减少重复创建小整数对象 | 回移 `IntegerJassValue` 的 -128～1024 缓存；数值运算和 real 精度保持原样 |
| SLK 解析修复 | 读取倒序行、列号省略、X/Y 字段交错的表格 | 从 `DataTable` 选择性回移 SLK 方法及辅助扫描器；保留本地 TXT 解析、继承规则；额外处理空文件、BOM、缺少尺寸 |
| WTS 标头容错 | 地图名称和剧情文字允许 tab、额外空白与注释标头 | 回移 `WTSFile` 标头解析，溢出编号跳过、重复编号保留首次；保留本项目缺 WTS 时显示原引用的规则 |
| JASS 字符串单次转义 | 正确解析换行、引号、反斜杠和资源路径 | 同步更新 `.flex` 与生成的 Java；不修改 rawcode、算术精度、Lua 或 native 注册体系 |
| MPQ 读取隔离 | Java MPQ 后端多个文件/线程读取时不再互相改变游标和解压缓冲 | 适配上游 `SharedChannelView` 和每流独立解码器；修正斜杠路径；保留本地 ByteBuffer 位置约定、listfile 缓存和 Android 的 StormLib 后端 |
| 对象键查找 | 避免系统语言影响对象/字段名称查找 | 参考上游 `StringKey` 的无字符串分配思路，按 equalsIgnoreCase 的字符折叠预计算 hash；`ObjectMap` 使用 Locale.ROOT |

主要源文件：

- `jassparser/src/com/etheller/interpreter/ast/value/{ArrayJassValue,IntegerJassValue}.java`
- `jassparser/src/net/warsmash/parsers/jass/SmashJassLexer.{flex,java}`
- `core/src/com/etheller/warsmash/save/JassGlobalSnapshot.java`
- `core/src/com/etheller/warsmash/units/{DataTable,StringKey}.java`
- `core/src/com/etheller/warsmash/units/custom/{WTSFile,ObjectMap}.java`
- `core/src/com/etheller/warsmash/datasources/MpqDataSource.java`
- `core/src/com/etheller/warsmash/util/SharedChannelView.java`

## 未合入的部分

- CASC、1.31+ / Reforged 资源入口、HD 材质/水面/新版 W3I 布局：要求更高版本素材，不适合直接覆盖 1.27。
- 新版启动器、触控方案与用户界面：本项目已有独立的安卓外壳、中文界面、存储和触控配置。
- Lua、网络同步/回放、AI 与大批技能：依赖上游大量新 native、模拟与状态结构，无法作为独立修复直接搬入。本轮不声称补齐原有缺失技能。
- 精确计时器调度、real 单精度算术、句柄引用计数：涉及全局行为变化，未与本次稳定性回移混合。

## 验证结果

1. `:android:assembleDebug :desktop:exportRuntimeClasspath --offline` 成功；58 组着色器编译/链接检查全部通过。
2. `Compatibility127Test` 通过 1,066 项断言，包括数组默认值/增长/边界、整数缓存、稀疏数组存档往返、字符串转义、SLK/WTS 与土耳其语环境下对象键查找。
3. 既有 `JassArrayDefaultTest`、`MapStringReadTest`、`MissingWtsTest`、`SaveContainerTest`、`SoundFileDurationTest` 通过。
4. 在本地四个 1.27 MPQ 上比较全部 90 张 SLK 表：88 张内容摘要逐项相同；两张 `UI\SoundInfo\AmbienceSounds.slk` 各恢复一条原先漏读的记录，总行数由 28,011 变为 28,013。原始文件存在 `C;Y13;K"AmbientSoundTestWind"` 这类省略 X 的行，旧版把它的字段写到了上一条 `_` 记录。
5. Java MPQ 后端：3 轮交错小块读取、48 次四线程同步并发读取与 StormLib 的完整字节结果一致；斜杠路径与本地 ByteBuffer 约定通过。相同并发测试在更新前代码上复现 `block sector intersects sector offset table`。
6. 以本地 1.27 数据完成桌面图形运行检查并人工查看截图：

| 地图 | 达到的里程碑 | 截图 |
|---|---|---|
| `(2)EchoIsles.w3x` | `MAIN_INITIALIZED`、`RUN_300_TICKS`、`SNAPSHOT_400` | `echo-isles/diag/maps/probe.png` |
| `NightElfX01.w3x` | `MAIN_INITIALIZED`、`RUN_300_TICKS`、`SNAPSHOT_600` | `night-elf-x01/diag/maps/probe.png` |
| `(4)WarChasers.w3m` | `MAIN_INITIALIZED`、`RUN_300_TICKS`、`SNAPSHOT_400` | `war-chasers/diag/maps/probe.png` |

运行证据在 `diagnostics/compat-127-20261204/`。三次测试都未超时；桌面后端在 `Gdx.app.exit()` 后的进程退出码为 4294967295，不能按退出码零表述；这里以已落盘的阶段与截图为运行证据。日志仍有缺资源、未实现技能/native 等既有兼容性告警，不能解读为全部游戏逻辑无错误。

本轮没有把 APK 安装到手机；桌面运行与编译通过不等于真机或完整战役验收。也未执行完整地图矩阵、长期内存压力、听感与联机验收。

## 复测

先按项目原有方式配置 JDK 21、SDK 35、NDK 27.2、CMake 和 glslang，再执行：

```powershell
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
.\gradlew.bat :android:assembleDebug :desktop:exportRuntimeClasspath --offline --console=plain
.\tests\run-compatibility-127.ps1 -GameDirectory ..\war3data
```

`--offline` 仅适用于依赖已缓存的环境；新环境先正常下载项目依赖。测试使用本地 `native/build-windows/war3mpq.dll` 和对应 LLVM MinGW 运行库。本轮测试不需要下载参考仓库。

## 交付

- APK：`dist/war3-native-0.4.4-dev.apk`
- 大小：19,123,295 字节。
- SHA-256：`72A9DDE9F56FA1DB6D2FE81F422F9BCDFAACF9BFF138EC6C7A670C0A0E1915D1`
- 签名：Android Debug，APK v2 验证通过。
- 完整项目源码包：`dist/war3-native-0.4.4-dev-source.zip`（包含本轮改动及工作区原有源码改动，不含游戏素材、构建缓存、参考仓库或完整诊断日志）。
- 临时清理范围：本次 `.review/w3ae-20261204` 参考仓库、`.review/compat-20261204` 比对/基准副本，以及根目录旧的 `nikoltu` 检索碎片、`build-w3ae*.log` 参考构建日志。独立测试脚本、验证摘要及必要来源信息留在本项目。
