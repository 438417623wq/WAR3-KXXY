package com.war3.mobile.controls;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import com.etheller.warsmash.util.VirtualPointer;

/** Draws and drives the virtual key layer. One view owns every pointer so that a
 * held modifier on the left hand cannot steal a drag from the right hand. */
public final class ControlOverlayView extends View {
	private static final int MODE_NONE = 0;
	private static final int MODE_BUTTON = 1;
	private static final int MODE_PAN = 2;
	private static final int MODE_BOX = 3;
	private static final int MODE_JOYSTICK = 4;

	private static final class Pointer {
		int id;
		int mode;
		ControlButton button;
		float downX;
		float downY;
		float lastX;
		float lastY;
		long downTime;
		boolean moved;
		boolean keyHeld;
	}

	private final ControlOverlayManager manager;
	private final TouchInputRouter router;
	private final float density;
	private final float scaledDensity;
	private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private final SparseArray<Pointer> pointers = new SparseArray<>();

	private ControlProfile profile;
	private boolean buttonsHidden;

	private float boxLeft;
	private float boxTop;
	private float boxRight;
	private float boxBottom;

	private int joystickPointer = -1;
	private float joystickCenterX;
	private float joystickCenterY;
	private float joystickKnobX;
	private float joystickKnobY;
	private long lastJoystickTick;

	private float pinchBase;
	private float pinchAccum;
	private boolean pinching;
	private int maxPointers;
	private boolean gestureMoved;
	private boolean gestureHadButton;
	private float gestureStartX;
	private float gestureStartY;
	private float lastMapX = -1;
	private float lastMapY = -1;

	/** Fallback hold time; the live value comes from {@code profile.gestures.boxHoldMs}. */
	private static final long BOX_LONG_PRESS_MS = 260;
	/** Below this speed a flick is treated as a plain stop, not a glide. */
	private static final float FLING_MIN_SPEED = 320f;

	private Pointer boxPressPointer;
	private long lastMoveNanos;
	private long flingLastNanos;
	private float flingVX;
	private float flingVY;

	private final Runnable boxLongPress = new Runnable() {
		@Override
		public void run() {
			final Pointer pointer = boxPressPointer;
			if ((pointer == null) || (pointer.mode != MODE_PAN) || pointer.moved) {
				return;
			}
			pointer.mode = MODE_BOX;
			boxLeft = pointer.downX;
			boxTop = pointer.downY;
			boxRight = pointer.downX;
			boxBottom = pointer.downY;
			router.beginBoxSelect(pointer.downX, pointer.downY);
			performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
			invalidate();
		}
	};

	private final Runnable flingTick = new Runnable() {
		@Override
		public void run() {
			final long now = System.nanoTime();
			final float dt = Math.min(0.05f, (now - flingLastNanos) / 1_000_000_000f);
			flingLastNanos = now;
			if (dt <= 0f) {
				postOnAnimation(this);
				return;
			}
			router.pan(flingVX * dt, flingVY * dt);
			// Exponential glide: ~12% of the speed left after one second.
			final float decay = (float) Math.pow(0.12f, dt);
			flingVX *= decay;
			flingVY *= decay;
			if (Math.hypot(flingVX, flingVY) < FLING_MIN_SPEED * 0.25f) {
				flingVX = 0f;
				flingVY = 0f;
				return;
			}
			postOnAnimation(this);
		}
	};
	private final Runnable joystickTick = new Runnable() {
		@Override
		public void run() {
			if (joystickPointer < 0 || profile == null) {
				return;
			}
			final long now = System.nanoTime();
			final float dt = Math.min(0.05f, (now - lastJoystickTick) / 1_000_000_000f);
			lastJoystickTick = now;
			final float dx = joystickKnobX - joystickCenterX;
			final float dy = joystickKnobY - joystickCenterY;
			final float max = 60 * density;
			final float nx = Math.max(-1f, Math.min(1f, dx / max));
			final float ny = Math.max(-1f, Math.min(1f, dy / max));
			if ((Math.abs(nx) > 0.08f) || (Math.abs(ny) > 0.08f)) {
				router.pan(nx * 900f * dt, ny * 900f * dt);
			}
			postOnAnimation(this);
		}
	};

