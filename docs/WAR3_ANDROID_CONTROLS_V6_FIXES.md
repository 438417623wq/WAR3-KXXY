# 安卓原生版 操控系统 V6 · 问题修复与定稿

> 承接 `WAR3_ANDROID_CONTROLS_V5_HANDOVER.md`。
> V5 是"要不要换成 Winlator 方案"的设计稿；V6 是**真机实测后按实际故障修正**的版本。
> 结论：**保留直触式 RTS 操控（点哪打哪 + 拖屏移镜头），把三个硬伤修掉**。Winlator 的相对光标模式降级为可选，不再是默认。

---

## 一、你反馈的三个问题，根因已定位

### 问题 1：鼠标光标钉在左上角

**现象**：手指按在哪里，魔兽自带的指针都不动，一直在左上角。

**根因**（已用代码与日志确认）：
- 悬浮层 `ControlOverlayView.onTouchEvent` 对**每一个** `MotionEvent` 都 `return true`，事件不会传到底下的 `gameView`；
- libGDX 的 `AndroidInput` 因此**从未收到过任何触摸**，`Gdx.input.getX()/getY()` 恒为 `0,0`；
- 而 `MeleeUI.java:1845` 每帧正是用 `Gdx.input.getX()` 来摆放光标帧 `SmashCursorFrame`：

```java
final int baseMouseX = Gdx.input.getX();   // ← 永远是 0
int mouseX = baseMouseX;
final int baseMouseY = Gdx.input.getY();   // ← 永远是 0
```

所以光标被画在 (0,0)。**同一个 bug 还连带影响了**：单位悬停高亮、鼠标拾取位置、边缘滚屏判定、技能目标预览——它们全都在按 (0,0) 计算。

**修复**：新增 `core/.../util/VirtualPointer.java`，让覆盖层接管"逻辑鼠标位置"。`MeleeUI` 那两行改为读它：

```java
final int baseMouseX = VirtualPointer.getX();
final int baseMouseY = VirtualPointer.getY();
```

覆盖层在每次 DOWN / MOVE / UP 时把触点换算成引擎坐标写进去，进入对局时先置为屏幕中央，离开对局时 `clear()` 交还真实指针。

---

### 问题 2：短按框选不生效

**根因**：预设里「框选」键的触发方式写的是 `TRIGGER_HOLD`。

```java
// 按下
router.setBoxSelectHeld(true);
// 抬手（几十毫秒后）
router.setBoxSelectHeld(false);
```

短按 = 按下立刻抬手 → 框选状态瞬间失效 → 你还没开始拖，框选就已经关掉了。**这个键在 HOLD 模式下永远不可能被"短按"触发**，属于设计错误。

**修复**（两条路都给你）：
1. 「框选」键改为 `TRIGGER_TOGGLE`：点一下进入框选，画完一个框**自动退出**（一次性），不会污染后续点击；
2. **新增：在地图上长按 260ms 不动，直接进入框选**，松开前拖动即可拉框。不需要按任何键，这是主用路径。
   - 长按触发时有震动反馈；
   - 手指一旦移动超过阈值就取消长按，走拖动移镜头，两者不打架；
   - 第二根手指落下时取消长按，避免和双指缩放冲突。

框选本身没有重写，直接复用游戏原生的左键拖选：`touchDown(LEFT)` → `touchDragged` → `touchUp(LEFT)`。引擎里 `MeleeUI.touchDragged` 对 `Buttons.LEFT` 就是走 `dragSelectPreviewUnits` 那条原生框选逻辑，坐标用的是传入值，不受上面那个光标 bug 影响。

---

### 问题 3：拖动拉视野手感很怪

三个叠加因素：

| 因素 | 说明 |
|---|---|
| **光标 bug 连带** | 悬停/拾取/边缘判定全在 (0,0)，画面反馈和手指完全脱节，观感就是"乱飘" |
| **6dp 死区偏大** | 手指要移动约 16px 才开始动，起步有"粘住"感 |
| **无惯性、无手感参数** | 纯 1:1，快滑之后戛然而止；`pan.invertAxis` 字段存在但代码里根本没读 |

**修复**：
- 死区 `6dp → 4dp`，起步更跟手；
- `pan.invertAxis` 真正生效（方向上不习惯可以反转）；
- `pan.sensitivity` 生效（0.3 ~ 2.5，默认 1.0）；
- 新增 `pan.inertia`（滑行惯性），**默认关闭**——RTS 要的是可预测的 1:1，滑过头反而更难对准。想要"地图 App 那种甩动"可以在方案里打开。
- 位移换算核对过：`getWorldUnitsPerPixel()` 与 `camera.perspective()` 用的是同一套半 FOV，**满屏拖动 = 恰好移动一屏世界距离**，是准确的 1:1，不需要改。

---

## 二、V6 操控模型（最终定稿）

### 2.1 五种手势

