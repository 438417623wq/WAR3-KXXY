package com.etheller.warsmash.input.touch;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.utils.TimeUtils;

/**
 * Gives the RTS touch scheme its meaning: a finger that travels sweeps the camera, a finger held still and then dragged
 * draws the selection box, a tap clicks (left or right as the L/R key says) and a second tap at the same spot is a
 * right click. Two fingers still pan and pinch, and the interface keeps its usual meaning, so buttons can be pressed
 * while the other hand moves the camera.
 * <p>
 * The adapter below still does the actual mouse work, which keeps targeting, building ghosts and item dragging exactly
 * as the original touch scheme has them.
 */
public final class RtsGestureListener implements GestureListener {
	private final TouchSettings settings;
	private final RtsTouchAdapter adapter;
	private final RtsOverlayState state;
	private boolean panning;
	private boolean uiDrag;
	private boolean boxSelect;
	private boolean boxArmed;
	private float panOriginX;
	private float panOriginY;
	private float lastTapX;
	private float lastTapY;
	private long lastTapTime;
	private boolean hasLastTap;

	public RtsGestureListener(final TouchSettings settings, final RtsTouchAdapter adapter,
			final RtsOverlayState state) {
		this.settings = settings;
		this.adapter = adapter;
		this.state = state;
	}

	private static InputProcessor processor() {
		return Gdx.input.getInputProcessor();
	}

	private static TouchTarget target() {
		final InputProcessor processor = processor();
		return processor instanceof TouchTarget ? (TouchTarget) processor : null;
	}

	private static boolean overUi(final float x, final float y) {
		final TouchTarget target = target();
		if (target == null) {
			return false;
		}
		final int screenX = Math.round(x);
		final int screenY = Math.round(y);
		return target.isOverClickableUi(screenX, screenY) || (target.touchOverlaySlotAt(screenX, screenY) >= 0);
	}

	private void resetGesture() {
		this.panning = false;
		this.uiDrag = false;
		this.boxSelect = false;
		this.boxArmed = false;
	}

	@Override
	public void pressed(final float x, final float y, final long timeMillis) {
		resetGesture();
		this.adapter.pointerAt(x, y);
	}

	@Override
	public void pointerAt(final float x, final float y) {
		this.adapter.pointerAt(x, y);
	}

	@Override
	public void tap(final float x, final float y, final boolean pen) {
		if (overUi(x, y)) {
			this.adapter.tap(x, y, pen);
			this.hasLastTap = false;
			return;
		}
		final long now = TimeUtils.millis();
		final boolean doubleTap = this.hasLastTap && ((now - this.lastTapTime) <= this.settings.doubleTapMs)
				&& (Math.hypot(x - this.lastTapX, y - this.lastTapY) <= this.settings.doubleTapSlopPx);
		if (this.state.rightButton()) {
			this.adapter.secondaryTap(x, y);
		}
		else {
			// One tap is one click here, so a building goes down where the finger fell.
			this.adapter.tap(x, y, pen, true);
			if (doubleTap) {
				this.adapter.secondaryTap(x, y);
			}
		}
		this.hasLastTap = !doubleTap;
		this.lastTapX = x;
		this.lastTapY = y;
		this.lastTapTime = now;
	}

	@Override
	public void secondaryTap(final float x, final float y) {
		this.adapter.secondaryTap(x, y);
	}

	@Override
	public void longPress(final float x, final float y) {
		if (overUi(x, y)) {
			this.adapter.longPress(x, y);
			return;
		}
		this.adapter.pointerAt(x, y);
		this.boxArmed = true;
		this.state.feedback();
	}

	@Override
	public void longPressEnd(final float x, final float y) {
		if (!this.boxSelect) {
			this.adapter.longPressEnd(x, y);
		}
		this.boxArmed = false;
	}

	@Override
	public void holdTap(final float heldX, final float heldY) {
		this.adapter.holdTap(heldX, heldY);
	}

	@Override
	public float dragSlopFactor(final float x, final float y) {
		return this.adapter.dragSlopFactor(x, y);
	}

	@Override
	public boolean canDragAfterLongPress(final float x, final float y) {
		if (overUi(x, y)) {
			return this.adapter.canDragAfterLongPress(x, y);
		}
		return true;
	}

	@Override
	public void dragStart(final float x, final float y, final boolean pen) {
		if (overUi(x, y)) {
			this.adapter.dragStart(x, y, pen);
			this.uiDrag = true;
			return;
		}
		final TouchTarget target = target();
		if ((target != null) && target.hasActiveCommand()) {
			// A command waits for a target: the drag aims it, as in the original touch scheme.
			this.adapter.dragStart(x, y, pen);
			this.uiDrag = true;
			return;
		}
		if (this.boxArmed) {
			this.boxSelect = true;
			this.adapter.dragStart(x, y, pen);
			return;
		}
		this.panning = true;
		this.panOriginX = x;
		this.panOriginY = y;
		this.adapter.panStart(x, y);
	}

	@Override
	public void drag(final float x, final float y) {
		if (this.uiDrag || this.boxSelect) {
			this.adapter.drag(x, y);
			return;
		}
		if (this.panning) {
			final float speed = this.state.panSpeed();
			this.adapter.pan(this.panOriginX + ((x - this.panOriginX) * speed),
					this.panOriginY + ((y - this.panOriginY) * speed));
		}
	}

	@Override
	public void dragEnd(final float x, final float y) {
		if (this.uiDrag) {
			this.uiDrag = false;
			this.adapter.dragEnd(x, y);
			return;
		}
		if (this.boxSelect) {
			this.boxSelect = false;
			this.boxArmed = false;
			this.adapter.dragEnd(x, y);
			return;
		}
		if (this.panning) {
			this.panning = false;
			final float speed = this.state.panSpeed();
			this.adapter.panEnd(this.panOriginX + ((x - this.panOriginX) * speed),
					this.panOriginY + ((y - this.panOriginY) * speed));
		}
	}

	@Override
	public void panStart(final float x, final float y) {
		this.panning = false;
		this.panOriginX = x;
		this.panOriginY = y;
		this.adapter.panStart(x, y);
	}

	@Override
	public void pan(final float x, final float y) {
		final float speed = this.state.panSpeed();
		this.adapter.pan(this.panOriginX + ((x - this.panOriginX) * speed),
				this.panOriginY + ((y - this.panOriginY) * speed));
	}

	@Override
	public void panEnd(final float x, final float y) {
		final float speed = this.state.panSpeed();
		this.adapter.panEnd(this.panOriginX + ((x - this.panOriginX) * speed),
				this.panOriginY + ((y - this.panOriginY) * speed));
	}

	@Override
	public void zoomStep(final int direction) {
		this.adapter.zoomStep(direction);
	}

	@Override
	public void twoFingerTap(final float x, final float y) {
		this.adapter.twoFingerTap(x, y);
	}

	@Override
	public void cancel() {
		resetGesture();
		this.adapter.cancel();
	}
}
