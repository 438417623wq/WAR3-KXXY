package com.etheller.warsmash.android;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.net.Uri;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.SparseBooleanArray;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.RtsKeyBinding;
import com.etheller.warsmash.input.touch.RtsKeyLayout;
import com.etheller.warsmash.input.touch.RtsLayoutBook;
import com.etheller.warsmash.input.touch.RtsOverlayState;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.VirtualModifiers;

/**
 * The floating layer over the running game: a ball that can be dragged and tucked against the edge, a control centre
 * that switches schemes and tunes the feel, and the custom key layer. It is a plain view over the game surface, so it
 * needs no permission to draw over other apps and disappears with the game.
 * <p>
 * Touches are split by pointer: a finger on the ball, the panel or a key belongs to the layer, every other finger goes
 * to the game. That is what lets one hand hold Shift while the other sweeps the camera.
 */
final class RtsOverlay extends FrameLayout {
	interface Listener {
		/** The player picked another scheme; the game applies it at once. */
		void onSchemeChanged(ControlScheme scheme);

		/** A native control was hidden or shown, or the key layer moved; the interface redraws from the new state. */
		void onStateChanged();
	}

	/** Where the fingers that do not belong to the layer go. */
	interface GameSink {
		boolean dispatch(MotionEvent event);
	}

	private interface BoolSink {
		void accept(boolean value);
	}

	private interface FloatSink {
		void accept(float value);
	}

	private static final int CARD = 0xFF141C1F;
	private static final int ACCENT = 0xFF2FD8CB;
	private static final int TEXT = 0xFFE8F1F2;
	private static final int TEXT_DIM = 0xFF8FA3A8;
	private static final int WARN = 0xFFFF9E5E;
	private static final float BALL_DP = 52;
	private static final long COLLAPSE_DELAY_MS = 3000;
	/** How much of the ball stays on the screen once it has tucked itself against the edge, as a share of its width. */
	private static final float BALL_TUCKED_VISIBLE = 0.54f;
	/** Room left around the ball for its shadow, which is drawn inside the view rather than cast by the window. */
	private static final float BALL_MARGIN_DP = 6f;
	private static final long BALL_MOVE_MS = 160;
	/** Answers from the activity: a layout file to import, and a picture for a key. */
	static final int REQUEST_IMPORT_FILE = 0x5254;
	static final int REQUEST_PICK_IMAGE = 0x5255;
	/** The game looks at held keys once a frame, so a tap keeps its key down at least this long. */
	private static final int TAP_PRESS_MS = 90;
	/** A direction key is held longer, so one tap moves the camera far enough to be seen. */
	private static final int PAN_PRESS_MS = 180;

	private final TouchInputRouter router;
	private final RtsOverlaySettings settings;
	private final RtsHaptics haptics;
	/** The picture picker while it is open, and the key waiting for a picture from the gallery. */
	private RtsKeyBinding pendingIconKey;
	/** Which of the key's two pictures the gallery answer belongs to. */
	private int pendingIconSlot;
	/** Where the last touch on empty canvas started, so a drag across the grid is not read as a tap. */
	private float blankDownX;
	private float blankDownY;
	private final RtsOverlayState state = RtsOverlayState.get();
	private final Listener listener;
	private final float density;

	private final BallView ball;
	private final FrameLayout panelHolder;
	private final MaxHeightScrollView panelScroll;
	private final LinearLayout panel;
	private final RtsGridBackdrop grid;
	private final FrameLayout keyLayer;
	private final RtsEditToolbar toolbar;
	private final RtsKeyEditor editor;
	private final List<RtsKeyView> keyViews = new ArrayList<>();
	private final Set<Integer> heldKeys = new HashSet<>();
	private final Map<Integer, Integer> modRefs = new HashMap<>();
	/** Buttons whose key stays down after the finger lifts, until the button is tapped again. */
	private final Set<RtsKeyBinding> latchedKeys = new HashSet<>();
	/** Keys let go a moment after the tap that sent them, so one frame of the game sees them held. */
	private final Map<Integer, Runnable> pendingRelease = new HashMap<>();
	private final SparseBooleanArray overlayPointers = new SparseBooleanArray();
	private final Runnable collapseRunnable = this::collapse;
	private final Runnable saveSettings = this::saveNow;

	private ControlScheme scheme = ControlScheme.TOUCH;
	private TextView mouseChip;
	private TextView hintView;
	private float ballX;
	private float ballY;
	private boolean collapsed;
	private boolean panelOpen;
	private boolean editing;
	private boolean draggingBall;
	private boolean ballMoved;
	private float ballDownRawX;
	private float ballDownRawY;
	private float ballStartX;
	private float ballStartY;
	/** How far the ball is tucked against the edge: 0 standing out, 1 tucked. It travels between the two. */
	private float ballTuck;
	private ValueAnimator ballTuckAnimator;
	/** The ring's colour as drawn, which moves towards the colour of the state rather than snapping to it. */
	private int ballRing = ACCENT;
	private ValueAnimator ballRingAnimator;
	private RtsKeyView selectedKey;
	private LinearLayout lockBox;
	private TextView lockNames;

