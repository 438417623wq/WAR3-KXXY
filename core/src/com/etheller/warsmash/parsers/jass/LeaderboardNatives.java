package com.etheller.warsmash.parsers.jass;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntSupplier;

import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CLeaderboardManager;

/** Common.j leaderboard natives. Register before common.j native declarations are bound. */
public final class LeaderboardNatives {
	private LeaderboardNatives() { }

	public static void register(final JassNativeManager natives, final CLeaderboardManager manager,
			final IntSupplier handleIds, final HandleJassType leaderboardType) {
		natives.createNative("CreateLeaderboard", (a, g, t) ->
				new HandleJassValue(leaderboardType, manager.createLeaderboard(handleIds.getAsInt())));
		natives.createNative("DestroyLeaderboard", (a, g, t) -> {
			manager.destroyLeaderboard(board(a, 0));
			return null;
		});
		mutation(natives, "LeaderboardDisplay", (b, a) -> b.setVisible(flag(a, 1)));
		natives.createNative("IsLeaderboardDisplayed", (a, g, t) -> {
			final CLeaderboard b = board(a, 0);
			return BooleanJassValue.of(b != null && b.isVisible());
		});
		natives.createNative("LeaderboardGetItemCount", (a, g, t) -> {
			final CLeaderboard b = board(a, 0);
			return IntegerJassValue.of(b == null ? 0 : b.getItemCount());
		});
		mutation(natives, "LeaderboardSetSizeByItemCount", (b, a) -> b.setSizeByItemCount(integer(a, 1)));
		mutation(natives, "LeaderboardAddItem", (b, a) -> b.addItem(string(a, 1), integer(a, 2), player(a, 3)));
		mutation(natives, "LeaderboardRemoveItem", (b, a) -> b.removeItem(integer(a, 1)));
		mutation(natives, "LeaderboardRemovePlayerItem", (b, a) -> b.removePlayerItem(player(a, 1)));
		mutation(natives, "LeaderboardClear", (b, a) -> b.clear());
		mutation(natives, "LeaderboardSortItemsByValue", (b, a) -> b.sortByValue(flag(a, 1)));
		mutation(natives, "LeaderboardSortItemsByPlayer", (b, a) -> b.sortByPlayer(flag(a, 1)));
		mutation(natives, "LeaderboardSortItemsByLabel", (b, a) -> b.sortByLabel(flag(a, 1)));
		natives.createNative("LeaderboardHasPlayerItem", (a, g, t) -> {
			final CLeaderboard b = board(a, 0);
			return BooleanJassValue.of(b != null && b.getPlayerIndex(player(a, 1)) >= 0);
		});
		natives.createNative("LeaderboardGetPlayerIndex", (a, g, t) -> {
			final CLeaderboard b = board(a, 0);
			return IntegerJassValue.of(b == null ? -1 : b.getPlayerIndex(player(a, 1)));
		});
		mutation(natives, "LeaderboardSetLabel", (b, a) -> b.setLabel(string(a, 1)));
		natives.createNative("LeaderboardGetLabelText", (a, g, t) -> {
			final CLeaderboard b = board(a, 0);
			return new StringJassValue(b == null ? "" : b.getLabel());
		});
		natives.createNative("PlayerSetLeaderboard", (a, g, t) -> {
			manager.setPlayerLeaderboard(player(a, 0), board(a, 1));
			return null;
		});
		natives.createNative("PlayerGetLeaderboard", (a, g, t) -> {
			final CLeaderboard b = manager.getPlayerLeaderboard(player(a, 0));
			return b == null ? leaderboardType.getNullValue() : new HandleJassValue(leaderboardType, b);
		});
		mutation(natives, "LeaderboardSetLabelColor", (b, a) ->
				b.setLabelColor(integer(a, 1), integer(a, 2), integer(a, 3), integer(a, 4)));
		mutation(natives, "LeaderboardSetValueColor", (b, a) ->
				b.setValueColor(integer(a, 1), integer(a, 2), integer(a, 3), integer(a, 4)));
		mutation(natives, "LeaderboardSetStyle", (b, a) ->
				b.setStyle(flag(a, 1), flag(a, 2), flag(a, 3), flag(a, 4)));
		mutation(natives, "LeaderboardSetItemValue", (b, a) -> b.setItemValue(integer(a, 1), integer(a, 2)));
		mutation(natives, "LeaderboardSetItemLabel", (b, a) -> b.setItemLabel(integer(a, 1), string(a, 2)));
		mutation(natives, "LeaderboardSetItemStyle", (b, a) ->
				b.setItemStyle(integer(a, 1), flag(a, 2), flag(a, 3), flag(a, 4)));
		mutation(natives, "LeaderboardSetItemLabelColor", (b, a) ->
				b.setItemLabelColor(integer(a, 1), integer(a, 2), integer(a, 3), integer(a, 4), integer(a, 5)));
		mutation(natives, "LeaderboardSetItemValueColor", (b, a) ->
				b.setItemValueColor(integer(a, 1), integer(a, 2), integer(a, 3), integer(a, 4), integer(a, 5)));
	}

	private static void mutation(final JassNativeManager natives, final String name,
			final BiConsumer<CLeaderboard, List<JassValue>> action) {
		natives.createNative(name, (a, g, t) -> {
			final CLeaderboard b = board(a, 0);
			if (b != null && !b.isDestroyed()) action.accept(b, a);
			return null;
		});
	}

	private static CLeaderboard board(final List<JassValue> args, final int index) {
		final JassValue value = args.get(index);
		return value == null ? null : value.visit(ObjectJassValueVisitor.<CLeaderboard>getInstance());
	}

	private static int player(final List<JassValue> args, final int index) {
		final JassValue value = args.get(index);
		final CPlayer player = value == null ? null : value.visit(ObjectJassValueVisitor.<CPlayer>getInstance());
		return player == null ? -1 : player.getId();
	}

	private static int integer(final List<JassValue> args, final int index) {
		return args.get(index).visit(IntegerJassValueVisitor.getInstance());
	}

	private static boolean flag(final List<JassValue> args, final int index) {
		return args.get(index).visit(BooleanJassValueVisitor.getInstance());
	}

	private static String string(final List<JassValue> args, final int index) {
		return args.get(index).visit(StringJassValueVisitor.getInstance());
	}
}
