package com.war3.mobile.controls;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Full-screen drag-and-drop layout editor with snap-to-grid and a key library. */
public final class LayoutEditorView extends View {
	public interface Listener {
		void onSave(ControlProfile profile);

		void onCancel();
	}

	private static final class KeyDef {
		final String label;
		final String actionType;
		final int keyCode;
		final String trigger;
		final String shape;

		KeyDef(final String label, final String actionType, final int keyCode, final String trigger,
				final String shape) {
			this.label = label;
			this.actionType = actionType;
			this.keyCode = keyCode;
			this.trigger = trigger;
			this.shape = shape;
		}
	}

	private final ControlOverlayManager manager;
	private final Listener listener;
	private final float density;
	private final float scaledDensity;
	private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint grid = new Paint();
	private final RectF rect = new RectF();
	private final List<KeyDef> library = new ArrayList<>();

	private ControlProfile working;
	private int selected = -1;
	private boolean snap = true;
	private boolean libraryOpen;
	private int dragPointer = -1;
	private float dragOffsetX;
	private float dragOffsetY;

	public LayoutEditorView(final Context context, final ControlOverlayManager manager, final Listener listener) {
		super(context);
		this.manager = manager;
		this.listener = listener;
		this.density = getResources().getDisplayMetrics().density;
		this.scaledDensity = getResources().getDisplayMetrics().scaledDensity;
		this.text.setTextAlign(Paint.Align.CENTER);
		this.text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
		this.grid.setColor(Color.argb(70, 120, 170, 220));
		this.grid.setStrokeWidth(Math.max(1f, this.density));
		buildLibrary();
	}

	public void open(final ControlProfile profile) {
		this.working = profile.deepCopy();
		this.working.id = profile.id;
		this.working.name = profile.name;
		this.working.builtin = profile.builtin;
		this.selected = -1;
		this.libraryOpen = false;
		setVisibility(VISIBLE);
		invalidate();
	}

	private void buildLibrary() {
		this.library.add(new KeyDef("左/右键", ControlButton.ACTION_MOUSE_TOGGLE, 0, ControlButton.TRIGGER_TOGGLE,
				ControlButton.SHAPE_CAPSULE));
		this.library.add(new KeyDef("单次右键", ControlButton.ACTION_MOUSE_RIGHT, 0, ControlButton.TRIGGER_TAP,
				ControlButton.SHAPE_CIRCLE));
		this.library.add(new KeyDef("框选", ControlButton.ACTION_BOX_SELECT, 0, ControlButton.TRIGGER_HOLD,
				ControlButton.SHAPE_CIRCLE));
		this.library.add(new KeyDef("摇杆", ControlButton.ACTION_JOYSTICK, 0, ControlButton.TRIGGER_HOLD,
				ControlButton.SHAPE_CIRCLE));
		addKey("A", com.badlogic.gdx.Input.Keys.A);
		addKey("S", com.badlogic.gdx.Input.Keys.S);
		addKey("H", com.badlogic.gdx.Input.Keys.H);
		addKey("M", com.badlogic.gdx.Input.Keys.M);
		addKey("P", com.badlogic.gdx.Input.Keys.P);
		addKey("Q", com.badlogic.gdx.Input.Keys.Q);
		addKey("W", com.badlogic.gdx.Input.Keys.W);
		addKey("E", com.badlogic.gdx.Input.Keys.E);
		addKey("R", com.badlogic.gdx.Input.Keys.R);
		for (int i = 1; i <= 6; i++) {
			addKey(Integer.toString(i), com.badlogic.gdx.Input.Keys.NUM_0 + i);
		}
		addKey("F1", com.badlogic.gdx.Input.Keys.F1);
		addKey("F2", com.badlogic.gdx.Input.Keys.F2);
		addKey("F3", com.badlogic.gdx.Input.Keys.F3);
		addKey("Tab", com.badlogic.gdx.Input.Keys.TAB);
		addKey("Ctrl", com.badlogic.gdx.Input.Keys.CONTROL_LEFT);
		addKey("Shift", com.badlogic.gdx.Input.Keys.SHIFT_LEFT);
		addKey("Alt", com.badlogic.gdx.Input.Keys.ALT_LEFT);
		addKey("物1", com.badlogic.gdx.Input.Keys.NUMPAD_7);
		addKey("物2", com.badlogic.gdx.Input.Keys.NUMPAD_8);
		addKey("物3", com.badlogic.gdx.Input.Keys.NUMPAD_4);
		addKey("物4", com.badlogic.gdx.Input.Keys.NUMPAD_5);
		addKey("物5", com.badlogic.gdx.Input.Keys.NUMPAD_1);
		addKey("物6", com.badlogic.gdx.Input.Keys.NUMPAD_2);
		addKey("F9", com.badlogic.gdx.Input.Keys.F9);
		addKey("F10", com.badlogic.gdx.Input.Keys.F10);
		addKey("Esc", com.badlogic.gdx.Input.Keys.ESCAPE);
		addKey("空格", com.badlogic.gdx.Input.Keys.SPACE);
	}

