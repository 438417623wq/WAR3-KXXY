package com.etheller.warsmash.android;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.RtsOverlayState;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchSettings;

/**
 * Glue between the game activity and the RTS floating layer: builds the router, installs the overlay as a view of the
 * activity, feeds it the touches that belong to the layer and hands the other fingers to the engine as pointer
 * events. The layer is drawn only while a map is on screen, so the menus keep their plain pointer.
 * <p>
 * Nothing here needs the overlay or accessibility permission: the view is a child of this activity, so it goes away
 * with the game and cannot take a touch that belongs to another app.
 */
public final class RtsOverlayHost {
	private static final String TAG = "War3RtsOverlay";

	private final Activity activity;
	private RtsOverlay overlay;
	private RtsOverlaySettings settings;
	private TouchInputRouter router;
	private boolean installed;
	private boolean inGame;
	private boolean loopRunning;
	private float scaleX = 1f;
	private float scaleY = 1f;

	/** The screen pixel size the layer was last told about, so a rotation or a resize re-applies the layout once. */
	private int lastWidth = -1;
	private int lastHeight = -1;

	public RtsOverlayHost(final Activity activity) {
		this.activity = activity;
	}

	/** Builds the layer and puts it over the game surface. Safe to call once, after the libGDX application exists. */
	public void install() {
		if (this.installed) {
			return;
		}
		this.settings = new RtsOverlaySettings(this.activity);
		this.settings.loadInto(RtsOverlayState.get());
		// Every game starts on the left button, so a right click is never sent by surprise.
		RtsOverlayState.get().setRightButton(false);

		final float density = this.activity.getResources().getDisplayMetrics().density;
		final TouchSettings touch = TouchSettings.defaults(density, ControlScheme.RTS);
		final boolean debug = System.getProperty("warsmash.diag.touch") != null;
		this.router = new TouchInputRouter(touch, SystemClock::uptimeMillis, debug);
		TouchInputRouter.install(this.router);

		final ControlScheme scheme = this.settings.scheme(ControlScheme.RTS);
		this.router.setScheme(scheme);

		final RtsOverlay layer = new RtsOverlay(this.activity, this.router, this.settings, new RtsOverlay.Listener() {
			@Override
			public void onSchemeChanged(final ControlScheme chosen) {
				RtsOverlayHost.this.router.setScheme(chosen);
				RtsOverlayHost.this.settings.setScheme(chosen);
			}

			@Override
			public void onStateChanged() {
				// The interface reads RtsOverlayState as it draws, so a hidden native bar needs no further push.
			}
		});
		this.overlay = layer;
		layer.setVisibility(View.GONE);
		this.activity.addContentView(layer,
				new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		layer.applyScheme(scheme);
		this.installed = true;
		startFrameLoop();
		android.util.Log.i(TAG, "OVERLAY_INSTALLED scheme=" + scheme + " density=" + density);
	}

	public void detach() {
		this.loopRunning = false;
		this.installed = false;
		TouchInputRouter.install(null);
		if (this.overlay != null) {
			final ViewGroup parent = (ViewGroup) this.overlay.getParent();
			if (parent != null) {
				parent.removeView(this.overlay);
			}
			this.overlay = null;
		}
	}

	private static boolean debug() {
		return System.getProperty("warsmash.diag.touch") != null;
	}

	public boolean isInstalled() {
		return this.installed;
	}

	/**
	 * Decides which finger belongs to the layer. Fingers outside the layer's own controls go to the engine through
	 * {@link #feedGame(MotionEvent)}; a mouse is left to the view hierarchy as it was before.
	 *
	 * @return true when the event was taken here and must not go on to the activity's usual path
	 */
	public boolean handleTouch(final MotionEvent event) {
		if (!this.installed || (this.overlay == null) || !this.inGame) {
			if (debug()) {
				android.util.Log.i(TAG, "SKIP installed=" + this.installed + " overlay=" + (this.overlay != null)
						+ " inGame=" + this.inGame + " action=" + event.getActionMasked());
			}
			return false;
		}
		if (debug() && (event.getActionMasked() != MotionEvent.ACTION_MOVE)) {
			android.util.Log.i(TAG, "TOUCH tool=" + event.getToolType(0) + " action=" + event.getActionMasked() + " "
					+ (int) event.getX() + "," + (int) event.getY());
		}
		return this.overlay.handleEvent(event, this::feedGame);
	}

	/** Called from the activity's onActivityResult, for the layout import and the key's picture. */
	public void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
		if ((this.overlay == null)
				|| ((requestCode != RtsOverlay.REQUEST_IMPORT_FILE) && (requestCode != RtsOverlay.REQUEST_PICK_IMAGE))) {
			return;
		}
		this.overlay.onActivityResultFromHost(requestCode, (resultCode == Activity.RESULT_OK) ? data : null);
	}

	// -------------------------------------------------------------- touches to the engine

