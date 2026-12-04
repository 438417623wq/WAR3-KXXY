package com.etheller.warsmash.util;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

/**
 * Central, persistent configuration for the whole application.
 *
 * <p>
 * Values are stored through LibGDX {@link Preferences} so that Android writes to
 * {@code SharedPreferences} and the desktop backend writes to a user config file. The
 * class also implements a small transaction model ({@link #snapshot()} /
 * {@link #apply()} / {@link #revert()} / {@link #resetDefaults()}) so that the options
 * screen can offer OK / Cancel semantics.
 *
 * <p>
 * Every mutation that should be visible to the rest of the engine goes through
 * {@link #apply()}, which pushes the values into {@link WarsmashConstants} and notifies
 * the registered listeners. That keeps a single source of truth: the settings object.
 */
public class GameSettings {
	private static final String PREF_NAME = "warsmash_settings";

	private static final String KEY_ENABLE_MUSIC = "enableMusic";
	private static final String KEY_ENABLE_SOUND = "enableSound";
	private static final String KEY_MUSIC_VOLUME = "musicVolume";
	private static final String KEY_SFX_VOLUME = "sfxVolume";
	private static final String KEY_ENABLE_UNIT_SPEECH = "enableUnitSpeech";
	private static final String KEY_ENABLE_AMBIENT_SOUND = "enableAmbientSound";
	private static final String KEY_ALWAYS_SHOW_HEALTH_BARS = "alwaysShowHealthBars";
	private static final String KEY_SHOW_FPS = "showFps";
	private static final String KEY_HOTKEY_MODE = "hotkeyMode";
	private static final String KEY_CAMERA_SCROLL_SPEED = "cameraScrollSpeed";
	private static final String KEY_ENABLE_LIGHTING = "enableLighting";
	private static final String KEY_LIGHT_QUALITY = "lightQuality";
	private static final String KEY_ENABLE_DYNAMIC_SHADOWS = "enableDynamicShadows";
	private static final String KEY_PARTICLE_DETAIL = "particleDetail";
	private static final String KEY_SHOW_TOUCH_TOOLBAR = "showTouchToolbar";

	/** Called after {@link GameSettings#apply()} so the engine can react immediately. */
	public interface Listener {
		void onSettingsApplied(GameSettings settings);
	}

	private static GameSettings instance;

	// --- audio ---
	/** Music is enabled by default; this is a product decision for the mobile build. */
	public boolean enableMusic = true;
	public boolean enableSound = true;
	public float musicVolume = 0.7f;
	public float sfxVolume = 1.0f;
	public boolean enableUnitSpeech = true;
	public boolean enableAmbientSound = true;

	// --- gameplay ---
	public boolean alwaysShowHealthBars = true;
	public int hotkeyMode = 1;
	public float cameraScrollSpeed = 1.0f;
	public boolean showTouchToolbar = true;

	// --- video ---
	public boolean showFps = true;
	public boolean enableLighting = true;
	/** 0 = low (off), 1 = medium, 2 = high. Mirrors the three-item 光线 popup. */
	public int lightQuality = 2;
	public boolean enableDynamicShadows = true;
	/** 0 = low, 1 = medium, 2 = high. Maps to the model particle detail factor. */
	public int particleDetail = 2;

	private final List<Listener> listeners = new ArrayList<>();

	private GameSettings() {
	}

	public static GameSettings get() {
		if (instance == null) {
			instance = new GameSettings();
			instance.load();
			instance.pushToEngine();
		}
		return instance;
	}

	/** Test hook: drops the cached singleton so the next access re-reads storage. */
	public static void resetInstance() {
		instance = null;
	}

	// ------------------------------------------------------------------
	// persistence
	// ------------------------------------------------------------------

	private Preferences preferences() {
		if (Gdx.app == null) {
			return null;
		}
		return Gdx.app.getPreferences(PREF_NAME);
	}