	RtsOverlay(final Context context, final TouchInputRouter router, final RtsOverlaySettings settings,
			final Listener listener) {
		super(context);
		this.router = router;
		this.settings = settings;
		this.haptics = new RtsHaptics(context);
		this.listener = listener;
		this.density = context.getResources().getDisplayMetrics().density;
		setClipChildren(false);
		setClipToPadding(false);
		// The default layer's keys run down the right edge, so the ball starts on the left, clear of them.
		this.ballX = settings.ballX(0.055f);
		this.ballY = settings.ballY(0.45f);
		this.collapsed = settings.collapsed();
		this.ballTuck = this.collapsed ? 1f : 0f;
		// The gesture runs on the render thread; the shake must be asked for on the view's own thread.
		state.setFeedback(() -> post(this::haptic));

		this.keyLayer = new FrameLayout(context);
		// The grid goes under the keys rather than over them, so a key is arranged against the same dark surface every
		// time instead of against whatever part of the map happens to be behind it.
		this.grid = new RtsGridBackdrop(context);
		this.grid.setVisibility(GONE);
		addView(this.grid, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
		addView(this.keyLayer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

		this.ball = new BallView(context);
		this.ball.setOnTouchListener((view, event) -> {
			handleBallTouch(event);
			return true;
		});
		final int ballSide = px(BALL_DP + (BALL_MARGIN_DP * 2));
		addView(this.ball, new LayoutParams(ballSide, ballSide));

		this.panelHolder = new FrameLayout(context);
		this.panelHolder.setVisibility(GONE);
		addView(this.panelHolder, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

		this.panelScroll = new MaxHeightScrollView(context);
		this.panelScroll.setBackground(rounded(CARD, 0x552FD8CB, 18, 1));
		this.panelScroll.setVerticalScrollBarEnabled(false);
		this.panelHolder.addView(this.panelScroll,
				new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

		this.panel = new LinearLayout(context);
		this.panel.setOrientation(LinearLayout.VERTICAL);
		this.panel.setPadding(px(16), px(14), px(16), px(14));
		this.panelScroll.addView(this.panel,
				new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

		this.toolbar = new RtsEditToolbar(context, this.toolbarHost);
		addView(this.toolbar, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
		this.toolbar.setVisibility(GONE);
		this.toolbar.makeDraggable();

		this.editor = new RtsKeyEditor(context, this.editorHost);
		final LayoutParams editorParams = new LayoutParams(LayoutParams.WRAP_CONTENT,
				LayoutParams.WRAP_CONTENT);
		editorParams.gravity = Gravity.TOP | Gravity.START;
		addView(this.editor, editorParams);
		this.editor.setVisibility(GONE);

		buildPanel();
		syncKeys();
	}

	/** What the property card asks the overlay to do while a button is being changed. */
	private final RtsKeyEditor.Host editorHost = new RtsKeyEditor.Host() {
		@Override
		public void onKeyChanged() {
			applyEditorChange();
		}

		@Override
		public void onDelete(final RtsKeyBinding key) {
			deleteKey(key);
		}

		@Override
		public void onDuplicate(final RtsKeyBinding key) {
			duplicateKey(key);
		}

		@Override
		public void onClose() {
			deselectKey();
		}

		@Override
		public void onPickImage(final RtsKeyBinding key, final int slot) {
			pendingIconKey = key;
			pendingIconSlot = slot;
			pickImage();
		}

		@Override
		public void onIconDeleted(final String icon) {
			deleteIcon(icon);
		}

		@Override
		public void onResized() {
			positionEditor();
		}
	};

	/** What the floating bar asks the overlay to do; it acts on the key that is selected, if there is one. */
	private final RtsEditToolbar.Host toolbarHost = new RtsEditToolbar.Host() {
		@Override
		public void onAdd() {
			addKey();
		}

		@Override
		public void onRemove() {
			if (RtsOverlay.this.selectedKey == null) {
				return;
			}
			deleteKey(RtsOverlay.this.selectedKey.binding());
		}

		@Override
		public void onSettings() {
			// A switch rather than "open again": the button has to be able to put the card away, or the screen is left
			// with a card the player can only dismiss by finding the small cross.
			if (RtsOverlay.this.editor.getVisibility() == VISIBLE) {
				hideEditor();
			}
			else {
				showEditor();
			}
		}

		@Override
		public void onIcons() {
			if (RtsOverlay.this.selectedKey == null) {
				return;
			}
			if (RtsOverlay.this.editor.getVisibility() != VISIBLE) {
				showEditor();
				RtsOverlay.this.editor.showIconPage();
			}
			else if (RtsOverlay.this.editor.showsIcons()) {
				hideEditor();
			}
			else {
				showEditor();
				RtsOverlay.this.editor.showIconPage();
			}
		}

		@Override
		public void onUndo() {
			undoLayout();
		}

		@Override
		public void onRedo() {
			redoLayout();
		}

		@Override
		public void onDone() {
			leaveEditMode();
			openPanel();
		}

		@Override
		public void onPlan() {
			showLayoutDialog();
		}
	};

	@Override
	protected void onDetachedFromWindow() {
		state.setFeedback(null);
		removeCallbacks(this.collapseRunnable);
		removeCallbacks(this.saveSettings);
		super.onDetachedFromWindow();
	}

	// ---------------------------------------------------------------- geometry

	private int px(final float dp) {
		return Math.round(dp * this.density);
	}

	private float screenWidth() {
		return Math.max(1, getWidth());
	}

	private float screenHeight() {
		return Math.max(1, getHeight());
	}

	private void haptic() {
		this.haptics.tap(this.state.hapticLevel());
	}

	@Override
	protected void onSizeChanged(final int w, final int h, final int oldw, final int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		positionBall();
		positionKeys();
		if (this.panelOpen) {
			openPanelLayout();
		}
		positionToolbar();
		positionEditor();
	}

	/** The middle of the ball across the screen, standing out or tucked, whichever it is closer to at the moment. */
	private float ballCenterX() {
		final float size = px(BALL_DP);
		final float out = this.ballX * screenWidth();
		// Tucked, the ball is at the edge itself rather than a little way in: it is a tab on the edge of the screen.
		final float tucked = (this.ballX < 0.5f) ? (size * (0.5f - BALL_TUCKED_VISIBLE))
				: (screenWidth() - (size * (0.5f - BALL_TUCKED_VISIBLE)));
		return out + ((tucked - out) * this.ballTuck);
	}

	private void positionBall() {
		final float side = px(BALL_DP + (BALL_MARGIN_DP * 2));
		final LayoutParams params = (LayoutParams) this.ball.getLayoutParams();
		params.leftMargin = Math.round(ballCenterX() - (side / 2f));
		params.topMargin = Math.round((this.ballY * screenHeight()) - (side / 2f));
		params.width = Math.round(side);
		params.height = Math.round(side);
		this.ball.setLayoutParams(params);
		// Tucked, the ball is still a thing to grab, so it is only quietened, not faded away.
		this.ball.setAlpha(1f - (0.15f * this.ballTuck));
		this.ball.invalidate();
	}

	private void positionKeys() {
		for (final RtsKeyView view : this.keyViews) {
			positionKey(view);
		}
	}

	private void positionKey(final RtsKeyView view) {
		final int size = view.sizePx(this.density);
		final LayoutParams params = new LayoutParams(size, size);
		params.leftMargin = Math.round((view.binding().x * screenWidth()) - (size / 2f));
		params.topMargin = Math.round((view.binding().y * screenHeight()) - (size / 2f));
		view.setLayoutParams(params);
	}

	/** Measures the panel, caps it to the screen and puts it beside the ball, on whichever side has room. */
	private void openPanelLayout() {
		final int width = Math.min(px(320), Math.round(screenWidth() - px(24)));
		this.panelScroll.setMaxHeight(Math.max(px(160), Math.round(screenHeight() - px(24))));
		this.panelHolder.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
				MeasureSpec.makeMeasureSpec(Math.round(screenHeight()), MeasureSpec.AT_MOST));
		final int height = Math.max(px(120), this.panelHolder.getMeasuredHeight());
		final LayoutParams params = (LayoutParams) this.panelHolder.getLayoutParams();
		params.width = width;
		params.height = height;
		final boolean right = this.ballX >= 0.5f;
		params.leftMargin = right ? Math.max(px(8), Math.round((this.ballX * screenWidth()) - width - px(34)))
				: Math.min(Math.round(screenWidth() - width - px(8)),
						Math.round((this.ballX * screenWidth()) + px(34)));
		params.topMargin = Math.max(px(8), Math.min(Math.round((this.ballY * screenHeight()) - (height / 2f)),
				Math.round(screenHeight() - height - px(8))));
		this.panelHolder.setLayoutParams(params);
	}

	/** The bar sits centred at the top, where a thumb reaches without covering the keys along the sides. */
	private void positionToolbar() {
		final LayoutParams params = (LayoutParams) this.toolbar.getLayoutParams();
		params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
		params.topMargin = px(8);
		params.width = LayoutParams.WRAP_CONTENT;
		params.height = LayoutParams.WRAP_CONTENT;
		this.toolbar.setLayoutParams(params);
	}

	// ------------------------------------------------------------------- state

	void applyScheme(final ControlScheme scheme) {
		this.scheme = scheme;
		syncBallRing();
		this.ball.invalidate();
		if (scheme != ControlScheme.RTS) {
			leaveEditMode();
		}
		updateKeyLayerVisibility();
		refreshSegments();
		if (!this.panelOpen && !this.editing) {
			scheduleCollapse();
		}
	}

	ControlScheme scheme() {
		return this.scheme;
	}

	/** Called once the router already knows the scheme, to make the layer follow. */
	void syncFromState() {
		updateKeyLayerVisibility();
		refreshSegments();
		refreshMouseRow();
		refreshLocks();
	}

	private void updateKeyLayerVisibility() {
		final boolean visible = (this.scheme == ControlScheme.RTS) && this.state.keyLayerVisible();
		this.keyLayer.setVisibility(visible || this.editing ? VISIBLE : GONE);
	}

	private void syncKeys() {
		this.keyLayer.removeAllViews();
		this.keyViews.clear();
		this.selectedKey = null;
		for (final RtsKeyBinding binding : this.state.layout().keys()) {
			final RtsKeyView view = new RtsKeyView(getContext(), binding);
			view.setOverlay(this);
			view.setEditing(this.editing);
			view.setRightMode(this.state.rightButton());
			this.keyLayer.addView(view, new LayoutParams(px(binding.sizeDp), px(binding.sizeDp)));
			this.keyViews.add(view);
		}
		positionKeys();
		syncLatches();
	}

	void saveLayout() {
		recordHistory();
		this.settings.saveLayout(this.state.layout());
	}

	// ------------------------------------------------------------ undo history

	/** How many changes can be taken back; deep enough for an arranging session, shallow enough to stay small. */
	private static final int HISTORY_LIMIT = 40;
	private final java.util.ArrayDeque<String> undoHistory = new java.util.ArrayDeque<>();
	private final java.util.ArrayDeque<String> redoHistory = new java.util.ArrayDeque<>();
	/** The layout as it was last written, so a save that changed nothing adds no step. */
	private String committed;
	/** When the last step was recorded, so a dragged slider counts as one change rather than fifty. */
	private long lastHistoryAt;

	/**
	 * Every write of the layer passes through the save, so that is where a step is recorded: whatever the change was —
	 * a drag, a colour, a deletion — it can be taken back without every control having to report it.
	 */
	private void recordHistory() {
		final String now = this.state.layout().toJson();
		if (this.committed == null) {
			this.committed = now;
			this.lastHistoryAt = android.os.SystemClock.uptimeMillis();
			syncHistoryButtons();
			return;
		}
		if (now.equals(this.committed)) {
			return;
		}
		final long at = android.os.SystemClock.uptimeMillis();
		// A slider reports every step while a finger moves it. Those steps are one change to the player, so they share
		// one entry instead of filling the forty slots with the same drag.
		if ((at - this.lastHistoryAt) < 600) {
			this.committed = now;
			return;
		}
		this.undoHistory.push(this.committed);
		while (this.undoHistory.size() > HISTORY_LIMIT) {
			this.undoHistory.removeLast();
		}
		this.redoHistory.clear();
		this.committed = now;
		this.lastHistoryAt = at;
		syncHistoryButtons();
	}

	private void undoLayout() {
		stepHistory(this.undoHistory, this.redoHistory);
	}

	private void redoLayout() {
		stepHistory(this.redoHistory, this.undoHistory);
	}

	private void stepHistory(final java.util.ArrayDeque<String> from, final java.util.ArrayDeque<String> to) {
		if (from.isEmpty()) {
			return;
		}
		final String target = from.pop();
		to.push(this.state.layout().toJson());
		restoreLayout(target);
		// The restore is the state that was in place, so it must not be recorded as a new step of its own.
		this.committed = target;
		syncHistoryButtons();
	}

	/** Puts a saved layer back in place of the live one, keeping the selected key when it still exists. */
	private void restoreLayout(final String json) {
		final RtsKeyLayout parsed = RtsKeyLayout.read(json);
		if (parsed == null) {
			return;
		}
		final String selectedId = (this.selectedKey == null) ? null : this.selectedKey.binding().id;
		this.state.layout().editableKeys().clear();
		this.state.layout().editableKeys().addAll(parsed.editableKeys());
		syncKeys();
		this.settings.saveLayout(this.state.layout());
		final RtsKeyBinding again = (selectedId == null) ? null : this.state.layout().byId(selectedId);
		if (again != null) {
			// The restored layer holds fresh copies, so the panel has to follow the object that is in it now.
			this.editor.bind(again);
			for (final RtsKeyView view : this.keyViews) {
				if (view.binding() == again) {
					this.selectedKey = view;
					view.setChosen(true);
				}
			}
		}
		else {
			deselectKey();
		}
	}

	private void syncHistoryButtons() {
		if (this.toolbar != null) {
			this.toolbar.setHistory(!this.undoHistory.isEmpty(), !this.redoHistory.isEmpty());
		}
	}

	/** A different layout starts with nothing to take back. */
	private void forgetHistory() {
		this.undoHistory.clear();
		this.redoHistory.clear();
		this.committed = this.state.layout().toJson();
		syncHistoryButtons();
	}

	private void saveNow() {
		this.settings.saveFrom(this.state);
	}

	private void scheduleSave() {
		removeCallbacks(this.saveSettings);
		postDelayed(this.saveSettings, 320);
	}

	void refreshKeyLabels() {
		for (final RtsKeyView view : this.keyViews) {
			view.setRightMode(this.state.rightButton());
		}
		refreshMouseRow();
		syncLatches();
	}

	// ------------------------------------------------------------- key presses

	void pressKey(final RtsKeyView view) {
		final RtsKeyBinding binding = view.binding();
		if (RtsKeyBinding.TOGGLE_LR.equals(binding.action)) {
			this.state.toggleRightButton();
			refreshKeyLabels();
			return;
		}
		switch (binding.trigger) {
		case LONG_PRESS:
			// The key goes out only once the ring closes, so a finger passing over the button sends nothing.
			view.armLongPress(binding.holdMs, () -> tap(binding));
			this.haptics.tap(this.state.hapticLevel());
			break;
		case LATCH:
			// A locking button acts on the press alone: lifting the finger must not let the key go.
			final boolean locked = !this.latchedKeys.contains(binding);
			toggleLatch(binding);
			if (locked) {
				this.haptics.latchOn(this.state.hapticLevel());
			}
			else {
				this.haptics.latchOff(this.state.hapticLevel());
			}
			break;
		default:
			tap(binding);
			this.haptics.tap(this.state.hapticLevel());
			break;
		}
	}

	void releaseKey(final RtsKeyView view) {
		final RtsKeyBinding binding = view.binding();
		if (binding.trigger == RtsKeyBinding.Trigger.LONG_PRESS) {
			view.disarmLongPress();
		}
	}

	/**
	 * A tap sends the key and lets go of it a moment later. The wait is what makes a single tap work at all: the game
	 * asks the camera and the command card whether a key is held once a frame, so a press and a release in the same
	 * frame would never be seen.
	 */
	private void tap(final RtsKeyBinding binding) {
		final List<Integer> mods = effectiveMods(binding);
		for (final Integer code : mods) {
			pressMod(code.intValue());
		}
		final int main = effectiveMain(binding);
		if (main != 0) {
			cancelPendingRelease(main);
		}
		fire(binding);
		if (main == 0) {
			// A lone modifier or a mouse click has nothing to keep down; the click has already gone out.
			releaseMods(mods);
			return;
		}
		final Runnable release = () -> {
			this.pendingRelease.remove(Integer.valueOf(main));
			this.heldKeys.remove(Integer.valueOf(main));
			this.router.releaseKey(main);
			releaseMods(mods);
		};
		this.pendingRelease.put(Integer.valueOf(main), release);
		postDelayed(release, minPressMs(binding));
	}

	/**
	 * A 长按 button: the first tap presses the key and leaves it down, lighting the button, and the second tap lets it
	 * go. A locked Shift keeps working for every other tap meanwhile, which is what a held key does on a keyboard.
	 */
	private void toggleLatch(final RtsKeyBinding binding) {
		if (RtsKeyBinding.isInstant(binding.action)) {
			// A click is over the moment it is made, so a lock on one would only leave the light on.
			tap(binding);
			return;
		}
		if (this.latchedKeys.remove(binding)) {
			letGo(binding);
		}
		else {
			this.latchedKeys.add(binding);
			holdDown(binding);
		}
		syncLatches();
	}

	private void holdDown(final RtsKeyBinding binding) {
		for (final Integer code : effectiveMods(binding)) {
			pressMod(code.intValue());
		}
		fire(binding);
	}

	private void letGo(final RtsKeyBinding binding) {
		final int main = effectiveMain(binding);
		if (main != 0) {
			cancelPendingRelease(main);
			this.heldKeys.remove(Integer.valueOf(main));
			this.router.releaseKey(main);
		}
		releaseMods(effectiveMods(binding));
	}

	/**
	 * The modifiers a button presses, including a button that is nothing but a modifier such as a lone Shift; a key
	 * set too, so it is not pressed twice when the action itself is Shift.
	 */
	private static List<Integer> effectiveMods(final RtsKeyBinding binding) {
		final List<Integer> mods = new ArrayList<>(binding.modifierCodes());
		if (RtsKeyBinding.isModifier(binding.action)) {
			final int code = RtsKeyBinding.modifierCode(binding.action);
			if ((code != 0) && !mods.contains(Integer.valueOf(code))) {
				mods.add(Integer.valueOf(code));
			}
		}
		return mods;
	}

	private static int effectiveMain(final RtsKeyBinding binding) {
		return RtsKeyBinding.isModifier(binding.action) ? 0 : binding.mainKeyCode();
	}

	private void releaseMods(final List<Integer> mods) {
		for (int i = mods.size() - 1; i >= 0; i--) {
			releaseModsOne(mods.get(i).intValue());
		}
	}

	/** Sends the action itself, without the modifiers the caller already pressed. */
	private void fire(final RtsKeyBinding binding) {
		final String action = binding.action;
		if (RtsKeyBinding.MOUSE_LEFT.equals(action)) {
			this.router.clickMouse(Input.Buttons.LEFT);
			return;
		}
		if (RtsKeyBinding.MOUSE_RIGHT.equals(action)) {
			this.router.clickMouse(Input.Buttons.RIGHT);
			return;
		}
		if (RtsKeyBinding.MOUSE_MIDDLE.equals(action)) {
			this.router.clickMouse(Input.Buttons.MIDDLE);
			return;
		}
		final int code = effectiveMain(binding);
		if (code == 0) {
			return;
		}
		this.router.pressKey(code);
		this.heldKeys.add(Integer.valueOf(code));
	}

	/** The engine looks at held keys once a frame, so even a quick tap keeps its key down for a moment. */
	private static int minPressMs(final RtsKeyBinding binding) {
		return RtsKeyBinding.isPanKey(binding.mainKeyCode()) ? PAN_PRESS_MS : TAP_PRESS_MS;
	}

	private void cancelPendingRelease(final int code) {
		final Runnable pending = this.pendingRelease.remove(Integer.valueOf(code));
		if (pending != null) {
			removeCallbacks(pending);
		}
	}

	/**
	 * Presses a modifier once. Two buttons that both carry Ctrl share it, so letting go of one does not lift the other,
	 * and a locked key keeps it down after every button that borrowed it has let go.
	 */
	private void pressMod(final int code) {
		final Integer key = Integer.valueOf(code);
		final Integer count = this.modRefs.get(key);
		final int next = (count == null) ? 1 : (count.intValue() + 1);
		this.modRefs.put(key, Integer.valueOf(next));
		if (next == 1) {
			VirtualModifiers.setHeld(code, true);
			this.router.pressKey(code);
		}
	}

	private void releaseModsOne(final int code) {
		final Integer key = Integer.valueOf(code);
		final Integer count = this.modRefs.get(key);
		if (count == null) {
			return;
		}
		final int next = count.intValue() - 1;
		if (next > 0) {
			this.modRefs.put(key, Integer.valueOf(next));
			return;
		}
		this.modRefs.remove(key);
		VirtualModifiers.setHeld(code, false);
		this.router.releaseKey(code);
	}

	/** Lights the keys that are locked, so the player can see what is still held. */
	private void syncLatches() {
		for (final RtsKeyView view : this.keyViews) {
			view.setLatched(this.latchedKeys.contains(view.binding()));
		}
		refreshLocks();
	}

	/** Shows what is still held on the panel, and marks the ball while anything is. */
	private void refreshLocks() {
		if (this.lockBox != null) {
			this.lockBox.setVisibility(this.latchedKeys.isEmpty() ? GONE : VISIBLE);
		}
		if (this.lockNames != null) {
			final StringBuilder names = new StringBuilder();
			for (final RtsKeyBinding key : this.latchedKeys) {
				if (names.length() > 0) {
					names.append('、');
				}
				names.append(key.displayLabel(this.state.rightButton()));
			}
			this.lockNames.setText(names.toString());
		}
		this.ball.invalidate();
	}

	/** Lets go of everything a finger or a lock was holding, so nothing stays down across a change. */
	void releaseAll() {
		for (final RtsKeyView view : this.keyViews) {
			view.disarmLongPress();
		}
		this.latchedKeys.clear();
		for (final Runnable pending : this.pendingRelease.values()) {
			removeCallbacks(pending);
		}
		this.pendingRelease.clear();
		for (final Integer code : this.modRefs.keySet()) {
			VirtualModifiers.setHeld(code.intValue(), false);
			this.router.releaseKey(code.intValue());
		}
		this.modRefs.clear();
		VirtualModifiers.setShiftHeld(false);
		for (final Integer code : this.heldKeys) {
			this.router.releaseKey(code.intValue());
		}
		this.heldKeys.clear();
		syncLatches();
	}

	// --------------------------------------------------------------- key layer

	void selectKey(final RtsKeyView view) {
		for (final RtsKeyView other : this.keyViews) {
			other.setChosen(other == view);
		}
		this.selectedKey = view;
		this.toolbar.setSelection(view != null);
	}

	void editKey(final RtsKeyView view) {
		selectKey(view);
		this.editor.bind(view.binding());
		positionEditor();
	}

	/**
	 * Brings the card back for the key that is still chosen. The card and the choice are separate on purpose: putting
	 * the card away is a way to see the layout, not a way to stop working on a key, and the toolbar's switch relies on
	 * the choice surviving it.
	 */
	void showEditor() {
		if (this.selectedKey == null) {
			return;
		}
		if (this.editor.getVisibility() != VISIBLE) {
			this.editor.bind(this.selectedKey.binding());
		}
		positionEditor();
	}

	/** Puts the card away and leaves the key chosen, so the same switch can bring it back. */
	void hideEditor() {
		if (this.editor.getVisibility() != VISIBLE) {
			return;
		}
		this.editor.unbind();
		syncToolbarState();
	}

	/**
	 * A tap on empty canvas is the other way out of the card, and the one everybody reaches for first. The card and the
	 * toolbar keep their own touches, so what arrives here is genuinely empty space; a press that travels is a drag
	 * across the grid and does nothing.
	 */
	@Override
	public boolean onTouchEvent(final MotionEvent event) {
		if (!this.editing) {
			return super.onTouchEvent(event);
		}
		switch (event.getActionMasked()) {
		case MotionEvent.ACTION_DOWN:
			this.blankDownX = event.getRawX();
			this.blankDownY = event.getRawY();
			return true;
		case MotionEvent.ACTION_UP:
			final float dx = event.getRawX() - this.blankDownX;
			final float dy = event.getRawY() - this.blankDownY;
			if ((dx * dx) + (dy * dy) < (px(10) * px(10))) {
				onBlankTap();
			}
			return true;
		default:
			return true;
		}
	}

	/** First tap puts the card away, a second one lets go of the key entirely. */
	private void onBlankTap() {
		if (this.editor.getVisibility() == VISIBLE) {
			hideEditor();
		}
		else if (this.selectedKey != null) {
			deselectKey();
		}
	}

	/** Redraws the button that wears this binding, after something other than the card changed it. */
	private void syncKeyView(final RtsKeyBinding binding) {
		final RtsKeyView view = viewOf(binding);
		if (view != null) {
			view.invalidate();
		}
	}

	/** Puts the editor away without leaving layout mode, so another key can be picked. */
	void deselectKey() {
		for (final RtsKeyView other : this.keyViews) {
			other.setChosen(false);
		}
		this.selectedKey = null;
		this.toolbar.setSelection(false);
		if (this.editor != null) {
			this.editor.unbind();
			this.toolbar.setPanelOpen(false, false);
		}
	}

	/** A button changed in the editor: it may have a new size, so it has to be placed again. */
	private void applyEditorChange() {
		final RtsKeyBinding key = this.editor.boundKey();
		if (key == null) {
			return;
		}
		for (final RtsKeyView view : this.keyViews) {
			if (view.binding() == key) {
				positionKey(view);
				view.invalidate();
			}
		}
		saveLayout();
	}

	private void deleteKey(final RtsKeyBinding key) {
		this.state.layout().remove(key);
		deselectKey();
		syncKeys();
		saveLayout();
	}

	private void duplicateKey(final RtsKeyBinding key) {
		final RtsKeyBinding copy = this.state.layout().duplicate(key);
		syncKeys();
		final RtsKeyView view = viewOf(copy);
		if (view != null) {
			selectKey(view);
			this.editor.bind(copy);
		}
		saveLayout();
	}

	private RtsKeyView viewOf(final RtsKeyBinding binding) {
		for (final RtsKeyView view : this.keyViews) {
			if (view.binding() == binding) {
				return view;
			}
		}
		return null;
	}

	/** Keeps the bar's two lit buttons in step with the card, wherever the card changed. */
	private void syncToolbarState() {
		final boolean card = this.editor.getVisibility() == VISIBLE;
		this.toolbar.setPanelOpen(card, card && this.editor.showsIcons());
	}

	private void positionEditor() {
		syncToolbarState();
		if (this.editor.getVisibility() != VISIBLE) {
			return;
		}
		final int width = Math.min(px(300), Math.round(screenWidth() * 0.46f));
		final int cap = Math.max(px(180), Math.round(screenHeight() * 0.84f));
		this.editor.setMaxHeight(cap);
		this.editor.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
				MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST));
		final int height = Math.min(cap, Math.max(px(120), this.editor.getMeasuredHeight()));

		// The card goes beside the key it edits, on whichever side has room: the default layer keeps its keys at the
		// edges, so the side facing the middle of the screen is the empty one.
		final RtsKeyView chosen = this.selectedKey;
		final float keyX = (chosen == null) ? (screenWidth() / 2f) : (chosen.binding().x * screenWidth());
		final float keyY = (chosen == null) ? (screenHeight() / 2f) : (chosen.binding().y * screenHeight());
		final float half = (chosen == null) ? 0 : (chosen.sizePx(this.density) / 2f);
		final int gap = px(12);
		final int margin = px(8);
		final int toolbarBottom = px(8) + Math.max(px(40), this.toolbar.getHeight()) + px(6);
		final int top = Math.round(Math.max(toolbarBottom,
				Math.min(screenHeight() - height - margin, keyY - (height / 2f))));

		// Four places are considered: hard against either edge, and just beside the key on either side. The one that
		// covers the fewest other keys wins, which keeps a card from hiding the very buttons being arranged.
		final int[] candidates = { margin, Math.round(screenWidth() - width - margin),
				Math.round(keyX + half + gap), Math.round(keyX - half - gap - width) };
		int bestLeft = margin;
		int bestScore = Integer.MAX_VALUE;
		for (final int candidate : candidates) {
			final int left = Math.round(Math.max(margin,
					Math.min(screenWidth() - width - margin, candidate)));
			final int covered = keysUnder(left, top, width, height);
			final int distance = Math.round(Math.abs(left - (keyX - (width / 2f))) / px(60));
			final int score = (covered * 100) + distance;
			if (score < bestScore) {
				bestScore = score;
				bestLeft = left;
			}
		}

		final LayoutParams params = (LayoutParams) this.editor.getLayoutParams();
		params.width = width;
		params.height = height;
		params.gravity = Gravity.TOP | Gravity.START;
		params.leftMargin = bestLeft;
		params.topMargin = top;
		this.editor.setLayoutParams(params);
	}

	/** How many keys the card would sit on top of, counted by their own boxes rather than their centres. */
	private int keysUnder(final int left, final int top, final int width, final int height) {
		int count = 0;
		for (final RtsKeyView view : this.keyViews) {
			if (view == this.selectedKey) {
				continue;
			}
			final float half = view.sizePx(this.density) / 2f;
			final float cx = view.binding().x * screenWidth();
			final float cy = view.binding().y * screenHeight();
			final boolean overlaps = (cx + half > (left - px(6))) && ((cx - half) < (left + width + px(6)))
					&& ((cy + half) > (top - px(6))) && ((cy - half) < (top + height + px(6)));
			if (overlaps) {
				count++;
			}
		}
		return count;
	}

	private void addKey() {
		final RtsKeyLayout layout = this.state.layout();
		final RtsKeyBinding key = new RtsKeyBinding("key-" + System.nanoTime(), "Q", RtsKeyBinding.KEY_PREFIX + "Q",
				0.5f, 0.5f, 46, false);
		layout.add(key);
		syncKeys();
		final RtsKeyView view = viewOf(key);
		if (view != null) {
			selectKey(view);
			this.editor.bind(key);
			positionEditor();
		}
		saveLayout();
	}

	void dragKey(final RtsKeyView view, final float rawX, final float rawY) {
		// The layer fills the window, so a pointer's raw place is its place in the layer; the game runs full screen.
		view.binding().x = rawX / screenWidth();
		view.binding().y = rawY / screenHeight();
		RtsKeyLayout.clamp(view.binding());
		positionKey(view);
	}

	/**
	 * Resizes a key by dragging one of its corners. The key stays centred where it is and grows both ways, which is what
	 * a corner handle promises; the size is kept to whole dp so the same layout looks the same on another screen.
	 */
	void resizeKey(final RtsKeyView view, final float rawX, final float rawY) {
		final float centerX = view.binding().x * screenWidth();
		final float centerY = view.binding().y * screenHeight();
		final float side = 2f * Math.max(Math.abs(rawX - centerX), Math.abs(rawY - centerY));
		// The same range the card's size slider offers, and no bigger than the nearest edge allows: a button that hangs
		// off the screen cannot be tapped, so growing into the edge stops rather than clips.
		final float toEdge = Math.min(Math.min(centerX, screenWidth() - centerX),
				Math.min(centerY, screenHeight() - centerY));
		final int ceiling = (int) Math.min(MAX_SIZE_DP, (toEdge * 2f) / this.density);
		final int wanted = Math.max(MIN_SIZE_DP, Math.min(ceiling, Math.round(side / this.density)));
		if (wanted == Math.round(view.binding().sizeDp)) {
			return;
		}
		view.binding().sizeDp = wanted;
		positionKey(view);
		if (this.editor.boundKey() == view.binding()) {
			this.editor.syncSize();
		}
		positionEditor();
	}

	/** The card's size slider runs from 55% to 220% of a 46dp key, so a corner drag stops where the slider does. */
	private static final int MIN_SIZE_DP = 25;
	private static final int MAX_SIZE_DP = 101;

	private void enterEditMode() {
		this.editing = true;
		this.selectedKey = null;
		closePanel();
		syncBallRing();
		// The ball would sit on the grid and cover keys; the bar carries the way out, so it is hidden here.
		this.ball.setVisibility(GONE);
		this.grid.setVisibility(VISIBLE);
		this.keyLayer.setVisibility(VISIBLE);
		this.toolbar.setVisibility(VISIBLE);
		this.toolbar.setSelection(false);
		this.toolbar.setPlanName(this.state.activeLayoutName());
		this.toolbar.setHistory(!this.undoHistory.isEmpty(), !this.redoHistory.isEmpty());
		this.keyViews.forEach(view -> view.setEditing(true));
		positionToolbar();
		refreshLocks();
	}

	private void leaveEditMode() {
		if (!this.editing) {
			return;
		}
		this.editing = false;
		this.toolbar.setVisibility(GONE);
		this.grid.setVisibility(GONE);
		this.ball.setVisibility(VISIBLE);
		syncBallRing();
		this.editor.unbind();
		for (final RtsKeyView view : this.keyViews) {
			view.setEditing(false);
		}
		if (this.selectedKey != null) {
			this.selectedKey.setChosen(false);
			this.selectedKey = null;
		}
		saveLayout();
		updateKeyLayerVisibility();
		positionBall();
	}


	// -------------------------------------------------------------------- ball

	/**
	 * The ball, drawn by hand rather than from a platform theme because it has to read over any part of any map: a
	 * dark disc that holds its own against snow and ash alike, a ring that says what state the overlay is in, and a
	 * mark that says which scheme is running without asking the player to remember a letter.
	 */
	private final class BallView extends View {
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final BlurMaskFilter blur;
		private final RectF oval = new RectF();

		BallView(final Context context) {
			super(context);
			setClickable(true);
			// A blurred shadow only comes out of a software canvas.
			setLayerType(LAYER_TYPE_SOFTWARE, null);
			this.blur = new BlurMaskFilter(px(4.5f), BlurMaskFilter.Blur.NORMAL);
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float cx = getWidth() / 2f;
			final float cy = getHeight() / 2f;
			final float radius = (px(BALL_DP) / 2f) - px(1.5f);
			final boolean held = isPressed();
			// Badges go on the side of the ball that faces into the screen, where they are not cut off by the edge.
			final float inward = RtsOverlay.this.ballX < 0.5f ? 1f : -1f;

			this.shadow.setMaskFilter(this.blur);
			this.shadow.setColor(held ? 0x99000000 : 0x5C000000);
			canvas.drawCircle(cx, cy + (radius * 0.12f), radius * 0.95f, this.shadow);
			this.shadow.setMaskFilter(null);

			this.paint.setStyle(Paint.Style.FILL);
			this.paint.setColor(0xF21D2629);
			canvas.drawCircle(cx, cy, radius, this.paint);

			this.paint.setStyle(Paint.Style.STROKE);
			this.paint.setStrokeCap(Paint.Cap.ROUND);
			// A thin light along the top edge, so the disc reads as raised rather than as a flat dot of colour.
			this.paint.setStrokeWidth(Math.max(1f, px(1)));
			this.paint.setColor(0x3DFFFFFF);
			final float light = radius - px(0.7f);
			this.oval.set(cx - light, cy - light, cx + light, cy + light);
			canvas.drawArc(this.oval, 200, 140, false, this.paint);

			final float stroke = radius * (held ? 0.17f : 0.085f);
			this.paint.setStrokeWidth(stroke);
			this.paint.setColor(RtsOverlay.this.ballRing);
			canvas.drawCircle(cx, cy, radius - (stroke / 2f) - px(0.75f), this.paint);

			// The mark and the bars cross over as the ball tucks. The alpha travels in the colour rather than on the
			// paint, because the icon drawing sets the colour itself and would put the alpha straight back.
			final float tuck = RtsOverlay.this.ballTuck;
			RtsIcons.glyph(canvas, this.paint, markName(), cx, cy, radius * 1.05f, withAlpha(TEXT, 1f - tuck));
			if (tuck > 0f) {
				// Tucked, the mark is mostly off the edge: two short bars stand in its place and say "pull me".
				final float grip = cx + (inward * radius * 0.42f);
				this.paint.setStrokeWidth(Math.max(2f, px(2)));
				this.paint.setColor(withAlpha(TEXT, tuck));
				for (int i = -1; i <= 1; i += 2) {
					final float x = grip + (i * radius * 0.17f);
					canvas.drawLine(x, cy - (radius * 0.42f), x, cy + (radius * 0.42f), this.paint);
				}
			}

			if (RtsOverlay.this.scheme == ControlScheme.RTS) {
				// Which mouse button a tap sends: the mouse is drawn with that button filled in, so the badge says
				// what it means without a colour having to be learned.
				final boolean right = RtsOverlay.this.state.rightButton();
				final float bx = cx + (inward * radius * 0.72f);
				final float by = cy - (radius * 0.72f);
				final float br = radius * 0.28f;
				final int color = right ? WARN : ACCENT;
				this.paint.setStyle(Paint.Style.FILL);
				this.paint.setColor(0xFF10191C);
				canvas.drawCircle(bx, by, br, this.paint);
				this.paint.setStyle(Paint.Style.STROKE);
				this.paint.setStrokeWidth(Math.max(1f, px(1)));
				this.paint.setColor(color);
				canvas.drawCircle(bx, by, br - (this.paint.getStrokeWidth() / 2f), this.paint);
				RtsIcons.draw(canvas, this.paint, right ? "mouseRight" : "mouseLeft", bx, by, br * 1.3f, color);
			}

			final int heldKeys = RtsOverlay.this.latchedKeys.size();
			if (heldKeys > 0) {
				// A key is still held: say so even with the panel closed, so a locked Shift is never a mystery.
				final float height = radius * 0.5f;
				final String count = String.valueOf(heldKeys);
				final float width = (height * 1.3f) + ((heldKeys > 1) ? (count.length() * height * 0.6f) : 0f);
				final float anchor = cx + (inward * radius * 0.98f);
				final float left = (inward > 0) ? (anchor - width) : anchor;
				final float top = cy + (radius * 0.44f);
				this.oval.set(left, top, left + width, top + height);
				this.paint.setStyle(Paint.Style.FILL);
				this.paint.setColor(WARN);
				canvas.drawRoundRect(this.oval, height / 2f, height / 2f, this.paint);
				RtsIcons.glyph(canvas, this.paint, "lock", left + (height * 0.62f), top + (height / 2f), height * 0.62f,
						0xFF10191C);
				if (heldKeys > 1) {
					this.paint.setStyle(Paint.Style.FILL);
					this.paint.setTextAlign(Paint.Align.CENTER);
					this.paint.setTypeface(Typeface.DEFAULT_BOLD);
					this.paint.setTextSize(height * 0.62f);
					this.paint.setColor(0xFF10191C);
					final float textX = left + (height * 1.3f) + ((width - (height * 1.3f)) / 2f);
					canvas.drawText(count, textX, top + (height / 2f) - ((this.paint.descent() + this.paint.ascent()) / 2f),
							this.paint);
					this.paint.setTypeface(Typeface.DEFAULT);
				}
			}
		}

		/** The mark in the middle, which names the scheme running. */
		private String markName() {
			switch (RtsOverlay.this.scheme) {
			case RTS:
				return "swords";
			case TOUCH:
				return "tap";
			default:
				return "mouse";
			}
		}
	}

	/** Moves the ring to the colour of the state the overlay is in, over a moment rather than between two frames. */
	private void syncBallRing() {
		final int target = (this.panelOpen || this.editing) ? WARN : ACCENT;
		if (target == this.ballRing) {
			return;
		}
		if (this.ballRingAnimator != null) {
			this.ballRingAnimator.cancel();
		}
		final ValueAnimator animator = ValueAnimator.ofArgb(this.ballRing, target);
		animator.setDuration(BALL_MOVE_MS);
		animator.addUpdateListener(animation -> {
			this.ballRing = (int) animation.getAnimatedValue();
			this.ball.invalidate();
		});
		this.ballRingAnimator = animator;
		animator.start();
	}

	private void handleBallTouch(final MotionEvent event) {
		switch (event.getActionMasked()) {
		case MotionEvent.ACTION_DOWN:
			this.ballDownRawX = event.getRawX();
			this.ballDownRawY = event.getRawY();
			this.ballStartX = this.ballX;
			this.ballStartY = this.ballY;
			this.ballMoved = false;
			this.draggingBall = false;
			removeCallbacks(this.collapseRunnable);
			// The ball answers the finger before anything has been decided about the gesture.
			scaleBall(0.92f, 70, new DecelerateInterpolator());
			break;
		case MotionEvent.ACTION_MOVE: {
			final float dx = event.getRawX() - this.ballDownRawX;
			final float dy = event.getRawY() - this.ballDownRawY;
			if (!this.draggingBall && ((Math.abs(dx) + Math.abs(dy)) > px(10))) {
				this.draggingBall = true;
				this.ballMoved = true;
				this.ball.setPressed(true);
				closePanel();
				if (this.collapsed) {
					// A half hidden ball would jump when grabbed; bring it out first and start the drag from there.
					setTucked(false, true);
					this.ballStartX = this.ballX;
					this.ballStartY = this.ballY;
					this.ballDownRawX = event.getRawX();
					this.ballDownRawY = event.getRawY();
				}
				// Carried, the ball stands a little larger than it rests, and its ring thickens with it.
				scaleBall(1.08f, 140, new OvershootInterpolator(1.4f));
				this.ball.invalidate();
			}
			if (this.draggingBall) {
				this.ballX = clamp01(((this.ballStartX * screenWidth()) + dx) / screenWidth());
				this.ballY = clamp01(((this.ballStartY * screenHeight()) + dy) / screenHeight());
				positionBall();
			}
			break;
		}
		case MotionEvent.ACTION_UP:
			this.ball.setPressed(false);
			scaleBall(1f, 180, new OvershootInterpolator(1.2f));
			this.ball.invalidate();
			if (this.draggingBall) {
				snapBall();
			}
			else if (this.collapsed) {
				expand();
			}
			else if (this.panelOpen) {
				closePanel();
			}
			else {
				openPanel();
			}
			this.draggingBall = false;
			break;
		case MotionEvent.ACTION_CANCEL:
			this.draggingBall = false;
			this.ball.setPressed(false);
			scaleBall(1f, 180, new OvershootInterpolator(1.2f));
			this.ball.invalidate();
			break;
		default:
			break;
		}
	}

	private void scaleBall(final float to, final long ms, final Interpolator curve) {
		this.ball.animate().scaleX(to).scaleY(to).setDuration(ms).setInterpolator(curve).start();
	}

	private static float clamp01(final float value) {
		return Math.max(0, Math.min(1, value));
	}

	/** The same colour at another opacity, on a scale from clear to solid. */
	private static int withAlpha(final int color, final float alpha) {
		return (color & 0x00FFFFFF) | (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24);
	}

	private void snapBall() {
		final float target = this.ballX < 0.5f ? 0.06f : 0.94f;
		final ValueAnimator animator = ValueAnimator.ofFloat(this.ballX, target);
		animator.setDuration(160);
		animator.addUpdateListener(animation -> {
			this.ballX = (float) animation.getAnimatedValue();
			positionBall();
		});
		animator.start();
		this.settings.setBall(target, this.ballY);
		scheduleCollapse();
	}

	private void scheduleCollapse() {
		removeCallbacks(this.collapseRunnable);
		if (!this.panelOpen && !this.editing) {
			postDelayed(this.collapseRunnable, COLLAPSE_DELAY_MS);
		}
	}

	private void collapse() {
		if (this.panelOpen || this.editing || this.draggingBall) {
			return;
		}
		setTucked(true, false);
	}

	private void expand() {
		setTucked(false, false);
	}

	/**
	 * Tucks the ball against the edge or brings it out.
	 *
	 * @param atOnce to land there in this frame, which is what a grab needs: a ball still sliding out from under the
	 *            finger would start the drag from the wrong place
	 */
	private void setTucked(final boolean tucked, final boolean atOnce) {
		this.collapsed = tucked;
		this.settings.setCollapsed(tucked);
		if (this.ballTuckAnimator != null) {
			this.ballTuckAnimator.cancel();
			this.ballTuckAnimator = null;
		}
		final float target = tucked ? 1f : 0f;
		if (atOnce || (target == this.ballTuck)) {
			this.ballTuck = target;
			positionBall();
			return;
		}
		final ValueAnimator animator = ValueAnimator.ofFloat(this.ballTuck, target);
		animator.setDuration(BALL_MOVE_MS);
		animator.addUpdateListener(animation -> {
			this.ballTuck = (float) animation.getAnimatedValue();
			positionBall();
		});
		this.ballTuckAnimator = animator;
		animator.start();
	}

	private void openPanel() {
		if (this.panelOpen || this.editing) {
			return;
		}
		this.panelOpen = true;
		expand();
		this.panelHolder.setVisibility(VISIBLE);
		this.panelHolder.setAlpha(0f);
		openPanelLayout();
		this.panelHolder.animate().alpha(1f).setDuration(140).start();
		syncBallRing();
		removeCallbacks(this.collapseRunnable);
	}

	private void closePanel() {
		if (!this.panelOpen) {
			return;
		}
		this.panelOpen = false;
		this.panelHolder.setVisibility(GONE);
		syncBallRing();
		scheduleCollapse();
	}

	// ------------------------------------------------------------ touch split

	/**
	 * Decides which pointer belongs to which layer and dispatches each part with a stream of its own. A mouse is left
	 * to the view hierarchy, as it was before.
	 *
	 * @return true when the event was handled here and must not go on to the activity's usual path
	 */
	boolean handleEvent(final MotionEvent event, final GameSink sink) {
		// A mouse is left to the view hierarchy. A finger and a synthetic touch that names no tool are both fingers;
		// the platform's own injection (and some ROMs) send TOOL_TYPE_UNKNOWN.
		final int tool = event.getToolType(0);
		if ((tool == MotionEvent.TOOL_TYPE_MOUSE) || (tool == MotionEvent.TOOL_TYPE_STYLUS)
				|| (tool == MotionEvent.TOOL_TYPE_ERASER)) {
			return false;
		}
		final int action = event.getActionMasked();
		if ((action == MotionEvent.ACTION_DOWN) || (action == MotionEvent.ACTION_POINTER_DOWN)) {
			final int index = event.getActionIndex();
			final int id = event.getPointerId(index);
			if (hitTest(event.getX(index), event.getY(index))) {
				this.overlayPointers.put(id, true);
			}
			else {
				this.overlayPointers.delete(id);
			}
		}
		if (this.overlayPointers.size() == 0) {
			return (sink != null) && sink.dispatch(event);
		}
		final int count = event.getPointerCount();
		final int[] overlay = new int[count];
		final int[] game = new int[count];
		int overlayCount = 0;
		int gameCount = 0;
		for (int i = 0; i < count; i++) {
			if (this.overlayPointers.get(event.getPointerId(i), false)) {
				overlay[overlayCount++] = i;
			}
			else {
				game[gameCount++] = i;
			}
		}
		boolean handled = false;
		final MotionEvent overlayEvent = subset(event, overlay, overlayCount);
		if (overlayEvent != null) {
			handled = super.dispatchTouchEvent(overlayEvent) || handled;
			overlayEvent.recycle();
		}
		final MotionEvent gameEvent = subset(event, game, gameCount);
		if (gameEvent != null) {
			handled = ((sink != null) && sink.dispatch(gameEvent)) || handled;
			gameEvent.recycle();
		}
		if ((action == MotionEvent.ACTION_UP) || (action == MotionEvent.ACTION_CANCEL)) {
			this.overlayPointers.clear();
		}
		else if (action == MotionEvent.ACTION_POINTER_UP) {
			this.overlayPointers.delete(event.getPointerId(event.getActionIndex()));
		}
		return handled || (overlayCount > 0);
	}

	private boolean hitTest(final float x, final float y) {
		if (this.editing) {
			// While the layout is being arranged the game takes no touches at all, so dragging a key never orders a unit.
			return true;
		}
		final float size = px(BALL_DP + (BALL_MARGIN_DP * 2));
		final float ballLeft = ballCenterX() - (size / 2f);
		final float ballTop = (this.ballY * screenHeight()) - (size / 2f);
		if ((x >= (ballLeft - px(6))) && (x <= (ballLeft + size + px(6))) && (y >= (ballTop - px(6)))
				&& (y <= (ballTop + size + px(6)))) {
			return true;
		}
		if (this.toolbar.getVisibility() == VISIBLE) {
			if ((x >= this.toolbar.getLeft()) && (x <= this.toolbar.getRight()) && (y >= this.toolbar.getTop())
					&& (y <= this.toolbar.getBottom())) {
				return true;
			}
		}
		if (this.panelOpen) {
			final View holder = this.panelHolder;
			if ((x >= holder.getLeft()) && (x <= (holder.getLeft() + holder.getWidth()))
					&& (y >= holder.getTop()) && (y <= (holder.getTop() + holder.getHeight()))) {
				return true;
			}
		}
		if (this.editor.getVisibility() == VISIBLE) {
			if ((x >= this.editor.getLeft()) && (x <= this.editor.getRight()) && (y >= this.editor.getTop())
					&& (y <= this.editor.getBottom())) {
				return true;
			}
		}
		if (this.keyLayer.getVisibility() == VISIBLE) {
			for (final RtsKeyView view : this.keyViews) {
				final float half = (view.sizePx(this.density) / 2f) + px(4);
				final float cx = view.binding().x * screenWidth();
				final float cy = view.binding().y * screenHeight();
				if ((x >= (cx - half)) && (x <= (cx + half)) && (y >= (cy - half)) && (y <= (cy + half))) {
					return true;
				}
			}
		}
		return false;
	}

	/** Builds an event holding only the given pointer indices, with the action turned into the right kind. */
	private static MotionEvent subset(final MotionEvent event, final int[] indices, final int count) {
		if (count == 0) {
			return null;
		}
		final int action = event.getActionMasked();
		final int actionIndex = event.getActionIndex();
		int newAction;
		int newIndex = -1;
		for (int i = 0; i < count; i++) {
			if (indices[i] == actionIndex) {
				newIndex = i;
			}
		}
		switch (action) {
		case MotionEvent.ACTION_DOWN:
			newAction = MotionEvent.ACTION_DOWN;
			break;
		case MotionEvent.ACTION_UP:
			newAction = MotionEvent.ACTION_UP;
			break;
		case MotionEvent.ACTION_MOVE:
			newAction = MotionEvent.ACTION_MOVE;
			break;
		case MotionEvent.ACTION_CANCEL:
			newAction = MotionEvent.ACTION_CANCEL;
			break;
		case MotionEvent.ACTION_POINTER_DOWN:
		case MotionEvent.ACTION_POINTER_UP:
			if (newIndex >= 0) {
				newAction = action;
			}
			else {
				// The pointer that changed is not in this part: the rest merely moved.
				newAction = MotionEvent.ACTION_MOVE;
				newIndex = 0;
			}
			break;
		default:
			return null;
		}
		if (count == 1) {
			// A stream of one pointer starts and ends with DOWN and UP; a view would wait forever for them otherwise.
			if (newAction == MotionEvent.ACTION_POINTER_DOWN) {
				newAction = MotionEvent.ACTION_DOWN;
			}
			else if (newAction == MotionEvent.ACTION_POINTER_UP) {
				newAction = MotionEvent.ACTION_UP;
			}
			newIndex = -1;
		}
		if ((newAction == MotionEvent.ACTION_POINTER_DOWN) || (newAction == MotionEvent.ACTION_POINTER_UP)) {
			newAction |= newIndex << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
		}
		final MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
		final MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
		for (int i = 0; i < count; i++) {
			final int source = indices[i];
			properties[i] = new MotionEvent.PointerProperties();
			event.getPointerProperties(source, properties[i]);
			coords[i] = new MotionEvent.PointerCoords();
			event.getPointerCoords(source, coords[i]);
		}
		return MotionEvent.obtain(event.getDownTime(), event.getEventTime(), newAction, count, properties, coords,
				event.getMetaState(), event.getButtonState(), event.getXPrecision(), event.getYPrecision(),
				event.getDeviceId(), event.getEdgeFlags(), event.getSource(), event.getFlags());
	}

	// ------------------------------------------------------------------- panel

	private void buildPanel() {
		this.lockBox = null;
		this.lockNames = null;
		this.panel.removeAllViews();
		final TextView title = new TextView(getContext());
		title.setText("RTS 控制台");
		title.setTextColor(TEXT);
		title.setTextSize(16);
		title.setTypeface(Typeface.DEFAULT_BOLD);
		this.panel.addView(title);

		final TextView hint = new TextView(getContext());
		hint.setText("对局内随时切换，无需重开");
		hint.setTextColor(TEXT_DIM);
		hint.setTextSize(11);
		this.panel.addView(hint);

		this.panel.addView(space(10));
		this.panel.addView(section("控制方案"));
		final LinearLayout segments = new LinearLayout(getContext());
		segments.setOrientation(LinearLayout.HORIZONTAL);
		final String[] names = { "原生键鼠", "原生触控", "RTS" };
		for (int i = 0; i < names.length; i++) {
			final ControlScheme target = ControlScheme.values()[i];
			final TextView segment = chip(names[i], false);
			segment.setGravity(Gravity.CENTER);
			segment.setTag("segment:" + target.name());
			segment.setOnClickListener(v -> chooseScheme(target));
			final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
					ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
			if (i > 0) {
				params.leftMargin = px(4);
			}
			segments.addView(segment, params);
		}
		this.panel.addView(segments);

		this.panel.addView(space(12));
		this.panel.addView(section("鼠标单击"));
		this.panel.addView(mouseRow());

		this.lockBox = buildLockBox();
		this.panel.addView(this.lockBox);

		this.panel.addView(space(12));
		this.panel.addView(section("原生控件（RTS 专属）"));
		this.panel.addView(toggleRow("隐藏原生编队条", !this.state.groupBarVisible(), hidden -> {
			this.state.setGroupBarVisible(!hidden);
			this.listener.onStateChanged();
			scheduleSave();
		}));
		this.panel.addView(toggleRow("隐藏原生 Shift 键", !this.state.shiftVisible(), hidden -> {
			this.state.setShiftVisible(!hidden);
			this.listener.onStateChanged();
			scheduleSave();
		}));

		this.panel.addView(space(12));
		this.panel.addView(section("自定义按键层"));
		this.panel.addView(toggleRow("显示按键层", this.state.keyLayerVisible(), value -> {
			this.state.setKeyLayerVisible(value);
			updateKeyLayerVisibility();
			scheduleSave();
		}));
		this.panel.addView(layoutRow());
		this.panel.addView(buttonRow("编辑按键布局", true, v -> enterEditMode()));

		this.panel.addView(space(12));
		this.panel.addView(section("手感调节 · 拖动即时生效"));
		this.panel.addView(sliderRow("滑屏速度", RtsOverlayState.MIN_PAN_SPEED, RtsOverlayState.MAX_PAN_SPEED,
				this.state.panSpeed(), "%.2f×", value -> {
					this.state.setPanSpeed(value);
					scheduleSave();
				}));
		this.panel.addView(sliderRow("框选长按", RtsOverlayState.MIN_BOX_HOLD_MS, RtsOverlayState.MAX_BOX_HOLD_MS,
				this.state.boxHoldMs(), "%d ms", value -> {
					this.state.setBoxHoldMs(Math.round(value));
					scheduleSave();
				}));
		this.panel.addView(sliderRow("视野缩放", RtsOverlayState.MIN_VIEW_ZOOM, RtsOverlayState.MAX_VIEW_ZOOM,
				this.state.viewZoom(), "%.2f×", value -> {
					this.state.setViewZoom(value);
					scheduleSave();
				}));
		final TextView zoomNote = new TextView(getContext());
		zoomNote.setText("数值越大镜头拉得越远，看到的地图越多；1.00× 是地图原本的视野");
		zoomNote.setTextColor(TEXT_DIM);
		zoomNote.setTextSize(10);
		this.panel.addView(zoomNote);

		this.panel.addView(space(12));
		this.panel.addView(section("画面"));
		this.panel.addView(choicesRow("画面比例", RtsOverlayState.ASPECT_NAMES, this.state.aspect(), choice -> {
			this.state.setAspect(choice);
			scheduleSave();
			rebuildPanel();
		}));
		this.panel.addView(choicesRow("渲染分辨率", new String[] { "100%", "85%", "75%", "60%", "50%" }, renderScaleChoice(),
				choice -> {
					this.state.setRenderScalePercent(RtsOverlayState.RENDER_SCALES[choice]);
					scheduleSave();
					rebuildPanel();
				}));

		this.panel.addView(space(12));
		this.panel.addView(section("震动"));
		this.panel.addView(choicesRow("按键震动", new String[] { "关", "轻", "中", "强" }, this.state.hapticLevel(),
				choice -> {
					this.state.setHapticLevel(choice);
					this.haptics.tap(choice);
					scheduleSave();
					rebuildPanel();
				}));

		this.panel.addView(space(12));
		this.panel.addView(section("方案导入导出"));
		final LinearLayout exportRow = new LinearLayout(getContext());
		exportRow.setOrientation(LinearLayout.HORIZONTAL);
		exportRow.setPadding(0, px(6), 0, px(4));
		exportRow.addView(chip("导出当前", false), weight(1f));
		exportRow.addView(chip("导出全部", false), weight(1f));
		exportRow.addView(chip("导入", true), weight(1f));
		final TextView exportOne = (TextView) exportRow.getChildAt(0);
		final TextView exportAll = (TextView) exportRow.getChildAt(1);
		final TextView importOne = (TextView) exportRow.getChildAt(2);
		exportOne.setOnClickListener(v -> exportLayouts(false));
		exportAll.setOnClickListener(v -> exportLayouts(true));
		importOne.setOnClickListener(v -> showImportDialog());
		this.panel.addView(exportRow);
		final TextView transferNote = new TextView(getContext());
		transferNote.setText("导出的文件在 Download/Warsmash/rts，也会复制到剪贴板");
		transferNote.setTextColor(TEXT_DIM);
		transferNote.setTextSize(10);
		this.panel.addView(transferNote);

		this.panel.addView(buttonRow("恢复默认", false, v -> resetTuning()));

		this.panel.addView(space(6));
		final TextView footer = new TextView(getContext());
		footer.setText("拖动悬浮球可移动位置 · 3 秒无操作自动贴边");
		footer.setTextColor(TEXT_DIM);
		footer.setTextSize(10);
		this.panel.addView(footer);
		refreshSegments();
		refreshMouseRow();
		refreshLocks();
	}

	/** The keys that stay down, with one button to let all of them go: a lock must never be hard to undo. */
	private LinearLayout buildLockBox() {
		final LinearLayout box = new LinearLayout(getContext());
		box.setOrientation(LinearLayout.VERTICAL);
		box.addView(space(12));
		box.addView(section("已锁定按键"));
		final LinearLayout row = new LinearLayout(getContext());
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(0, px(4), 0, px(4));
		this.lockNames = new TextView(getContext());
		this.lockNames.setTextColor(WARN);
		this.lockNames.setTextSize(12);
		this.lockNames.setSingleLine(true);
		row.addView(this.lockNames, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		final TextView release = chip("全部解锁", false);
		release.setOnClickListener(v -> releaseAll());
		row.addView(release);
		box.addView(row);
		return box;
	}

	private LinearLayout mouseRow() {
		final LinearLayout row = new LinearLayout(getContext());
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(0, px(4), 0, px(4));
		final TextView name = new TextView(getContext());
		name.setText("下一次世界单击");
		name.setTextColor(TEXT);
		name.setTextSize(13);
		row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		final TextView chip = chip("L", false);
		chip.setOnClickListener(v -> {
			this.state.toggleRightButton();
			refreshKeyLabels();
		});
		this.mouseChip = chip;
		row.addView(chip);
		return row;
	}

	private void refreshMouseRow() {
		if (this.mouseChip == null) {
			return;
		}
		final boolean right = this.state.rightButton();
		this.mouseChip.setText(right ? "右键 R" : "左键 L");
		this.mouseChip.setTextColor(right ? 0xFF3A1B08 : 0xFF06181A);
		this.mouseChip.setBackground(rounded(right ? WARN : ACCENT, 0, 10, 1));
	}

	private void chooseScheme(final ControlScheme target) {
		if (target == this.scheme) {
			return;
		}
		releaseAll();
		this.scheme = target;
		this.settings.setScheme(target);
		this.listener.onSchemeChanged(target);
		applyScheme(target);
		closePanel();
		final String name = target == ControlScheme.RTS ? "RTS 模式"
				: target == ControlScheme.TOUCH ? "原生触控" : "原生键鼠";
		hint("已切换 " + name);
	}

	private void refreshSegments() {
		for (int i = 0; i < this.panel.getChildCount(); i++) {
			final View child = this.panel.getChildAt(i);
			if (!(child instanceof LinearLayout)) {
				continue;
			}
			final LinearLayout row = (LinearLayout) child;
			for (int j = 0; j < row.getChildCount(); j++) {
				final View item = row.getChildAt(j);
				final Object tag = item.getTag();
				if ((tag instanceof String) && ((String) tag).startsWith("segment:")) {
					styleChip((TextView) item, ((String) tag).endsWith(this.scheme.name()));
				}
			}
		}
	}

	private void resetTuning() {
		this.state.setPanSpeed(1f);
		this.state.setBoxHoldMs(260);
		this.state.setViewZoom(1f);
		scheduleSave();
		buildPanel();
		openPanelLayout();
	}

	private LinearLayout layoutRow() {
		final LinearLayout row = new LinearLayout(getContext());
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(0, px(6), 0, px(6));
		final TextView name = new TextView(getContext());
		name.setText("当前布局");
		name.setTextColor(TEXT);
		name.setTextSize(13);
		row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		final TextView value = new TextView(getContext());
		value.setText(this.state.activeLayoutName() + "  ›");
		value.setTextColor(ACCENT);
		value.setTextSize(13);
		row.addView(value);
		row.setOnClickListener(v -> showLayoutDialog());
		return row;
	}

	private LinearLayout.LayoutParams weight(final float value) {
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
				ViewGroup.LayoutParams.WRAP_CONTENT, value);
		params.rightMargin = px(3);
		return params;
	}

	private int renderScaleChoice() {
		for (int i = 0; i < RtsOverlayState.RENDER_SCALES.length; i++) {
			if (RtsOverlayState.RENDER_SCALES[i] == this.state.renderScalePercent()) {
				return i;
			}
		}
		return 0;
	}

	/** A label and a row of choices that takes effect as soon as one is tapped; the panel is rebuilt to show it. */
	private LinearLayout choicesRow(final String label, final String[] names, final int selected,
			final IntSink sink) {
		final LinearLayout row = new LinearLayout(getContext());
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(0, px(6), 0, px(6));
		final TextView name = new TextView(getContext());
		name.setText(label);
		name.setTextColor(TEXT);
		name.setTextSize(13);
		row.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT));
		// The choices scroll sideways rather than shrinking: five small chips and a label do not fit a narrow panel.
		final android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(getContext());
		scroll.setHorizontalScrollBarEnabled(false);
		final LinearLayout chips = new LinearLayout(getContext());
		chips.setOrientation(LinearLayout.HORIZONTAL);
		for (int i = 0; i < names.length; i++) {
			final int choice = i;
			final TextView chip = chip(names[i], i == selected);
			chip.setTextSize(11);
			chip.setPadding(px(8), px(5), px(8), px(5));
			chip.setOnClickListener(v -> sink.accept(choice));
			final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			params.leftMargin = px(3);
			chips.addView(chip, params);
		}
		scroll.addView(chips, new android.widget.HorizontalScrollView.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		row.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		return row;
	}

	private interface IntSink {
		void accept(int choice);
	}

	private void rebuildPanel() {
		buildPanel();
		if (this.panelOpen) {
			openPanelLayout();
		}
	}

	// ----------------------------------------------------------- transfer

	/** Writes the layout in force, or every layout, to Download/Warsmash/rts and offers to send it. */
	private void exportLayouts(final boolean all) {
		final String json = this.state.book().toJson(all);
		final String name = all ? "全部方案" : this.state.activeLayoutName();
		final String fileName = RtsLayoutTransfer.fileName(name, all ? "all" : "one");
		try {
			final RtsLayoutTransfer.Export export = RtsLayoutTransfer.write(getContext(), json, fileName);
			RtsLayoutTransfer.copyToClipboard(getContext(), json);
			RtsLayoutTransfer.share(getContext(), export);
			hint("已导出 " + export.location);
		}
		catch (final java.io.IOException e) {
			hint("导出失败：" + e.getMessage());
		}
	}

	/** Asks where the file is: the picker, the clipboard, or nothing. */
	private void showImportDialog() {
		RtsDialog.create(getContext()).title("导入按键方案").message("方案会作为新的一套加入，不会覆盖已有的。")
				.action("从文件选择", true, this::pickImportFile)
				.action("从剪贴板粘贴", false,
						() -> importText(RtsLayoutTransfer.fromClipboard(getContext()), "剪贴板"))
				.action("取消", false, null)
				.show();
	}

	private void pickImportFile() {
		final Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
		pick.addCategory(Intent.CATEGORY_OPENABLE);
		pick.setType("*/*");
		pick.putExtra(Intent.EXTRA_MIME_TYPES, RtsLayoutTransfer.MIME_FILTER);
		if (!(getContext() instanceof Activity)) {
			hint("这个界面不能打开文件选择器");
			return;
		}
		try {
			((Activity) getContext()).startActivityForResult(pick, RtsOverlay.REQUEST_IMPORT_FILE);
		}
		catch (final RuntimeException e) {
			hint("没有可用的文件选择器");
		}
	}

	/** Adds every layout in the text, keeping the ones already here. */
	void importText(final String text, final String source) {
		if ((text == null) || text.trim().isEmpty()) {
			hint("没有可导入的内容（" + source + "）");
			return;
		}
		final int added = this.state.book().importText(text);
		if (added <= 0) {
			hint("这段内容里没有可用的方案（" + source + "）");
			return;
		}
		this.settings.saveBook(this.state.book());
		syncKeys();
		refreshPlanChip();
		rebuildPanel();
		hint("已导入 " + added + " 个方案（" + source + "）");
	}

	/** Called when the player returns from the file picker or the gallery. */
	void onActivityResultFromHost(final int requestCode, final Intent data) {
		if (requestCode == REQUEST_IMPORT_FILE) {
			final Uri uri = (data == null) ? null : data.getData();
			if (uri == null) {
				return;
			}
			try {
				importText(RtsLayoutTransfer.read(getContext(), uri), "文件");
			}
			catch (final java.io.IOException e) {
				hint("读取失败：" + e.getMessage());
			}
			return;
		}
		if (requestCode == REQUEST_PICK_IMAGE) {
			importImages(imagesOf(data));
		}
	}

	/** Every picture the gallery answered with, whether one was picked or several. */
	private static java.util.List<Uri> imagesOf(final Intent data) {
		final java.util.List<Uri> uris = new java.util.ArrayList<>();
		if (data == null) {
			return uris;
		}
		final android.content.ClipData clip = data.getClipData();
		if (clip != null) {
			for (int i = 0; i < clip.getItemCount(); i++) {
				final Uri uri = clip.getItemAt(i).getUri();
				if (uri != null) {
					uris.add(uri);
				}
			}
		}
		else if (data.getData() != null) {
			uris.add(data.getData());
		}
		return uris;
	}

	/**
	 * Copies the pictures into the app's own folder and puts the first one on the key. The rest only join the library:
	 * a key has one picture per state, so a handful chosen at once is a handful saved for the next keys.
	 */
	private void importImages(final java.util.List<Uri> uris) {
		final RtsKeyBinding key = this.pendingIconKey;
		final int slot = this.pendingIconSlot;
		this.pendingIconKey = null;
		if (uris.isEmpty()) {
			return;
		}
		String assigned = null;
		for (int i = 0; i < uris.size(); i++) {
			final String icon = storeImage(uris.get(i));
			if ((i == 0) && (icon != null)) {
				assigned = icon;
			}
		}
		if (assigned == null) {
			return;
		}
		if (key != null) {
			if ((slot == 1) && key.swapsMouseButtons()) {
				key.iconAlt = assigned;
			}
			else {
				key.icon = assigned;
			}
			key.textMode = RtsKeyBinding.TextMode.ICON;
			if (this.editor.boundKey() == key) {
				// The page was open when the gallery was, so it is still open when the player comes back.
				this.editor.refreshIcons();
			}
			applyEditorChange();
		}
		hint(uris.size() > 1 ? ("已导入 " + uris.size() + " 张，第一张已换上") : "已换上自定义图片");
	}

	/** Copies one picture into the app's own folder, so the layout keeps working after the gallery changes. */
	private String storeImage(final Uri uri) {
		final String name = "img-" + System.nanoTime() + ".png";
		final java.io.File target = new java.io.File(RtsIcons.folder(getContext()), name);
		try (java.io.InputStream in = getContext().getContentResolver().openInputStream(uri);
				java.io.OutputStream out = new java.io.FileOutputStream(target)) {
			if (in == null) {
				throw new java.io.IOException("打不开这张图片");
			}
			final byte[] buffer = new byte[8192];
			int read;
			while ((read = in.read(buffer)) > 0) {
				out.write(buffer, 0, read);
			}
		}
		catch (final java.io.IOException | RuntimeException e) {
			hint("图片没有保存：" + e.getMessage());
			return null;
		}
		RtsIcons.forget(target.getAbsolutePath());
		return "file:" + name;
	}

	private void pickImage() {
		final Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
		pick.addCategory(Intent.CATEGORY_OPENABLE);
		pick.setType("image/*");
		// Several at once, so a player filling a dozen keys does not visit the gallery a dozen times.
		pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
		if (!(getContext() instanceof Activity)) {
			hint("这个界面不能打开相册");
			return;
		}
		try {
			((Activity) getContext()).startActivityForResult(pick, RtsOverlay.REQUEST_PICK_IMAGE);
		}
		catch (final RuntimeException e) {
			hint("没有可用的相册");
		}
	}

	// -------------------------------------------------------------- icons

	/** Removes one of the player's pictures and takes it off every key that wore it. */
	private void deleteIcon(final String icon) {
		if (!RtsIcons.delete(getContext(), icon)) {
			hint("这个图标已经不在了");
			return;
		}
		for (final RtsKeyBinding key : this.state.layout().keys()) {
			boolean touched = false;
			if (icon.equals(key.icon)) {
				key.icon = "";
				touched = true;
			}
			if (icon.equals(key.iconAlt)) {
				key.iconAlt = "";
				touched = true;
			}
			if (touched) {
				syncKeyView(key);
			}
		}
		if (this.editor.bound()) {
			this.editor.refreshIcons();
		}
		// Saved directly: the card may be put away, in which case nothing is bound and the usual path would skip it.
		saveLayout();
		hint("图标已删除");
	}

	/** Called by the editor after it opens or closes its appearance rows, so the panel is measured again. */
	void editorGrew() {
		positionEditor();
	}

	// ------------------------------------------------------------ layout schemes

	/** The dialogs that choose, save, rename, copy and delete the layout schemes. */
	private final RtsLayoutDialogs.Host layoutHost = new RtsLayoutDialogs.Host() {
		@Override
		public RtsLayoutBook book() {
			return RtsOverlay.this.state.book();
		}

		@Override
		public void selectLayout(final String id) {
			RtsOverlay.this.selectLayout(id);
		}

		@Override
		public void layoutChanged() {
			RtsOverlay.this.settings.saveBook(RtsOverlay.this.state.book());
			RtsOverlay.this.refreshPlanChip();
			RtsOverlay.this.buildPanel();
			if (RtsOverlay.this.panelOpen) {
				RtsOverlay.this.openPanelLayout();
			}
		}

		@Override
		public void say(final String text) {
			RtsOverlay.this.hint(text);
		}
	};

	void showLayoutDialog() {
		RtsLayoutDialogs.showList(getContext(), this.layoutHost);
	}

	/** Switches the layout in force, letting go of every key first so nothing stays held across the change. */
	private void selectLayout(final String id) {
		if (id.equals(this.state.book().activeId())) {
			deselectKey();
			return;
		}
		releaseAll();
		deselectKey();
		if (!this.state.selectLayout(id)) {
			return;
		}
		syncKeys();
		forgetHistory();
		this.settings.saveBook(this.state.book());
		refreshPlanChip();
		buildPanel();
		if (this.panelOpen) {
			openPanelLayout();
		}
		hint("已切换布局：" + this.state.activeLayoutName());
	}

	private void refreshPlanChip() {
		if (this.toolbar != null) {
			this.toolbar.setPlanName(this.state.activeLayoutName());
		}
	}

	private LinearLayout toggleRow(final String label, final boolean on, final BoolSink sink) {
		final LinearLayout row = new LinearLayout(getContext());
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(0, px(6), 0, px(6));
		final TextView name = new TextView(getContext());
		name.setText(label);
		name.setTextColor(TEXT);
		name.setTextSize(13);
		row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		final ToggleChip toggle = new ToggleChip(getContext());
		toggle.setPadding(px(12), px(6), px(12), px(6));
		toggle.setTextSize(12);
		toggle.setGravity(Gravity.CENTER);
		toggle.setValue(on);
		toggle.setOnClickListener(v -> {
			toggle.setValue(!toggle.value);
			sink.accept(toggle.value);
		});
		row.addView(toggle);
		return row;
	}

	private LinearLayout sliderRow(final String label, final float min, final float max, final float value,
			final String format, final FloatSink sink) {
		final LinearLayout group = new LinearLayout(getContext());
		group.setOrientation(LinearLayout.VERTICAL);
		group.setPadding(0, px(8), 0, px(2));

		final LinearLayout top = new LinearLayout(getContext());
		top.setOrientation(LinearLayout.HORIZONTAL);
		final TextView name = new TextView(getContext());
		name.setText(label);
		name.setTextColor(TEXT);
		name.setTextSize(13);
		top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		final TextView readout = new TextView(getContext());
		readout.setTextColor(ACCENT);
		readout.setTextSize(13);
		readout.setText(formatValue(value, format));
		top.addView(readout);
		group.addView(top);

		final SeekBar bar = new SeekBar(getContext());
		bar.setMax(100);
		bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
		bar.setThumbTintList(ColorStateList.valueOf(ACCENT));
		bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
		bar.setProgress(Math.round(((value - min) / (max - min)) * 100));
		bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
			@Override
			public void onProgressChanged(final SeekBar seekBar, final int progress, final boolean fromUser) {
				final float next = min + (((max - min) * progress) / 100f);
				readout.setText(formatValue(next, format));
				if (fromUser) {
					sink.accept(next);
				}
			}

			@Override
			public void onStartTrackingTouch(final SeekBar seekBar) {
				removeCallbacks(RtsOverlay.this.saveSettings);
			}

			@Override
			public void onStopTrackingTouch(final SeekBar seekBar) {
				scheduleSave();
			}
		});
		group.addView(bar);
		return group;
	}

