package com.war3.mobile.controls;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Game;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.util.GameSettings;
import com.etheller.warsmash.util.VirtualPointer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Owns the whole in-app control surface: hub, drawer, virtual keys and the layout
 * editor. It never asks for overlay or accessibility permissions; the views are
 * children of the activity, so all input stays inside the app.
 */
public final class ControlOverlayManager {
	private static final String TAG = "War3Controls";
	public static final int REQUEST_IMPORT_JSON = 0x51;

	private final Activity activity;
	private final View gameView;
	private final File gameDirectory;
	private FrameLayout root;
	private ControlOverlayView controls;
	private LayoutEditorView editor;
	private HubDrawerPanel drawer;
	private FloatingHubView hub;

	private final ControlProfileStore store;
	private ControlProfile profile;
	private boolean inGame;
	private boolean attached;
	private volatile boolean showToolbar = true;
	private boolean lastHidden;
	private boolean lastInGame;

	private final GameSettings.Listener settingsListener = new GameSettings.Listener() {
		@Override
		public void onSettingsApplied(final GameSettings settings) {
			showToolbar = settings.showTouchToolbar;
			activity.runOnUiThread(new Runnable() {
				@Override
				public void run() {
					refreshVisibility();
				}
			});
		}
	};

	private final Runnable visibilityPoll = new Runnable() {
		@Override
		public void run() {
			refreshVisibility();
			if (attached && root != null) {
				root.postDelayed(this, 350);
			}
		}
	};

	public ControlOverlayManager(final Activity activity, final View gameView, final File gameDirectory) {
		this.activity = activity;
		this.gameView = gameView;
		this.gameDirectory = gameDirectory;
		this.store = new ControlProfileStore(activity);
	}

	public void attach() {
		if (this.attached) {
			return;
		}
		this.store.init();
		this.profile = this.store.active();
		Log.i(TAG, "ATTACH profile=" + describeActiveProfile() + " show=" + this.showToolbar + " idx="
				+ this.store.index().showVirtualButtons + " autoHide=" + this.store.index().autoHideForPeripherals);

		this.root = new FrameLayout(this.activity);
		this.root.setClipChildren(false);
		this.root.setVisibility(View.GONE);

		this.controls = new ControlOverlayView(this.activity, this);
		this.root.addView(this.controls, new FrameLayout.LayoutParams(-1, -1));

		this.editor = new LayoutEditorView(this.activity, this, new LayoutEditorView.Listener() {
			@Override
			public void onSave(final ControlProfile edited) {
				commitEditedProfile(edited);
			}

			@Override
			public void onCancel() {
				// Nothing to persist; the live profile was never mutated.
			}
		});
		this.editor.setVisibility(View.GONE);
		this.root.addView(this.editor, new FrameLayout.LayoutParams(-1, -1));

		this.drawer = new HubDrawerPanel(this.activity, this);
		this.root.addView(this.drawer, new FrameLayout.LayoutParams(-1, -1));

		this.hub = new FloatingHubView(this.activity);
		this.hub.setListener(new FloatingHubView.Listener() {
			@Override
			public void onHubTapped() {
				toggleDrawer();
			}

			@Override
			public void onHubDocked(final String edge, final float yRatio) {
				store.index().hubEdge = edge;
				store.index().hubYRatio = yRatio;
				store.saveIndex();
			}
		});
		this.root.addView(this.hub);

		this.activity.addContentView(this.root, new FrameLayout.LayoutParams(-1, -1));
		this.attached = true;
		this.hub.applyDock(this.store.index().hubEdge, this.store.index().hubYRatio);
		applyProfile(true);
		refreshVisibility();
		this.root.postDelayed(this.visibilityPoll, 350);

		Gdx.app.postRunnable(new Runnable() {
			@Override
			public void run() {
				final GameSettings settings = GameSettings.get();
				settings.addListener(settingsListener);
				settingsListener.onSettingsApplied(settings);
			}
		});
	}

	public void detach() {
		this.attached = false;
		VirtualPointer.clear();
		if (this.root != null) {
			this.root.removeCallbacks(this.visibilityPoll);
			if (this.controls != null) {
				this.controls.onDetached();
			}
			if (this.root.getParent() instanceof android.view.ViewGroup) {
				((android.view.ViewGroup) this.root.getParent()).removeView(this.root);
			}
			this.root = null;
		}
		if (Gdx.app != null) {
			Gdx.app.postRunnable(new Runnable() {
				@Override
				public void run() {
					GameSettings.get().removeListener(settingsListener);
				}
			});
		}
	}

