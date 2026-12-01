# V4 未完成项清单（机器可读速查）

生成：2026-12-01 16:50。详细说明见 `../WAR3_ANDROID_NATIVE_HANDOVER.md`。
本文件只列**未完成**项与验收状态，便于接手方逐条勾销。

状态取值：DONE=已实测有证据 / PARTIAL=部分达成 / TODO=未做 / BLOCKED=需先决策

## A. 发布基线
- [ ] TODO versionCode 2 + versionName 0.2.0-dev（当前 1 / 0.1.0-native）
- [ ] TODO README_ANDROID.md、ANDROID_NATIVE_DELIVERY.md 更新到 v0.2
- [ ] TODO 统一构建重编译（含 ParseUtils / AudioCache / MobileAudio；GameStorage 未接线）

## B. 707 图运行矩阵
- [ ] PARTIAL 元数据：674/707 完成，33 停 UNITS
- [ ] TODO 桌面 133 张（128 冲突 + 5 待测）全新目录重跑
- [ ] TODO 安卓 537 张剩余图用同一 APK 重跑（旧批次 314 条为 ADB 失联工具错误）
- [ ] TODO 统一版本 170 张标准图复测并计算 ≥95%
- [ ] TODO 失败按致命栈分类归档（工具已就绪）

## C. 兼容性决策
- [ ] BLOCKED 玩家槽上限：16 → 24 或越界返回 null（需先取原版语义证据）
- [ ] TODO 空句柄 native 语义（GetItemX/Y 等）实证后再改
- [ ] TODO 单位“配置为空美术”与物品对齐（`createNoArt` 目前仅物品）
- [ ] TODO simulation 空 group/player/trigger 的正当处理（禁止全局跳过）

## D. 内存与稳定性
- [ ] PARTIAL 安卓 10 轮 Echo Isles：10/10、单 PID、+269,072 B
- [ ] TODO 精确 Java 堆峰值（非轮询采样）< 400 MiB
- [ ] TODO 4v4 满编 10 轮进退图
- [ ] TODO 原生/GPU 内存保留验证

## E. 画面 / GPU
- [ ] TODO RenderDoc 实际抓帧（工具已下载，未抓）
- [ ] TODO 桌面↔手机同机位截图对比（工具 compare_screenshots.py 已有）
- [ ] TODO 菜单 + Echo Isles 渲染一致性验收

## F. 音频
- [ ] TODO 真实可听输出验证（当前 audio 为播放桩）
- [ ] TODO 空间音频/音量/音高
- [ ] TODO AudioCache 内容哈希版本上机（跨地图不串音）

## G. 存储与部署
- [ ] TODO GameStorage 接线：启动 + MapPicker + deploy 统一外部存储
- [ ] TODO 真机验证 app UID 可读外部目录（历史坑：shell 建目录不可读）
- [ ] TODO 保留私有目录回退，不删除用户旧数据

## H. 工具健壮性
- [ ] TODO android runner：logcat FATAL 即时判崩溃（当前会记成 TIMEOUT）
- [ ] TODO android runner：ADB 失联时停整批，不逐图写失败
- [ ] TODO android runner 接入 output_lock
- [ ] TODO 旧残留 runner 进程的清场流程固化

## I. 已知真实缺陷（有日志）
- [ ] 24 人地图 config 越界：`ArrayIndexOutOfBoundsException: length=16; index=27`
- [ ] WormWar：越过 typed-null 后仍在 renderPeer 为空处失败
- [ ] Monolith：物品枚举外调用 `GetEnumItem()`，空物品取坐标
- [ ] FunnyBunny：player 为 null；WarChasers：group 为 null
- [ ] patch MPQ 索引：482/483 列名无法解析（仅 408 资源可交叉解析）
