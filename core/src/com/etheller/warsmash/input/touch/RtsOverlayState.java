package com.etheller.warsmash.input.touch;

/**
 * What the RTS scheme and its floating layer keep in common: the feel of the gestures, which native controls stay on
 * screen, and the custom key layout. The engine reads it from its rendering and input code, the Android overlay writes
 * it, so both always agree without either owning the other.
 */
public final class RtsOverlayState {
	public static final float MIN_PAN_SPEED = 0.5f;
	public static final float MAX_PAN_SPEED = 2f;
	public static final long MIN_BOX_HOLD_MS = 120;
	public static final long MAX_BOX_HOLD_MS = 500;
	/** The camera's eye moves this far from the map's own distance: below 1 it is pulled back to show more. */
	public static final float MIN_VIEW_ZOOM = 0.6f;
	public static final float MAX_VIEW_ZOOM = 3f;
	/** How many steps of the vibration motor a press may ask for; 0 turns the vibration off. */
	public static final int MAX_HAPTIC_LEVEL = 3;
	/**
	 * The widths over heights the world may be drawn at: 0 keeps the screen's own shape and fills it, the rest leave
	 * black bars so a phone shows the same framing as a desktop. Index into this with {@link #aspect()}.
	 */
	public static final float[] ASPECTS = { 0f, 16f / 9f, 16f / 10f, 4f / 3f };
	public static final String[] ASPECT_NAMES = { "铺满", "16:9", "16:10", "4:3" };
	/** The render scales offered for the world, in percent; 100 draws at the screen's own resolution. */
	public static final int[] RENDER_SCALES = { 100, 85, 75, 60, 50 };

	private static final RtsOverlayState INSTANCE = new RtsOverlayState();

	public static RtsOverlayState get() {
		return INSTANCE;
	}

	private volatile float panSpeed = 1f;
	private volatile long boxHoldMs = 260;
	private volatile float viewZoom = 1f;
	private volatile int aspect;
	private volatile int renderScalePercent = 100;
	private volatile int hapticLevel = 2;
	private volatile boolean rightButton;
	private volatile boolean groupBarVisible = true;
	private volatile boolean shiftVisible = true;
	private volatile boolean keyLayerVisible = true;
	private volatile RtsLayoutBook book = RtsLayoutBook.fresh();
	private volatile Runnable feedback;

	private RtsOverlayState() {
	}

	public float panSpeed() {
		return this.panSpeed;
	}

	public void setPanSpeed(final float panSpeed) {
		this.panSpeed = clamp(panSpeed, MIN_PAN_SPEED, MAX_PAN_SPEED);
	}

	public long boxHoldMs() {
		return this.boxHoldMs;
	}

	public void setBoxHoldMs(final long boxHoldMs) {
		this.boxHoldMs = Math.max(MIN_BOX_HOLD_MS, Math.min(MAX_BOX_HOLD_MS, boxHoldMs));
	}

	/**
	 * @return how far the camera's eye sits from where the map put it; 1 is the map's own view, below it the eye is
	 *         pulled back so more of the map is on screen, above it the eye moves in
	 */
	public float viewZoom() {
		return this.viewZoom;
	}

	public void setViewZoom(final float viewZoom) {
		this.viewZoom = clamp(viewZoom, MIN_VIEW_ZOOM, MAX_VIEW_ZOOM);
	}

	/** Multiplies the eye distance by this, used by a pinch: the camera follows while the fingers move. */
	public void zoomBy(final float factor) {
		setViewZoom(this.viewZoom * factor);
	}

	/** Index into {@link #ASPECTS}: 0 fills the screen, the rest ask for black bars around a fixed shape. */
	public int aspect() {
		return this.aspect;
	}

	public void setAspect(final int aspect) {
		this.aspect = Math.max(0, Math.min(ASPECTS.length - 1, aspect));
	}

	/** The width over height the world should be drawn at, or 0 to fill the screen. */
	public float aspectRatio() {
		return ASPECTS[this.aspect];
	}

	/** The percentage of the screen's pixels the world is drawn at; the interface always stays at full size. */
	public int renderScalePercent() {
		return this.renderScalePercent;
	}

	public void setRenderScalePercent(final int percent) {
		this.renderScalePercent = Math.max(50, Math.min(100, percent));
	}

	/** 0 turns the press vibration off, 1 to 3 make it stronger. */
	public int hapticLevel() {
		return this.hapticLevel;
	}

	public void setHapticLevel(final int level) {
		this.hapticLevel = Math.max(0, Math.min(MAX_HAPTIC_LEVEL, level));
	}

	public boolean rightButton() {
		return this.rightButton;
	}

	public void setRightButton(final boolean rightButton) {
		this.rightButton = rightButton;
	}

	public void toggleRightButton() {
		this.rightButton = !this.rightButton;
		feedback();
	}

	public boolean groupBarVisible() {
		return this.groupBarVisible;
	}

	public void setGroupBarVisible(final boolean visible) {
		this.groupBarVisible = visible;
	}

	public boolean shiftVisible() {
		return this.shiftVisible;
	}

	public void setShiftVisible(final boolean visible) {
		this.shiftVisible = visible;
	}

	public boolean keyLayerVisible() {
		return this.keyLayerVisible;
	}

	public void setKeyLayerVisible(final boolean visible) {
		this.keyLayerVisible = visible;
	}

	public RtsKeyLayout layout() {
		return this.book.activeLayout();
	}

	/** Replaces what the active layout holds, keeping the other layouts of the book untouched. */
	public void setLayout(final RtsKeyLayout layout) {
		this.book.active().setLayout((layout == null) ? RtsKeyLayout.defaultLayout() : layout);
	}

	public RtsLayoutBook book() {
		return this.book;
	}

	public void setBook(final RtsLayoutBook book) {
		this.book = (book == null) ? RtsLayoutBook.fresh() : book;
	}

	/** @return whether the book knew that layout; the active one then changes at once */
	public boolean selectLayout(final String id) {
		return this.book.select(id);
	}

	public String activeLayoutName() {
		return this.book.active().name();
	}

	/** A short shake the platform may give when a gesture changes state; harmless when the platform sets none. */
	public void feedback() {
		final Runnable runnable = this.feedback;
		if (runnable != null) {
			runnable.run();
		}
	}

	public void setFeedback(final Runnable feedback) {
		this.feedback = feedback;
	}

	private static float clamp(final float value, final float min, final float max) {
		return Math.max(min, Math.min(max, value));
	}
}