	private void refreshVisibility() {
		if (this.root == null) {
			return;
		}
		final boolean wasInGame = this.inGame;
		this.inGame = isGameScreen() && this.showToolbar;
		this.root.setVisibility(this.inGame ? View.VISIBLE : View.GONE);
		if (!this.inGame) {
			// Hand the cursor back so menus and the main screen use the real pointer.
			VirtualPointer.clear();
			if (this.drawer != null && this.drawer.isOpen()) {
				this.drawer.hide();
			}
			if (this.hub != null) {
				this.hub.setDrawerOpen(false);
				this.hub.setVisibility(View.VISIBLE);
			}
			return;
		}
		if (!wasInGame && this.hub != null) {
			this.hub.resetIdleTimer();
			// The map just became playable: re-apply the saved view zoom, since any
			// earlier queue was posted before the camera existed.
			applyCameraZoom();
		}
		if (!VirtualPointer.isActive() && (getOverlayWidth() > 0) && (getOverlayHeight() > 0)) {
			// Start in the middle instead of the top-left corner on the first frame.
			VirtualPointer.set(getOverlayWidth() / 2, getOverlayHeight() / 2);
		}
		final boolean hideButtons = !this.store.index().showVirtualButtons || shouldHideForPeripheral();
		if (hideButtons != this.lastHidden || this.inGame != this.lastInGame) {
			this.lastHidden = hideButtons;
			this.lastInGame = this.inGame;
			Log.i(TAG, "OVERLAY inGame=" + this.inGame + " hideButtons=" + hideButtons + " peripheral="
					+ shouldHideForPeripheral() + " profile=" + describeActiveProfile() + " size="
					+ getOverlayWidth() + "x" + getOverlayHeight());
		}
		this.controls.setButtonsHidden(hideButtons);
	}

	private boolean shouldHideForPeripheral() {
		if (!this.store.index().autoHideForPeripherals) {
			return false;
		}
		// Only a real alphabetic keyboard counts; the hardware-keyboard flag also
		// flips on for USB debugging and virtual input devices on some ROMs.
		final android.hardware.input.InputManager inputManager = (android.hardware.input.InputManager) this.activity
				.getSystemService(Context.INPUT_SERVICE);
		if (inputManager == null) {
			return false;
		}
		for (final int id : inputManager.getInputDeviceIds()) {
			final android.view.InputDevice device = inputManager.getInputDevice(id);
			if (device == null || device.isVirtual()) {
				continue;
			}
			if (device.getKeyboardType() == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC) {
				return true;
			}
		}
		return false;
	}

	private boolean isGameScreen() {
		if (Gdx.app == null) {
			return false;
		}
		if (!(Gdx.app.getApplicationListener() instanceof Game)) {
			return false;
		}
		return ((Game) Gdx.app.getApplicationListener()).getScreen() instanceof WarsmashGdxMapScreen;
	}

	// ------------------------------------------------------------------
	// Accessors used by the views
	// ------------------------------------------------------------------

	public ControlProfileStore getStore() {
		return this.store;
	}

	public ControlProfile getProfile() {
		return this.profile;
	}

	public TouchInputRouter getRouter() {
		return this.controls == null ? new TouchInputRouter(this) : this.controls.getRouter();
	}

	public int getOverlayWidth() {
		if (this.controls != null && this.controls.getWidth() > 0) {
			return this.controls.getWidth();
		}
		return this.activity.getResources().getDisplayMetrics().widthPixels;
	}

	public int getOverlayHeight() {
		if (this.controls != null && this.controls.getHeight() > 0) {
			return this.controls.getHeight();
		}
		return this.activity.getResources().getDisplayMetrics().heightPixels;
	}

	// ------------------------------------------------------------------
	// Profile lifecycle
	// ------------------------------------------------------------------

	public void useProfile(final ControlProfile next) {
		if (next == null) {
			return;
		}
		this.profile = next;
		this.store.setActive(next.id);
		applyProfile(true);
		Toast.makeText(this.activity, "已切换到：" + next.name, Toast.LENGTH_SHORT).show();
	}