	public ControlOverlayView(final Context context, final ControlOverlayManager manager) {
		super(context);
		this.manager = manager;
		this.router = new TouchInputRouter(manager);
		this.density = getResources().getDisplayMetrics().density;
		this.scaledDensity = getResources().getDisplayMetrics().scaledDensity;
		this.text.setTextAlign(Paint.Align.CENTER);
		this.text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
		setWillNotDraw(false);
	}

	public TouchInputRouter getRouter() {
		return this.router;
	}

	public void setProfile(final ControlProfile profile) {
		this.profile = profile;
		invalidate();
	}

	public void setButtonsHidden(final boolean hidden) {
		this.buttonsHidden = hidden;
		invalidate();
	}

	public boolean areButtonsHidden() {
		return this.buttonsHidden;
	}

	// ------------------------------------------------------------------
	// Touch
	// ------------------------------------------------------------------

	@Override
	public boolean onTouchEvent(final MotionEvent event) {
		if (this.profile == null) {
			return false;
		}
		final int action = event.getActionMasked();
		final int index = event.getActionIndex();

		if (action == MotionEvent.ACTION_DOWN) {
			resetGesture();
			stopFling();
			final Pointer pointer = new Pointer();
			pointer.id = event.getPointerId(0);
			beginPointer(pointer, event.getX(0), event.getY(0));
			this.pointers.put(pointer.id, pointer);
			this.maxPointers = 1;
			this.gestureStartX = event.getX(0);
			this.gestureStartY = event.getY(0);
			this.lastMoveNanos = System.nanoTime();
			this.flingVX = 0f;
			this.flingVY = 0f;
			syncPointer(event.getX(0), event.getY(0));
			if (pointer.mode == MODE_PAN) {
				scheduleBoxPress(pointer);
			}
			return true;
		}
		if (action == MotionEvent.ACTION_POINTER_DOWN) {
			// A second finger means a pinch or a two-handed grip: no selection box.
			cancelBoxPress();
			final Pointer pointer = new Pointer();
			pointer.id = event.getPointerId(index);
			beginPointer(pointer, event.getX(index), event.getY(index));
			this.pointers.put(pointer.id, pointer);
			this.maxPointers = Math.max(this.maxPointers, event.getPointerCount());
			if (event.getPointerCount() == 2) {
				this.pinchBase = distance(event, 0, 1);
				this.pinchAccum = 1f;
			}
			syncPointer(event.getX(index), event.getY(index));
			return true;
		}
		if (action == MotionEvent.ACTION_MOVE) {
			// Two free fingers on the map pinch; a finger parked on a button or a
			// box-select drag must not be mistaken for a zoom gesture.
			if ((event.getPointerCount() >= 2)
					&& (this.pinching || ((countFreePointers() >= 2) && !hasBoxPointer()))) {
				if (!this.pinching) {
					this.pinching = true;
					for (int i = 0; i < this.pointers.size(); i++) {
						final Pointer pointer = this.pointers.valueAt(i);
						if (pointer.mode == MODE_PAN) {
							pointer.mode = MODE_NONE;
						}
					}
				}
				handlePinch(event);
				return true;
			}
			syncPointer(event.getX(0), event.getY(0));
			for (int i = 0; i < event.getPointerCount(); i++) {
				final Pointer pointer = this.pointers.get(event.getPointerId(i));
				if ((pointer != null) && (pointer.mode != MODE_BUTTON) && (pointer.mode != MODE_JOYSTICK)) {
					movePointer(pointer, event.getX(i), event.getY(i));
				}
			}
			return true;
		}
		if ((action == MotionEvent.ACTION_UP) || (action == MotionEvent.ACTION_POINTER_UP)) {
			cancelBoxPress();
			final int pointerId = event.getPointerId(index);
			final Pointer pointer = this.pointers.get(pointerId);
			syncPointer(event.getX(index), event.getY(index));
			final boolean flick = (action == MotionEvent.ACTION_UP) && (pointer != null) && (pointer.mode == MODE_PAN)
					&& pointer.moved && (this.profile != null) && this.profile.pan.inertia
					&& ((System.nanoTime() - this.lastMoveNanos) < 80_000_000L)
					&& (Math.hypot(this.flingVX, this.flingVY) > FLING_MIN_SPEED);
			if (pointer != null) {
				endPointer(pointer, event.getX(index), event.getY(index), action == MotionEvent.ACTION_UP);
				this.pointers.remove(pointerId);
			}
			if (action == MotionEvent.ACTION_UP) {
				if (flick) {
					startFling();
				} else {
					stopFling();
				}
			}
			if ((event.getPointerCount() - 1) < 2) {
				this.pinching = false;
			}
			if (action == MotionEvent.ACTION_POINTER_UP) {
				if (event.getPointerCount() >= 3) {
					this.pinchBase = distance(event, 0, 1);
					this.pinchAccum = 1f;
				}
				return true;
			}
			finishGesture();
			return true;
		}
		if (action == MotionEvent.ACTION_CANCEL) {
			cancelBoxPress();
			stopFling();
			for (int i = 0; i < this.pointers.size(); i++) {
				cancelPointer(this.pointers.valueAt(i));
			}
			this.pointers.clear();
			this.joystickPointer = -1;
			invalidate();
			return true;
		}
		return super.onTouchEvent(event);
	}

