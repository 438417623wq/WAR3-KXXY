# 操控手感调节 V7 · 三个滑块的落地记录

> 目标：把「滑屏速度」「框选长按时长」「视野缩放」做成抽屉里可拖的滑块，拖动即时生效、退出保留、随方案走。
> 范围：`android` 模块控件层 + `core` 相机一处轻量扩展（连续缩放）。
> 状态：已构建、已装 K60 Pro（1080×2400，横屏 2400×1080）实测通过。

---

## 一、最终形态

抽屉 →「操控」页 → 第三块 **手感调节 · 拖动即时生效**：

| 滑块 | 范围 | 步长 | 默认 | 显示 | 作用点 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 滑屏速度 | 0.40× ~ 2.00× | 0.05 | 1.00× | `1.75×` | `profile.pan.sensitivity`，`TouchInputRouter.pan()` 每次读 |
| 框选长按 | 120 ~ 800 ms | 10 ms | 260 ms | `610 ms` | `profile.gestures.boxHoldMs`，`scheduleBoxPress()` 每次读 |
| 视野缩放 | 0.60× ~ 1.80× | 0.02 | 1.00× | `1.66×` | `profile.camera.zoom` → `GameCameraManager.zoomScale` |

底部一行「默认：1.00× / 260 ms / 1.00×」+「恢复默认」按钮，一键回到三组默认值。
滑块条头部加粗显示实时数值，下面一行小字说明这个参数到底影响什么。

**为什么不是普通 SeekBar 直接绑字段**：拖动过程中若走 `saveProfileNow()/refreshProfile()`，会触发 `drawer.rebuild()`，SeekBar 被销毁重建 → 手指还在屏上，滑块已经回弹。所以拆成两段：

- `onProgressChanged(fromUser)` → 只写内存字段 + 更新标题文字 +（缩放）推给相机，**不落盘、不重建**；
- `onStopTrackingTouch` → 调 `manager.saveProfileQuiet()` 落盘，**仍不重建**。

---

## 二、改动清单（文件级）

### 1. `core/.../camera/GameCameraManager.java`（新增连续缩放）

原先只有 `scrolled(int)` 走预设档位（离散 3~4 档），做不出滑块。新增一个"距离倍率"：

```java
private float zoomScale = 1f;          // 1 = 预设原始距离
private float queuedZoomScale = -1f;   // <0 表示没有排队

public static void queueZoomScale(float scale)   // 0.35 ~ 3.0，任意线程安全
public static float getZoomScale()
```

`applyQueuedCameraInput()` 每帧取一次排队值写入 `zoomScale`；
`updateCamera()` 把目标距离改成：

```java
this.distance = applyAtRate(this.distance,
        cameraPreset.getDistance() / Math.max(0.2f, this.zoomScale), cameraRate.distance);
```

因为仍走 `applyAtRate`，拖动滑块是**平滑推拉**（约 0.3 秒到位），不是硬跳。
`restoreSnapshot()` 里把 `zoomScale` 复位为 1，避免读档时被二次缩放。

与捏合缩放的关系：捏合仍改预设档位（`scrolled`），滑块是乘在预设距离上的倍率 → **两者可叠加**，互不打架。

### 2. `ControlProfile.java`（数据模型，向后兼容）

```java
public Camera camera = new Camera();
public static final class Camera { public float zoom = 1f; }

// Gestures 里新增
public long boxHoldMs = 260;
```

`sanitize()`：`zoom` 夹到 0.5~2.0，`boxHoldMs` 夹到 90~900；
`copy()` 同步复制新字段。
`SCHEMA_VERSION` 保持 1 —— Gson 对 JSON 中缺失的字段不动，老方案文件可直接读，字段落到默认值。

### 3. `ControlOverlayView.java`

```java
final long hold = (this.profile == null) ? BOX_LONG_PRESS_MS : this.profile.gestures.boxHoldMs;
postDelayed(this.boxLongPress, Math.max(60L, hold));
```

常量退化为兜底值。长按期间手指一动就 `cancelBoxPress()`，所以**调长只推迟框选，不影响拖屏**。

### 4. `TouchInputRouter.java`

