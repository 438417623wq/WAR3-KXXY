package com.war3.mobile.controls;

import android.content.Context;
import com.badlogic.gdx.Input;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Persists control profiles under {@code files/control_profiles/}. The three
 * built-in presets are recreated in code on every launch and are never written to
 * disk, which makes "restore defaults" free and keeps user data separate.
 */
public final class ControlProfileStore {
	public static final String ID_RTS = "builtin_rts";
	public static final String ID_CAMPAIGN = "builtin_campaign";
	public static final String ID_TRACKPAD = "builtin_trackpad";

	/** Global state that is not part of a single profile. */
	public static final class Index {
		public int version = 1;
		public String activeProfileId = ID_RTS;
		public String hubEdge = "RIGHT";
		public float hubYRatio = 0.5f;
		public boolean showVirtualButtons = true;
		public boolean autoHideForPeripherals = false;
	}

	private final File root;
	private final File profilesDir;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private final List<ControlProfile> profiles = new ArrayList<>();
	private Index index = new Index();

	public ControlProfileStore(final Context context) {
		this.root = new File(context.getFilesDir(), "control_profiles");
		this.profilesDir = new File(this.root, "profiles");
	}

	public synchronized void init() {
		if (!this.profilesDir.isDirectory() && !this.profilesDir.mkdirs()) {
			// Keep going: save() re-reports the failure with a clear message.
			android.util.Log.e("War3Controls", "Cannot create " + this.profilesDir);
		}
		this.index = readIndex();
		this.profiles.clear();
		this.profiles.add(buildRtsPreset());
		this.profiles.add(buildCampaignPreset());
		this.profiles.add(buildTrackpadPreset());

		final File[] files = this.profilesDir.listFiles();
		if (files != null) {
			for (final File file : files) {
				if (!file.isFile() || !file.getName().toLowerCase(Locale.ROOT).endsWith(".json")) {
					continue;
				}
				try (InputStream input = new FileInputStream(file)) {
					final ControlProfile profile = this.gson.fromJson(readText(input), ControlProfile.class);
					if (profile == null || profile.builtin) {
						continue;
					}
					profile.sanitize();
					if (!profile.id.isEmpty() && find(profile.id) == null) {
						this.profiles.add(profile);
					}
				} catch (final RuntimeException | IOException e) {
					android.util.Log.e("War3Controls", "Skipping unreadable profile " + file.getName(), e);
				}
			}
		}
		sortProfiles();
		if (find(this.index.activeProfileId) == null) {
			this.index.activeProfileId = ID_RTS;
			saveIndex();
		}
	}

	public synchronized Index index() {
		return this.index;
	}

	public synchronized List<ControlProfile> profiles() {
		return new ArrayList<>(this.profiles);
	}

	public synchronized ControlProfile find(final String id) {
		for (final ControlProfile profile : this.profiles) {
			if (profile.id.equals(id)) {
				return profile;
			}
		}
		return null;
	}

	public synchronized ControlProfile active() {
		ControlProfile profile = find(this.index.activeProfileId);
		if (profile == null) {
			profile = find(ID_RTS);
		}
		return profile;
	}

	public synchronized void setActive(final String id) {
		if (find(id) == null) {
			return;
		}
		this.index.activeProfileId = id;
		saveIndex();
	}

	public synchronized void saveIndex() {
		writeAtomically(new File(this.root, "index.json"), this.gson.toJson(this.index));
	}

	public synchronized ControlProfile createFrom(final ControlProfile source, final String name) {
		final ControlProfile copy = source.copy("custom_" + System.currentTimeMillis(), uniqueName(name));
		this.profiles.add(copy);
		save(copy);
		sortProfiles();
		return copy;
	}

	public synchronized ControlProfile duplicate(final ControlProfile source) {
		return createFrom(source, source.name + " 副本");
	}

	public synchronized void rename(final ControlProfile profile, final String name) {
		profile.name = uniqueName(name);
		save(profile);
		sortProfiles();
	}

	public synchronized boolean delete(final ControlProfile profile) {
		if (profile == null || profile.builtin) {
			return false;
		}
		this.profiles.remove(profile);
		final File file = new File(this.profilesDir, profile.id + ".json");
		if (file.isFile() && !file.delete()) {
			android.util.Log.w("War3Controls", "Cannot delete " + file);
		}
		if (this.index.activeProfileId.equals(profile.id)) {
			this.index.activeProfileId = ID_RTS;
			saveIndex();
		}
		return true;
	}

	public synchronized void save(final ControlProfile profile) {
		profile.sanitize();
		writeAtomically(new File(this.profilesDir, profile.id + ".json"), this.gson.toJson(profile));
	}

