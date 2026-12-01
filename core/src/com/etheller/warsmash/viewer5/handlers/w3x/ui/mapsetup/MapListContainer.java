package com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame.ListBoxSelelectionListener;
import com.etheller.warsmash.util.ListItemEnum;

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
		final Collection<String> listfile = dataSource.getListfile();
		final List<String> displayItemPaths = new ArrayList<>();
		for (final String file : listfile == null ? java.util.Collections.<String>emptyList() : listfile) {
			if ((file.toLowerCase().endsWith(".w3x") || file.toLowerCase().endsWith(".w3m")) && !file.contains("/")
					&& !file.contains("\\")) {
				displayItemPaths.add(file);
			}
		}
		for (final String displayItemPath : displayItemPaths) {
			final long itemStarted = com.etheller.warsmash.util.StartupDiagnostics.begin("map " + displayItemPath);
			this.mapListBox.addItem(displayItemPath, ListItemEnum.ITEM_MAP, rootFrame, uiViewport);
			com.etheller.warsmash.util.StartupDiagnostics.end("map " + displayItemPath, itemStarted, 1);
		}
		this.mapListBox.sortItems();
		this.mapListContainer.add(this.mapListBox);
		com.etheller.warsmash.util.StartupDiagnostics.end("MapListContainer", started, displayItemPaths.size());
	}

	public void addSelectionListener(final ListBoxSelelectionListener listener) {
		this.mapListBox.setSelectionListener(listener);
	}

	public String getSelectedItem() {
		return this.mapListBox.getSelectedItem();
	}
}