	private static String formatValue(final float value, final String format) {
		if ("%d ms".equals(format)) {
			return String.format(Locale.ROOT, format, Math.round(value));
		}
		return String.format(Locale.ROOT, format, value);
	}

	private LinearLayout buttonRow(final String label, final boolean primary, final OnClickListener click) {
		final TextView button = chip(label, primary);
		button.setGravity(Gravity.CENTER);
		button.setOnClickListener(click);
		final LinearLayout row = new LinearLayout(getContext());
		row.setOrientation(LinearLayout.HORIZONTAL);
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
				ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
		params.topMargin = px(6);
		row.addView(button, params);
		return row;
	}

	private TextView section(final String text) {
		final TextView view = new TextView(getContext());
		view.setText(text);
		view.setTextColor(TEXT_DIM);
		view.setTextSize(11);
		view.setPadding(0, px(2), 0, px(2));
		return view;
	}

	private View space(final int dp) {
		final View view = new View(getContext());
		view.setLayoutParams(new LinearLayout.LayoutParams(1, px(dp)));
		return view;
	}

	private TextView chip(final String text, final boolean selected) {
		final TextView view = new TextView(getContext());
		view.setText(text);
		view.setTextSize(13);
		view.setPadding(px(12), px(7), px(12), px(7));
		styleChip(view, selected);
		return view;
	}

