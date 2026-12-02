# 安卓原生版 操控系统 V5 · 定稿方案与交接文档

> **本文档取代** `WAR3_ANDROID_NATIVE_PLAN.md` / `_V4.md` 中的「操控」章节。
> 悬浮球 / 抽屉 / 布局编辑器的 **UI 设计全部保留**；**操控内核整体替换为 Winlator 的输入控件方案**。
>
> 参考实现：`https://github.com/hostei33/winlator-cn`（分支 `main`）
> 关键源文件（已核对）：
> - `app/src/main/java/com/winlator/inputcontrols/ControlElement.java`
> - `app/src/main/java/com/winlator/inputcontrols/ControlsProfile.java`
> - `app/src/main/java/com/winlator/widget/TouchpadView.java` + `TouchpadViewV1.java`
> - `app/src/main/assets/inputcontrols/profiles/controls-1.icp` ← **内置 RTS 方案原文**

---

## 0. 交接速览（先读这一节）

| 项目 | 状态 |
|---|---|
| 工程路径 | `E:/deepseek-harness/WAR3/warsmash`（Gradle 多模块：`core` / `android` / `mobile-core` / `desktop`） |
| 构建 | `:android:assembleDebug` **通过** |
| 真机 | K60 Pro，设备号 `2d77a485`，已装可跑，地图 `Maps/EchoIsles.w3x` 正常渲染，FPS 61 |
| 悬浮层 | 已挂载成功：`ATTACH profile=RTS 滑屏标准 [RTS_PAN_DIRECT] buttons=9 show=true autoHide=false` |
| **当前问题** | **操控方式不符合需求**：现在是"拖屏=平移镜头、点按=左右键"。用户要求换成 Winlator 那套（相对光标 + 屏幕按键）。 |
| **下一步第一个动作** | 新建 `Binding.java` + `ControlElement.java`，把 `ControlButton` 模型替换掉；再改 `TouchInputRouter` 为 Winlator 手势状态机。 |
| 引擎侧必改点 | `MeleeUI.java` 第 **1845 / 1847** 行，`Gdx.input.getX()` 必须改为可被虚拟光标覆盖（见 §6） |

---

## 1. 本次决策：保留 UI，替换操控内核

### 1.1 保留（不动或只加页签）
- `FloatingHubView` 悬浮球：右侧停靠、拖拽、3 秒贴边半隐藏
- `HubDrawerPanel` 功能抽屉：插件式页签
- `LayoutEditorView` 拖拽布局编辑器
- `ControlProfileStore` 持久化（路径 `files/control_profiles/`）
- `AndroidLauncher.dispatchTouchEvent` 接入方式

### 1.2 替换（重写）
- `TouchInputRouter`：从"手势→动作"改为"**Winlator 手势状态机 → 引擎事件**"
- `ControlButton`：从"单键 + actionType"改为"**ControlElement + Binding[]**"
- `ControlMode`：三种模式改为 Winlator 的输入面组合

### 1.3 根因说明（为什么原来的不对）
原方案把所有操作压成两种手势：拖=镜头、点=点击。这丢掉了 Winlator 方案的两个核心：
1. **相对光标（TouchpadView）**：手指在任意位置拖动 = 移动鼠标指针，指针位置与手指位置解耦。这是手机玩 PC 游戏的基础手感。
2. **按键即键位（ControlElement）**：屏幕按键直接绑定 `KEY_UP` / `MOUSE_RIGHT_BUTTON` 这类原始信号，由游戏自己解释，而不是在安卓层拼"业务动作"。

Winlator 自带的 `RTS` 预设（`controls-1.icp`）就是给魔兽争霸这类游戏用的，它的做法是：
- 轻点触控板 = 鼠标左键
- 屏幕上的方向键按钮 = `KEY_UP/DOWN/LEFT/RIGHT`（WC3 原生支持方向键移动镜头）
- 屏幕右键按钮 = `MOUSE_RIGHT_BUTTON`
- `Ctrl / Shift / Alt / Tab / Esc / 空格 / 回车` 各一个按钮
- 一个 **0~9 力度盘（RANGE_BUTTON）** 用来点编队
- 双指拖动 = 按住左键框选

**本方案直接照搬这个结构**，只调整坐标以避开 WC3 的底部命令栏。