	private void syncPointer(final float x, final float y) {
		VirtualPointer.set(this.router.toEngineX(x), this.router.toEngineY(y));
	}

	private void scheduleBoxPress(final Pointer pointer) {
		cancelBoxPress();
		this.boxPressPointer = pointer;
		final long hold = (this.profile == null) ? BOX_LONG_PRESS_MS : this.profile.gestures.boxHoldMs;
		postDelayed(this.boxLongPress, Math.max(60L, hold));
	}

	/** Drops a pending long-press; an already started box is left alone. */
	private void cancelBoxPress() {
		removeCallbacks(this.boxLongPress);
		this.boxPressPointer = null;
	}

	private void trackFling(final float dx, final float dy) {
		final long now = System.nanoTime();
		final float dt = (now - this.lastMoveNanos) / 1_000_000_000f;
		this.lastMoveNanos = now;
		if ((dt <= 0.0005f) || (dt > 0.1f)) {
			return;
		}
		this.flingVX = (this.flingVX * 0.65f) + ((dx / dt) * 0.35f);
		this.flingVY = (this.flingVY * 0.65f) + ((dy / dt) * 0.35f);
	}

	private void startFling() {
		stopFling();
		this.flingLastNanos = System.nanoTime();
		postOnAnimation(this.flingTick);
	}

	private void stopFling() {
		removeCallbacks(this.flingTick);
		this.flingVX = 0f;
		this.flingVY = 0f;
	}

	private void beginPointer(final Pointer pointer, final float x, final float y) {
		pointer.downX = x;
		pointer.downY = y;
		pointer.lastX = x;
		pointer.lastY = y;
		pointer.downTime = System.currentTimeMillis();
		pointer.mode = MODE_NONE;

		final ControlButton hit = hitButton(x, y);
		if (hit != null) {
			this.gestureHadButton = true;
			pointer.mode = MODE_BUTTON;
			pointer.button = hit;
			pressButton(hit, pointer);
			invalidate();
			return;
		}
		if ((this.profile.mode() == ControlMode.JOYSTICK) && (x < getWidth() * 0.32f) && (y > getHeight() * 0.58f)) {
			this.gestureHadButton = true;
			pointer.mode = MODE_JOYSTICK;
			this.joystickPointer = pointer.id;
			this.joystickCenterX = x;
			this.joystickCenterY = y;
			this.joystickKnobX = x;
			this.joystickKnobY = y;
			this.lastJoystickTick = System.nanoTime();
			postOnAnimation(this.joystickTick);
			invalidate();
			return;
		}
		if (this.router.isBoxSelectArmed()) {
			pointer.mode = MODE_BOX;
			this.boxLeft = x;
			this.boxTop = y;
			this.boxRight = x;
			this.boxBottom = y;
			this.router.beginBoxSelect(x, y);
			invalidate();
			return;
		}
		pointer.mode = MODE_PAN;
	}

