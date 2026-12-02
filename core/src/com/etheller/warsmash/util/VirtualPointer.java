package com.etheller.warsmash.util;

import com.badlogic.gdx.Gdx;

/**
 * Lets a platform overlay own the logical mouse position.
 * <p>
 * On Android the touch overlay consumes every {@code MotionEvent} before the
 * libGDX backend sees it, so {@link Gdx#input}.getX()/getY() would stay at
 * (0,0). The in-game cursor sprite, hover highlight and edge-scroll logic all
 * read those values, which made the cursor stick to the top-left corner.
 * <p>
 * While {@link #isActive()} is true, the UI reads the pointer from here. The
 * overlay updates it on every touch, so the cursor follows the finger and a
 * trackpad-style virtual cursor can drive it too.
 * <p>
 * Written from the UI thread, read from the GL thread: the fields are volatile
 * and every read is a single snapshot-free int, so tearing is not observable.
 */
public final class VirtualPointer {
	private static volatile boolean active;
	private static volatile int x;
	private static volatile int y;

	private VirtualPointer() {
	}

	/** Takes ownership of the cursor and places it at the given screen pixel. */
	public static void set(final int screenX, final int screenY) {
		x = screenX;
		y = screenY;
		active = true;
	}

	/** Hands the cursor back to the real input backend. */
	public static void clear() {
		active = false;
	}

	public static boolean isActive() {
		return active;
	}

	public static int getX() {
		return active ? x : (Gdx.input == null ? 0 : Gdx.input.getX());
	}

	public static int getY() {
		return active ? y : (Gdx.input == null ? 0 : Gdx.input.getY());
	}
}
