package com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** Lobby defaults for a new local single-player game, after the map's config() has run. */
public final class SinglePlayerMapSetup {
	private SinglePlayerMapSetup() {
	}

	/**
	 * Occupies only the first human slot. Keep the custom-game menu's computer defaults:
	 * enable the first computer, or every computer for fixed player settings, without
	 * clearing other author-configured computers or special/neutral controllers.
	 * Apply only to a fresh config, never to a saved game or an edited/network lobby.
	 *
	 * @return the local human slot, or -1 if the map has no human slot
	 */
	public static int initialize(final War3MapConfig config, final int maxPlayers,
			final boolean fixedPlayerSettings, final String profileName) {
		int localPlayerIndex = -1;
		boolean foundComputer = false;
		for (int i = 0; i < maxPlayers; i++) {
			final CBasePlayer player = config.getPlayer(i);
			if (player == null) {
				continue;
			}
			if (player.getController() == CMapControl.USER) {
				if (localPlayerIndex == -1) {
					player.setSlotState(CPlayerSlotState.PLAYING);
					if (profileName != null) {
						player.setName(profileName);
					}
					localPlayerIndex = i;
				}
				else {
					player.setSlotState(CPlayerSlotState.EMPTY);
				}
			}
			else if (player.getController() == CMapControl.COMPUTER) {
				if (!foundComputer || fixedPlayerSettings) {
					player.setSlotState(CPlayerSlotState.PLAYING);
				}
				foundComputer = true;
			}
		}
		return localPlayerIndex;
	}

	/** Reads the current lobby selection without reapplying defaults or inventing player 0. */
	public static int findLocalPlayer(final War3MapConfig config, final int maxPlayers) {
		if (config != null) {
			for (int i = 0; i < maxPlayers; i++) {
				final CBasePlayer player = config.getPlayer(i);
				if ((player != null) && (player.getController() == CMapControl.USER)
						&& (player.getSlotState() == CPlayerSlotState.PLAYING)) {
					return i;
				}
			}
		}
		return -1;
	}
}