---

## 2. Winlator 方案逆向结论（源码事实，不是推测）

### 2.1 两套并存的输入面

```
┌──────────────────────────────────────────────┐
│ InputControlsView   (按键层, 透明覆盖)        │  ← ControlElement 们
│   ├ BUTTON / D_PAD / RANGE_BUTTON / STICK     │
│   └ TRACKPAD / TAP_TRACKPAD (局部触控板)      │
├──────────────────────────────────────────────┤
│ TouchpadView        (全屏触控板)              │  ← 相对光标 + 手势
│   单指拖=移动指针 / 点=左键 / 长按=右键        │
│   双指=滚动 或 拖选 / 三指四指=回调            │
└──────────────────────────────────────────────┘
```

事件顺序：**先按键层命中 → 未命中的交给触控板**。多指时按键层按 `pointerId` 独立消费，不干扰触控板。

### 2.2 TouchpadView V1 手势真值表（常量已从源码核实）

```java
MAX_TAP_TRAVEL_DISTANCE = 10;      // 位移 <10px 才算点按
MAX_TAP_MILLISECONDS = 200;        // 按下 <200ms 才算点按
MAX_LONG_PRESS_MILLISECONDS = 250; // >250ms 且未移动 = 长按
CURSOR_ACCELERATION = 1.5f;
CURSOR_ACCELERATION_THRESHOLD = 6; // 单帧位移 >6px 时 ×1.5
MAX_TWO_FINGERS_SCROLL_DISTANCE = 350; // 两指间距 <350 视为滚动，≥350 视为拖选
MAX_SCROLL_ACCUM = 100;            // 累计 100px 触发一次滚轮
MOVE_TO_CLICK_DELAY_MS = 30;
MAX_FINGERS = 4;                   // fingers[pointerId]，null=未按下
```

| 手势 | 判定条件 | 动作 |
|---|---|---|
| 单指拖动 | MOVE 事件 | `dx = (x-lastX)*sens`；`|dx|>6 → ×1.5`；`injectPointerMoveDelta(dx,dy)` |
| 单指轻点 | <200ms 且位移<10 | 左键 press→release（延时 30ms） |
| 单指长按 | >250ms 且位移<10 | 右键 press→release |
| 双指轻点 | 两指均 tap | 右键单击 |
| 双指滚动 | 间距<350 | 累计中点 Y 位移，±100 触发一次滚轮上/下 |
| 双指拖选 | 间距≥350 且非 tap 且左键未按 | 按下左键并跟随拖动（框选） |
| 双指捏合 | `pinchZoomEnabled` | 缩放 + 平移锚点，抬手保持 |
| 三指轻点 | 全部 tap | 回调（我们绑 Esc） |
| 四指轻点 | 全部 tap | 回调（我们绑"打开抽屉"） |

指针按下/释放用 `fingerPointerButtonLeft/Right` 记录"是哪个手指按的"，避免多指并发误释放。

### 2.3 ControlElement 模型

8 种 `Type`（本项目实现前 6 种）：
`BUTTON` / `D_PAD` / `RANGE_BUTTON` / `STICK` / `TRACKPAD` / `TAP_TRACKPAD`（`MIDI_KEY`、`RADIAL_MENU` 不移植）

关键字段：
```java
Type type; Shape shape;          // CIRCLE / RECT / ROUND_RECT / SQUARE
Binding[] bindings;              // 方向语义：0=上 1=右 2=下 3=左
float scale, opacity;
short x, y;  float percentX, percentY;   // 像素 + 归一化百分比（序列化存百分比）
String text;  byte iconId;  String customIconData;
MouseBtn mouseBtn;               // NONE / MOUSE_LEFT_BUTTON / MOUSE_RIGHT_BUTTON / MOUSE_MIDDLE_BUTTON
boolean toggleSwitch;            // 开关式（按一下锁住）
short deadZone;                  // STICK 0.15 / D_PAD 0.3
Range range;                     // FROM_A_TO_Z / FROM_0_TO_9 / FROM_F1_TO_F12 / FROM_NP0_TO_NP9
```

`D_PAD` / `STICK` 默认绑定：`[0]=KEY_W [1]=KEY_D [2]=KEY_S [3]=KEY_A`
`TRACKPAD` 默认绑定：`[0]=MOUSE_MOVE_UP [1]=MOUSE_MOVE_RIGHT [2]=MOUSE_MOVE_DOWN [3]=MOUSE_MOVE_LEFT`