	private void applyProfile(final boolean resetState) {
		if (this.controls != null) {
			this.controls.setProfile(this.profile);
		}
		if (resetState) {
			getRouter().resetForProfile(this.profile);
		}
		applyCameraZoom();
		if (this.drawer != null && this.drawer.isOpen()) {
			this.drawer.rebuild();
		}
	}

	public void refreshProfile() {
		applyProfile(false);
	}

	/** Pushes the profile's zoom onto the live camera (safe before the map exists). */
	public void applyCameraZoom() {
		if (this.profile != null) {
			GameCameraManager.queueZoomScale(this.profile.camera.zoom);
		}
	}

	/** Live preview while a slider is being dragged; nothing is persisted yet. */
	public void applyZoomLive(final float zoom) {
		GameCameraManager.queueZoomScale(zoom);
	}

	/**
	 * Persists tuning edits (sliders) without rebuilding the open drawer, so a
	 * SeekBar keeps its thumb while the user drags. A built-in preset forks into a
	 * custom copy exactly like {@link #saveProfileNow()}.
	 */
	public void saveProfileQuiet() {
		if (this.profile == null) {
			return;
		}
		if (this.profile.builtin) {
			this.profile = this.store.createFrom(this.profile, this.profile.name + " 自定义");
			this.store.setActive(this.profile.id);
			Log.i(TAG, "FORK builtin profile on tuning change -> " + this.profile.id);
			if (this.controls != null) {
				this.controls.setProfile(this.profile);
			}
		} else {
			this.store.save(this.profile);
		}
		applyCameraZoom();
	}

	/** Saves the in-memory profile; built-in presets fork into a custom copy. */
	public void saveProfileNow() {
		if (this.profile == null) {
			return;
		}
		if (this.profile.builtin) {
			Log.i(TAG, "FORK builtin profile on save from "
					+ new Exception().getStackTrace()[1].getMethodName());
			this.profile = this.store.createFrom(this.profile, this.profile.name + " 自定义");
			this.store.setActive(this.profile.id);
		} else {
			this.store.save(this.profile);
		}
		applyProfile(true);
	}

	public void renameActive(final String name) {
		if (this.profile == null) {
			return;
		}
		if (this.profile.builtin) {
			final ControlProfile copy = this.store.createFrom(this.profile, name);
			useProfile(copy);
		} else {
			this.store.rename(this.profile, name);
			Toast.makeText(this.activity, "已重命名", Toast.LENGTH_SHORT).show();
		}
	}

	public boolean deleteActive() {
		if (this.profile == null || this.profile.builtin) {
			return false;
		}
		this.store.delete(this.profile);
		this.profile = this.store.active();
		applyProfile(true);
		return true;
	}

	public boolean restoreBuiltin() {
		if (this.profile == null || !this.profile.builtin) {
			return false;
		}
		this.profile = this.store.restoreBuiltin(this.profile.id);
		applyProfile(true);
		return true;
	}

	private void commitEditedProfile(final ControlProfile edited) {
		if (edited == null) {
			return;
		}
		if (edited.builtin) {
			final ControlProfile copy = this.store.createFrom(edited, edited.name + " 自定义");
			useProfile(copy);
			return;
		}
		if (this.profile == null) {
			return;
		}
		this.profile.buttons = edited.buttons;
		this.profile.controlMode = edited.controlMode;
		this.profile.globalOpacity = edited.globalOpacity;
		this.store.save(this.profile);
		applyProfile(true);
		Toast.makeText(this.activity, "布局已保存", Toast.LENGTH_SHORT).show();
	}

	// ------------------------------------------------------------------
	// Drawer / editor / tools
	// ------------------------------------------------------------------

	public void toggleDrawer() {
		if (this.drawer == null) {
			return;
		}
		if (this.drawer.isOpen()) {
			closeDrawer();
		} else {
			openDrawer();
		}
	}

	public void openDrawer() {
		if (this.drawer == null) {
			return;
		}
		this.drawer.show(this.hub == null ? "RIGHT" : this.hub.getEdge());
		if (this.hub != null) {
			this.hub.setDrawerOpen(true);
			// The panel reaches the right edge, so the ball would sit on top of the
			// last slider and its buttons. Get out of the way while it is open.
			this.hub.setVisibility(View.GONE);
		}
	}

	public void closeDrawer() {
		if (this.drawer != null) {
			this.drawer.hide();
		}
		if (this.hub != null) {
			this.hub.setDrawerOpen(false);
			this.hub.setVisibility(View.VISIBLE);
			this.hub.resetIdleTimer();
		}
	}