	private void movePointer(final Pointer pointer, final float x, final float y) {
		final float dx = x - pointer.lastX;
		final float dy = y - pointer.lastY;
		if (!pointer.moved && (Math.hypot(x - pointer.downX, y - pointer.downY) > 4 * this.density)) {
			pointer.moved = true;
			if (pointer == this.boxPressPointer) {
				cancelBoxPress();
			}
		}
		switch (pointer.mode) {
		case MODE_PAN:
			if (!pointer.moved) {
				pointer.lastX = x;
				pointer.lastY = y;
				return;
			}
			if (this.profile.mode() == ControlMode.TRACKPAD) {
				moveTrackpadCursor(dx / Math.max(1, getWidth()) * 1.45f, dy / Math.max(1, getHeight()) * 1.45f);
			} else {
				this.router.pan(dx, dy);
				trackFling(dx, dy);
			}
			pointer.lastX = x;
			pointer.lastY = y;
			break;
		case MODE_BOX:
			this.boxRight = x;
			this.boxBottom = y;
			this.router.updateBoxSelect(x, y);
			invalidate();
			break;
		case MODE_JOYSTICK: {
			final float max = 60 * this.density;
			float kx = x - this.joystickCenterX;
			float ky = y - this.joystickCenterY;
			final float len = (float) Math.hypot(kx, ky);
			if (len > max) {
				kx = kx * max / len;
				ky = ky * max / len;
			}
			this.joystickKnobX = this.joystickCenterX + kx;
			this.joystickKnobY = this.joystickCenterY + ky;
			invalidate();
			break;
		}
		case MODE_BUTTON:
			pointer.lastX = x;
			pointer.lastY = y;
			break;
		default:
			break;
		}
		pointer.lastX = x;
		pointer.lastY = y;
	}

	private void endPointer(final Pointer pointer, final float x, final float y, final boolean lastFinger) {
		switch (pointer.mode) {
		case MODE_BUTTON:
			releaseButton(pointer.button, pointer);
			break;
		case MODE_BOX:
			this.router.endBoxSelect(x, y);
			clearBoxLatch();
			break;
		case MODE_PAN:
			if (!pointer.moved && (System.currentTimeMillis() - pointer.downTime < 420)) {
				if (this.profile.mode() == ControlMode.TRACKPAD) {
					this.router.tapAtCursor(false);
				} else {
					this.router.tapMap(x, y);
					this.lastMapX = x;
					this.lastMapY = y;
				}
			}
			break;
		case MODE_JOYSTICK:
			this.joystickPointer = -1;
			break;
		default:
			break;
		}
		invalidate();
	}

	/** Mirrors the one-shot latch reset that {@link TouchInputRouter} performs. */
	private void clearBoxLatch() {
		if (this.profile == null) {
			return;
		}
		for (int i = 0; i < this.profile.buttons.size(); i++) {
			final ControlButton button = this.profile.buttons.get(i);
			if (ControlButton.ACTION_BOX_SELECT.equals(button.actionType)) {
				button.latched = false;
			}
		}
		invalidate();
	}

	private void cancelPointer(final Pointer pointer) {
		if (pointer.mode == MODE_BUTTON) {
			releaseButton(pointer.button, pointer);
		} else if (pointer.mode == MODE_BOX) {
			this.router.endBoxSelect(this.boxRight, this.boxBottom);
		} else if (pointer.mode == MODE_JOYSTICK) {
			this.joystickPointer = -1;
		}
	}

	private void resetGesture() {
		this.maxPointers = 0;
		this.gestureMoved = false;
		this.gestureHadButton = false;
		this.pinchBase = 0f;
		this.pinchAccum = 1f;
		this.pinching = false;
	}

	private int countFreePointers() {
		int count = 0;
		for (int i = 0; i < this.pointers.size(); i++) {
			if (this.pointers.valueAt(i).mode == MODE_PAN) {
				count++;
			}
		}
		return count;
	}