### 2.4 内置 RTS 方案原文（`controls-1.icp`，节选全部 16 个元素）

```json
{"id":1,"name":"RTS","cursorSpeed":1,"elements":[
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_DEL"],"x":0.127,"y":0.356,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_DOWN"],"x":0.127,"y":0.756,"iconId":5},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_RIGHT"],"x":0.127,"y":0.622,"iconId":4},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_LEFT"],"x":0.069,"y":0.622,"iconId":2},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_UP"],"x":0.127,"y":0.489,"iconId":3},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_ESC"],"x":0.069,"y":0.356,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["MOUSE_RIGHT_BUTTON"],"x":0.872,"y":0.756,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_TAB"],"x":0.069,"y":0.489,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_SHIFT_L"],"x":0.069,"y":0.756,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_CTRL_L"],"x":0.069,"y":0.889,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_ALT_L"],"x":0.127,"y":0.889,"iconId":0},
 {"type":"RANGE_BUTTON","shape":"CIRCLE","range":"FROM_0_TO_9","x":0.157,"y":0.089,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_SPACE"],"x":0.872,"y":0.889,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_BKSP"],"x":0.931,"y":0.756,"iconId":0},
 {"type":"BUTTON","shape":"SQUARE","bindings":["KEY_ENTER"],"x":0.931,"y":0.889,"iconId":0},
 {"type":"RANGE_BUTTON","shape":"CIRCLE","range":"FROM_0_TO_9","x":0.843,"y":0.089,"iconId":0}
]}
```
> 注意：`y` 以**顶部为 0**（`KEY_UP` 在 0.489、`KEY_DOWN` 在 0.756，UP 在上）。所有坐标是元素**中心点**的归一化值。这套坐标是给全屏 PC 游戏的，WC3 底部有命令栏，需按 §7 调整。

### 2.5 与当前实现的差异

| 维度 | 当前（V4，已实现） | 目标（V5，Winlator） |
|---|---|---|
| 拖屏 | 直接平移镜头 | 移动**鼠标指针**（相对） |
| 镜头移动 | 拖屏 | 方向键按钮 / D_PAD（WC3 原生支持） |
| 左键 | 依赖"左/右键切换键"状态 | **轻点即左键**，无状态 |
| 右键 | 切换后单击 | 长按 / 双指点 / 专用右键钮（可锁定） |
| 框选 | 专用"框选键" + 拖动 | **双指张开拖动**（无需按键） |
| 按键模型 | actionType 枚举（KEY/A/B 语义） | **Binding[] 原始键码**，游戏自己解释 |
| 编队 | 6 个独立按钮 | 1 个 **0~9 力度盘** |
| 方案文件 | 自定义 JSON | **兼容 `.icp`**（可直接导入 Winlator 方案） |
| 指针可见性 | 无（点哪打哪） | 需要绘制虚拟指针（引擎已有 `SmashCursorFrame`） |

---

## 3. 新架构

### 3.1 分层

```
AndroidLauncher.dispatchTouchEvent
  └─ ControlOverlayManager          总控：生命周期 / 可见性 / 屏幕尺寸 / 引擎桥
       ├─ FloatingHubView           悬浮球（保留）
       ├─ HubDrawerPanel            抽屉（保留，加"操控/方案/手势"页签）
       ├─ LayoutEditorView          布局编辑器（保留，改数据模型）
       ├─ InputControlsView         按键层（重写：渲染 + 命中 + 分发）
       │    └─ List<ControlElement>
       └─ TouchpadView              触控板（重写：Winlator 手势状态机）
            └─ VirtualMouse         注入器（唯一接触 Gdx InputProcessor 的地方）
```

### 3.2 事件优先级（从高到低）
1. `LayoutEditorView`（编辑模式，拦截全部，暂停单人）
2. `HubDrawerPanel`（展开时拦截面板区域，点外部收起）
3. `FloatingHubView`
4. `InputControlsView` 的按键元素（命中则按 `pointerId` 独占消费）
5. `TouchpadView`（未命中的触控 → 光标/手势）

### 3.3 类清单