	public void enterEditor() {
		if (this.editor == null || this.profile == null) {
			return;
		}
		closeDrawer();
		this.editor.open(this.profile);
	}

	public void openMapPicker() {
		closeDrawer();
		new com.war3.mobile.MapPicker(this.activity, this.gameDirectory).show();
	}

	public void openLauncher() {
		closeDrawer();
		final android.content.Intent intent = new android.content.Intent(this.activity,
				com.war3.mobile.LauncherActivity.class);
		intent.putExtra(com.war3.mobile.LauncherActivity.EXTRA_STAY_IN_LAUNCHER, true);
		this.activity.startActivity(intent);
		this.activity.finish();
	}

	public void setButtonsVisible(final boolean visible) {
		this.store.index().showVirtualButtons = visible;
		this.store.saveIndex();
		this.controls.setButtonsHidden(!visible || shouldHideForPeripheral());
	}

	public boolean areButtonsVisible() {
		return this.store.index().showVirtualButtons;
	}

	public void setAutoHidePeripherals(final boolean value) {
		this.store.index().autoHideForPeripherals = value;
		this.store.saveIndex();
		refreshVisibility();
	}

	public boolean autoHidePeripherals() {
		return this.store.index().autoHideForPeripherals;
	}

	public void toast(final String message) {
		Toast.makeText(this.activity, message, Toast.LENGTH_SHORT).show();
	}

	// ------------------------------------------------------------------
	// JSON import / export
	// ------------------------------------------------------------------

	public void exportToFile() {
		if (this.profile == null) {
			return;
		}
		try {
			final File file = this.store.exportToFile(this.profile);
			toast("已导出到 " + file.getAbsolutePath());
		} catch (final IOException e) {
			toast("导出失败：" + e.getMessage());
		}
	}

	public void copyJsonToClipboard() {
		if (this.profile == null) {
			return;
		}
		final ClipboardManager clipboard = (ClipboardManager) this.activity.getSystemService(Context.CLIPBOARD_SERVICE);
		if (clipboard == null) {
			toast("剪贴板不可用");
			return;
		}
		clipboard.setPrimaryClip(ClipData.newPlainText("WAR3 操控方案", this.store.toJson(this.profile)));
		toast("方案 JSON 已复制");
	}

	public void importFromClipboard() {
		final ClipboardManager clipboard = (ClipboardManager) this.activity.getSystemService(Context.CLIPBOARD_SERVICE);
		if (clipboard == null || !clipboard.hasPrimaryClip() || clipboard.getPrimaryClip() == null
				|| clipboard.getPrimaryClip().getItemCount() == 0) {
			toast("剪贴板中没有文本");
			return;
		}
		final CharSequence text = clipboard.getPrimaryClip().getItemAt(0).coerceToText(this.activity);
		try {
			final ControlProfile imported = this.store.fromJson(text.toString(), "剪贴板方案");
			useProfile(imported);
		} catch (final IOException e) {
			toast("导入失败：" + e.getMessage());
		}
	}

	public void importFromFile() {
		final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
		intent.addCategory(Intent.CATEGORY_OPENABLE);
		intent.setType("application/json");
		try {
			this.activity.startActivityForResult(intent, REQUEST_IMPORT_JSON);
		} catch (final RuntimeException e) {
			toast("没有可用的文件选择器，可改用剪贴板导入");
		}
	}

	public void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
		if (requestCode != REQUEST_IMPORT_JSON || resultCode != Activity.RESULT_OK || data == null
				|| data.getData() == null) {
			return;
		}
		final Uri uri = data.getData();
		try (InputStream input = this.activity.getContentResolver().openInputStream(uri)) {
			if (input == null) {
				throw new IOException("无法读取文件");
			}
			final ControlProfile imported = this.store.importFrom(input, "导入方案");
			useProfile(imported);
		} catch (final IOException | RuntimeException e) {
			Log.e(TAG, "Import failed", e);
			toast("导入失败：" + e.getMessage());
		}
	}

	// ------------------------------------------------------------------
	// Diagnostics
	// ------------------------------------------------------------------

	public String describeActiveProfile() {
		if (this.profile == null) {
			return "none";
		}
		final List<ControlButton> buttons = this.profile.buttons;
		return this.profile.name + " [" + this.profile.controlMode + "] buttons=" + buttons.size();
	}

	boolean isInGame() {
		return this.inGame;
	}
}