	private boolean hasBoxPointer() {
		for (int i = 0; i < this.pointers.size(); i++) {
			if (this.pointers.valueAt(i).mode == MODE_BOX) {
				return true;
			}
		}
		return false;
	}

	private void finishGesture() {
		if ((this.maxPointers >= 2) && !this.gestureHadButton) {
			if (!this.gestureMoved) {
				final float mx = this.gestureStartX;
				final float my = this.gestureStartY;
				if ((this.maxPointers >= 3) && this.profile.gestures.threeFingerEsc) {
					this.router.keyTap(com.badlogic.gdx.Input.Keys.ESCAPE);
				} else if ((this.maxPointers == 2) && this.profile.gestures.twoFingerRightClick) {
					this.router.rightClickAt(mx, my);
				}
			}
		}
		resetGesture();
	}

	private void handlePinch(final MotionEvent event) {
		this.gestureMoved = true;
		if (!this.profile.gestures.pinchZoom || (this.pinchBase <= 0)) {
			return;
		}
		final float distance = distance(event, 0, 1);
		final float ratio = distance / this.pinchBase;
		this.pinchAccum *= ratio;
		this.pinchBase = distance;
		if (this.pinchAccum > 1.18f) {
			this.router.zoom(1);
			this.pinchAccum = 1f;
		} else if (this.pinchAccum < 0.85f) {
			this.router.zoom(-1);
			this.pinchAccum = 1f;
		}
	}

	private static float distance(final MotionEvent event, final int a, final int b) {
		final float dx = event.getX(a) - event.getX(b);
		final float dy = event.getY(a) - event.getY(b);
		return (float) Math.hypot(dx, dy);
	}

	// ------------------------------------------------------------------
	// Buttons
	// ------------------------------------------------------------------

	private void pressButton(final ControlButton button, final Pointer pointer) {
		pointer.keyHeld = false;
		if (ControlButton.ACTION_MOUSE_TOGGLE.equals(button.actionType)) {
			this.router.toggleMouseButton();
			return;
		}
		if (ControlButton.ACTION_BOX_SELECT.equals(button.actionType)) {
			if (ControlButton.TRIGGER_TOGGLE.equals(button.triggerMode)) {
				this.router.toggleBoxSelect();
				button.latched = this.router.isBoxSelectArmed();
			} else {
				this.router.setBoxSelectHeld(true);
				button.latched = true;
			}
			return;
		}
		if (ControlButton.ACTION_KEY.equals(button.actionType)) {
			if (ControlButton.TRIGGER_HOLD.equals(button.triggerMode)) {
				this.router.keyDown(button.keyCode);
				pointer.keyHeld = true;
			} else if (ControlButton.TRIGGER_TOGGLE.equals(button.triggerMode)) {
				if (button.latched) {
					this.router.keyUp(button.keyCode);
					button.latched = false;
				} else {
					this.router.keyDown(button.keyCode);
					button.latched = true;
				}
			}
		}
	}

	private void releaseButton(final ControlButton button, final Pointer pointer) {
		if (button == null) {
			return;
		}
		if (ControlButton.ACTION_BOX_SELECT.equals(button.actionType)) {
			if (!ControlButton.TRIGGER_TOGGLE.equals(button.triggerMode)) {
				this.router.setBoxSelectHeld(false);
				button.latched = false;
			}
			return;
		}
		if (ControlButton.ACTION_MOUSE_TOGGLE.equals(button.actionType)) {
			return;
		}
		if (ControlButton.ACTION_MOUSE_RIGHT.equals(button.actionType)) {
			if (this.lastMapX >= 0) {
				this.router.rightClickAt(this.lastMapX, this.lastMapY);
			} else {
				this.router.tapAtCursor(true);
			}
			return;
		}
		if (ControlButton.ACTION_KEY.equals(button.actionType)) {
			if (pointer.keyHeld) {
				this.router.keyUp(button.keyCode);
				pointer.keyHeld = false;
			} else if (!ControlButton.TRIGGER_TOGGLE.equals(button.triggerMode)) {
				this.router.keyTap(button.keyCode);
			}
		}
	}

