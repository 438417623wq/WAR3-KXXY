package com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame.ListBoxSelelectionListener;
import com.etheller.warsmash.util.AbstractListItemProperty;
import com.etheller.warsmash.util.ListItemMapProperty;

public class MapListContainer {
	private final SimpleFrame mapListContainer;
	private final ListBoxFrame mapListBox;

	public MapListContainer(final GameUI rootFrame, final Viewport uiViewport, final String containerKey,
			final DataSource dataSource, final BitmapFont font) {
		final long started = com.etheller.warsmash.util.StartupDiagnostics.begin("MapListContainer");
		this.mapListContainer = (SimpleFrame) rootFrame.getFrameByName(containerKey, 0);
		this.mapListBox = (ListBoxFrame) rootFrame.createFrameByType("LISTBOX", "MapListBox", this.mapListContainer,
				"WITHCHILDREN", 0);
		this.mapListBox.setSetAllPoints(true);
		this.mapListBox.setFrameFont(font);

		final List<AbstractListItemProperty> items = new ArrayList<>();
		for (final String path : collectMapPaths(dataSource)) {
			final long itemStarted = com.etheller.warsmash.util.StartupDiagnostics.begin("map " + path);
			items.add(toListItem(dataSource, path));
			com.etheller.warsmash.util.StartupDiagnostics.end("map " + path, itemStarted, 1);
		}
		this.mapListBox.setItems(items, rootFrame, uiViewport);
		this.mapListBox.sortItems();
		this.mapListContainer.add(this.mapListBox);
		com.etheller.warsmash.util.StartupDiagnostics.end("MapListContainer", started, items.size());
	}

	/**
	 * Every playable map in the data source, including the ones under {@code Maps\Download\} and
	 * friends.
	 *
	 * <p>
	 * This used to keep only entries with no path separator, i.e. the maps sitting in the MPQ
	 * roots. On this port the user's own maps live in the game folder as plain files, so the list
	 * showed the six stock maps and nothing the user had actually added.
	 */
	private static List<String> collectMapPaths(final DataSource dataSource) {
		final Collection<String> listfile = dataSource == null ? null : dataSource.getListfile();
		if (listfile == null) {
			return java.util.Collections.emptyList();
		}
		// Case-insensitive de-duplication: a map present both inside an MPQ and as an extracted
		// file would otherwise show up twice and resolve to whichever copy came first.
		final Map<String, String> byKey = new LinkedHashMap<>();
		for (final String file : listfile) {
			if (file == null) {
				continue;
			}
			final String normalized = file.replace('\\', '/');
			final String lower = normalized.toLowerCase(Locale.ROOT);
			if (!lower.endsWith(".w3x") && !lower.endsWith(".w3m")) {
				continue;
			}
			if (lower.contains("war3map") || lower.contains("war3campaign")) {
				// Archive components that happen to match the extension; never a real map.
				continue;
			}
			byKey.putIfAbsent(lower, normalized);
		}
		return new ArrayList<>(byKey.values());
	}

	private static AbstractListItemProperty toListItem(final DataSource dataSource, final String path) {
		final String fileName = path.substring(path.lastIndexOf('/') + 1);
		final String fallbackTitle = stripExtension(fileName);
		final Header header = readHeader(dataSource, path);
		if (header == null) {
			return ListItemMapProperty.fromHeader(path, fallbackTitle, 0);
		}
		return ListItemMapProperty.fromHeader(path, header.title, header.players);
	}

	private static final class Header {
		final String title;
		final int players;

		Header(final String title, final int players) {
			this.title = title;
			this.players = players;
		}
	}

	/**
	 * Reads the {@code HM3W} header a map file starts with: magic, four bytes, a NUL-terminated
	 * name, four flag bytes and the player count.
	 */
	private static Header readHeader(final DataSource dataSource, final String path) {
		final byte[] buffer = new byte[512];
		int read = 0;
		try (InputStream in = dataSource.getResourceAsStream(path)) {
			if (in == null) {
				return null;
			}
			int count;
			while ((read < buffer.length) && ((count = in.read(buffer, read, buffer.length - read)) > 0)) {
				read += count;
			}
		}
		catch (final IOException e) {
			return null;
		}
		if ((read < 12) || (buffer[0] != 'H') || (buffer[1] != 'M') || (buffer[2] != '3') || (buffer[3] != 'W')) {
			return null;
		}
		int end = 8;
		while ((end < read) && (buffer[end] != 0)) {
			end++;
		}
		String title = null;
		if (end > 8) {
			title = new String(buffer, 8, end - 8, java.nio.charset.StandardCharsets.UTF_8);
			title = stripColorCodes(title).trim();
			if (title.isEmpty() || title.startsWith("TRIGSTR_")) {
				title = null;
			}
		}
		int players = 0;
		final int playersOffset = end + 1 + 4;
		if ((playersOffset + 4) <= read) {
			final int parsed = (buffer[playersOffset] & 0xFF) | ((buffer[playersOffset + 1] & 0xFF) << 8)
					| ((buffer[playersOffset + 2] & 0xFF) << 16) | ((buffer[playersOffset + 3] & 0xFF) << 24);
			if ((parsed >= 1) && (parsed <= 24)) {
				players = parsed;
			}
		}
		if (title == null) {
			return null;
		}
		return new Header(title, players);
	}

	private static String stripColorCodes(final String input) {
		return input.replaceAll("(?i)\\|c[0-9a-f]{8}", "").replaceAll("(?i)\\|r", "");
	}

	private static String stripExtension(final String fileName) {
		final int dot = fileName.lastIndexOf('.');
		return dot > 0 ? fileName.substring(0, dot) : fileName;
	}

	public void addSelectionListener(final ListBoxSelelectionListener listener) {
		this.mapListBox.setSelectionListener(listener);
	}

	public String getSelectedItem() {
		return this.mapListBox.getSelectedItem();
	}
}