	/**
	 * Turns an Android touch stream into the router's pointer events. Only fingers arrive here: the layer itself
	 * keeps its own pointers and the mouse never enters the RTS path.
	 */
	private boolean feedGame(final MotionEvent event) {
		if (this.router == null) {
			return false;
		}
		final int tool = event.getToolType(0);
		if ((tool == MotionEvent.TOOL_TYPE_MOUSE) || (tool == MotionEvent.TOOL_TYPE_STYLUS)
				|| (tool == MotionEvent.TOOL_TYPE_ERASER)) {
			return false;
		}
		if (!this.router.scheme().usesFingers()) {
			return false;
		}
		refreshScale();
		final int action = event.getActionMasked();
		switch (action) {
		case MotionEvent.ACTION_DOWN:
		case MotionEvent.ACTION_POINTER_DOWN:
			post(event, event.getActionIndex(), PointerEvent.Action.DOWN);
			break;
		case MotionEvent.ACTION_UP:
		case MotionEvent.ACTION_POINTER_UP:
			post(event, event.getActionIndex(), PointerEvent.Action.UP);
			break;
		case MotionEvent.ACTION_MOVE:
			for (int i = 0; i < event.getPointerCount(); i++) {
				post(event, i, PointerEvent.Action.MOVE);
			}
			break;
		case MotionEvent.ACTION_CANCEL:
			this.router.post(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.CANCEL, 0, 0, 0, 0, 0,
					0, SystemClock.uptimeMillis()));
			break;
		default:
			return false;
		}
		return true;
	}

	private void post(final MotionEvent event, final int index, final PointerEvent.Action action) {
		final int id = event.getPointerId(index);
		final float x = event.getX(index) * this.scaleX;
		final float y = event.getY(index) * this.scaleY;
		this.router.post(new PointerEvent(id, PointerEvent.Tool.FINGER, action, x, y, 0, event.getPressure(index),
				event.getTouchMajor(index) * Math.max(this.scaleX, this.scaleY), 0, SystemClock.uptimeMillis()));
	}

	/** The engine measures in its own pixels; on a full screen surface they are the same, but a resize is not. */
	private void refreshScale() {
		if ((Gdx.graphics == null) || (this.overlay == null)) {
			return;
		}
		final int width = this.overlay.getWidth();
		final int height = this.overlay.getHeight();
		if ((width > 0) && (height > 0)) {
			this.scaleX = Gdx.graphics.getWidth() / (float) width;
			this.scaleY = Gdx.graphics.getHeight() / (float) height;
		}
	}

	// -------------------------------------------------------------- frame loop

	/**
	 * The gesture recognizer needs a tick every frame even when no finger moved, so a long press fires on time. A
	 * runnable that re-posts itself runs once per frame on the render thread, which is where the engine's input
	 * processor lives.
	 */
	private void startFrameLoop() {
		if (this.loopRunning || (Gdx.app == null)) {
			return;
		}
		this.loopRunning = true;
		Gdx.app.postRunnable(new Runnable() {
			@Override
			public void run() {
				if (!RtsOverlayHost.this.loopRunning) {
					return;
				}
				TouchInputRouter.drainInstalled();
				syncScreen();
				Gdx.app.postRunnable(this);
			}
		});
	}

	/** Shows the layer while a map is on screen and hides it on the menus, where the plain pointer is enough. */
	private void syncScreen() {
		final boolean nowInGame = isGameScreen();
		int width = 0;
		int height = 0;
		if (this.overlay != null) {
			width = this.overlay.getWidth();
			height = this.overlay.getHeight();
		}
		final boolean resized = (width != this.lastWidth) || (height != this.lastHeight);
		if ((nowInGame == this.inGame) && !resized) {
			return;
		}
		this.lastWidth = width;
		this.lastHeight = height;
		this.inGame = nowInGame;
		if (this.overlay == null) {
			return;
		}
		final int loggedWidth = width;
		final int loggedHeight = height;
		this.activity.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				if (RtsOverlayHost.this.overlay == null) {
					return;
				}
				if (nowInGame) {
					RtsOverlayHost.this.overlay.setVisibility(View.VISIBLE);
					RtsOverlayHost.this.overlay.syncFromState();
				}
				else {
					RtsOverlayHost.this.overlay.setVisibility(View.GONE);
				}
				android.util.Log.i(TAG, "SCREEN inGame=" + nowInGame + " size=" + loggedWidth + "x" + loggedHeight
						+ " gdx=" + (Gdx.graphics == null ? "-"
								: Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight())
						+ " processor=" + (Gdx.input == null || Gdx.input.getInputProcessor() == null ? "-"
								: Gdx.input.getInputProcessor().getClass().getSimpleName()));
			}
		});
	}

	private static boolean isGameScreen() {
		if (Gdx.app == null) {
			return false;
		}
		if (!(Gdx.app.getApplicationListener() instanceof Game)) {
			return false;
		}
		return ((Game) Gdx.app.getApplicationListener()).getScreen() instanceof WarsmashGdxMapScreen;
	}
}