	private ControlButton hitButton(final float x, final float y) {
		if (this.buttonsHidden || (this.profile == null)) {
			return null;
		}
		for (int i = this.profile.buttons.size() - 1; i >= 0; i--) {
			final ControlButton button = this.profile.buttons.get(i);
			if (ControlButton.ACTION_JOYSTICK.equals(button.actionType)) {
				continue;
			}
			buttonRect(button, this.rect);
			final float pad = 6 * this.density;
			if (this.rect.contains(x, y) || (Math.hypot(x - this.rect.centerX(), y - this.rect.centerY()) < (this.rect.width() * 0.5f) + pad
					&& Math.hypot(x - this.rect.centerX(), y - this.rect.centerY()) < (this.rect.height() * 0.5f) + pad)) {
				return button;
			}
		}
		return null;
	}

	private void buttonRect(final ControlButton button, final RectF out) {
		final float cx = button.xRatio * getWidth();
		final float cy = button.yRatio * getHeight();
		final float radius = 26 * this.density * button.scale;
		if (ControlButton.SHAPE_CAPSULE.equals(button.shape)) {
			final float halfW = Math.max(radius * 1.45f, 40 * this.density * button.scale);
			final float halfH = radius * 0.82f;
			out.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
		} else if (ControlButton.SHAPE_ROUND_RECT.equals(button.shape)) {
			final float halfW = radius * 1.15f;
			final float halfH = radius * 0.9f;
			out.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
		} else {
			out.set(cx - radius, cy - radius, cx + radius, cy + radius);
		}
	}

	// ------------------------------------------------------------------
	// Drawing
	// ------------------------------------------------------------------

	@Override
	protected void onDraw(final Canvas canvas) {
		super.onDraw(canvas);
		if (this.profile == null) {
			return;
		}
		if (this.profile.mode() == ControlMode.TRACKPAD) {
			drawTrackpadCursor(canvas);
		}
		if (this.buttonsHidden) {
			drawBox(canvas);
			return;
		}
		final float globalAlpha = this.profile.globalOpacity;
		for (final ControlButton button : this.profile.buttons) {
			if (ControlButton.ACTION_JOYSTICK.equals(button.actionType)) {
				continue;
			}
			drawButton(canvas, button, globalAlpha);
		}
		if (this.profile.mode() == ControlMode.JOYSTICK) {
			drawJoystick(canvas);
		}
		drawBox(canvas);
	}

	private void drawButton(final Canvas canvas, final ControlButton button, final float globalAlpha) {
		buttonRect(button, this.rect);
		final boolean mouseToggle = ControlButton.ACTION_MOUSE_TOGGLE.equals(button.actionType);
		final boolean right = mouseToggle && this.router.isRightArmed();
		final boolean active = button.latched || right;
		final int alpha = Math.round(255 * button.opacity * globalAlpha);

		this.fill.setStyle(Paint.Style.FILL);
		this.fill.setColor(active ? Color.argb(alpha, 34, 76, 128) : Color.argb(Math.round(alpha * 0.62f), 12, 16, 22));
		final float corner = ControlButton.SHAPE_CIRCLE.equals(button.shape) ? this.rect.height() * 0.5f
				: this.rect.height() * 0.32f;
		canvas.drawRoundRect(this.rect, corner, corner, this.fill);

		this.stroke.setStyle(Paint.Style.STROKE);
		this.stroke.setStrokeWidth(2f * this.density);
		this.stroke.setColor(active ? Color.argb(235, 255, 176, 64) : Color.argb(Math.round(alpha * 0.85f), 170, 202, 235));
		canvas.drawRoundRect(this.rect, corner, corner, this.stroke);

		this.text.setColor(Color.argb(Math.min(255, Math.round(alpha * 1.15f)), 244, 248, 255));
		this.text.setTextSize(Math.min(this.rect.height() * 0.42f, 15 * this.scaledDensity));
		final String label = button.displayLabel(right);
		final float baseline = this.rect.centerY() - ((this.text.descent() + this.text.ascent()) * 0.5f);
		canvas.drawText(fitLabel(label, this.rect.width() - 8 * this.density), this.rect.centerX(), baseline, this.text);
	}

