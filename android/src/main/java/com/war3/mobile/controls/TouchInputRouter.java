package com.war3.mobile.controls;

import android.os.SystemClock;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;

/**
 * Translates overlay gestures into engine input. Everything that reaches the
 * engine is injected through the active {@link InputProcessor}; camera movement
 * instead goes through the thread-safe queue in {@link GameCameraManager}.
 */
public final class TouchInputRouter {
	private final ControlOverlayManager manager;

	private int mouseButton = Input.Buttons.LEFT;
	private boolean boxSelectLatched;
	private boolean boxSelectHeld;
	private float boxStartX;
	private float boxStartY;

	/** Trackpad cursor position, normalized to the overlay. */
	public float cursorX = 0.5f;
	public float cursorY = 0.5f;

	public TouchInputRouter(final ControlOverlayManager manager) {
		this.manager = manager;
	}

	public void resetForProfile(final ControlProfile profile) {
		this.mouseButton = "RIGHT".equalsIgnoreCase(profile.mouseToggle.defaultButton) ? Input.Buttons.RIGHT
				: Input.Buttons.LEFT;
		this.boxSelectLatched = false;
		this.boxSelectHeld = false;
	}

	public boolean isRightArmed() {
		return this.mouseButton == Input.Buttons.RIGHT;
	}

	public void setRightArmed(final boolean right) {
		this.mouseButton = right ? Input.Buttons.RIGHT : Input.Buttons.LEFT;
	}

	public boolean toggleMouseButton() {
		this.mouseButton = this.mouseButton == Input.Buttons.LEFT ? Input.Buttons.RIGHT : Input.Buttons.LEFT;
		return isRightArmed();
	}

	public boolean isBoxSelectArmed() {
		return this.boxSelectHeld || this.boxSelectLatched;
	}

	public void setBoxSelectHeld(final boolean held) {
		this.boxSelectHeld = held;
	}

	public void toggleBoxSelect() {
		this.boxSelectLatched = !this.boxSelectLatched;
	}

	// ------------------------------------------------------------------
	// Coordinates
	// ------------------------------------------------------------------

	public int toEngineX(final float overlayX) {
		final int viewWidth = Math.max(1, this.manager.getOverlayWidth());
		final int gdxWidth = Math.max(1, Gdx.graphics.getWidth());
		return Math.round(overlayX * gdxWidth / viewWidth);
	}

	public int toEngineY(final float overlayY) {
		final int viewHeight = Math.max(1, this.manager.getOverlayHeight());
		final int gdxHeight = Math.max(1, Gdx.graphics.getHeight());
		return Math.round(overlayY * gdxHeight / viewHeight);
	}

	// ------------------------------------------------------------------
	// Camera
	// ------------------------------------------------------------------

	public void pan(final float dxPixels, final float dyPixels) {
		final ControlProfile profile = this.manager.getProfile();
		final float sensitivity = profile == null ? 1f : profile.pan.sensitivity;
		final float sign = (profile != null) && profile.pan.invertAxis ? -1f : 1f;
		GameCameraManager.queueScreenPan(dxPixels * sensitivity * sign, dyPixels * sensitivity * sign);
	}

	public void zoom(final int steps) {
		GameCameraManager.queueZoom(steps);
	}

	/** Absolute view zoom: 1 = map default, &gt;1 = closer (used by the slider). */
	public void applyZoom(final float zoom) {
		GameCameraManager.queueZoomScale(zoom);
	}

	// ------------------------------------------------------------------
	// Mouse / keys
	// ------------------------------------------------------------------

	/** A tap on the map, using the armed button unless the HUD needs a left click. */
	public void tapMap(final float overlayX, final float overlayY) {
		final int gx = toEngineX(overlayX);
		final int gy = toEngineY(overlayY);
		final ControlProfile profile = this.manager.getProfile();
		boolean left = !isRightArmed();
		if (!left && (profile == null || profile.mouseToggle.smartLeftOnHud) && isHudPoint(overlayX, overlayY)) {
			left = true;
		}
		injectClick(gx, gy, left ? Input.Buttons.LEFT : Input.Buttons.RIGHT);
	}