	private void addKey(final String label, final int code) {
		this.library.add(new KeyDef(label, ControlButton.ACTION_KEY, code, ControlButton.TRIGGER_TAP,
				ControlButton.SHAPE_CIRCLE));
	}

	// ------------------------------------------------------------------
	// Touch
	// ------------------------------------------------------------------

	@Override
	public boolean onTouchEvent(final MotionEvent event) {
		if (this.working == null) {
			return false;
		}
		final float x = event.getX();
		final float y = event.getY();
		if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
			if (this.libraryOpen) {
				handleLibraryTap(x, y);
				return true;
			}
			final String topAction = hitTopBar(x, y);
			if (topAction != null) {
				handleTopAction(topAction);
				return true;
			}
			if ((this.selected >= 0) && (y > getHeight() - bottomBarHeight())) {
				handleBottomBar(x, y);
				return true;
			}
			final int hit = hitButton(x, y);
			if (hit >= 0) {
				this.selected = hit;
				this.dragPointer = event.getPointerId(0);
				final ControlButton button = this.working.buttons.get(hit);
				this.dragOffsetX = (button.xRatio * getWidth()) - x;
				this.dragOffsetY = (button.yRatio * getHeight()) - y;
				invalidate();
				return true;
			}
			this.selected = -1;
			invalidate();
			return true;
		}
		if (event.getActionMasked() == MotionEvent.ACTION_MOVE && (this.dragPointer >= 0) && (this.selected >= 0)) {
			final ControlButton button = this.working.buttons.get(this.selected);
			float cx = x + this.dragOffsetX;
			float cy = y + this.dragOffsetY;
			if (this.snap) {
				final float stepX = 40 * this.density;
				final float stepY = 40 * this.density;
				cx = Math.round(cx / stepX) * stepX;
				cy = Math.round(cy / stepY) * stepY;
			}
			button.xRatio = ControlButton.clamp(cx / Math.max(1, getWidth()), 0.02f, 0.98f);
			button.yRatio = ControlButton.clamp(cy / Math.max(1, getHeight()), 0.02f, 0.98f);
			invalidate();
			return true;
		}
		if ((event.getActionMasked() == MotionEvent.ACTION_UP)
				|| (event.getActionMasked() == MotionEvent.ACTION_CANCEL)) {
			this.dragPointer = -1;
			return true;
		}
		return super.onTouchEvent(event);
	}

	private void handleLibraryTap(final float x, final float y) {
		final int cols = 4;
		final float pad = 16 * this.density;
		final float rowHeight = 42 * this.density;
		final float panelTop = 90 * this.density;
		final float panelLeft = pad;
		final float panelWidth = getWidth() - (pad * 2);
		final float cellWidth = panelWidth / cols;
		if ((x < panelLeft) || (x > panelLeft + panelWidth) || (y < panelTop)) {
			this.libraryOpen = false;
			invalidate();
			return;
		}
		final int col = (int) ((x - panelLeft) / cellWidth);
		final int row = (int) ((y - panelTop) / rowHeight);
		final int index = (row * cols) + col;
		if ((index < 0) || (index >= this.library.size())) {
			return;
		}
		final KeyDef def = this.library.get(index);
		final ControlButton button = new ControlButton();
		button.label = def.label;
		button.actionType = def.actionType;
		button.triggerMode = def.trigger;
		button.shape = def.shape;
		button.keyCode = def.keyCode;
		button.id = "btn_" + def.actionType.toLowerCase(java.util.Locale.ROOT) + "_" + System.currentTimeMillis();
		button.xRatio = 0.5f + ((this.working.buttons.size() % 4) * 0.04f);
		button.yRatio = 0.5f + ((this.working.buttons.size() / 4) * 0.07f);
		button.scale = 1f;
		button.opacity = 0.9f;
		button.sanitize();
		this.working.buttons.add(button);
		this.selected = this.working.buttons.size() - 1;
		this.libraryOpen = false;
		invalidate();
	}

	private String hitTopBar(final float x, final float y) {
		if (y > topBarHeight()) {
			return null;
		}
		final String[] actions = { "add", "snap", "reset", "cancel", "save" };
		final float cell = getWidth() / (float) actions.length;
		final int index = Math.min(actions.length - 1, (int) (x / cell));
		return actions[index];
	}

	private void handleTopAction(final String action) {
		if ("add".equals(action)) {
			this.libraryOpen = true;
			invalidate();
		} else if ("snap".equals(action)) {
			this.snap = !this.snap;
			invalidate();
		} else if ("reset".equals(action)) {
			final ControlProfile defaults = this.manager.getStore().find(ControlProfileStore.ID_RTS);
			if (defaults != null) {
				this.working.buttons.clear();
				for (final ControlButton button : defaults.buttons) {
					this.working.buttons.add(button.copy());
				}
				this.selected = -1;
				invalidate();
			}
		} else if ("cancel".equals(action)) {
			setVisibility(GONE);
			this.listener.onCancel();
		} else if ("save".equals(action)) {
			this.working.sanitize();
			setVisibility(GONE);
			this.listener.onSave(this.working);
		}
	}

	private void handleBottomBar(final float x, final float y) {
		if (this.selected < 0 || this.selected >= this.working.buttons.size()) {
			return;
		}
		final ControlButton button = this.working.buttons.get(this.selected);
		final int slot = Math.min(7, (int) (x / (getWidth() / 8f)));
		switch (slot) {
		case 0:
			button.scale = ControlButton.clamp(button.scale - 0.1f, 0.6f, 1.6f);
			break;
		case 1:
			button.scale = ControlButton.clamp(button.scale + 0.1f, 0.6f, 1.6f);
			break;
		case 2:
			button.opacity = ControlButton.clamp(button.opacity - 0.1f, 0.2f, 1f);
			break;
		case 3:
			button.opacity = ControlButton.clamp(button.opacity + 0.1f, 0.2f, 1f);
			break;
		case 4:
			if (ControlButton.SHAPE_CIRCLE.equals(button.shape)) {
				button.shape = ControlButton.SHAPE_CAPSULE;
			} else if (ControlButton.SHAPE_CAPSULE.equals(button.shape)) {
				button.shape = ControlButton.SHAPE_ROUND_RECT;
			} else {
				button.shape = ControlButton.SHAPE_CIRCLE;
			}
			break;
		case 5:
			button.triggerMode = nextTrigger(button.triggerMode);
			break;
		case 6: {
			final ControlButton copy = button.copy();
			copy.id = button.id + "_copy";
			copy.xRatio = ControlButton.clamp(button.xRatio + 0.05f, 0.02f, 0.98f);
			copy.yRatio = ControlButton.clamp(button.yRatio + 0.05f, 0.02f, 0.98f);
			this.working.buttons.add(copy);
			this.selected = this.working.buttons.size() - 1;
			break;
		}
		case 7:
			this.working.buttons.remove(this.selected);
			this.selected = -1;
			break;
		default:
			break;
		}
		invalidate();
	}

	private static String nextTrigger(final String trigger) {
		if (ControlButton.TRIGGER_TAP.equals(trigger)) {
			return ControlButton.TRIGGER_HOLD;
		}
		if (ControlButton.TRIGGER_HOLD.equals(trigger)) {
			return ControlButton.TRIGGER_TOGGLE;
		}
		return ControlButton.TRIGGER_TAP;
	}

	private int hitButton(final float x, final float y) {
		for (int i = this.working.buttons.size() - 1; i >= 0; i--) {
			buttonRect(this.working.buttons.get(i), this.rect);
			this.rect.inset(-6 * this.density, -6 * this.density);
			if (this.rect.contains(x, y)) {
				return i;
			}
		}
		return -1;
	}

	private void buttonRect(final ControlButton button, final RectF out) {
		final float cx = button.xRatio * getWidth();
		final float cy = button.yRatio * getHeight();
		final float radius = 26 * this.density * button.scale;
		if (ControlButton.SHAPE_CAPSULE.equals(button.shape)) {
			out.set(cx - (radius * 1.45f), cy - (radius * 0.82f), cx + (radius * 1.45f), cy + (radius * 0.82f));
		} else if (ControlButton.SHAPE_ROUND_RECT.equals(button.shape)) {
			out.set(cx - (radius * 1.15f), cy - (radius * 0.9f), cx + (radius * 1.15f), cy + (radius * 0.9f));
		} else {
			out.set(cx - radius, cy - radius, cx + radius, cy + radius);
		}
	}

	private float topBarHeight() {
		return 52 * this.density;
	}

	private float bottomBarHeight() {
		return 54 * this.density;
	}

	// ------------------------------------------------------------------
	// Drawing
	// ------------------------------------------------------------------

	@Override
	protected void onDraw(final Canvas canvas) {
		super.onDraw(canvas);
		if (this.working == null) {
			return;
		}
		canvas.drawColor(Color.argb(120, 0, 0, 0));
		if (this.snap) {
			final float step = 40 * this.density;
			for (float gx = step; gx < getWidth(); gx += step) {
				canvas.drawLine(gx, topBarHeight(), gx, getHeight() - bottomBarHeight(), this.grid);
			}
			for (float gy = topBarHeight() + step; gy < getHeight() - bottomBarHeight(); gy += step) {
				canvas.drawLine(0, gy, getWidth(), gy, this.grid);
			}
		}
		for (int i = 0; i < this.working.buttons.size(); i++) {
			drawButton(canvas, this.working.buttons.get(i), i == this.selected);
		}
		drawTopBar(canvas);
		drawBottomBar(canvas);
		if (this.libraryOpen) {
			drawLibrary(canvas);
		}
	}

	private void drawButton(final Canvas canvas, final ControlButton button, final boolean isSelected) {
		buttonRect(button, this.rect);
		final int alpha = Math.round(255 * button.opacity * this.working.globalOpacity);
		this.fill.setStyle(Paint.Style.FILL);
		this.fill.setColor(Color.argb(alpha, 16, 22, 30));
		final float corner = ControlButton.SHAPE_CIRCLE.equals(button.shape) ? this.rect.height() * 0.5f
				: this.rect.height() * 0.3f;
		canvas.drawRoundRect(this.rect, corner, corner, this.fill);
		this.stroke.setStyle(Paint.Style.STROKE);
		this.stroke.setStrokeWidth((isSelected ? 2.5f : 1.5f) * this.density);
		if (isSelected) {
			this.stroke.setColor(Color.rgb(255, 190, 80));
			this.stroke.setPathEffect(new DashPathEffect(new float[] { 10 * this.density, 6 * this.density }, 0));
		} else {
			this.stroke.setColor(Color.argb(200, 160, 195, 230));
			this.stroke.setPathEffect(null);
		}
		canvas.drawRoundRect(this.rect, corner, corner, this.stroke);
		this.stroke.setPathEffect(null);
		this.text.setColor(Color.WHITE);
		this.text.setTextSize(Math.min(this.rect.height() * 0.4f, 14 * this.scaledDensity));
		canvas.drawText(button.label == null ? "" : button.label, this.rect.centerX(),
				this.rect.centerY() - ((this.text.descent() + this.text.ascent()) * 0.5f), this.text);
	}

	private void drawTopBar(final Canvas canvas) {
		this.fill.setStyle(Paint.Style.FILL);
		this.fill.setColor(Color.argb(240, 16, 20, 26));
		canvas.drawRect(0, 0, getWidth(), topBarHeight(), this.fill);
		final String[] labels = { "+ 添加按键", this.snap ? "吸附:开" : "吸附:关", "重置默认", "取消", "保存" };
		final float cell = getWidth() / (float) labels.length;
		for (int i = 0; i < labels.length; i++) {
			final boolean primary = i == labels.length - 1;
			this.text.setColor(primary ? Color.rgb(255, 214, 130) : Color.rgb(220, 230, 245));
			this.text.setTextSize(Math.min(13 * this.scaledDensity, cell * 0.16f));
			canvas.drawText(labels[i], (cell * i) + (cell * 0.5f), (topBarHeight() * 0.5f) - ((this.text.descent()
					+ this.text.ascent()) * 0.5f), this.text);
		}
	}

	private void drawBottomBar(final Canvas canvas) {
		if (this.selected < 0 || this.selected >= this.working.buttons.size()) {
			return;
		}
		final float top = getHeight() - bottomBarHeight();
		this.fill.setStyle(Paint.Style.FILL);
		this.fill.setColor(Color.argb(240, 16, 20, 26));
		canvas.drawRect(0, top, getWidth(), getHeight(), this.fill);
		final ControlButton button = this.working.buttons.get(this.selected);
		final String[] labels = { "大小−", "大小+", "透明−", "透明+", "形状", "触发", "复制", "删除" };
		final float cell = getWidth() / (float) labels.length;
		this.text.setTextSize(Math.min(12 * this.scaledDensity, cell * 0.17f));
		for (int i = 0; i < labels.length; i++) {
			this.text.setColor(i == 7 ? Color.rgb(255, 140, 130) : Color.rgb(215, 225, 240));
			canvas.drawText(labels[i], (cell * i) + (cell * 0.5f), top + (bottomBarHeight() * 0.5f)
					- ((this.text.descent() + this.text.ascent()) * 0.5f), this.text);
		}
		this.text.setColor(Color.argb(200, 150, 200, 255));
		this.text.setTextSize(10 * this.scaledDensity);
		this.text.setTextAlign(Paint.Align.LEFT);
		canvas.drawText("选中：" + button.label + "  尺寸 " + Math.round(button.scale * 100) + "%  透明度 "
				+ Math.round(button.opacity * 100) + "%", 8 * this.density, top - (6 * this.density), this.text);
		this.text.setTextAlign(Paint.Align.CENTER);
	}

	private void drawLibrary(final Canvas canvas) {
		canvas.drawColor(Color.argb(170, 0, 0, 0));
		final float pad = 16 * this.density;
		final float panelTop = 90 * this.density;
		final float rowHeight = 42 * this.density;
		final int cols = 4;
		final int rows = (this.library.size() + cols - 1) / cols;
		final float panelHeight = (rows * rowHeight) + (pad * 2);
		final float panelWidth = getWidth() - (pad * 2);
		this.fill.setStyle(Paint.Style.FILL);
		this.fill.setColor(Color.argb(248, 20, 26, 34));
		this.rect.set(pad, panelTop - pad, pad + panelWidth, panelTop - pad + panelHeight);
		canvas.drawRoundRect(this.rect, 14 * this.density, 14 * this.density, this.fill);
		this.stroke.setStyle(Paint.Style.STROKE);
		this.stroke.setStrokeWidth(1.5f * this.density);
		this.stroke.setColor(Color.argb(160, 90, 160, 230));
		canvas.drawRoundRect(this.rect, 14 * this.density, 14 * this.density, this.stroke);
		this.text.setTextSize(13 * this.scaledDensity);
		this.text.setColor(Color.rgb(225, 235, 250));
		final float cellWidth = panelWidth / cols;
		for (int i = 0; i < this.library.size(); i++) {
			final int col = i % cols;
			final int row = i / cols;
			final float cx = pad + (col * cellWidth) + (cellWidth * 0.5f);
			final float cy = panelTop + (row * rowHeight) + (rowHeight * 0.5f);
			this.rect.set(pad + (col * cellWidth) + (3 * this.density), panelTop + (row * rowHeight) + (3 * this.density),
					pad + ((col + 1) * cellWidth) - (3 * this.density), panelTop + ((row + 1) * rowHeight) - (3 * this.density));
			this.fill.setColor(Color.argb(220, 34, 42, 54));
			canvas.drawRoundRect(this.rect, 8 * this.density, 8 * this.density, this.fill);
			canvas.drawText(this.library.get(i).label, cx,
					cy - ((this.text.descent() + this.text.ascent()) * 0.5f), this.text);
		}
		this.text.setColor(Color.rgb(150, 200, 255));
		this.text.setTextSize(12 * this.scaledDensity);
		this.text.setTextAlign(Paint.Align.LEFT);
		canvas.drawText("按键库 · 点击添加（点空白关闭）", pad + (6 * this.density), panelTop - (10 * this.density),
				this.text);
		this.text.setTextAlign(Paint.Align.CENTER);
	}
}