| 文件 | 动作 | 说明 |
|---|---|---|
| `controls/ControlOverlayManager.java` | 改造 | 挂载两个新视图；暴露 `getOverlayWidth/Height`、`getProfile()` |
| `controls/FloatingHubView.java` | 保留 | 不动 |
| `controls/HubDrawerPanel.java` | 改造 | 页签：操控 / 方案 / 手势 / 工具 |
| `controls/LayoutEditorView.java` | 改造 | 元素增删拖拽、类型切换、Binding 绑定弹窗、RANGE 选择 |
| `controls/ControlProfileStore.java` | 改造 | schema v2 + `.icp` 导入导出 + 预设重建 |
| `controls/ControlProfile.java` | 改造 | 顶层字段改为 `cursorSpeed / touchpad / elements[]` |
| `controls/Binding.java` | **新增** | 枚举 + `toGdxKey()` 映射表 + `isMouse()` / `isKey()` |
| `controls/ControlElement.java` | **新增** | 替代 `ControlButton`；绘制、命中、序列化 |
| `controls/InputControlsView.java` | **新增** | 按键层宿主 |
| `controls/TouchpadView.java` | **新增** | 手势状态机（V1 语义） |
| `controls/VirtualMouse.java` | **新增** | 引擎注入：`moveDelta/click/press/release/keyDown/keyUp/wheel` |
| `controls/ControlButton.java` | **删除** | 被 `ControlElement` 取代 |
| `controls/TouchInputRouter.java` | **删除/拆分** | 注入部分迁到 `VirtualMouse`，手势部分迁到 `TouchpadView` |
| `core/.../util/VirtualPointer.java` | **新增** | 静态虚拟光标坐标覆盖（见 §6） |
| `core/.../ui/MeleeUI.java` | **改 2 行** | 1845/1847 行改为读 `VirtualPointer` |

---

## 4. 数据模型 V2（`.icp` 兼容超集）

### 4.1 顶层结构

```json
{
  "schemaVersion": 2,
  "id": "builtin_rts",
  "name": "RTS 标准（Winlator）",
  "builtin": true,
  "cursorSpeed": 1.0,

  "touchpad": {
    "mode": "RELATIVE",
    "tapLeftClick": true,
    "longPressRightClick": true,
    "twoFingerRightClick": true,
    "twoFingerDragSelect": true,
    "twoFingerScrollToZoom": true,
    "threeFingerTap": "KEY_ESC",
    "fourFingerTap": "OPEN_HUB",
    "pinchZoom": false,
    "maxTapMs": 200,
    "maxTapTravelDp": 10,
    "longPressMs": 250,
    "acceleration": 1.5,
    "accelerationThresholdDp": 6,
    "moveCursorToTouchpoint": false
  },

  "ui": {
    "globalOpacity": 0.85,
    "showVirtualButtons": true,
    "showVirtualCursor": true
  },

  "elements": [ ... ]
}
```

`mode` 三选一：
- `"RELATIVE"` —— Winlator 标准（默认）：拖动移光标，镜头靠方向键/边缘
- `"DIRECT"` —— 直触：点哪打哪，拖动平移镜头（即 V4 的行为，保留给不习惯的人）
- `"JOYSTICK"` —— 左下虚拟摇杆平移镜头，其余同 DIRECT

### 4.2 元素字段

```json
{
  "type": "BUTTON",
  "shape": "CIRCLE",
  "bindings": ["MOUSE_RIGHT_BUTTON", "NONE", "NONE", "NONE"],
  "x": 0.90, "y": 0.42,
  "scale": 1.1,
  "opacity": 0.85,
  "text": "右键",
  "toggleSwitch": true,
  "deadZone": 0.3,
  "mouseBtn": "MOUSE_RIGHT_BUTTON",
  "range": null,
  "iconId": 0
}
```
- `x/y`：**元素中心点**，相对安全区（扣掉状态栏/挖孔/手势区），顶部为 0，取值 0~1
- `bindings`：数组长度按类型定；`BUTTON` 只用 `[0]`（可多键同发，如 `["KEY_CTRL_L","KEY_1"]` 组合键）
- `toggleSwitch`：`true` 时按一下锁住（持续按住），再按一下释放
- `mouseBtn`：`MOUSE_LEFT_BUTTON / MOUSE_RIGHT_BUTTON / MOUSE_MIDDLE_BUTTON`

