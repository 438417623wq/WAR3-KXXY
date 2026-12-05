package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Per-map ownership and player-to-board assignment; also usable in headless tests. */
public final class CLeaderboardManager {
	private final List<CLeaderboard> leaderboards = new ArrayList<>();
	private final List<CLeaderboard> readOnlyLeaderboards = Collections.unmodifiableList(this.leaderboards);
	private final Map<Integer, CLeaderboard> playerLeaderboards = new HashMap<>();

	public CLeaderboard createLeaderboard(final int handleId) {
		final CLeaderboard leaderboard = new CLeaderboard(handleId);
		this.leaderboards.add(leaderboard);
		return leaderboard;
	}

	public List<CLeaderboard> getLeaderboards() {
		return this.readOnlyLeaderboards;
	}

	public void setPlayerLeaderboard(final int playerIndex, final CLeaderboard leaderboard) {
		if (playerIndex < 0) return;
		if (leaderboard == null || leaderboard.isDestroyed()) {
			this.playerLeaderboards.remove(playerIndex);
		}
		else {
			this.playerLeaderboards.put(playerIndex, leaderboard);
		}
	}

	public CLeaderboard getPlayerLeaderboard(final int playerIndex) {
		final CLeaderboard leaderboard = this.playerLeaderboards.get(playerIndex);
		return leaderboard == null || leaderboard.isDestroyed() ? null : leaderboard;
	}

	public void destroyLeaderboard(final CLeaderboard leaderboard) {
		if (leaderboard != null) {
			leaderboard.destroy();
			this.leaderboards.remove(leaderboard);
			this.playerLeaderboards.values().removeIf(value -> value == leaderboard);
		}
	}

	public void clear() {
		for (final CLeaderboard leaderboard : this.leaderboards) leaderboard.destroy();
		this.leaderboards.clear();
		this.playerLeaderboards.clear();
	}
}