	public void load() {
		final Preferences prefs = preferences();
		if (prefs == null) {
			return;
		}
		this.enableMusic = prefs.getBoolean(KEY_ENABLE_MUSIC, this.enableMusic);
		this.enableSound = prefs.getBoolean(KEY_ENABLE_SOUND, this.enableSound);
		this.musicVolume = prefs.getFloat(KEY_MUSIC_VOLUME, this.musicVolume);
		this.sfxVolume = prefs.getFloat(KEY_SFX_VOLUME, this.sfxVolume);
		this.enableUnitSpeech = prefs.getBoolean(KEY_ENABLE_UNIT_SPEECH, this.enableUnitSpeech);
		this.enableAmbientSound = prefs.getBoolean(KEY_ENABLE_AMBIENT_SOUND, this.enableAmbientSound);
		this.alwaysShowHealthBars = prefs.getBoolean(KEY_ALWAYS_SHOW_HEALTH_BARS, this.alwaysShowHealthBars);
		this.showFps = prefs.getBoolean(KEY_SHOW_FPS, this.showFps);
		this.hotkeyMode = prefs.getInteger(KEY_HOTKEY_MODE, this.hotkeyMode);
		this.cameraScrollSpeed = prefs.getFloat(KEY_CAMERA_SCROLL_SPEED, this.cameraScrollSpeed);
		this.enableLighting = prefs.getBoolean(KEY_ENABLE_LIGHTING, this.enableLighting);
		this.lightQuality = prefs.getInteger(KEY_LIGHT_QUALITY, this.enableLighting ? 2 : 0);
		this.enableDynamicShadows = prefs.getBoolean(KEY_ENABLE_DYNAMIC_SHADOWS, this.enableDynamicShadows);
		this.particleDetail = prefs.getInteger(KEY_PARTICLE_DETAIL, this.particleDetail);
		this.showTouchToolbar = prefs.getBoolean(KEY_SHOW_TOUCH_TOOLBAR, this.showTouchToolbar);
	}

	public void save() {
		final Preferences prefs = preferences();
		if (prefs == null) {
			return;
		}
		prefs.putBoolean(KEY_ENABLE_MUSIC, this.enableMusic);
		prefs.putBoolean(KEY_ENABLE_SOUND, this.enableSound);
		prefs.putFloat(KEY_MUSIC_VOLUME, this.musicVolume);
		prefs.putFloat(KEY_SFX_VOLUME, this.sfxVolume);
		prefs.putBoolean(KEY_ENABLE_UNIT_SPEECH, this.enableUnitSpeech);
		prefs.putBoolean(KEY_ENABLE_AMBIENT_SOUND, this.enableAmbientSound);
		prefs.putBoolean(KEY_ALWAYS_SHOW_HEALTH_BARS, this.alwaysShowHealthBars);
		prefs.putBoolean(KEY_SHOW_FPS, this.showFps);
		prefs.putInteger(KEY_HOTKEY_MODE, this.hotkeyMode);
		prefs.putFloat(KEY_CAMERA_SCROLL_SPEED, this.cameraScrollSpeed);
		prefs.putBoolean(KEY_ENABLE_LIGHTING, this.enableLighting);
		prefs.putInteger(KEY_LIGHT_QUALITY, this.lightQuality);
		prefs.putBoolean(KEY_ENABLE_DYNAMIC_SHADOWS, this.enableDynamicShadows);
		prefs.putInteger(KEY_PARTICLE_DETAIL, this.particleDetail);
		prefs.putBoolean(KEY_SHOW_TOUCH_TOOLBAR, this.showTouchToolbar);
		prefs.flush();
	}

	// ------------------------------------------------------------------
	// transaction model
	// ------------------------------------------------------------------

	/** Immutable copy of every field, used to roll back an edit session. */
	public static final class Snapshot {
		private final boolean enableMusic;
		private final boolean enableSound;
		private final float musicVolume;
		private final float sfxVolume;
		private final boolean enableUnitSpeech;
		private final boolean enableAmbientSound;
		private final boolean alwaysShowHealthBars;
		private final boolean showFps;
		private final int hotkeyMode;
		private final float cameraScrollSpeed;
		private final boolean enableLighting;
		private final int lightQuality;
		private final boolean enableDynamicShadows;
		private final int particleDetail;
		private final boolean showTouchToolbar;