### 4.3 Binding 枚举（移植范围）

```java
NONE,
KEY_A..KEY_Z, KEY_0..KEY_9, KEY_F1..KEY_F12,
KEY_UP, KEY_DOWN, KEY_LEFT, KEY_RIGHT,
KEY_ESC, KEY_TAB, KEY_SPACE, KEY_ENTER, KEY_BKSP, KEY_DEL,
KEY_CTRL_L, KEY_SHIFT_L, KEY_ALT_L,
KEY_NUMPAD_0..KEY_NUMPAD_9,
NUMPAD_DIVIDE, NUMPAD_MULTIPLY, NUMPAD_SUBTRACT, NUMPAD_ADD,
MOUSE_LEFT_BUTTON, MOUSE_RIGHT_BUTTON, MOUSE_MIDDLE_BUTTON,
MOUSE_SCROLL_UP, MOUSE_SCROLL_DOWN,
MOUSE_MOVE_UP, MOUSE_MOVE_RIGHT, MOUSE_MOVE_DOWN, MOUSE_MOVE_LEFT   // 仅 D_PAD/STICK 用
```
`Binding.toGdxKey()` 映射到 `com.badlogic.gdx.Input.Keys.*`；`KEY_*` 命名与 Winlator 完全一致，**保证 `.icp` 可直接导入**。

### 4.4 兼容转换（`.icp` → v2）

```java
static ControlProfile fromWinlator(String json) {
    // 1. 读 id/name/cursorSpeed/elements
    // 2. elements[].x/y 原样（都是中心点归一化，顶部为 0）
    // 3. bindings 按 Binding.valueOf 还原；未知名字 → NONE 并记日志
    // 4. 缺失 touchpad 段 → 套默认 RELATIVE 设置
    // 5. name 重名 → 追加 " (导入)" / " (导入 2)"
}
```
导出时反向：只写 `id/name/cursorSpeed/elements`，**去掉本项目扩展字段**，保证能被 Winlator 读回（可选开关）。

---

## 5. 手势 → 引擎事件映射（RELATIVE 模式）

| 手势 | 触发条件 | 注入到引擎 |
|---|---|---|
| 单指拖动 | 任意 MOVE | `mouseMoved(vx+dx, vy+dy)`，`dx = (x-lastX)*cursorSpeed`，`|dx|>thr → ×1.5` |
| 单指轻点 | <200ms，<10dp | `touchDown/mouseMoved/touchUp(LEFT)` at (vx,vy)（若右键已锁定则 RIGHT） |
| 单指长按 | >250ms，<10dp | RIGHT 单击 |
| 双指轻点 | 两指 tap | RIGHT 单击 |
| 双指上下滑 | 间距<350，累计>±100 | 滚轮 → `GameCameraManager.queueZoom(±1)` |
| 双指张开拖动 | 间距≥350 | `touchDown(LEFT)` → `touchDragged` → `touchUp(LEFT)`（框选） |
| 三指轻点 | 全 tap | `keyTap(Keys.ESCAPE)` |
| 四指轻点 | 全 tap | 打开抽屉 |
| 按键元素按下 | 命中 | `keyDown` / `touchDown`（mouseBtn） |
| 按键元素抬起 | — | `keyUp` / `touchUp` |

**所有注入必须 `Gdx.app.postRunnable` 到 GL 线程**（现有 `TouchInputRouter.post()` 已这么做，`VirtualMouse` 沿用）。

DIRECT 模式差异：
- 单指轻点 → 在**触点位置**点击（不移动光标）
- 单指拖动 → `GameCameraManager.queueScreenPan(dx, dy)`（现有 `pan()` 逻辑）
- 双指拖动 → 框选（不再需要"框选键"）

---

## 6. 引擎侧改造（很小，但必须做）

### 6.1 问题
`MeleeUI.update()` 每帧用 `Gdx.input.getX()/getY()` 定位光标帧：

```java
// MeleeUI.java:1845
final int baseMouseX = Gdx.input.getX();
int mouseX = baseMouseX;
final int baseMouseY = Gdx.input.getY();
int mouseY = baseMouseY;
```

