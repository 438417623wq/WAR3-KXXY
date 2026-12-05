# 全英雄测试图技能修复 — 会话交接（2026-12-04）

## 1. 任务与地图

- 目标地图（附件副本，SHA256 与用户附件一致）：
  `E:\deepseek-harness\WAR3\_maps\All-Units.w3x`
  `5bbcc4313bf8ddda449eaef3e133a787dc96f1edd19afa9475c19482b42fd33c`
- 地图未被修改。
- 地图事实（已解包核实）：w3i 格式 25；79 个英雄单位；720 次 `SelectHeroSkill`，涉及 112 个技能 alias；6 个自定义技能全部继承原生技能；无实际技能触发器（JASS 中没有 TriggerRegister/GetSpell 等）。
- 结论：问题主体是**原生技能行为覆盖不足**，不是地图脚本或 vJass/EX 兼容问题。

## 2. 根因（已确认）

1. `CAbilityData.getAbilityType()` 按 alias 对象 `code` 查注册表；未注册时返回 null，`createAbility()` 回退 `CAbilityGenericDoNothing`（按钮可见、点击无效果）。
2. 英雄学习入口在技能未实现时仍可能显示可学习；已修为主线程版本：类型不存在时 `activationCheckFailed`，失败不扣技能点。
3. `GetUnitAbilityLevel` 对已存在技能恒返回 1；Set/Inc 等级绕过 `CAbilityType.setLevel`（已改源码，行为回归未做）。
4. Java 通用施法链缺 `SPELL_*` 事件；JSON `end()` 无条件发 ENDCAST/FINISH（已改源码，行为回归未做）。
5. `AUan` 临时复生到期再 `kill()` 会重复扣科技上限（已加 `CUnit.animatedDead` 标记并在死亡扣科技分支跳过）。

## 3. 已实现并注册（源码级）

`CAbilityData.java` 本轮新增注册：

| code | 技能 | 实现位置 |
|---|---|---|
| AHdr | 魔法吸吮 | skills/channel/CAbilitySiphonMana |
| AEtq | 宁静 | skills/channel/CAbilityTranquility |
| AOeq | 地震 | skills/channel/CAbilityEarthquake |
| AEer | 纠缠根须 | skills/nightelf/keeper/CAbilityEntanglingRoots + CBuffEntanglingRoots |
| AUfn | 霜冻新星 | skills/undead/lich/CAbilityFrostNova |
| ANbf | 喷火 | skills/neutral/brewmaster/CAbilityBreathOfFire |
| ANdh | 醉酒云雾 | skills/neutral/brewmaster/CAbilityDrunkenHaze + CBuffDrunkenHaze |
| AUan | 操纵死尸 | skills/undead/deathknight/CAbilityAnimateDead + CBuffAnimateDead |
| AUds | 黑暗召唤（A003 测试入口） | skills/undead/CAbilityDarkSummoning |

配套新增：`skills/util/CBuffSpellSlow.java`、`CBuffTimedSpellDamage.java`、`skills/channel/ChannelSpellClock.java`。

`CAbilityData` 另新增 `getImplementationSource(alias)`（java / ability-builder / jass / missing-object / missing-code）与 `MISSING_ABILITY_OBJECT` 诊断。

## 4. 验证矩阵（真实结果）

| 项目 | 结果 | 证据 |
|---|---|---|
| `:core:compileJava`（最终） | PASS（exit 0） | `diagnostics/allunits-skills-20261204/final-core-check.log` |
| 核心 jar | 已构建（22:54），但共享事件文件 22:56 后才改，**jar 落后于源码** | `core/build/libs/core-1.0.jar` |
| 全图覆盖审计 baseline | 147 distinct missing code | `diagnostics/allunits-ability-audit-baseline-20261204-03/evidence/summary.json` |
| 全图覆盖审计 post-fix | **138 missing code；456 alias = 257 可构造 + 199 缺失** | `diagnostics/allunits-ability-audit-postfix-20261204-01/evidence/summary.json` |
| 英雄预设 112 | 72 可构造，40 缺失（39 code） | 同上 |
| uabi 331 | 180 可构造，151 缺失（109 code） | 同上 |
| uhab 124 | 77 可构造，47 缺失（39 code） | 同上 |
| 自定义 w3a 6 | 6/6 可构造，0 缺失 | 同上 |
| 构造异常 | 0 | 同上 |
| AUds 真实效果测试 | **PASS**（真实注册 + 延迟传送/范围/目标过滤/碰撞/取消清理） | `diagnostics/dark-summoning-20261204-03/stdout.log` |
| HeroSkillAvailabilityTest | **PASS** | 本会话运行（实现来源、未实现/不存在技能、技能点保留、等级/满级） |
| PermanentImmolationTest | **PASS** | 本会话运行 |
| ThreeScenarioAbilityTest | **PASS**（需 Storm DLL + PATH） | 本会话运行 |
| HeroSpellEffectsTest（AEer/AUfn/ANbf/ANdh） | **FAIL（未通过）**：卡在 `hero root expires` 断言 | `tests/run-hero-spell-effects.ps1` |
| AdvancedHeroSkillsTest（AUan） | **FAIL（未通过）**：卡在临时复生 food/technology 断言 | `tests/AdvancedHeroSkillsTest.java` |
| ChannelHeroSkillsTest（AHdr/AEtq/AOeq） | **未编译、未运行** | `tests/ChannelHeroSkillsTest.java` |
| 共享施法事件/等级 natives | 仅编译通过，**无行为回归** | `CSpellCastEvents.java` 等 |
| Android APK | 本轮**未构建、未部署** | 最新 dist 仍为 0.5.2-visuals-dev（versionCode 18） |

## 5. 已知未完成 / 风险

1. `HeroSpellEffectsTest` 失败点：纠缠根须英雄时长 0.5s，10 tick 后 `isMovementDisabled()` 仍为 true。需判定是夹具 tick/状态清理问题还是 `CBuffTimed` 到期移除顺序的真实缺陷。
2. `AdvancedHeroSkillsTest` 失败点：AUan 到期死亡后 food/科技计数断言不成立；`animatedDead` 跳过扣科技的路径需真实验证。
3. `ChannelHeroSkillsTest` 未跑；三类通道技能语义未验证，尤其 `doChannelEnd` 是否被真实 stop 调用。
4. 共享施法事件：`CBehaviorMove` 当前行为仍为 Move 时转接施法、JSON `runBeginCastingActions` 回调后 stop/kill/removeAbility 重入、事件顺序/去重/作用域均未验证。**不要把编译通过当完成。**
5. `Jass2` 等级边界、未注册类型 Set 的返回语义未验证。
6. 语义缺口（源码注释已写）：
   - ANdh 立即范围生效，无原版投射物飞行延迟；DataA 沉默未实现（原版 0）。
   - AUfn 固定 50% 移速/25% 攻速，未读 Misc 全局霜冻参数。
   - AHdr 非零自定义 DataA/D/F/G/H/I 生命吸取/奖励字段未实现（原生为 0）。
   - AOeq DataD 最终区域按线性变化，未验证原版；树木清除未测。
   - **AOmi 镜像未实现**（工程缺 illusion 状态/伤害系数/经验/物品/净化机制），未注册假实现。
