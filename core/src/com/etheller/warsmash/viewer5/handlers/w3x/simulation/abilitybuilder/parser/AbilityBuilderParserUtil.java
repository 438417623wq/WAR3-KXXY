package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;

public class AbilityBuilderParserUtil {
	/** Resolve configurations through the same resource overlay on desktop and Android. */
	public static void loadAbilityBuilderFiles(final DataSource dataSource, final AbilityBuilderFileListener listener) {
		final Gson gson = AbilityBuilderGsonBuilder.create();
		final Map<String, String> paths = new TreeMap<>();
		final Collection<String> listfile = dataSource.getListfile();
		if (listfile != null) {
			for (final String path : listfile) {
				final String key = path.replace('\\', '/').toLowerCase(Locale.ROOT);
				if (key.startsWith("abilitybehaviors/") && key.endsWith(".json")) paths.put(key, path);
			}
		}
		int loaded = 0;
		int failed = 0;
		for (final String path : paths.values()) {
			try (InputStream input = dataSource.getResourceAsStream(path)) {
				if (input == null) throw new IOException("Resource not found: " + path);
				try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
					load(gson, reader, listener);
				}
				loaded++;
			}
			catch (final IOException | JsonParseException | IllegalArgumentException e) {
				failed++;
				System.err.println("Failed to load Ability Builder config: " + path);
				e.printStackTrace();
			}
		}
		System.out.println("[War3Abilities] CONFIG_FILES loaded=" + loaded + " discovered=" + paths.size()
				+ " failed=" + failed);
		if (paths.isEmpty()) {
			System.err.println("[War3Abilities] No abilityBehaviors/*.json was enumerated from "
					+ dataSource.getClass().getSimpleName()
					+ "; ability registration will fall back to hardcoded codes only");
		}
	}

	/** File-based entry point retained for the standalone configuration tools. */
	public static void loadAbilityBuilderFiles(final AbilityBuilderFileListener listener) {
		final Gson gson = AbilityBuilderGsonBuilder.create();
		try {
			loadAbilityBuilderFile(gson, new File("abilityBehaviors"), listener);
		}
		catch (final FileNotFoundException e) { e.printStackTrace(); }
	}

	public static void loadAbilityBuilderFile(final Gson gson, final File file,
			final AbilityBuilderFileListener listener) throws FileNotFoundException {
		if (file.isDirectory()) {
			final File[] children = file.listFiles();
			if (children != null) {
				java.util.Arrays.sort(children);
				for (final File child : children) loadAbilityBuilderFile(gson, child, listener);
			}
			return;
		}
		if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".json")) return;
		try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			load(gson, reader, listener);
		}
		catch (final IOException | JsonParseException | IllegalArgumentException e) {
			System.err.println("Failed to load Ability Builder config: " + file);
			e.printStackTrace();
		}
	}

	private static void load(final Gson gson, final Reader reader, final AbilityBuilderFileListener listener) {
		final AbilityBuilderFile behaviors = gson.fromJson(reader, AbilityBuilderFile.class);
		if (behaviors == null || behaviors.getAbilityList() == null) throw new JsonParseException("Missing abilityList");
		for (final AbilityBuilderParser behavior : behaviors.getAbilityList()) listener.callback(behavior);
	}

	public interface AbilityBuilderFileListener {
		void callback(AbilityBuilderParser behavior);
	}
}
