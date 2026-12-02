package com.war3.mobile.controls;

import java.util.ArrayList;
import java.util.List;

/** A complete control scheme: mode, gesture preferences and the virtual key set. */
public final class ControlProfile {
	public static final int SCHEMA_VERSION = 1;

	public int schemaVersion = SCHEMA_VERSION;
	public String id = "";
	public String name = "";
	public boolean builtin;
	public String controlMode = ControlMode.RTS_PAN_DIRECT.getId();
	public Pan pan = new Pan();
	public Camera camera = new Camera();
	public MouseToggle mouseToggle = new MouseToggle();
	public Gestures gestures = new Gestures();
	public float globalOpacity = 0.8f;
	public List<ControlButton> buttons = new ArrayList<>();

	public static final class Pan {
		public float sensitivity = 1f;
		public boolean invertAxis;
		/** Glide after a flick. Off by default: an RTS wants a predictable 1:1 drag. */
		public boolean inertia;
		public float dragThresholdDp = 10f;
	}

	/** View zoom, independent of the engine's preset steps (pinch still works). */
	public static final class Camera {
		/** 1 = the map's own default view, &gt;1 = closer, &lt;1 = further out. */
		public float zoom = 1f;
	}

	public static final class MouseToggle {
		public String defaultButton = "LEFT";
		public boolean smartLeftOnHud = true;
	}

	public static final class Gestures {
		public boolean pinchZoom = true;
		public boolean twoFingerRightClick = false;
		public boolean threeFingerEsc = true;
		/** Hold still on the map this long to start a selection box. */
		public long boxHoldMs = 260;
	}

	public ControlMode mode() {
		return ControlMode.fromId(this.controlMode);
	}

	public void setMode(final ControlMode mode) {
		this.controlMode = mode.getId();
	}

	public ControlButton findButton(final String buttonId) {
		for (final ControlButton button : this.buttons) {
			if (button.id.equals(buttonId)) {
				return button;
			}
		}
		return null;
	}

	public void sanitize() {
		if (this.schemaVersion <= 0) {
			this.schemaVersion = SCHEMA_VERSION;
		}
		if (this.id == null || this.id.isEmpty()) {
			this.id = "custom_" + System.currentTimeMillis();
		}
		if (this.name == null || this.name.trim().isEmpty()) {
			this.name = "未命名方案";
		}
		this.controlMode = mode().getId();
		if (this.pan == null) {
			this.pan = new Pan();
		}
		if (this.camera == null) {
			this.camera = new Camera();
		}
		if (this.mouseToggle == null) {
			this.mouseToggle = new MouseToggle();
		}
		if (this.gestures == null) {
			this.gestures = new Gestures();
		}
		this.globalOpacity = ControlButton.clamp(this.globalOpacity, 0.2f, 1f);
		this.camera.zoom = ControlButton.clamp(this.camera.zoom, 0.5f, 2f);
		this.gestures.boxHoldMs = Math.max(90L, Math.min(900L, this.gestures.boxHoldMs));
		this.pan.sensitivity = ControlButton.clamp(this.pan.sensitivity, 0.3f, 2.5f);
		this.pan.dragThresholdDp = ControlButton.clamp(this.pan.dragThresholdDp, 4f, 40f);
		if (!"RIGHT".equalsIgnoreCase(this.mouseToggle.defaultButton)) {
			this.mouseToggle.defaultButton = "LEFT";
		}
		if (this.buttons == null) {
			this.buttons = new ArrayList<>();
		}
		final List<ControlButton> clean = new ArrayList<>();
		for (final ControlButton button : this.buttons) {
			if (button != null) {
				button.sanitize();
				clean.add(button);
			}
		}
		this.buttons = clean;
	}

	public ControlProfile copy(final String newId, final String newName) {
		final ControlProfile out = new ControlProfile();
		out.schemaVersion = SCHEMA_VERSION;
		out.id = newId;
		out.name = newName;
		out.builtin = false;
		out.controlMode = this.controlMode;
		out.pan.sensitivity = this.pan.sensitivity;
		out.pan.invertAxis = this.pan.invertAxis;
		out.pan.inertia = this.pan.inertia;
		out.pan.dragThresholdDp = this.pan.dragThresholdDp;
		out.camera.zoom = this.camera.zoom;
		out.mouseToggle.defaultButton = this.mouseToggle.defaultButton;
		out.mouseToggle.smartLeftOnHud = this.mouseToggle.smartLeftOnHud;
		out.gestures.pinchZoom = this.gestures.pinchZoom;
		out.gestures.twoFingerRightClick = this.gestures.twoFingerRightClick;
		out.gestures.threeFingerEsc = this.gestures.threeFingerEsc;
		out.gestures.boxHoldMs = this.gestures.boxHoldMs;
		out.globalOpacity = this.globalOpacity;
		for (final ControlButton button : this.buttons) {
			out.buttons.add(button.copy());
		}
		return out;
	}

	public ControlProfile deepCopy() {
		return copy(this.id, this.name);
	}
}