7. 全图仍有 138 个缺失 code（英雄预设 39 个），见 postfix summary。

## 6. 环境与命令

- `JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot`
- `ANDROID_HOME` 必须为 `C:\Users\Administrator\AppData\Local\Android\Sdk`（`E:\android-sdk` 缺 NDK）。
- 构建（离线）：
  `gradlew.bat :core:compileJava :desktop:classes --offline --console=plain`
- 重建 jar（审计/运行前必须）：
  `gradlew.bat :core:jar :shared:jar :jassparser:jar :fdfparser:jar --offline`
- 审计：
  `powershell -NoProfile -ExecutionPolicy Bypass -Command "& '<repo>\tests\run-allunits-ability-audit.ps1' -OutputDirectory <new-dir>"`
- AUds：
  `powershell -NoProfile -ExecutionPolicy Bypass -Command "& '<repo>\tests\run-dark-summoning.ps1' -OutputDirectory <new-dir>"`
- 四技能：
  `powershell -NoProfile -ExecutionPolicy Bypass -Command "& '<repo>\tests\run-hero-spell-effects.ps1'"`
- 桌面地图实跑（Python 不可用时）：
  在独立目录写 `probe.ini`（6 个 DataSources，见 `diagnostics/allunits-skills-20261204/baseline-runtime-direct/probe.ini`），用
  `java -Dwarsmash.probe.exitAtSnapshot=true -Dwarsmash.probe.snapshotTicks=400 -Dwarsmash.mpq.backend=storm -Djava.library.path=<repo>\native\build-windows -cp <classpath> com.etheller.warsmash.desktop.DesktopLauncher -window -ini probe.ini -loadfile "<map>"`
  并给 PATH 加 `.tools\llvm-mingw-20261117-ucrt-x86_64\bin`。
- 本轮 baseline 实跑证据：`diagnostics/allunits-skills-20261204/baseline-runtime-direct`（400 tick 正常退出，147 个 MISSING_ABILITY code）。

## 7. 下一步建议顺序

1. 修复并跑通 `HeroSpellEffectsTest`（AEer/AUfn/ANbf/ANdh），失败点在根须英雄到期解锁。
2. 跑通 `AdvancedHeroSkillsTest`（AUan 科技计数），再决定是否补 AOmi。
3. 编译并运行 `ChannelHeroSkillsTest`，验证 `doChannelEnd` 由真实 stop 触发。
4. 为共享施法事件补 headless 回归（顺序/打断/重入/移动转接/事件去重），再重建 jar。
5. 重跑审计，确认缺失 code 从 138 继续下降且无回归。
6. 构建 Android（先升 versionCode/versionName），用 `deploy-android.ps1` 部署 `All-Units.w3x`，真机验证学习、施法、目标过滤、打断与清理。

## 8. 2026-12-05 续作状态（本节取代第 4、5、7 节中已过时的结论）

持续目标（用户指令）：`/goal 持续修复修复技能到全部能正常使用` —— 把本图用到的技能持续修到全部可用。进度见第 11 节。

### 8.1 已落地的引擎修复（均有回归或基线证据）

| 修复 | 位置 | 证据 |
|---|---|---|
| 行为切换保留 `end()` 回调里新装的行为；`finishMoveBehavior` 先装远端行为再首次 update | `CUnit.beginBehavior/finishMoveBehavior` | `SharedSpellEventsTest` PASS 122 例 |
| 共享施法事件活动判定直接对施法行为 | `CSpellCastEvents`、`CBehaviorAbilityBuilderBase` | 同上 |
| `GetSpellTarget*` natives 空安全（非事件域返回空/0） | `Jass2.registerSpellTargetNatives` | 同上（原版语义未逐项对照） |
| `Random.nextFloat(float)` 在 Android 13 ART 上不存在 → `CSimulation.nextRandomFloat` | `CSimulation` 及 4 个调用点 | `PortableRandomTest` PASS；`AndroidRuntimeApiAudit` PASS；真机不再崩溃 |
| 醉酒云雾改为点目标（原实现是单位目标，点订单被拒） | `CAbilityDrunkenHaze` | 真机点目标场景 PASS 18/0 |
| 被缠绕/未扎根的单位保留移动命令原地等待 | `CBehaviorMove` | `WormSimulationTest.snaredHold`；真机根须场景 |
| 四叉树 `remove/translate` 跨分裂节点的空指针 | `Quadtree` | 根须 v3 崩溃复现 → 修复后不崩 |
| `CWorldCollision.translate` 对 DISABLED 移动类型同步三层索引 | `CWorldCollision` | `WormSimulationTest.snaredRelocation` |
| **坚守位置的单位受击后会追击**（反击带移动）→ 原地反击、不逃跑 | `CUnit.damage` | `WormSimulationTest.returnFire`；基线 `tests/run-worm-hold-baseline.ps1`（修复前的类上失败） |

### 8.2 验证矩阵（真实结果）