	private void styleChip(final TextView view, final boolean selected) {
		view.setTextColor(selected ? 0xFF06181A : TEXT);
		view.setBackground(rounded(selected ? ACCENT : 0x22FFFFFF, selected ? 0 : 0x33FFFFFF, 10, 1));
	}

	/** A line of feedback in the layer's own colours, in place of the system toast that would pop up white. */
	void hint(final String text) {
		if (!isAttachedToWindow()) {
			return;
		}
		if (this.hintView != null) {
			removeView(this.hintView);
		}
		final TextView view = new TextView(getContext());
		view.setText(text);
		view.setTextColor(ACCENT);
		view.setTextSize(12);
		view.setPadding(px(14), px(8), px(14), px(8));
		view.setBackground(rounded(0xE6141C1F, 0x772FD8CB, 14, 1));
		final LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
		params.topMargin = px(26);
		addView(view, params);
		view.animate().alpha(0f).setStartDelay(1200).setDuration(420).withEndAction(() -> removeView(view)).start();
		this.hintView = view;
	}

	private GradientDrawable rounded(final int fill, final int stroke, final int radiusDp, final int strokeDp) {
		final GradientDrawable drawable = new GradientDrawable();
		drawable.setColor(fill);
		drawable.setCornerRadius(px(radiusDp));
		if (stroke != 0) {
			drawable.setStroke(Math.max(1, px(strokeDp)), stroke);
		}
		return drawable;
	}

	/** A switch the panel draws itself: the theme's own switch would look foreign on the game surface. */
	private final class ToggleChip extends TextView {
		private boolean value;

		ToggleChip(final Context context) {
			super(context);
		}

		void setValue(final boolean value) {
			this.value = value;
			setText(value ? "开" : "关");
			setTextColor(value ? 0xFF06181A : TEXT_DIM);
			setBackground(rounded(value ? ACCENT : 0x22FFFFFF, value ? 0 : 0x33FFFFFF, 10, 1));
		}
	}

	private static final class MaxHeightScrollView extends ScrollView {
		private int maxHeight;

		MaxHeightScrollView(final Context context) {
			super(context);
		}

		void setMaxHeight(final int maxHeight) {
			this.maxHeight = maxHeight;
		}

		@Override
		protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
			final int capped = this.maxHeight > 0
					? MeasureSpec.makeMeasureSpec(this.maxHeight, MeasureSpec.AT_MOST)
					: heightMeasureSpec;
			super.onMeasure(widthMeasureSpec, capped);
		}
	}
}
