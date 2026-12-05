# 自定义游戏显示修复 0.5.2

日期：2026-12-04（Asia/Shanghai）。版本：0.5.2-visuals-dev，versionCode 18。

## 修复内容

- 高级选项“总是可见”现在作用于迷雾、黑幕、单位可见性和小地图。地图脚本即使调用 FogEnable/FogMaskEnable，也不能覆盖这一房间设置。“已探索”只关闭黑幕，仍保留视野外迷雾；“默认”和“隐藏地形”保留地图脚本的控制。
- 单位上方的生命/魔法条放在界面根节点前部绘制，保证后创建和复用的血条都在顶部菜单、资源栏、对话框下方。
- 地图预览先检查专用封面，再尝试地形小地图。缺失、读取失败或无法解码的封面不再被透明占位图误判为成功；都不可用时显示问号图标。原地图明确隐藏预览时仍显示问号。

修改的是共用引擎逻辑。原地图文件未改写，回归前后 SHA-256 相同。

## 验证范围

| 地图 | 类型 | 可见度 | 结果 |
| --- | --- | --- | --- |
| FrozenThrone/Scenario/(12)WormWar.w3x | 贪吃虫 | 总是可见 | 通过；专用封面正常 |
| FrozenThrone/Scenario/(6)BlizzardTD.w3x | 塔防 | 总是可见 | 通过；无专用封面时显示地形预览 |
| Scenario/(4)WarChasers.w3m | 英雄闯关 | 总是可见 | 通过；原图隐藏预览，显示问号 |
| Scenario/(4)WarChasers.w3m | 对照 | 默认 | 通过 |
| Scenario/(4)WarChasers.w3m | 对照 | 已探索 | 通过 |

桌面测试从单人→自定义游戏回调进入，切换四项可见度、来回切换高级/地图信息面板后启动。加载后等待至少 10 个渲染帧和 60 个模拟 tick，检查真实 CSimulation、远端迷雾格和血条层级；截图已人工查看。5 个运行场景通过。另有 15 项封面回退检查通过，覆盖缺失、损坏、优先级和流关闭。

最终证据：diagnostics/custom-game-visuals-20261204/final/results.json；各地图目录内有 map-preview.png、advanced-options.png、game-visible.png 和 checks.txt。早期目录中的调试失败不属于最终验收结果。

双端编译、58 组着色器编译链接、APK v2 签名检查通过。安装包：dist/war3-native-0.5.2-visuals-dev.apk。

## 手机复核

已覆盖安装到已连接的 22127RK46C，包名 com.war3.mobile；安装后确认 versionCode=18 / versionName=0.5.2-visuals-dev。

实际触控验证：

- 单人→自定义游戏；Worm War 专用封面可见。
- 切换 Ice Crown，缺少专用封面时显示彩色地形预览，再切回 Worm War，封面随地图刷新。
- 高级选项选择“总是可见”，从开始游戏进入 Worm War。
- 运行超过 3000 个渲染帧 / 1159 tick；日志约 60 FPS。顶部菜单可点击打开，血条位于菜单下方。
- 从结束游戏→退出任务返回单人菜单。测试结束后手机留在单人菜单。

手机截图与日志：diagnostics/custom-game-visuals-20261204/phone/。

本轮针对可见度、血条层级、封面显示及开局运行，没有声称三图完整通关或所有自定义地图完全兼容。

## 重跑

先运行 :desktop:classes :desktop:exportRuntimeClasspath；再执行 tests/run-custom-game-presentation.ps1。脚本输出到新证据目录，读取现有游戏数据，不修改地图档案。
