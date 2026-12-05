package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.etheller.interpreter.ast.util.CHandle;

/** Script-owned leaderboard state. No frames or graphics context are needed. */
public final class CLeaderboard implements CHandle {
	private final int handleId;
	private final List<Item> items = new ArrayList<>();
	private final List<Item> readOnlyItems = Collections.unmodifiableList(this.items);
	private String label = "";
	private boolean visible;
	private boolean destroyed;
	private boolean showLabel = true;
	private boolean showNames = true;
	private boolean showValues = true;
	private boolean showIcons = true;
	private int labelColor = 0xFFFFFFFF;
	private int valueColor = 0xFFFFFFFF;
	private int sizeByItemCount;
	private long revision;

	public CLeaderboard(final int handleId) {
		this.handleId = handleId;
	}

	@Override
	public int getHandleId() { return this.handleId; }
	public String getLabel() { return this.label; }
	public boolean isVisible() { return this.visible && !this.destroyed; }
	public boolean isDestroyed() { return this.destroyed; }
	public int getItemCount() { return this.items.size(); }
	public List<Item> getItems() { return this.readOnlyItems; }
	public long getRevision() { return this.revision; }
	public int getSizeByItemCount() { return this.sizeByItemCount; }
	public boolean isShowLabel() { return this.showLabel; }
	public boolean isShowNames() { return this.showNames; }
	public boolean isShowValues() { return this.showValues; }
	public boolean isShowIcons() { return this.showIcons; }
	public int getLabelColor() { return this.labelColor; }
	public int getValueColor() { return this.valueColor; }

	public void setLabel(final String label) {
		if (!this.destroyed) {
			this.label = text(label);
			this.revision++;
		}
	}

	public void setVisible(final boolean visible) {
		if (!this.destroyed && this.visible != visible) {
			this.visible = visible;
			this.revision++;
		}
	}

	public void setSizeByItemCount(final int count) {
		if (!this.destroyed) {
			// Blizzard.j passes -1 for an empty board without a title.
			this.sizeByItemCount = Math.max(-1, count);
			this.revision++;
		}
	}

	public void addItem(final String label, final int value, final int playerIndex) {
		if (!this.destroyed) {
			this.items.add(new Item(text(label), value, playerIndex, this.labelColor, this.valueColor));
			this.revision++;
		}
	}

	/** Native indices are zero-based; BJ helpers add one for GUI positions. */
	public int getPlayerIndex(final int playerIndex) {
		if (playerIndex >= 0 && !this.destroyed) {
			for (int i = 0; i < this.items.size(); i++) {
				if (this.items.get(i).playerIndex == playerIndex) return i;
			}
		}
		return -1;
	}

	public void removeItem(final int index) {
		if (item(index) != null) {
			this.items.remove(index);
			this.revision++;
		}
	}

	public void removePlayerItem(final int playerIndex) {
		removeItem(getPlayerIndex(playerIndex));
	}

	public void clear() {
		if (!this.destroyed && !this.items.isEmpty()) {
			this.items.clear();
			this.revision++;
		}
	}

	public void sortByValue(final boolean ascending) {
		sort(Comparator.comparingInt(Item::getValue), ascending);
	}

	public void sortByPlayer(final boolean ascending) {
		sort(Comparator.comparingInt(Item::getPlayerIndex), ascending);
	}

	public void sortByLabel(final boolean ascending) {
		sort(Comparator.comparing(Item::getLabel, String.CASE_INSENSITIVE_ORDER), ascending);
	}

	private void sort(final Comparator<Item> comparator, final boolean ascending) {
		if (!this.destroyed) {
			// List.sort is stable: equal scores retain their previous order.
			this.items.sort(ascending ? comparator : comparator.reversed());
			this.revision++;
		}
	}

	public void setStyle(final boolean showLabel, final boolean showNames, final boolean showValues,
			final boolean showIcons) {
		if (!this.destroyed) {
			this.showLabel = showLabel;
			this.showNames = showNames;
			this.showValues = showValues;
			this.showIcons = showIcons;
			this.revision++;
		}
	}

	public void setLabelColor(final int red, final int green, final int blue, final int alpha) {
		if (!this.destroyed) {
			this.labelColor = rgba(red, green, blue, alpha);
			for (final Item item : this.items) item.labelColor = this.labelColor;
			this.revision++;
		}
	}

	public void setValueColor(final int red, final int green, final int blue, final int alpha) {
		if (!this.destroyed) {
			this.valueColor = rgba(red, green, blue, alpha);
			for (final Item item : this.items) item.valueColor = this.valueColor;
			this.revision++;
		}
	}

	public void setItemValue(final int index, final int value) {
		final Item item = item(index);
		if (item != null && item.value != value) {
			item.value = value;
			this.revision++;
		}
	}

	public void setItemLabel(final int index, final String label) {
		final Item item = item(index);
		if (item != null) {
			item.label = text(label);
			this.revision++;
		}
	}

	public void setItemStyle(final int index, final boolean showLabel, final boolean showValue,
			final boolean showIcon) {
		final Item item = item(index);
		if (item != null) {
			item.showLabel = showLabel;
			item.showValue = showValue;
			item.showIcon = showIcon;
			this.revision++;
		}
	}

	public void setItemLabelColor(final int index, final int red, final int green, final int blue, final int alpha) {
		final Item item = item(index);
		if (item != null) {
			item.labelColor = rgba(red, green, blue, alpha);
			this.revision++;
		}
	}

	public void setItemValueColor(final int index, final int red, final int green, final int blue, final int alpha) {
		final Item item = item(index);
		if (item != null) {
			item.valueColor = rgba(red, green, blue, alpha);
			this.revision++;
		}
	}

	public void destroy() {
		if (!this.destroyed) {
			this.destroyed = true;
			this.visible = false;
			this.items.clear();
			this.label = "";
			this.revision++;
		}
	}

	private Item item(final int index) {
		return !this.destroyed && index >= 0 && index < this.items.size() ? this.items.get(index) : null;
	}

	private static String text(final String value) { return value == null ? "" : value; }

	/** Packed RGBA8888, matching the renderer without depending on libGDX. */
	private static int rgba(final int red, final int green, final int blue, final int alpha) {
		return (channel(red) << 24) | (channel(green) << 16) | (channel(blue) << 8) | channel(alpha);
	}

	private static int channel(final int value) { return Math.max(0, Math.min(255, value)); }

	public static final class Item {
		private String label;
		private int value;
		private final int playerIndex;
		private boolean showLabel = true;
		private boolean showValue = true;
		private boolean showIcon = true;
		private int labelColor;
		private int valueColor;

		private Item(final String label, final int value, final int playerIndex, final int labelColor,
				final int valueColor) {
			this.label = label;
			this.value = value;
			this.playerIndex = playerIndex;
			this.labelColor = labelColor;
			this.valueColor = valueColor;
		}

		public String getLabel() { return this.label; }
		public int getValue() { return this.value; }
		public int getPlayerIndex() { return this.playerIndex; }
		public boolean isShowLabel() { return this.showLabel; }
		public boolean isShowValue() { return this.showValue; }
		public boolean isShowIcon() { return this.showIcon; }
		public int getLabelColor() { return this.labelColor; }
		public int getValueColor() { return this.valueColor; }
	}
}