	private String fitLabel(final String label, final float maxWidth) {
		if (label == null) {
			return "";
		}
		if (this.text.measureText(label) <= maxWidth) {
			return label;
		}
		String out = label;
		while (out.length() > 1 && this.text.measureText(out + "…") > maxWidth) {
			out = out.substring(0, out.length() - 1);
		}
		return out + "…";
	}

	private void drawBox(final Canvas canvas) {
		if (this.pointers.size() == 0) {
			return;
		}
		boolean drawing = false;
		for (int i = 0; i < this.pointers.size(); i++) {
			if (this.pointers.valueAt(i).mode == MODE_BOX) {
				drawing = true;
				break;
			}
		}
		if (!drawing) {
			return;
		}
		this.rect.set(Math.min(this.boxLeft, this.boxRight), Math.min(this.boxTop, this.boxBottom),
				Math.max(this.boxLeft, this.boxRight), Math.max(this.boxTop, this.boxBottom));
		this.fill.setStyle(Paint.Style.FILL);
		this.fill.setColor(Color.argb(46, 90, 180, 255));
		canvas.drawRect(this.rect, this.fill);
		this.stroke.setStyle(Paint.Style.STROKE);
		this.stroke.setStrokeWidth(2f * this.density);
		this.stroke.setColor(Color.argb(210, 140, 205, 255));
		canvas.drawRect(this.rect, this.stroke);
	}

	private void drawTrackpadCursor(final Canvas canvas) {
		final float cx = this.router.cursorX * getWidth();
		final float cy = this.router.cursorY * getHeight();
		this.stroke.setStyle(Paint.Style.STROKE);
		this.stroke.setStrokeWidth(2f * this.density);
		this.stroke.setColor(Color.argb(220, 255, 214, 120));
		final float r = 11 * this.density;
		canvas.drawCircle(cx, cy, r, this.stroke);
		canvas.drawLine(cx - r * 1.8f, cy, cx - r * 0.4f, cy, this.stroke);
		canvas.drawLine(cx + r * 0.4f, cy, cx + r * 1.8f, cy, this.stroke);
		canvas.drawLine(cx, cy - r * 1.8f, cx, cy - r * 0.4f, this.stroke);
		canvas.drawLine(cx, cy + r * 0.4f, cx, cy + r * 1.8f, this.stroke);
	}

	private void drawJoystick(final Canvas canvas) {
		final float cx = (this.joystickPointer >= 0) ? this.joystickCenterX : 0.14f * getWidth();
		final float cy = (this.joystickPointer >= 0) ? this.joystickCenterY : 0.72f * getHeight();
		final float max = 60 * this.density;
		this.fill.setStyle(Paint.Style.FILL);
		this.fill.setColor(Color.argb(64, 20, 26, 34));
		canvas.drawCircle(cx, cy, max, this.fill);
		this.stroke.setStyle(Paint.Style.STROKE);
		this.stroke.setStrokeWidth(2f * this.density);
		this.stroke.setColor(Color.argb(140, 170, 202, 235));
		canvas.drawCircle(cx, cy, max, this.stroke);
		final float kx = (this.joystickPointer >= 0) ? this.joystickKnobX : cx;
		final float ky = (this.joystickPointer >= 0) ? this.joystickKnobY : cy;
		this.fill.setColor(Color.argb(190, 90, 170, 255));
		canvas.drawCircle(kx, ky, 24 * this.density, this.fill);
	}

	public void onDetached() {
		removeCallbacks(this.joystickTick);
	}

	public void moveTrackpadCursor(final float dxRatio, final float dyRatio) {
		this.router.cursorX = ControlButton.clamp(this.router.cursorX + dxRatio, 0f, 1f);
		this.router.cursorY = ControlButton.clamp(this.router.cursorY + dyRatio, 0f, 1f);
		this.router.mouseMoveToCursor();
		invalidate();
	}
}