	/** Restores a built-in preset to its shipped state and returns it. */
	public synchronized ControlProfile restoreBuiltin(final String id) {
		final ControlProfile fresh;
		if (ID_CAMPAIGN.equals(id)) {
			fresh = buildCampaignPreset();
		} else if (ID_TRACKPAD.equals(id)) {
			fresh = buildTrackpadPreset();
		} else {
			fresh = buildRtsPreset();
		}
		for (int i = 0; i < this.profiles.size(); i++) {
			if (this.profiles.get(i).id.equals(fresh.id)) {
				this.profiles.set(i, fresh);
				break;
			}
		}
		return fresh;
	}

	public String toJson(final ControlProfile profile) {
		return this.gson.toJson(profile);
	}

	/** Parses external JSON, rejecting anything that is not a plausible profile. */
	public ControlProfile fromJson(final String json, final String sourceName) throws IOException {
		final ControlProfile parsed;
		try {
			parsed = this.gson.fromJson(json, ControlProfile.class);
		} catch (final RuntimeException e) {
			throw new IOException("JSON 格式无效：" + e.getMessage(), e);
		}
		if (parsed == null) {
			throw new IOException("JSON 内容为空");
		}
		if (parsed.schemaVersion > ControlProfile.SCHEMA_VERSION) {
			throw new IOException("方案版本 " + parsed.schemaVersion + " 高于本应用支持的 "
					+ ControlProfile.SCHEMA_VERSION);
		}
		if (parsed.buttons == null || parsed.buttons.isEmpty()) {
			throw new IOException("方案中没有按键");
		}
		parsed.sanitize();
		if (parsed.name == null || parsed.name.trim().isEmpty()) {
			parsed.name = sourceName;
		}
		parsed.builtin = false;
		parsed.id = "custom_" + System.currentTimeMillis();
		parsed.name = uniqueName(parsed.name + " (导入)");
		this.profiles.add(parsed);
		save(parsed);
		sortProfiles();
		return parsed;
	}

	public ControlProfile importFrom(final InputStream input, final String sourceName) throws IOException {
		return fromJson(readText(input), sourceName);
	}

	/** Writes a shareable copy to app-specific external storage and returns its path. */
	public File exportToFile(final ControlProfile profile) throws IOException {
		final File dir = new File(this.root, "export");
		if (!dir.isDirectory() && !dir.mkdirs()) {
			throw new IOException("无法创建导出目录 " + dir);
		}
		final File out = new File(dir, sanitizeFileName(profile.name) + ".json");
		writeAtomically(out, this.gson.toJson(profile));
		return out;
	}

	public String exportDirectory() {
		return new File(this.root, "export").getAbsolutePath();
	}

	private void sortProfiles() {
		Collections.sort(this.profiles, new Comparator<ControlProfile>() {
			@Override
			public int compare(final ControlProfile a, final ControlProfile b) {
				if (a.builtin != b.builtin) {
					return a.builtin ? -1 : 1;
				}
				return a.name.compareToIgnoreCase(b.name);
			}
		});
	}

	private String uniqueName(final String name) {
		final String base = name == null || name.trim().isEmpty() ? "未命名方案" : name.trim();
		String candidate = base;
		int suffix = 2;
		while (nameTaken(candidate)) {
			candidate = base + " " + suffix++;
		}
		return candidate;
	}