| 项目 | 结果 | 证据目录 `diagnostics/skills-continuation-20261204/` |
|---|---|---|
| headless 全套 `final4`（坚守位置修复**之前**的 jar 01:13） | 全部 PASS：hero 100 检查、advanced 87、related、dark、channel、shared 122 例/12,882 检查、worm 97、api-audit、portable-random 411,004、audit 138/199/0 | `final4\`（`advanced`/`channel` 在日志里标 1 是脚本路径问题，修正后重跑 PASS） |
| `WormSimulationTest`（含新 `returnFire`） | PASS 100 检查 | 本节修复后直接运行 |
| 其余 headless 套件在坚守位置修复**之后** | **尚未重跑** | 待办 |
| 真机 v4（APK 01:13:26） | 宁静 PASS 11/0；根须 FAIL（场景设计缺陷）；霜冻新星被人为按 HOME 打断 | `v4-*` |
| 真机 v5（同一 APK） | 霜冻新星 PASS；宁静 PASS 11/0；点目标技能 PASS 18/0；根须 FAIL（暴露坚守位置缺陷） | `v5-*` |
| 桌面端真实引擎（jar 02:14:55，含坚守位置修复） | 宁静 PASS 11/0，数值与真机**逐值一致**；根须 PASS 34/0 | `desktop-smoke-3`、`desktop-roots-4` |
| 根须修复后的真机复验 | **尚未做**（需重建 APK） | 待办 |
| B 组三张原版地图真机回归 | **尚未做** | 待办 |
| 审计 | 138 缺失 code / 199 缺失 alias / 257 已注册未验证 / 0 构造错误（未变） | `final3\audit` |

### 8.3 新增工具

- `tests/run-desktop-skill-scenario.ps1`：在**桌面端真实引擎**里跑 ScenarioProbe 场景（窗口移到屏幕外 `-Hidden`；副本场景强制 `exitWhenDone` 并去掉截图）。与真机同一探针代码路径，已验证结果逐值一致，可作为真机的确定性代理。单次约 2–4 分钟（加载耗时波动大）。
- `tests/run-allunits-neighborhood.ps1`：`near x y [半径]`（列出脚本在一点周围创建的单位及其后续调用）、`clearings [最小距离]`（远离所有单位的空地）、`ability <alias> [字段...]`（各等级对象数据）、`extract <输出文件>`（导出 war3map.j）。
- `diagnostics/skills-continuation-20261204/run-device-suite.ps1 -Part D|A|B -Tag <标签>`：D 部署、A 本图技能场景、B 三张原版地图；无摘要（加载时被切后台）自动重试一次。
- ScenarioProbe 的单位快照新增 `behavior` / `behaviorOrder` / `behaviorTarget` / `buffs[{alias,remaining}]`，每行新增 `wallMillis`。注意 `orderId` 是“最后启动的订单”，自动索敌与反击不经过订单队列，不能用它判断当前行为。

### 8.4 写真机/桌面场景时必须避开的坑

1. 本图玩家 0 有约 690 个单位铺满英雄周围（`CreateUnitsForPlayer0`）。**不要用 `SetPlayerAllianceStateBJ(0,15,0)` 解除玩家 0 与中立被动的同盟**来让技能可施放 —— 会让目标周围十几个玩家 0 单位围攻它。正确做法：用 `teleport` 把施法者和目标送到空地（`clearings` 输出，例如 (−4900,−5632) 一带），再 `RescueUnitBJ(目标, 玩家1, true)` 并 `SetPlayerAllianceStateBJ(0,1,0)`；**先传送再改归属**，否则原地的玩家 0 单位会跨全图追击（每个寻路任务 20001 次迭代）。
2. 根须英雄持续 3/4/5 秒（守护者 Ekee 是 3 级 = 5 秒），断言必须放在有效期内。
3. 施法者施法后会自动攻击敌方目标；空闲的敌方目标受击后会走过来还手。断言用“到达后马上”的时点。
4. 平板可能有人在用：系统日志里出现过触摸 + HOME 键把游戏切到后台，libGDX 加载期 pause 同步超时自杀。这不是技能失败，套件会重试一次。
5. 桌面端离屏窗口每帧 2–70 秒，但仿真在一帧内会追赶上万个 tick（`wallMillis` 可见：228 个 tick 只用 0.7 秒）。所以**桌面场景可以写得很长**（一个英雄的全部技能串行验证），单次成本仍约 2–4 分钟，几乎全在首帧。

## 9. 技能实现契约（分批并行实现时每个执行者必须遵守）

1. **只新增文件。** 禁止修改任何已有文件，尤其：`CAbilityData.java`、`CUnit.java`、`CSimulation.java`、`CBehavior*.java`、`CWorldCollision.java`、`Quadtree.java`、`Jass2.java`、`OrderIds.java`、所有已有的 `tests/*Test.java` 与 runner。需要注册时，在本批新建的 `core/src/com/etheller/warsmash/viewer5/handlers/w3x/simulation/abilities/batches/<批次名>.java` 里提供 `public static void register(Map<War3ID, CAbilityTypeDefinition> registry)`，由主线程在 `CAbilityData.registerCodes` 末尾加一行调用。缺少订单常量时在汇报里列出，不要自己改 `OrderIds`。
2. **注册写法**统一为 `registry.put(War3ID.fromString("<code>"), new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityXxx(handleId, alias)))`。主动技能继承 `CAbilityNoTargetSpellBase` / `CAbilityTargetSpellBase`（单位目标）/ `CAbilityPointTargetSpellBase`（点目标）/ `CAbilityUnitOrPointTargetSpellBase`；被动继承 `CAbilityPassiveSpellBase(handleId, code, alias)`。类放在 `.../simulation/abilities/skills/<阵营>/<英雄>/`，参照同目录已有实现（如 `CAbilityThunderBolt`、`CAbilityWarStomp`、`CAbilityBash`、`CAbilityEntanglingRoots` + `CBuffEntanglingRoots`）。
3. **数值一律数据驱动**：`populateData(GameObject, level)` 里用 `AbilityFields.DATA_A + level` 等读取本等级字段；英雄/普通单位的持续时间用现成的 `getDurationForTarget(unit)`（`Dur` vs `HeroDur`）。字段含义以游戏数据 `E:\deepseek-harness\WAR3\war3data\UI\AbilityMetaData.slk`、`Units\AbilityData.slk`、`Units\AbilityBuffData.slk` 为准；可用 `tests/run-allunits-neighborhood.ps1 ability <alias> [字段...]` 直接打印各等级数值。
4. **语义以原版魔兽争霸 III（1.26–1.31）为准**：目标类型（单位 / 点 / 无目标）、目标过滤、持续、伤害、跳跃、叠加规则都要对照原版；不确定时查社区资料并在汇报里写明依据与置信度。**禁止用别的技能冒充**（例如用普通召唤冒充镜像、用固定伤害冒充有成长公式的效果）。确实无法实现的部分（如需要新引擎机制的视觉变形）在类注释写“未实现：<原因>”，汇报里单列，不得默认为完成。
5. **测试（headless，无 GL）**：每个技能至少覆盖 —— 通过 `CAbilityData` 用**本图真实对象数据**构造（alias 解析到新类；等级、消耗、冷却、射程、持续时间字段与对象数据一致）；订单层对正确目标类型的接受与对错误类型的拒绝（`checkCanTarget` / `checkCanTargetNoTarget` + `isTargetable()`）；对真实 `CUnit` 状态的效果断言（生命、魔法、Buff、状态标志、移速、护甲、攻击力）；目标过滤（敌我、有机、魔免、英雄与普通单位的 `Dur`/`HeroDur`）；等级缩放；到期清理（Buff 移除、效果不残留）；施法者死亡或被移除时不崩溃。夹具与 runner 参照 `tests/HeroSpellEffectsTest.java` + `tests/run-hero-spell-effects.ps1`；真实 MPQ 数据的写法参照 `tests/ChannelHeroSkillsTest.java` + `tests/run-channel-hero-skills.ps1`（`-GameDirectory`）。新测试 `tests/<批次名>Test.java`，runner `tests/run-<批次名>.ps1`（纯 ASCII；输出目录必须是新目录；失败退出码非 0）。
6. **可移植性**：代码要能在 Android 13 的 ART 上运行 —— 不用 `java.util.Random.nextFloat(float)`（用 `simulation.nextRandomFloat(bound)`），不用 JDK 17+ 才有的 `java.*` 成员（如 `List.getFirst()`）。
7. **禁止**运行 Gradle、git、adb、部署、真机/桌面场景，禁止写交接文档。编译与测试只用 `javac`（`--release 17`，把自己批次的源码与测试显式列进源文件列表，输出到新目录；类路径为自己的输出目录 + `core\build\classes\java\main` + `diagnostics\desktop-runtime-classpath.json` 各项）。需要 StormLib 时给 PATH 加 `.tools\llvm-mingw-20261117-ucrt-x86_64\bin` 并带 `-Djava.library.path=<repo>\native\build-windows`。
8. **汇报**：新建文件清单；每个技能的实现语义、与原版的差异和未实现部分；测试结果（断言数量、命令）；需要主线程做的事（注册调用、缺失常量、发现的引擎缺陷）。不要把“能编译”当作完成。

## 10. 集成流程（主线程，每批）

1. 在 `CAbilityData.registerCodes` 加批次 `register` 调用 → `gradlew.bat :core:jar :shared:jar :jassparser:jar :fdfparser:jar :desktop:classes --offline --console=plain`，核对 jar 时间晚于最新源码。
2. 跑批次的 runner + `diagnostics\skills-continuation-20261204\run-headless-suite.ps1 -Tag <新标签>`（全套 headless 回归）+ 审计（缺失 code 数应下降）。
3. 用 `tests/run-desktop-skill-scenario.ps1` 在桌面端真实引擎里跑该英雄的场景（空地隔离，见 8.4），PASS 后再上真机。
4. 更新第 11 节进度表。

## 11. 持续目标进度表（英雄预设缺失的 39 个 code）

状态取值：未实现 / 进行中 / headless 通过 / 真实引擎通过。初始审计：138 缺失 code、199 缺失 alias（另有单位技能表 uabi 109 个、英雄技能表 uhab 39 个 code 待分类，多数是战役/野怪变体）。

| 批次 | code | 技能 | 本图中拥有它的英雄（证据 `hero-presets.json`） | 状态 |
|---|---|---|---|---|
| 1A | AOhx | 妖术 Hex | 暗影猎手 Oshd（3） | 真实引擎通过（headless 143 checks + 桌面 23/0 + 真机 v7 23/0）；模型替换未实现 |
| 1A | ANso | 灵魂燃烧 Soul Burn | 火焰之主 Nfir（3） | headless 通过（未做真机场景，见 12.7） |
| 1A | ANfl | 叉状闪电 Forked Lightning | 海妖 Hvsh / Nngs（3） | headless 通过（锥形按常量宽度建模，见 12.7） |
| 1A | AOhw | 医疗波 Healing Wave | 暗影猎手 Oshd（3） | 真实引擎通过（headless + 桌面 + 真机 v7 23/0） |
| 1B | ANab | 酸性炸弹 Acid Bomb | 地精炼金术士 Nalc（3） | 真实引擎通过（headless 192 checks 含本批四项 + 桌面 61/0 + 真机 v8 61/0）；acid 用 ACID 伤害类型绕过护甲 |
| 1B | ANhs | 医疗气雾 Healing Spray | 地精炼金术士 Nalc（3） | 真实引擎通过；波间隔 DataB、每波上限 DataD、波数 DataF |
| 1B | ANht | 恐怖嚎叫 Howl of Terror | Nmag / 深渊领主 Nplh（3） | 真实引擎通过；无目标，Dur/HeroDur 15s，减伤走 STACKING 预伤害监听器 |
| 1B | AEfk | 刀阵旋风 Fan of Knives | 守望者 Ewar / Ewrd（3） | 真实引擎通过；DataA 每目标、DataB 总上限、DataC 目标上限 |
| 1C | AUfu | 霜冻护甲 Frost Armor | 巫妖 Ulic / Uktl / Uclc（3） | 真实引擎通过（headless 182 checks 含本批四项 + 桌面 93/0）；DataA 是护甲持续、DataB 是护甲加成、Dur 是减速持续 |
| 1C | AHfa | 灼热之箭 Searing Arrows | 月之女祭司 Emoo / Etyr（3） | 真实引擎通过；`CAbilityArrowBase` 与黑暗之箭共享，DataA 为 0 时仍标记并扣蓝（供 ANbs 复用） |
| 1C | ANba | 黑暗之箭 Black Arrow | 黑暗游侠 Usyl / Nbrn（3） | 真实引擎通过；`BuffID` 是 `BNba,BNdm` 逗号对，`HeroDur=0` 回退到 `Dur`，英雄死亡不召唤 |
| 1C | ANca | 分裂攻击 Cleaving Attack（近战溅射被动） | Nmag / 深渊领主 Nplh（3） | 真实引擎通过；按实际结算伤害分摊，先收集后结算，近战门控直读 `CWeaponType` 枚举 |
| 2 | AOfs | 透视 Farsight | 先知 Ofar / Odrt / Othr（3） | 未实现 |
| 2 | ANst | 惊吓（踏尘）Stampede | 兽王 Nbst | 未实现 |
| 2 | ANtm | 点金术 Transmute | 地精炼金术士 Nalc | 未实现 |
| 2 | ANcr | 化学风暴 Chemical Rage | 地精炼金术士 Nalc（3） | 未实现 |
| 2 | ANrg | 机器人地精 Robo-Goblin | 地精修补匠 Ntin | 未实现 |
| 2 | ANeg | 工程升级 Engineering Upgrade | 地精修补匠 Ntin（3） | 未实现 |
| 2 | ANic / ANia | 燃灰 Incinerate | 火焰之主 Nfir（各 3） | 未实现 |
| 3 | ANlm | 召唤炎魔 Summon Lava Spawn | 火焰之主 Nfir（3） | 未实现 |
| 3 | AEsv | 复仇之魂 Vengeance | 守望者 Ewar / Ewrd | 未实现 |
| 3 | AOwd | 产卵（召唤蛛后）Spawn Spiderlings | 仅出现在单位技能表，不在英雄预设 | 未实现 |
| 3 | ANef | 火土风暴 Storm, Earth, and Fire | 熊猫酒仙 Npbm | 未实现 |
| 3 | AOmi | 镜像 Mirror Image（禁止冒充） | 剑圣 Obla / Ogrh / Opgh / Osam / Nbbc（3） | 未实现 |
| 4 | ANrc | 混乱之雨 Rain of Chaos | Uwar / Utic（3） | 未实现 |
| 4 | ANrf | 火焰雨 Rain of Fire | Nmag / Uvar / 深渊领主 Nplh（3） | 未实现 |
| 4 | AEsf | 群星坠落 Starfall | 月之女祭司 Emoo / Etyr / Hvwd | 未实现 |
| 4 | AUin | 地狱火 Inferno | 恐惧魔王 Udre / Uvng | 未实现 |
| 4 | AUdd | 死亡凋零 Death and Decay | 巫妖 Ulic / Uktl / Udth / Uclc | 未实现 |
| 4 | ANvc | 火山爆发 Volcano | 火焰之主 Nfir | 未实现 |
| 4 | ANto | 龙卷风 Tornado | 海妖 Hvsh / Nngs | 未实现 |
| 4 | AUls | 蝗虫群 Locust Swarm | 地穴领主 Ucrl / Uanb | 未实现 |
| 4 | ANdo | 魔鬼缠身 Doom | Nmag / Uvar / 深渊领主 Nplh | 未实现 |
| 4 | ANfd | 痛苦之指 Finger of Death | Uwar / Utic | 未实现 |
| 4 | AOvd | 巫毒 Big Bad Voodoo | 暗影猎手 Oshd | 未实现 |
| 5 | ANdc / ANdp / ANsl | 黑暗转换 / 黑暗之门 / 灵魂保存（战役技能） | Umal / Uwar（先确认是否有可学习途径） | 未实现 |

## 12. 收尾状态（2026-12-05 02:40，交给下一个 AI 继续）

### 12.1 当前构建与部署

- 源码最新改动：`CUnit.java`（坚守位置反击修复，02:09:03）、`ScenarioProbe.java`（行为/Buff/墙钟观测，02:19:29）。
- `core-1.0.jar`：**02:19:50（晚于全部源码，可直接用于审计/测试）**。
- Android APK：`android/build/outputs/apk/debug/android-debug.apk`，**02:28:45，versionCode 20，versionName 0.5.4-skills-dev**，含坚守位置修复与探针新字段；**尚未部署到真机**（设备 `2d77a485`）。部署命令见 6/8.3 节（`run-device-suite.ps1 -Part D -Tag <标签>`）。

### 12.2 已验证（最新构建）

- `WormSimulationTest` PASS 100 检查（含新增 `returnFire`：坚守位置受击原地反击、空闲单位受击走近攻击者）；基线脚本 `tests/run-worm-hold-baseline.ps1` 证明修复前的类上该断言失败。
- 桌面端真实引擎（同一探针代码路径，与真机逐值一致）：
  - 宁静：PASS 11/0（`desktop-smoke-3`）。
  - 根须：**PASS 34/0**（`desktop-roots-4`）：目标坚守位置被打不移动；根须 tick≈64 生效、持续 5 秒、期间移动命令原地等待、结束后在 tick≈198 到达目的地。
- 真机（APK 01:13:26 / versionCode 19）：霜冻新星 PASS、宁静 PASS 11/0、点目标技能 PASS 18/0；根须 FAIL 但已由桌面端复现并定位为坚守位置缺陷（现已修复，待新 APK 复验）。
- 全套 headless 回归在 02:19 的 jar 上 **10/10 全部 PASS**：`final5\`（标签 `final5`，日志 `headless-suite-final5.log`）。含 `worm` 100 检查（新增坚守位置反击）、`shared` 122 例/12,882 检查、`portable-random` 411,004 检查、`audit` 138 缺失 code / 199 缺失 alias / 257 已注册未验证 / 0 构造错误。
  - 缺失 code 完整清单见 `final5\audit\evidence\summary.json` 的 `missingCodes`（138 个）；英雄预设占 39 个，其余 99 个是单位技能表（uabi）里的野怪/战役变体。

### 12.3 技能批次实现：未开始（三个并行子代理均因服务端额度/并发限制中断）

- **仓库干净**：`abilities/batches/` 目录未创建，`tests/Batch*` 不存在，`core/src` 与 `tests/` 下没有子代理遗留的半成品文件。进度表第 11 节里 1A/1B/1C 的 12 个技能状态均为“未实现”，接手后直接按“未实现”开始。
- 三个批次的完整任务书仍有效：第 9 节契约 + 第 11 节表格里的分组、code、所属英雄、已存在的订单常量。直接按“批次 1A / 1B / 1C”分组重新派发（每批 4 个技能，一个子代理）。
- 中断原因是模型服务端额度/并发限制，不是任务本身失败。**一次只派 1 个子代理**，完成后再派下一个，可显著降低被限流打断的概率；即使打断，子代理也没写半成品，仓库状态始终可交付。

### 12.4 已为接手者准备好的数据

游戏数据已从 MPQ 导出到 `diagnostics/skills-continuation-20261204/gamedata/`：

- `Units/AbilityMetaData.slk`（技能字段含义，字段名→显示名/类型）、`Units/AbilityBuffMetaData.slk`
- `Units/AbilityData.slk`（全部技能数值）、`Units/AbilityBuffData.slk`
- `Units/UnitData.slk`、`Units/UnitAbilities.slk`
- `UI/WorldEditStrings.txt`（`WESTRING_*` 文本；技能提示文本也在这里，不在 `UI\AbilityStrings.txt` —— 后者在本作 MPQ 中不存在）

其它可用产物：`allunits-war3map.j`（地图脚本全文）、`desktop-roots-4/`（根须通过证据，含 `results.jsonl` 时间线）。

### 12.5 接手后的建议顺序

1. **先复验已修复项**（30–40 分钟）：部署 02:28 的 APK → `run-device-suite.ps1 -Part A -Tag v6`（根须/霜冻新星/宁静/点目标）→ `-Part B -Tag v6`（三张原版地图回归）。任一 FAIL 先看 `results.jsonl` 的 `behavior`/`buff`/`wallMillis` 列与 `logcat.txt`。
2. **批次 1A**（妖术/灵魂燃烧/叉状闪电/医疗波）：按第 9 节派一个子代理；回来后在 `CAbilityData.registerCodes` 末尾加 `Batch1A.register(this.codeToAbilityTypeDefinition)`，重建 jar+桌面类，跑 `run-batch1a.ps1` + `run-headless-suite.ps1 -Tag after1a` + 审计（缺失 code 应从 138 下降），再用 `run-desktop-skill-scenario.ps1` 写一个该英雄的场景在真实引擎验证。
3. 依次 1B、1C，然后第 2、3、4 批（第 11 节表格）。第 5 批战役技能先确认本图是否有可学习入口，没有就只注册不验证或标记跳过。
4. 每批完成后更新第 11 节状态列与第 12 节构建信息。

### 12.6 这一轮新增的判定经验（避免重复踩坑）

- 判“技能是否生效”必须看 `behavior`/`buff`/生命/位置，不要只看 `orderId`：自动索敌、反击、Buff 都不经过订单队列。
- “坚守位置”的单位受击后**不得移动**（原版只还手）；这是一条独立于技能实现的引擎行为，回归在 `WormSimulationTest.returnFire`。
- 场景里让目标“可被敌对技能选中”的正确做法是换归属到玩家 1 并只解除 0↔1 的同盟，**不要**解除 0↔15（会让玩家 0 的 690 个单位围攻目标）。
- 桌面端离屏窗口首帧极慢（2–70 秒），但一帧内仿真会追赶上万 tick；长场景几乎不额外花时间，适合把同一英雄的全部技能写进一个场景串行验证。

## 13. 2026-12-05 批次 1A 交付（本节接续 12.5 的第 1–2 步）

### 13.1 构建与部署

- `core-1.0.jar`：**10:06:43**（含本批源码与新注册）。
- Android APK：`android/build/outputs/apk/debug/android-debug.apk`，**10:21:26，versionCode 21，versionName 0.5.5-skills-dev**，**已部署并真机复验**（设备 `2d77a485`）。
- 真机复验同时覆盖了 12.5 第 1 步（上一轮遗留的根须修复）：**v6 与 v7 均为 PASS**。

### 13.2 本批新增文件（全部新增，未改引擎行为）

- `core/.../abilities/batches/Batch1A.java`（注册 AOhx/ANso/ANfl/AOhw）
- `core/.../abilities/skills/orc/shadowhunter/CAbilityHex.java`、`CBuffHex.java`
- `core/.../abilities/skills/orc/shadowhunter/CAbilityHealingWave.java`
- `core/.../abilities/skills/neutral/firelord/CAbilitySoulBurn.java`、`CBuffSoulBurn.java`
- `core/.../abilities/skills/neutral/naga/CAbilityForkedLightning.java`
- `tests/Batch1ATest.java` + `tests/run-batch1a.ps1`
- `tests/scenarios/allunits-batch1a.json`（暗影猎手：Hex + 医疗波，桌面/真机通用）

集成处只有一行：`CAbilityData.registerCodes` 里的 `Batch1A.register(this.codeToAbilityTypeDefinition)`。

### 13.3 验证矩阵（真实结果）

| 项目 | 结果 | 证据 |
|---|---|---|
| `Batch1ATest`（合成数据 + 真实 MPQ 数据） | **PASS 143 checks** | `diagnostics/batch1a-20261205-08/stdout.log` |
| 全套 headless 回归（11 套） | **11/11 PASS** | `diagnostics/skills-continuation-20261204/after1a3/` |
| 覆盖审计 | **134 缺失 code**（138 → 134，只少了本批 4 个，无回归）；missing alias 199 → 190 | `diagnostics/allunits-ability-audit-batch1a-20261205/evidence/summary.json` |
| 桌面端真实引擎（allunits-batch1a） | **PASS 23/0** | `diagnostics/desktop-batch1a-3` |
| 真机 v7（roots/frost-nova/tranquility/point-skills/batch1a） | **PASS 34/0、12/0、11/0、18/0、23/0** | `diagnostics/skills-continuation-20261204/v7-*` |
| 真机 vs 桌面数值 | 逐值一致（Hex 后生命 1061.4、医疗波后 801.2 / 728.7、Hex 到期 686.1） | 同上 |
| B 组三张原版地图真机回归 | **本轮未跑** | 待办 |

### 13.4 语义与未实现（每一条都在类注释里）

- **AOhx Hex**：只做机械部分（`DISABLE_SPELLS` + `DISABLE_ATTACK`，Dur / HeroDur 分档）。**未实现模型替换**：原版会换成 DataB 里的随机小动物，引擎可用路径只有 `CUnit.setTypeId`，它会丢掉新类型没有的技能并重算生命/魔法，对英雄会丢已学技能，因此没有使用。
- **ANso Soul Burn**：DataA 每秒伤害 + 全程沉默；DataB(1)、DataC(0.5) 未消费（含义未验证，图上也不变化）。
- **ANfl Forked Lightning**：单位目标、法术伤害、最多 DataB 个目标、DataC 900 最大距离；锥形按 **DataD/2 常量半宽**建模（不随距离变宽）。**未画原版叉状闪电美术**，只播技能自身目标特效。Liquipedia 明确它是 unit target，所以没有做成点目标。
- **AOhw Healing Wave**：DataA 主目标治疗、DataB 总目标数、DataC 每跳衰减、Area 500 搜索半径，取最近未治疗过的友军。**所有跳跃在施法瞬间完成**，没有原版的逐跳飞行延迟和闪电美术。

### 13.5 环境坑（新增，务必注意）

本机环境同时存在 `HTTPS_PROXY` 与 `https_proxy` 两个键，Windows PowerShell 枚举环境时会抛
`已添加项。字典中的关键字:"HTTPS_PROXY"所添加的关键字:"https_proxy"`，**所有用 `Start-Process` 启动 java 的 runner 都会 0.1 秒内退出、留下空日志**。已改为直接调用并重定向：

- `tests/run-batch1a.ps1`（新）
- `tests/run-channel-hero-skills.ps1`
- `tests/run-desktop-skill-scenario.ps1`

若以后又出现 "NO_SUMMARY + seconds 0.1 + runtime 日志为空"，先怀疑这个，而不是技能。

### 13.6 下一步

1. 批次 1B（ANab 酸性炸弹 / ANhs 医疗气雾 / ANht 恐怖嚎叫 / AEfk 刀阵旋风），按第 9 节契约派发，一次一个执行者。
2. 给 Nfir（灵魂燃烧）与 Naga（叉状闪电）各写一个 `allunits-*` 场景，进桌面 + 真机，补齐 1A 的真实引擎覆盖。
3. `run-device-suite.ps1 -Part B -Tag v8` 跑三张原版地图回归（本轮未做）。
4. 之后按第 11 节顺序推进第 2/3/4 批；AOmi 镜像仍需要引擎级 illusion 支持，不能冒充。


## 14. 2026-12-05 批次 1B 交付（本节接续 13.6 的第 1 步）

### 14.1 构建与部署

- `versionCode 22 / 0.5.6-skills-dev`（上一版为 21 / 0.5.5-skills-dev）
- 桌面 jar：`core/build/libs/core-1.0.jar`（`ANDROID_HOME=/c/Users/Administrator/AppData/Local/Android/Sdk ./gradlew :core:jar`）
- APK：`android/build/outputs/apk/debug/android-debug.apk`（19287151 字节，`./gradlew :android:assembleDebug --offline`，71 tasks）
- 部署：`run-device-suite.ps1 -Part D -Tag v8` → `Success` + `Verified SHA256: Maps/SkillRegression/All-Units.w3x`

### 14.2 本批新增文件（全部新增，未改引擎行为）

| 文件 | 说明 |
|---|---|
| `abilities/skills/neutral/alchemist/CAbilityAcidBomb.java` | 单位目标；Area 命中所有合法敌人，主目标取 DataD、其余取 DataE，DataC 减甲（`NonStackingStatBuff` DEF） |
| `abilities/skills/neutral/alchemist/CBuffAcidBomb.java` | `CBuffSpellSlow` 子类；按 tick 积分 `dps * elapsed`，伤害类型 `CAttackType.SPELLS` + `CDamageType.ACID`；`replace()` 重施刷新不叠乘 |
| `abilities/skills/neutral/alchemist/CAbilityHealingSpray.java` | 点目标；首波立即治疗，其余挂 `CBuffHealingSpray`；DataA 每波、DataB 间隔、DataC 单位数、DataD 每波总量上限、DataF 波数 |
| `abilities/skills/neutral/alchemist/CBuffHealingSpray.java` | 按 `nextWaveTick` 逐波治疗，取最近单位，按实际回复量扣减每波 cap |
| `abilities/skills/neutral/pitlord/CAbilityHowlOfTerror.java` | 无目标；Area 内非友军加 debuff；`replace()` 保证只有一个实例 |
| `abilities/skills/neutral/pitlord/CBuffHowlOfTerror.java` | `CBuffTimed` 子类；`onBuffAdd` 注册 `CUnitAttackPreDamageListenerPriority.STACKING`，`addDamageMultiplier(1 - DataA)` |
| `abilities/skills/nightelf/warden/CAbilityFanOfKnives.java` | 无目标；按距离排序后逐个 `damage()`，受 DataB 总量与 DataC 目标数上限约束 |
| `abilities/batches/Batch1B.java` | 注册 ANab / ANhs / ANht / AEfk 四条 |
| `tests/Batch1BTest.java` + `tests/run-batch1b.ps1` | 192 断言，含真实 MPQ 数据校验 |
| `tests/scenarios/allunits-batch1b.json` | 61 个动作的桌面/真机场景 |
| `diagnostics/gen-batch1b-scenario.py` | 生成上面场景的脚本，注释里写着每条编排约束的来历 |

### 14.3 探针（ScenarioProbe）新增能力

本批为了让“真实引擎可观测”而扩了探针，均为向后兼容的增量：

| 能力 | 用法 | 为什么需要 |
|---|---|---|
| `order` 动作的 `noTarget: true` | `{"type":"order","order":"howlofterror","noTarget":true}` | 无目标技能此前被强制塞 `AbilityPointTarget`，`CUnit.order` 必然拒绝；现在走 `target == null` 分支 → `COrderNoTarget` |
| `unit` 动作的 `since` + `delta` | `{"type":"unit","since":"前一个动作id","delta":{"life":{"lt":-40}}}` | 地图对放置单位持续掉/回血、且有自动攻击，绝对值断言不可用；`delta` 与前置快照作差 |
| 快照 `buffCount` | `delta:{"buffCount":{"gt":0}}` | 目标身上有一个反复出现的 `BEah` buff，`buffs eq []` 既不可靠也不精确 |
| 快照 `mana` / `maxMana` | `delta:{"mana":{"lt":-1}}` | 判断施法是否真的走到结算（扣蓝发生在 `doEffect` 之前的同一分支） |
| 快照 `abilities`（alias/level/disabled） | 直接读结果 jsonl | 放置英雄的技能等级不等于 1（Nalc 的 ANhs 是 3 级、Ewar 的 AEfk 是 3 级），调试数据字段必须知道等级 |

### 14.4 验证矩阵（真实结果）

| 项目 | 结果 | 证据目录 |
|---|---|---|
| `Batch1BTest` | PASS 192 checks | `diagnostics/skills-continuation-20261204/after1b2/batch1b.log` |
| headless 全套 12 项 | 全部 exit=0 | `.../after1b2/`（hero 100、advanced 87、batch1a 143、batch1b 192、portable-random 411004、api-audit 49631 等） |
| 技能审计 | `missingCodeCount=130`（1B 前 134，正好减 4，无新增） | `.../after1b2/audit/evidence/summary.json` |
| 桌面真实引擎 | PASS 61 / FAIL 0 | `diagnostics/desktop-batch1b-13/` |
| 真机 All-Units（v8） | roots 34/0、frost-nova 12/0、tranquility 11/0、point-skills 18/0、batch1a 23/0、**batch1b 61/0** | `diagnostics/skills-continuation-20261204/v8-*` |

### 14.5 真实引擎语义（与 headless 的差别）

- **技能等级不是 1**：All-Units 地图给放置英雄的技能是满级/高级（`pitlord ANht = 3`、`warden AEfk = 3`、`alchemist ANhs = 3`）。所以 1 级数据（DataD=5/s）在真实引擎里表现为更高数值，headless 的精确数值校验仍按 1 级做。
- **Edem 不吃刀阵旋风**：同一发刀阵对 `Ekee` 造成约 157 点、对 `Edem` 造成 0 点；`Edem` 是恶魔猎手（`AEmb/AEim/AEev/AEme`），本图数据让它对 `SPELLS + MAGIC` 免疫，而酸性炸弹用 `SPELLS + ACID` 仍能正常跳伤。这不是实现 bug，场景因此改用 `Ekee` 作刀阵靶子。
- **视野会影响 AoE 目标**：`CUnit.canBeTargetedBy` 的三参重载按 `targeted = true` 走，包含 `isVisible()` 检查。把单位传送到未探索区域会让嚎叫/刀阵静默打空。桌面场景因此复用 `(-4736,-5632)/(-4436,-5632)` 这块已验证可见的空地。
- **`holdposition` 不等于不还手**：`CBehaviorHoldPosition.update` 会调 `autoAcquireTargets(game, true)`，警戒范围内照样起手。真正能切断战斗的是把双方玩家设为 `bj_ALLIANCE_ALLIED = 2`（它会设置 `ALLIANCE_PASSIVE`），但**必须等技能结算之后**再切，否则 `enemy` 目标校验失败、debuff 不落地。
- **地图会给放置单位残留移动指令**：`Nalc` 每帧都在往东走（约 45 u/s），所以医疗气雾必须先把施法者传送到喷射点再施法。

### 14.6 下一步

1. `run-device-suite.ps1 -Part B -Tag v8` 跑三张原版地图回归（WormWar / BlizzardTD / WarChasers），本轮未做。
2. 补 1A 的真实引擎覆盖：Nfir（ANso 灵魂燃烧）、Naga（ANfl 叉状闪电）各一个 `allunits-*` 场景。
3. ~~批次 1C~~ **已完成**，见第 15 节。
4. 第 2 批（ANtm 点金术 / ANcr 化学风暴 / AOfs 透视 …）按第 11 节顺序。

## 15. 2026-12-05 批次 1C 交付（本节接续 14.6 的第 3 步）

### 15.1 构建

- 桌面 jar：`core/build/libs/core-1.0.jar`（`ANDROID_HOME=/c/Users/Administrator/AppData/Local/Android/Sdk ./gradlew :core:jar`）
- 本批**未升 versionCode、未打 APK、未上真机**（1C 桌面真实引擎已全绿，真机验证留给下一步）

### 15.2 本批新增文件

| 文件 | 说明 |
|---|---|
| `abilities/skills/util/CAbilityArrowBase.java` | 灼热之箭 / 黑暗之箭共享基类；预伤害监听器加 `bonusDamage`、后置监听器扣蓝并回调 `onArrowHit` |
| `abilities/skills/nightelf/priestess/CAbilitySearingArrows.java` | 只提供三个订单常量 |
| `abilities/skills/neutral/darkranger/CAbilityBlackArrow.java` | `BuffID` 是 `BNba,BNdm` 逗号对，用 `getFieldAsList(...).size() > 1` 取第二项；`HeroDur=0` 回退到 `Dur` |
| `abilities/skills/neutral/darkranger/CBuffBlackArrow.java` | `onDeath` 先自移除，再对非英雄目标 `game.createUnit(minionType, ...)` 并挂 `CBuffTimedLife` |
| `abilities/skills/neutral/pitlord/CAbilityCleavingAttack.java` | 近战溅射被动；前置监听器记录武器类型，后置监听器按**实际结算伤害**分摊 |
| `abilities/skills/undead/lich/CAbilityFrostArmor.java` | `DataA`=护甲持续、`DataB`=护甲加成、`Dur`=减速持续；`replace()` 重施刷新不叠加 |
| `abilities/skills/undead/lich/CBuffFrostArmor.java` | 受击方监听器：`isAttack && !isRanged` 时给攻击者挂 `CBuffSpellSlow`（-50% 移速 / -25% 攻速） |
| `abilities/batches/Batch1C.java` | 注册 AUfu / **AUfa** / AHfa / ANba / ANca |
| `tests/Batch1CTest.java` + `tests/run-batch1c.ps1` | 182 断言（合成 163 + 真实 MPQ 数据） |
| `tests/scenarios/allunits-batch1c.json` | 93 个动作的桌面/真机场景 |
| `diagnostics/gen-batch1c-scenario.py` | 场景生成脚本，注释里写着每条编排约束的来历 |

### 15.3 引擎修复（本批发现并修掉，共三处）

1. **`CBehaviorMove.update` 碰撞矩形空指针**（会崩掉整个游戏）
   `CWorldCollision.removeUnit` 结尾必定 `unit.setCollisionRectangle(null)`，而 `CBehaviorMove.update` 的
   `tempRect.set(this.unit.getCollisionRectangle())` 没有空判断。任何在移动途中被移出碰撞世界的单位
   （被缠绕根须、被击杀后脚本复活）都会 NPE。现在矩形为 null 时本 tick 不移动。
2. **`CUnit.setLife` 脚本复活不完整**
   脚本把死单位的生命抬回 0 以上（`SetUnitLife` / `SetUnitLifeBJ`）应当复活单位。原实现只重置 corpse 标志，
   单位仍带着 null 碰撞矩形（见上条）。新增 `reviveAfterScriptedLifeChange` 重新注册碰撞。
3. **能力在脚本复活后丢失监听器**（本批最隐蔽的一个）
   `CUnit.kill` 会倒序遍历 abilities 调 `onDeath`，而 `CAbilityCleavingAttack` / `CAbilityArrowBase`
   在 `onDeath` 里调 `onRemove` 摘掉伤害监听器。脚本复活后能力仍在单位上，监听器却再也不会挂回去，
   于是**复活后的深渊领主完全不打分裂**。
   修法：`CAbility` 接口新增 `default void onRevive(CSimulation, CUnit)`，`reviveAfterScriptedLifeChange`
   倒序遍历 abilities 调用；箭矢基类与分裂攻击实现 `onRevive → onAdd`。
   `CAbilityPermanentImmolation` 早就在 `onTick` 里自愈，是这个问题的既有先例。

### 15.4 探针（ScenarioProbe）新增能力

| 能力 | 用法 | 为什么需要 |
|---|---|---|
| 数组断言 `contains` | `{"buffs": {"contains": {"alias": "BNba"}}}` | 放置英雄带反复出现的 `BEah` buff，`buffCount` 差值不可靠；`contains` 表示"至少一个元素匹配" |

### 15.5 验证矩阵（真实结果）

| 项目 | 结果 | 证据目录 |
|---|---|---|
| `Batch1CTest` | PASS 182 checks（合成 163 + 真实 MPQ） | `diagnostics/skills-continuation-20261204/` |
| headless 全套 13 项 | 全部 exit=0 | `.../skills-continuation-20261204/`（tag `v11`） |
| 技能审计 | `missingCodeCount=126`（1C 前 130，正好减 4，无新增） | `.../audit/evidence/summary.json` |
| 桌面真实引擎 | **PASS 93 / FAIL 0** | `diagnostics/desktop-batch1c-15/` |

headless 全套明细：`hero=0 advanced=0 related=0 dark=0 channel=0 shared=0 worm=0 api-audit=0 portable-random=0 audit=0 batch1a=0 batch1b=0 batch1c=0`

### 15.6 真实引擎语义（与 headless 的差别）

- **`ACsa` / `ACfa` 的真实归属**：`ACsa` 的 code 是 `AHfa`（解析为 `CAbilitySearingArrows`）；
  WarChasers 的 `ACfa` 继承的是 **`AUfa`**（无自动施放的霜冻护甲变体），不是 `AUfu`。
  两者数据完全一致，所以 `Batch1C` 同时注册了 `AUfa`。`ThreeScenarioAbilityTest` 里原先
  "必须为 null" 的守卫断言已改为断言真实类。
- **`AUfa` 与 `AUfu` 数据一致**，只是没有自动施放订单。
- **`GameObject.getField(field, index)` 的 index 是逗号列表索引**，且 `HashedGameObject.getField`
  索引越界时返回最后一项 —— 单值 `BuffID` 读 index 1 会拿回 index 0。判断"有没有第二项"必须用
  `getFieldAsList(field).size() > 1`。
- **`CWeaponType.isRanged()` 不可用**：构造函数从未给 `ranged` 字段赋值，`setRanged`/`isRanged` 全仓无调用者。
  判定近战必须直接比较枚举（`NORMAL` / `INSTANT` 为近战）。
- **后置伤害监听器拿不到武器类型**（签名只有 `attacker/target/damage`），所以分裂攻击必须用
  前置监听器先把 `weaponType` 记下来。
- **`CUnit.damage` 的 `isRanged` 由攻击类硬编码**：`CUnitAttackNormal` → false，
  `CUnitAttackInstant`/`Missile`/`MissileSplash` → true。霜冻护甲的近战判定因此可靠。
- **受伤监听器挂在受击方**，是"被近战打中"的唯一可靠信号。
- **恶魔猎手 `Edem` 带 `AEev` 闪避**：主攻击被闪避后 `runPostDamageListeners` 不触发，
  所以分裂溅射也不落地（溅射本身走 `isAttack=false`，不吃闪避）。场景里让深渊领主打巫妖、
  溅射落在恶魔猎手身上，绕开这个组合。
- **地图给单位残留移动指令**：传送只改坐标、不取消已有订单，深渊领主会被拉回早前的停放点。
  每次传送后必须补一条 `holdposition`；它转身很慢，还要补 `SetUnitFacing` 指向受害者。
- **单位被传送进被阻挡的格子会被引擎推开 64 单位**，可能导致超出 200 的分裂半径；用已验证的空地坐标。

### 15.7 下一步

1. 1C 真机验证：升 `versionCode`（当前 22 / `0.5.6-skills-dev`）、`assembleDebug`、部署、
   `run-device-suite.ps1 -Part A` 加 `batch1c` 场景。
2. 补 1A 真实引擎覆盖：Nfir（ANso 灵魂燃烧）、Naga（ANfl 叉状闪电）各一个 `allunits-*` 场景。
3. `run-device-suite.ps1 -Part B` 跑三张原版地图回归（WormWar / BlizzardTD / WarChasers）。
4. 第 2 批（AOfs 透视 / ANst 踏尘 / ANtm 点金术 / ANcr 化学风暴 …）按第 11 节顺序。