| 手势 | 判定 | 行为 |
|---|---|---|
| **轻点** | <420ms 且位移 <4dp | 在触点处点击（左键；右键锁定时为右键） |
| **拖动** | 位移 ≥4dp | 平移镜头，1:1 跟手 |
| **长按不动** | 260ms 且位移 <4dp | 进入框选；继续拖动即拉框，抬手完成 |
| **双指** | 两根手指 | 捏合缩放镜头 |
| **三指轻点** | 三指均为 tap | `Esc` |

### 2.2 屏幕按键

| 按键 | 作用 | 触发 |
|---|---|---|
| 左键 / 右键 | 切换点击属性（胶囊，显示当前状态） | 开关式 |
| 框选 | 下一次拖动变成框选 | 开关式，一次性 |
| A / S | 攻击 / 停止 | 点按 |
| F1 | 英雄 | 点按 |
| Esc | 取消 | 点按 |
| 1 / 2 / 3 | 编队 | 点按 |

### 2.3 光标

游戏自带指针**始终跟随手指**（或跟随虚拟光标位置）。这是 V6 的硬性要求：RTS 里指针形状（普通/攻击/拾取/不可达）本身就是信息，不能藏。

---

## 三、本次改动的文件

| 文件 | 改动 |
|---|---|
| `core/src/com/etheller/warsmash/util/VirtualPointer.java` | **新增**。逻辑光标的静态覆盖点，UI 线程写、GL 线程读，字段 volatile |
| `core/src/.../ui/MeleeUI.java` | 加 import；1845/1847 两行改读 `VirtualPointer` |
| `android/.../controls/ControlOverlayView.java` | 每次触摸同步虚拟光标；长按框选（含震动、二指取消）；4dp 死区；可选惯性滑行；框选结束后清按钮锁存 |
| `android/.../controls/TouchInputRouter.java` | `endBoxSelect` 里一次性解除框选锁存；`pan()` 支持 `invertAxis` |
| `android/.../controls/ControlProfile.java` | `Pan` 新增 `inertia` 字段并纳入 `copy()` |
| `android/.../controls/ControlProfileStore.java` | 3 套预设的「框选」键 `TRIGGER_HOLD → TRIGGER_TOGGLE` |
| `android/.../controls/ControlOverlayManager.java` | 进入对局把光标置中；离开对局/卸载时 `VirtualPointer.clear()` |

---

## 四、真机验证结果（K60 Pro，`Maps/EchoIsles.w3x`）

| 项 | 结果 |
|---|---|
| 启动 | 正常进入地图，`ATTACH ... buttons=9`，FPS 48→118 |
| 光标初始位置 | **画面中央**（修复前是左上角） |
| 点按跟随 | 点 (30%, 19%) 后光标出现在该点附近（指针热点有小偏移，正常） |
| 拖动移镜头 | 向左滑 240px，镜头左移、画面连续、无跳变、无崩溃 |
| 长按框选 | 长按 450ms 后拖动，**命令栏出现单位头像与技能格**，框选成功 |
| 崩溃 | 无 FATAL |

> ⚠️ **构建坑（务必记住）**：中途出现过一次 `NoClassDefFoundError: com.etheller.warsmash.units.DataTable`，但类明明在 dex 里。原因是**增量打包产物损坏**（并发跑过两个 gradle 任务）。解决办法：`./gradlew --stop` → 删除 `android/build` 与 `mobile-core/build` → 重新 `assembleDebug`。**不要**去改代码找原因。

---

## 五、遗留与下一步

### 5.1 待你确认的手感项
1. **拖动方向**：目前是"手指左滑 → 镜头向左"（符合你最初的需求）。如果你更习惯"抓住地图拖"（手指左滑 → 地图左移 → 镜头向右），把方案里的 `pan.invertAxis` 打开即可。
2. **拖动速度**：默认 1.0（1:1）。觉得太快调到 0.7~0.8，太慢调到 1.2。
3. **长按 260ms** 是否偏短/偏长，可调 `BOX_LONG_PRESS_MS`。
4. **是否要惯性**：`pan.inertia` 默认关。

### 5.2 还没做的
- Winlator 式**相对光标模式**（拖指移指针、方向键移镜头）——V5 设计仍在，作为可选模式实现，不占默认。
- 方案管理 UI 的完整增删改（存储层已具备）。
- 挖孔屏/手势返回区的精确避让（现在是固定比例）。
- 按键视觉（现在是最简圆环 + 文字）。

### 5.3 建议顺序
1. 先按 §5.1 把手感三参数定下来（改默认值即可，不用动结构）；
2. 再补右键锁定的视觉反馈（现在只有文字"左键/右键"）；
3. 最后才是 Winlator 相对光标模式与 `.icp` 导入。

---

## 六、给接手 AI 的两句话

> 1. 任何"光标/悬停/拾取位置不对"的问题，先看 `VirtualPointer` 有没有被正确 `set`——这是安卓覆盖层吞事件后的唯一坐标来源。
> 2. 框选走的是游戏原生左键拖选，别再自己画框发给引擎；只要保证 `touchDown/touchDragged/touchUp(LEFT)` 的坐标是引擎像素坐标即可。

---

*2026-12-02 04:55 · 全部改动均在 `android/` 与 `core/` 工作区，未提交 git*