安卓上 `Gdx.input.getX()` 返回**最后一次真实触摸**的坐标。相对光标模式下，光标位置是我们自己算的，两者会打架：
- 光标帧画在手指位置，不是虚拟指针位置
- 边缘滚屏（`applyVelocity`）判断也用这个值
- 悬停/高亮/命令目标预览都跟着错

`touchDown(screenX, screenY, ...)` 用的是**传入坐标**（已核实 MeleeUI:4325），所以点击本身没问题，**只有渲染与悬停这一处要改**。

### 6.2 新增 `core/.../util/VirtualPointer.java`

```java
package com.etheller.warsmash.util;

import com.badlogic.gdx.Gdx;

/** Lets a platform overlay own the logical mouse position (e.g. a touchpad cursor). */
public final class VirtualPointer {
    private static boolean active;
    private static int x, y;

    private VirtualPointer() {}

    public static void set(final int x, final int y) { VirtualPointer.x = x; VirtualPointer.y = y; active = true; }
    public static void clear() { active = false; }
    public static boolean isActive() { return active; }

    public static int getX() { return active ? x : Gdx.input.getX(); }
    public static int getY() { return active ? y : Gdx.input.getY(); }
}
```

### 6.3 改 `MeleeUI` 两行

```java
- final int baseMouseX = Gdx.input.getX();
+ final int baseMouseX = VirtualPointer.getX();
  int mouseX = baseMouseX;
- final int baseMouseY = Gdx.input.getY();
+ final int baseMouseY = VirtualPointer.getY();
```
`MenuUI.java:2116`、`TestUI.java:163` 同理（菜单阶段如果也要虚拟光标就一起改，否则可不动）。

### 6.4 相机接口（**已完成，不要重做**）
`GameCameraManager` 已有：
```java
public static void queueScreenPan(float dx, float dy);  // GL 线程排队，帧内应用
public static void queueZoom(int steps);
```
方向键路径也已通（`GameCameraManager:364~406` 处理 `Keys.UP/DOWN/LEFT/RIGHT`），**所以 D_PAD/方向键按钮不需要任何引擎改动**。

---

## 7. 内置方案 4 套（坐标已按 WC3 HUD 调整）

WC3 安全区：顶部资源栏 0~0.07，底部命令栏 0.72~1.0，左右各留 0.02。
可用区 `y ∈ [0.08, 0.70]`。

### 7.1 `RTS 标准（Winlator）` — 默认
触摸板 `RELATIVE`。9 个元素：

| 元素 | type | 绑定 | x | y | 说明 |
|---|---|---|---|---|---|
| 转向盘 | `D_PAD` | UP/RIGHT/DOWN/LEFT | 0.11 | 0.52 | 镜头平移（替代拖屏） |
| 编队盘 | `RANGE_BUTTON` | `FROM_0_TO_9` | 0.06 | 0.24 | 点选/拖动选 0~9 |
| 右键钮 | `BUTTON` | `MOUSE_RIGHT_BUTTON` | 0.90 | 0.40 | `toggleSwitch:true`，锁定右键 |
| 攻击 | `BUTTON` | `KEY_A` | 0.84 | 0.55 | |
| 停止 | `BUTTON` | `KEY_S` | 0.92 | 0.55 | |
| 英雄 | `BUTTON` | `KEY_F1` | 0.84 | 0.66 | |
| 取消 | `BUTTON` | `KEY_ESC` | 0.92 | 0.66 | |
| 编队加点 | `BUTTON` | `KEY_SHIFT_L` | 0.955 | 0.24 | 按住 Shift 加编队 |
| 子组 | `BUTTON` | `KEY_TAB` | 0.955 | 0.33 | 切子群 |

技能键 `Q/W/E/R` 与 `F9/F10`、`Space` 放抽屉的"扩展栏"里按需拖出（避免遮挡命令栏）。

### 7.2 `战役精简`
`RELATIVE` + 仅 5 个：转向盘、右键钮、`KEY_A`、`KEY_F1`、`KEY_ESC`。其余全走抽屉。

### 7.3 `触控直选`
`DIRECT` + 右键钮 + `KEY_A` + `KEY_ESC`。给"点哪打哪"习惯的人。

### 7.4 `摇杆辅助`
`JOYSTICK` + 左下摇杆 + 右键钮 + `KEY_A`。

---