	/** A tap at a fixed spot (trackpad), or an explicit right click. */
	public void tapAtCursor(final boolean forceRight) {
		final int gx = toEngineX(this.cursorX * Math.max(1, this.manager.getOverlayWidth()));
		final int gy = toEngineY(this.cursorY * Math.max(1, this.manager.getOverlayHeight()));
		final boolean right = forceRight || isRightArmed();
		injectClick(gx, gy, right ? Input.Buttons.RIGHT : Input.Buttons.LEFT);
	}

	public void rightClickAt(final float overlayX, final float overlayY) {
		injectClick(toEngineX(overlayX), toEngineY(overlayY), Input.Buttons.RIGHT);
	}

	private void injectClick(final int x, final int y, final int button) {
		final Runnable task = new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input == null) {
					return;
				}
				input.mouseMoved(x, y);
				input.touchDown(x, y, 0, button);
				input.touchUp(x, y, 0, button);
			}
		};
		post(task);
	}

	public void beginBoxSelect(final float overlayX, final float overlayY) {
		this.boxStartX = overlayX;
		this.boxStartY = overlayY;
		final int x = toEngineX(overlayX);
		final int y = toEngineY(overlayY);
		post(new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input != null) {
					input.mouseMoved(x, y);
					input.touchDown(x, y, 0, Input.Buttons.LEFT);
				}
			}
		});
	}

	public void updateBoxSelect(final float overlayX, final float overlayY) {
		final int x = toEngineX(overlayX);
		final int y = toEngineY(overlayY);
		post(new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input != null) {
					input.touchDragged(x, y, 0);
				}
			}
		});
	}

	public void endBoxSelect(final float overlayX, final float overlayY) {
		// One shot: a toggled box mode ends with the box it drew, so a plain tap
		// afterwards is a click again instead of an empty selection.
		this.boxSelectLatched = false;
		final int x = toEngineX(overlayX);
		final int y = toEngineY(overlayY);
		post(new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input != null) {
					input.touchUp(x, y, 0, Input.Buttons.LEFT);
				}
			}
		});
	}

	public void keyTap(final int keyCode) {
		post(new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input != null) {
					input.keyDown(keyCode);
					input.keyUp(keyCode);
				}
			}
		});
	}

	public void keyDown(final int keyCode) {
		post(new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input != null) {
					input.keyDown(keyCode);
				}
			}
		});
	}

	public void keyUp(final int keyCode) {
		post(new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input != null) {
					input.keyUp(keyCode);
				}
			}
		});
	}

	public void mouseMoveToCursor() {
		final int x = toEngineX(this.cursorX * Math.max(1, this.manager.getOverlayWidth()));
		final int y = toEngineY(this.cursorY * Math.max(1, this.manager.getOverlayHeight()));
		post(new Runnable() {
			@Override
			public void run() {
				final InputProcessor input = Gdx.input.getInputProcessor();
				if (input != null) {
					input.mouseMoved(x, y);
				}
			}
		});
	}

	/** Bottom command card, minimap and top resource bar always want a left click. */
	private boolean isHudPoint(final float x, final float y) {
		final float w = Math.max(1, this.manager.getOverlayWidth());
		final float h = Math.max(1, this.manager.getOverlayHeight());
		final float xr = x / w;
		final float yr = y / h;
		return (yr > 0.72f) || (yr < 0.07f) || ((xr < 0.02f) || (xr > 0.98f));
	}

	private void post(final Runnable task) {
		if (Gdx.app == null) {
			return;
		}
		Gdx.app.postRunnable(task);
	}

	long now() {
		return SystemClock.uptimeMillis();
	}
}