		private Snapshot(final GameSettings s) {
			this.enableMusic = s.enableMusic;
			this.enableSound = s.enableSound;
			this.musicVolume = s.musicVolume;
			this.sfxVolume = s.sfxVolume;
			this.enableUnitSpeech = s.enableUnitSpeech;
			this.enableAmbientSound = s.enableAmbientSound;
			this.alwaysShowHealthBars = s.alwaysShowHealthBars;
			this.showFps = s.showFps;
			this.hotkeyMode = s.hotkeyMode;
			this.cameraScrollSpeed = s.cameraScrollSpeed;
			this.enableLighting = s.enableLighting;
			this.lightQuality = s.lightQuality;
			this.enableDynamicShadows = s.enableDynamicShadows;
			this.particleDetail = s.particleDetail;
			this.showTouchToolbar = s.showTouchToolbar;
		}
	}

	public Snapshot snapshot() {
		return new Snapshot(this);
	}

	/** Restores a snapshot into the live object without persisting or notifying. */
	public void restore(final Snapshot snapshot) {
		if (snapshot == null) {
			return;
		}
		this.enableMusic = snapshot.enableMusic;
		this.enableSound = snapshot.enableSound;
		this.musicVolume = snapshot.musicVolume;
		this.sfxVolume = snapshot.sfxVolume;
		this.enableUnitSpeech = snapshot.enableUnitSpeech;
		this.enableAmbientSound = snapshot.enableAmbientSound;
		this.alwaysShowHealthBars = snapshot.alwaysShowHealthBars;
		this.showFps = snapshot.showFps;
		this.hotkeyMode = snapshot.hotkeyMode;
		this.cameraScrollSpeed = snapshot.cameraScrollSpeed;
		this.enableLighting = snapshot.enableLighting;
		this.lightQuality = snapshot.lightQuality;
		this.enableDynamicShadows = snapshot.enableDynamicShadows;
		this.particleDetail = snapshot.particleDetail;
		this.showTouchToolbar = snapshot.showTouchToolbar;
	}

	/** Commits the current values: pushes to the engine, persists and notifies. */
	public void apply() {
		pushToEngine();
		save();
		notifyListeners();
	}

	/** Rolls the object back to {@code snapshot} and re-applies it to the engine. */
	public void revert(final Snapshot snapshot) {
		restore(snapshot);
		pushToEngine();
		notifyListeners();
	}

	public void resetDefaults() {
		this.enableMusic = true;
		this.enableSound = true;
		this.musicVolume = 0.7f;
		this.sfxVolume = 1.0f;
		this.enableUnitSpeech = true;
		this.enableAmbientSound = true;
		this.alwaysShowHealthBars = true;
		this.showFps = true;
		this.hotkeyMode = 1;
		this.cameraScrollSpeed = 1.0f;
		this.enableLighting = true;
		this.lightQuality = 2;
		this.enableDynamicShadows = true;
		this.particleDetail = 2;
		this.showTouchToolbar = true;
	}

	public void addListener(final Listener listener) {
		if (listener != null && !this.listeners.contains(listener)) {
			this.listeners.add(listener);
		}
	}

	public void removeListener(final Listener listener) {
		this.listeners.remove(listener);
	}

	private void notifyListeners() {
		// Copy to tolerate listeners that unregister themselves during dispatch.
		for (final Listener listener : new ArrayList<>(this.listeners)) {
			listener.onSettingsApplied(this);
		}
	}

	/** Particle factor derived from {@link #particleDetail} (0.5 / 1.0 / 1.5). */
	public float getParticleDetailFactor() {
		switch (this.particleDetail) {
		case 0:
			return 0.5f;
		case 2:
			return 1.5f;
		default:
			return 1.0f;
		}
	}

	/**
	 * Mirrors the settings into the mutable statics the engine already reads. Safe to call
	 * at any time; it never touches storage.
	 */
	public void pushToEngine() {
		WarsmashConstants.ENABLE_MUSIC = this.enableMusic;
		WarsmashConstants.ENABLE_SOUND = this.enableSound;
		WarsmashConstants.SHOW_FPS = this.showFps;
		WarsmashConstants.INPUT_HOTKEY_MODE = this.hotkeyMode;
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = getParticleDetailFactor();
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR_INVERSE = 1f
				/ WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR;
		WarsmashConstants.ENABLE_LIGHTING = this.enableLighting;
		WarsmashConstants.ENABLE_DYNAMIC_SHADOWS = this.enableDynamicShadows;
		WarsmashConstants.ALWAYS_SHOW_HEALTH_BARS = this.alwaysShowHealthBars;
	}
}