## 8. 实施阶段

| 阶段 | 内容 | 验收 |
|---|---|---|
| **P1 数据模型** | `Binding` / `ControlElement` / `ControlProfile` v2 / `ControlProfileStore` v2 + `.icp` 导入 | 导入 Winlator `controls-1.icp` 能生成可渲染方案；导出再导入 100% 还原 |
| **P2 按键层** | `InputControlsView` 渲染 6 种类型（含 D_PAD 摇杆视觉、RANGE 弧形） | 按下有高亮；D_PAD 支持斜向（UP+RIGHT 同发）；RANGE 拖动选值 |
| **P3 触控板** | `TouchpadView` 手势状态机 + `VirtualMouse` + `VirtualPointer` | 拖指移光标、轻点左键、长按右键、双指拖选、双指滚轮缩放 |
| **P4 编辑器** | `LayoutEditorView` 适配元素模型；类型/Binding/Range 选择器 | 能改类型、改绑定、拖动保存，重启后保留 |
| **P5 打磨** | 挖孔/手势区避让、与 F9/F10 对话框共存、外接键鼠、性能 | 真机 30 分钟连续操作 0 崩溃、0 误触 |

**建议先做 P1+P3**：这两步就能验证"手感对不对"，再补 P2 的视觉细节。

---

## 9. 当前进度（截至 2026-12-02 04:18）

### 9.1 已完成并验证
- ✅ 删除旧顶栏 `RtsControls.java`（已删），`AndroidLauncher` 改为挂载 `ControlOverlayManager`
- ✅ `ControlOverlayManager`：生命周期、`dispatchTouchEvent` 接入、`GameSettings` 监听、可见性刷新
- ✅ `FloatingHubView`：右侧默认、拖拽、贴边半隐藏（截图可见右侧中部半隐藏胶囊）
- ✅ `HubDrawerPanel`：注册式页签（操控/工具）
- ✅ `LayoutEditorView`：拖拽 + 网格吸附 + 属性条 + 保存
- ✅ `ControlProfileStore`：3 套预设 + `files/control_profiles/` 原子写入 + JSON 导入导出
- ✅ `MapPicker` 改为 public，接入抽屉
- ✅ 引擎：`GameCameraManager.queueScreenPan/queueZoom`（静态、线程安全、帧内应用）
- ✅ 构建链：`:android:assembleDebug` 通过；APK 安装成功；游戏启动正常，FPS 61
- ✅ 运行日志：`ATTACH profile=RTS 滑屏标准 [RTS_PAN_DIRECT] buttons=9 show=true idx=true autoHide=false`
- ✅ 截图确认：左侧 `1 2 3`、右侧 `Esc / S / 左键 / 框选 / A / F1` 全部渲染，悬浮球贴边

### 9.2 未完成（本次新方案要做的）
- ❌ `Binding` / `ControlElement` 模型（当前还是 `ControlButton` + `actionType`）
- ❌ `TouchpadView` 相对光标 + Winlator 手势（当前是"拖=平移镜头"）
- ❌ `VirtualPointer` + `MeleeUI` 两行改动（相对光标的前置条件）
- ❌ `D_PAD` / `RANGE_BUTTON` / `STICK` 三种元素类型
- ❌ `.icp` 导入/导出
- ❌ 抽屉里的"方案管理"完整 UI（新建/另存/重命名/复制/删除）
- ❌ 虚拟指针绘制（引擎 `SmashCursorFrame` 已存在，改坐标源即可）
- ❌ 挖孔屏/手势返回区精确避让（当前用固定比例）

### 9.3 已知坑（接手请注意）
1. **`Gdx.input.getX()` 陷阱**：不改 `MeleeUI:1845/1847`，相对光标模式下光标帧会画在手指上。这是 P3 的硬前置。
2. **`autoHideForPeripherals` 曾经误判**：ADB 调试会被识别成"有硬件键盘"，导致按键全隐藏。已改为遍历 `InputDevice` 且跳过 `isVirtual()`，默认值改为 `false`。别改回去。
3. **坐标是中心点、顶部为 0**。`y=0.9` 在底部，不是顶部。写预设时容易搞反。
4. **注入必须在 GL 线程**：`Gdx.app.postRunnable`。直接在 UI 线程调 `InputProcessor` 会崩。
5. **多指不要互相打断**：按键层按 `pointerId` 独占；一旦某指命中按键，该指后续 MOVE/UP 都归按键，不能再进触控板（否则"按住右键拖地图"会变成移光标）。
6. **`ControlOverlayView` 现有 650 行手势代码建议整体弃用**，不要在它上面打补丁——它的 `MODE_PAN/BOX/JOYSTICK` 模型和目标模型冲突。
7. **logcat 中文乱码**是 PowerShell 控制台编码问题，不是 bug。