	private boolean nameTaken(final String name) {
		for (final ControlProfile profile : this.profiles) {
			if (profile.name.equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	private Index readIndex() {
		final File file = new File(this.root, "index.json");
		if (!file.isFile()) {
			return new Index();
		}
		try (InputStream input = new FileInputStream(file)) {
			final Index parsed = this.gson.fromJson(readText(input), Index.class);
			if (parsed == null) {
				return new Index();
			}
			if (!"LEFT".equalsIgnoreCase(parsed.hubEdge)) {
				parsed.hubEdge = "RIGHT";
			}
			parsed.hubYRatio = ControlButton.clamp(parsed.hubYRatio, 0.08f, 0.92f);
			return parsed;
		} catch (final RuntimeException | IOException e) {
			android.util.Log.e("War3Controls", "Cannot read control index; using defaults", e);
			return new Index();
		}
	}

	private void writeAtomically(final File target, final String json) {
		try {
			final File parent = target.getParentFile();
			if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
				android.util.Log.e("War3Controls", "Cannot create " + parent);
				return;
			}
			final File temp = new File(target.getPath() + ".tmp");
			try (Writer writer = new OutputStreamWriter(new FileOutputStream(temp), StandardCharsets.UTF_8)) {
				writer.write(json);
			}
			if (target.exists() && !target.delete()) {
				android.util.Log.w("War3Controls", "Cannot replace " + target);
			}
			if (!temp.renameTo(target)) {
				android.util.Log.e("War3Controls", "Cannot commit " + target);
			}
		} catch (final IOException e) {
			android.util.Log.e("War3Controls", "Cannot write " + target, e);
		}
	}

	private static String readText(final InputStream input) throws IOException {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		final byte[] buffer = new byte[8192];
		int read;
		while ((read = input.read(buffer)) != -1) {
			out.write(buffer, 0, read);
		}
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}

	private static String sanitizeFileName(final String name) {
		final String cleaned = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
		return cleaned.isEmpty() ? "control_profile" : cleaned;
	}

	// ------------------------------------------------------------------
	// Built-in presets
	// ------------------------------------------------------------------

	private static ControlButton key(final String id, final String label, final int code, final float x, final float y,
			final String shape) {
		return new ControlButton(id, label, ControlButton.ACTION_KEY, ControlButton.TRIGGER_TAP, shape, code, x, y);
	}

	private static ControlButton action(final String id, final String label, final String actionType,
			final String trigger, final String shape, final float x, final float y) {
		return new ControlButton(id, label, actionType, trigger, shape, 0, x, y);
	}

	private static ControlProfile buildRtsPreset() {
		final ControlProfile profile = new ControlProfile();
		profile.id = ID_RTS;
		profile.name = "RTS 滑屏标准";
		profile.builtin = true;
		profile.setMode(ControlMode.RTS_PAN_DIRECT);
		profile.globalOpacity = 0.85f;
		final ControlButton mouse = action("btn_mouse_toggle", "左键", ControlButton.ACTION_MOUSE_TOGGLE,
				ControlButton.TRIGGER_TOGGLE, ControlButton.SHAPE_CAPSULE, 0.912f, 0.40f);
		mouse.scale = 1.2f;
		mouse.opacity = 0.92f;
		profile.buttons.add(mouse);
		profile.buttons.add(action("btn_box_select", "框选", ControlButton.ACTION_BOX_SELECT,
				ControlButton.TRIGGER_TOGGLE, ControlButton.SHAPE_CIRCLE, 0.912f, 0.535f));
		profile.buttons.add(key("btn_attack", "A", Input.Keys.A, 0.84f, 0.535f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_stop", "S", Input.Keys.S, 0.84f, 0.40f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_hero1", "F1", Input.Keys.F1, 0.912f, 0.67f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_esc", "Esc", Input.Keys.ESCAPE, 0.84f, 0.28f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_team1", "1", Input.Keys.NUM_1, 0.055f, 0.46f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_team2", "2", Input.Keys.NUM_2, 0.055f, 0.56f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_team3", "3", Input.Keys.NUM_3, 0.055f, 0.66f, ControlButton.SHAPE_CIRCLE));
		return profile;
	}

	private static ControlProfile buildCampaignPreset() {
		final ControlProfile profile = new ControlProfile();
		profile.id = ID_CAMPAIGN;
		profile.name = "战役精简";
		profile.builtin = true;
		profile.setMode(ControlMode.RTS_PAN_DIRECT);
		profile.globalOpacity = 0.8f;
		profile.buttons.add(action("btn_mouse_toggle", "左键", ControlButton.ACTION_MOUSE_TOGGLE,
				ControlButton.TRIGGER_TOGGLE, ControlButton.SHAPE_CAPSULE, 0.912f, 0.36f));
		profile.buttons.add(action("btn_box_select", "框选", ControlButton.ACTION_BOX_SELECT,
				ControlButton.TRIGGER_TOGGLE, ControlButton.SHAPE_CIRCLE, 0.912f, 0.49f));
		profile.buttons.add(key("btn_attack", "A", Input.Keys.A, 0.84f, 0.49f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_hero1", "F1", Input.Keys.F1, 0.912f, 0.62f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_quest", "F9", Input.Keys.F9, 0.84f, 0.62f, ControlButton.SHAPE_CIRCLE));
		profile.buttons.add(key("btn_menu", "F10", Input.Keys.F10, 0.84f, 0.36f, ControlButton.SHAPE_CIRCLE));
		return profile;
	}

	private static ControlProfile buildTrackpadPreset() {
		final ControlProfile profile = new ControlProfile();
		profile.id = ID_TRACKPAD;
		profile.name = "触控板精准";
		profile.builtin = true;
		profile.setMode(ControlMode.TRACKPAD);
		profile.globalOpacity = 0.85f;
		profile.buttons.add(action("btn_mouse_toggle", "左键", ControlButton.ACTION_MOUSE_TOGGLE,
				ControlButton.TRIGGER_TOGGLE, ControlButton.SHAPE_CAPSULE, 0.912f, 0.45f));
		profile.buttons.add(action("btn_box_select", "框选", ControlButton.ACTION_BOX_SELECT,
				ControlButton.TRIGGER_TOGGLE, ControlButton.SHAPE_CIRCLE, 0.912f, 0.58f));
		profile.buttons.add(key("btn_esc", "Esc", Input.Keys.ESCAPE, 0.84f, 0.58f, ControlButton.SHAPE_CIRCLE));
		return profile;
	}
}
