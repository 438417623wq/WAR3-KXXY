package com.war3.mobile.controls;

import java.util.Locale;

/**
 * One virtual key on the overlay. Serialized as-is into the control profile JSON,
 * so every persisted field is public and has a safe default.
 */
public final class ControlButton {
	public static final String ACTION_KEY = "KEY";
	public static final String ACTION_MOUSE_TOGGLE = "MOUSE_BUTTON_TOGGLE";
	public static final String ACTION_MOUSE_RIGHT = "MOUSE_RIGHT_ONCE";
	public static final String ACTION_BOX_SELECT = "BOX_SELECT";
	public static final String ACTION_JOYSTICK = "CAMERA_JOYSTICK";

	public static final String TRIGGER_TAP = "TAP";
	public static final String TRIGGER_HOLD = "HOLD";
	public static final String TRIGGER_TOGGLE = "TOGGLE";
	public static final String TRIGGER_COMBO = "COMBO";

	public static final String SHAPE_CIRCLE = "CIRCLE";
	public static final String SHAPE_CAPSULE = "CAPSULE";
	public static final String SHAPE_ROUND_RECT = "ROUND_RECT";

	public String id = "";
	public String label = "";
	public String actionType = ACTION_KEY;
	public String triggerMode = TRIGGER_TAP;
	public String shape = SHAPE_CIRCLE;
	public int keyCode;
	/** Center of the button as a fraction of the safe area, 0..1. */
	public float xRatio = 0.5f;
	public float yRatio = 0.5f;
	public float scale = 1f;
	public float opacity = 0.9f;

	/** Runtime-only: TOGGLE / box-select latch state. */
	public transient boolean latched;

	public ControlButton() {
	}

	public ControlButton(final String id, final String label, final String actionType, final String triggerMode,
			final String shape, final int keyCode, final float xRatio, final float yRatio) {
		this.id = id;
		this.label = label;
		this.actionType = actionType;
		this.triggerMode = triggerMode;
		this.shape = shape;
		this.keyCode = keyCode;
		this.xRatio = xRatio;
		this.yRatio = yRatio;
	}

	public boolean isKey() {
		return ACTION_KEY.equals(this.actionType);
	}

	public String displayLabel(final boolean mouseRight) {
		if (ACTION_MOUSE_TOGGLE.equals(this.actionType)) {
			return mouseRight ? "右键" : "左键";
		}
		return this.label == null ? "" : this.label;
	}

	public ControlButton copy() {
		final ControlButton out = new ControlButton();
		out.id = this.id;
		out.label = this.label;
		out.actionType = this.actionType;
		out.triggerMode = this.triggerMode;
		out.shape = this.shape;
		out.keyCode = this.keyCode;
		out.xRatio = this.xRatio;
		out.yRatio = this.yRatio;
		out.scale = this.scale;
		out.opacity = this.opacity;
		return out;
	}

	public void sanitize() {
		if (this.id == null || this.id.isEmpty()) {
			this.id = "btn_" + Integer.toHexString(System.identityHashCode(this));
		}
		if (this.label == null) {
			this.label = "";
		}
		if (this.actionType == null) {
			this.actionType = ACTION_KEY;
		}
		if (this.triggerMode == null) {
			this.triggerMode = TRIGGER_TAP;
		}
		if (this.shape == null) {
			this.shape = SHAPE_CIRCLE;
		}
		this.xRatio = clamp(this.xRatio, 0.02f, 0.98f);
		this.yRatio = clamp(this.yRatio, 0.02f, 0.98f);
		this.scale = clamp(this.scale, 0.6f, 1.6f);
		this.opacity = clamp(this.opacity, 0.2f, 1f);
	}

	public static float clamp(final float value, final float min, final float max) {
		if (!Float.isFinite(value)) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}

	@Override
	public String toString() {
		return String.format(Locale.ROOT, "%s(%s)", this.label, this.actionType);
	}
}
