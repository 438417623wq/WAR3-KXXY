package com.etheller.warsmash.util;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.input.touch.VirtualCursor;

/**
 * Lets a platform overlay own the logical mouse position.
 * <p>
 * On Android the touch layer consumes every {@code MotionEvent} before the libGDX backend sees it, so
 * {@link Gdx#input}.getX()/getY() would stay at (0,0). The in-game cursor sprite, hover highlight and edge-scroll
 * logic all read those values, which made the cursor stick to the top-left corner.
 * <p>
 * This delegates to {@link VirtualCursor}, which the touch router updates as fingers and pens move, so the layer and
 * the engine agree on where the pointer is. When nothing has taken the cursor over, the backend's own position is
 * used as before.
 */
public final class VirtualPointer {
	private VirtualPointer() {
	}

	/** Takes ownership of the cursor and places it at the given screen pixel. */
	public static void set(final int screenX, final int screenY) {
		VirtualCursor.moveTo(screenX, screenY);
	}

	/** Hands the cursor back to the real input backend. */
	public static void clear() {
		VirtualCursor.clear();
	}

	public static boolean isActive() {
		return VirtualCursor.isActive();
	}

	public static int getX() {
		return VirtualCursor.getX();
	}

	public static int getY() {
		return VirtualCursor.getY();
	}
}
