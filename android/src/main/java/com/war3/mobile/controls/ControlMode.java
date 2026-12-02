package com.war3.mobile.controls;

/** How raw map touches are translated before they reach the engine. */
public enum ControlMode {
	/** One-finger drag pans the camera; a tap fires the armed mouse button. */
	RTS_PAN_DIRECT("RTS_PAN_DIRECT", "滑屏直触"),
	/** The screen is a relative touchpad that moves an on-screen cursor. */
	TRACKPAD("TRACKPAD", "触控板"),
	/** A virtual stick pans the camera while the map keeps native tap/drag. */
	JOYSTICK("JOYSTICK", "摇杆辅助");

	private final String id;
	private final String label;

	ControlMode(final String id, final String label) {
		this.id = id;
		this.label = label;
	}

	public String getId() {
		return this.id;
	}

	public String getLabel() {
		return this.label;
	}

	public static ControlMode fromId(final String id) {
		if (id != null) {
			for (final ControlMode mode : values()) {
				if (mode.id.equalsIgnoreCase(id) || mode.name().equalsIgnoreCase(id)) {
					return mode;
				}
			}
		}
		return RTS_PAN_DIRECT;
	}
}
