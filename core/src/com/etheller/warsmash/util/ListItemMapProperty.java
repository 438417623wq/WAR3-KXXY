package com.etheller.warsmash.util;

import java.io.IOException;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

public class ListItemMapProperty extends AbstractListItemProperty {

	public final String mapName;
	public final int playerCount;
	public final MapType mapType;

	public ListItemMapProperty(ListItemEnum dataType, String rawValue, GameUI gameUI, DataSource data) {
		super(dataType, rawValue);

		try {
			final War3Map map = War3MapViewer.beginLoadingMap(data, rawValue);
			final War3MapW3i mapInfo = map.readMapInformation();
			final WTS wtsFile = Warcraft3MapObjectData.loadWTS(map);
			gameUI.setMapStrings(wtsFile);

			final String mapNameString = gameUI.getTrigStr(mapInfo.getName());
			this.mapName = mapNameString == null ? mapInfo.getName() : mapNameString;
			this.playerCount = mapInfo.getPlayers().size();
			this.mapType = (mapInfo.hasFlag(War3MapW3iFlags.MELEE_MAP)) ? MapType.MELEE_MAP : MapType.CUSTOM_MAP;
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	/**
	 * Builds an entry from an already-parsed {@code HM3W} header.
	 *
	 * <p>
	 * Opening every archive to read its {@code war3map.w3i} costs a full MPQ open per map, which is
	 * several seconds once a user has a few hundred maps in their Maps folder. The custom game
	 * list therefore reads the 512-byte header instead and falls back to this constructor.
	 */
	public static ListItemMapProperty fromHeader(final String rawValue, final String mapName, final int playerCount) {
		return new ListItemMapProperty(ListItemEnum.ITEM_MAP, rawValue, mapName, playerCount);
	}

	private ListItemMapProperty(final ListItemEnum dataType, final String rawValue, final String mapName,
			final int playerCount) {
		super(dataType, rawValue);
		this.mapName = mapName;
		this.playerCount = playerCount;
		this.mapType = MapType.CUSTOM_MAP;
	}

	@Override
	public int compare(AbstractListItemProperty itemProperty) {
		if (getItemType() != itemProperty.getItemType()) {
			throw new RuntimeException("Cannot compare with mix items");
		}
		final ListItemMapProperty mapProperty = (ListItemMapProperty) itemProperty;
		if (this.playerCount == mapProperty.playerCount) {
			return this.mapName.compareTo(mapProperty.mapName);
		}
		else {
			return Integer.compare(this.playerCount, mapProperty.playerCount);
		}
	}
}