---

## 10. 环境与命令

```powershell
# 构建
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
cd E:\deepseek-harness\WAR3\warsmash
.\gradlew.bat :android:assembleDebug --console=plain

# 安装 + 启动（指定地图）
$adb="$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb -s 2d77a485 install -r android\build\outputs\apk\debug\android-debug.apk
& $adb -s 2d77a485 logcat -c
& $adb -s 2d77a485 shell am force-stop com.war3.mobile
& $adb -s 2d77a485 shell am start -W -n com.war3.mobile/.AndroidLauncher --es map "Maps/EchoIsles.w3x"

# 截图 / 日志
& $adb -s 2d77a485 shell screencap -p /sdcard/s.png
& $adb -s 2d77a485 pull /sdcard/s.png E:\deepseek-harness\WAR3\shots_desktop\s.png
& $adb -s 2d77a485 logcat -d | Select-String "War3Controls|FATAL"

# 方案文件位置（应用私有目录）
& $adb -s 2d77a485 shell "run-as com.war3.mobile ls files/control_profiles"
& $adb -s 2d77a485 shell "run-as com.war3.mobile cat files/control_profiles/index.json"
```

素材要求：MPQ 需部署到应用私有目录 `files/War3`（`run-as com.war3.mobile ls files/War3/Maps` 可验证）。

---

## 11. 风险清单

| 风险 | 影响 | 对策 |
|---|---|---|
| 相对光标 + 手机上跨屏慢 | 手感差 | `cursorSpeed` 默认 1.0~1.3；提供 `moveCursorToTouchpoint`（短拖动把指针拉到触点）作为开关 |
| 双指滚动 → 缩放与"双指拖选"冲突 | 误框选 | 用间距阈值 350 区分（Winlator 原逻辑），并在设置里可关 |
| WC3 命令栏被按键遮挡 | 点不到技能 | 安全区限制 `y ≤ 0.70`；默认方案不放底部 |
| 方向键平移速度由游戏决定 | 可能偏慢 | `applyVelocity` 已有 `cameraScrollSpeed` 设置项，暴露到抽屉 |
| `.icp` 里有我们不支持的 Binding | 导入报错 | `valueOf` 包 try/catch → `NONE` + 日志，不整单失败 |
| 编辑模式下误触游戏 | 单人被打断 | 进入编辑器即 `simulation.setPaused`，退出恢复 |

---

## 12. 接手 Checklist

1. 读 §2.2 / §2.3，把 Winlator 的手势表和元素模型记牢（这是全部设计依据）
2. 先做 `Binding.java`（枚举 + `toGdxKey()`），编译过
3. 再做 `ControlElement.java`（字段照 §4.2，`toJSON/fromJSON` 用 gson）
4. 改 `ControlProfile` 为 v2 结构，`ControlProfileStore` 加 `fromWinlator()`
5. 用 `controls-1.icp` 内容做单元自测：导入 → 序列化 → 对比字段
6. 新增 `VirtualPointer`，改 `MeleeUI` 两行，跑一次桌面版确认没回归
7. 写 `TouchpadView`（照 §2.2 状态机），先只支持单指拖动 + 轻点 + 长按
8. 写 `VirtualMouse`，把注入集中到这里
9. `InputControlsView` 先只支持 `BUTTON`，跑通"方向键移镜头"
10. 再补 `D_PAD` / `RANGE_BUTTON`，最后 `STICK` / `TRACKPAD`
11. 真机验证顺序：移光标 → 左键选中 → 右键移动 → 方向键移镜头 → 编队盘 → 双指框选
12. 全部通过后再动 `LayoutEditorView`

---

*文档生成时间：2026-12-02 04:20 · 基于 commit 工作区当前状态（无 git 提交，全为工作区改动）*