新增 `applyZoom(float)`，直通 `GameCameraManager.queueZoomScale`。平移侧无需改：`pan()` 本来每次从 profile 读 `sensitivity`，改完立刻生效。

### 5. `ControlOverlayManager.java`

- `applyCameraZoom()`：进场/切方案时把 `profile.camera.zoom` 推给相机。放在 `refreshVisibility()` 的 `!wasInGame` 分支里，因为切图示时排队的那次调用可能早于相机创建，必须补一次。
- `applyZoomLive(float)`：拖动时实时推，不落盘。
- `saveProfileQuiet()`：落盘但**不** `rebuild()`；内置预设被改动时照旧 fork 成 `xxx 自定义`。
- 顺手修了一个遮挡问题：抽屉展开时把悬浮球 `GONE`，收起/离场时恢复。之前球浮在面板最右缘，正好压住「恢复默认」按钮和滑块轨道右端。

### 6. `HubDrawerPanel.java`

- 新增 `buildFeelSection(profile)`：三个 `sliderRow(...)` + 重置行。
- `sliderRow()`：标题与数值同行加粗、SeekBar、下方 10sp 灰色说明；值按 `step` 量化，显示用 `ValueFormat` 回调，避免出现 1.7499999。
- 所有回调内部一律 `manager.getProfile()` 现取，不捕获外层 `profile` —— 因为第一次提交可能已 fork 出新对象，捕获旧引用会把后续拖动写进一个已经不存的方案。

---

## 三、真机验证记录（K60 Pro，EchoIsles）

| 项目 | 操作 | 结果 |
| :--- | :--- | :--- |
| 面板 | 点悬浮球 | 抽屉展开，三个滑块齐全，标题与说明换行正常 |
| 滑屏速度 | 拖到右端 | 标题实时变 `1.75×`，无回弹、无重建闪烁 |
| 框选长按 | 拖到 610 ms | 标题实时变 `610 ms` |
| 视野缩放 | 拖到 1.66× | 画面即时推近，FPS 122 |
| 长按阈值生效 | 610 ms 设置下，按住 ~400 ms 拖动 | 镜头平移，命令栏无选中 → 未误触发框选 |
| 长按阈值生效 | 同一设置下，按住 ~800 ms 拖动 | 城镇大厅被框中，命令栏出现头像与护甲 → 框选正常 |
| 恢复默认 | 点按钮 | 三项回到 1.00× / 260 ms / 1.00×，画面退回默认视野 |
| 持久化 | 强杀重启进图 | 缩放 1.66× 仍生效，`index.json` / `<id>.json` 中 `zoom=1.66`、`sensitivity=1.75`、`boxHoldMs=260` 均正确 |
| 稳定性 | 全程 | 无 FATAL，进程存活，logcat 无异常 |

字段落盘片段：

```json
"camera": { "zoom": 1.0 },
"sensitivity": 1.0,
"boxHoldMs": 260,
```

---

## 四、调参建议（给玩家的一句话版）

- **滑屏速度**：默认 1.00× 是"手指划过一屏 ≈ 镜头走一屏"。觉得拖不动就往右（1.3~1.6 常见），觉得一晃就飞过头就往左（0.8~0.9）。
- **框选长按**：默认 260 ms 适合先框选后微操；如果你经常"想拖屏结果选中了"，调到 400~600；如果你习惯快速框兵，调到 150~200。
- **视野缩放**：1.00× 是地图原视角。打团想看清站位用 1.3~1.6；想一眼看全分矿与主基地用 0.8~0.9。**它是方案的属性**，切换方案会一起切；捏合缩放仍可临时叠加。

---

## 五、已知边界

1. 缩放是"以镜头目标点为轴的推拉"，不是自由视角；推太近（>1.8×）时相机高度不变，贴地表单位可能被地形边缘裁切，默认上限就压在 1.8×。
2. 滑块只在「操控」页；切到「工具」页再回来会重建 UI，值从 profile 重新读，不会丢。
3. 老方案 JSON 没有 `camera` / `boxHoldMs` 字段也能导入，读入即默认值；只有拖动滑块或保存方案后才会把新字段写回文件。
