package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

/**
 * This class is not similar to how WC3 allocates handle IDs in any way.
 * Changing this would probably be necessary to support TimerUtils madness,
 * because I forget how it works but I know it uses subtraction on handle IDs.
 */
public class HandleIdAllocator {
	private int next = 3412532; // bogus number
	private int forcedId = -1;

	public int createId() {
		if (this.forcedId >= 0) {
			final int forced = this.forcedId;
			this.forcedId = -1;
			return forced;
		}
		return this.next++;
	}

	/**
	 * Hands {@code id} to the very next {@link #createId()} call and keeps the watermark above it.
	 *
	 * <p>Used while loading a save so a restored unit, item, destructable or quest keeps the handle
	 * id the script already stored in globals, hashtables and integer variables. Each creation path
	 * allocates its own id as the first thing it does, so a single forced slot is enough; if a path
	 * ever allocates before that, the caller notices the drift via the id returned by the object and
	 * the restore still resolves references through the saved-id map.</p>
	 */
	public void forceNextId(final int id) {
		this.forcedId = id;
		if (id >= this.next) {
			this.next = id + 1;
		}
	}

	/** Drops a forced id that was never consumed, so it cannot leak into unrelated objects. */
	public void clearForcedId() {
		this.forcedId = -1;
	}

	/** Next id that would be handed out; used by the saved-game snapshot. */
	public int peekNextId() {
		return this.next;
	}

	/** Forces the allocator above every id a restored snapshot already owns. */
	public void reserveUpTo(final int nextId) {
		if (nextId > this.next) {
			this.next = nextId;
		}
	}

	public void restoreNextId(final int nextId) {
		this.next = nextId;
	}
}
