import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.value.visitor.*;
import com.etheller.warsmash.parsers.jass.LeaderboardNatives;
import com.etheller.warsmash.units.custom.WTSFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CLeaderboardManager;
import net.warsmash.parsers.jass.SmashJassParser;

/** No GL or Gradle: exercises native argument dispatch and original Blizzard.j helpers. */
public final class LeaderboardTest {
    private static int checks;
    private static final HandleJassType BOARD = new HandleJassType(null, "leaderboard");
    private static final HandleJassType PLAYER = new HandleJassType(null, "player");

    public static void main(String[] args) throws Exception {
        final Path root = Paths.get(args[0]);
        model();
        nativesTest();
        originalBlizzardHelpers(root);
        System.out.println("PASS: " + checks + " leaderboard assertions; model, 27 natives, original common.j/BJ helpers; no GL");
    }

    private static void model() {
        CLeaderboardManager manager = new CLeaderboardManager();
        CLeaderboard board = manager.createLeaderboard(100);
        check(board.getHandleId() == 100 && !board.isVisible() && board.getItemCount() == 0, "initial state");
        manager.setPlayerLeaderboard(0, board);
        manager.setPlayerLeaderboard(1, board);
        board.setLabel("|cffffcc00得分|r");
        board.addItem("Zulu", Integer.MIN_VALUE, 2);
        board.addItem("Alpha", Integer.MAX_VALUE, 1);
        board.addItem("Beta", Integer.MAX_VALUE, 3);
        board.setItemLabelColor(2, 1, 2, 3, 4);
        board.setItemStyle(2, false, true, false);
        board.sortByValue(false);
        check(board.getItems().get(0).getPlayerIndex() == 1, "descending extreme integer values");
        check(board.getItems().get(1).getPlayerIndex() == 3, "stable score ties");
        check(board.getPlayerIndex(2) == 2 && board.getPlayerIndex(9) == -1, "zero-based player lookup");
        check(board.getItems().get(1).getLabelColor() == 0x01020304, "item colour follows sorted player");
        check(!board.getItems().get(1).isShowLabel() && !board.getItems().get(1).isShowIcon(), "item style follows sorted player");
        board.setItemValue(board.getPlayerIndex(2), Integer.MAX_VALUE);
        board.sortByValue(false);
        check(board.getPlayerIndex(2) == 2, "stable equal values after update");
        board.setItemValue(-1, 123);
        board.setItemValue(99, 123);
        check(board.getItems().get(0).getValue() == Integer.MAX_VALUE, "missing player cannot change first item");
        board.sortByLabel(true);
        check(board.getItems().get(0).getLabel().equals("Alpha"), "label ascending");
        board.sortByLabel(false);
        check(board.getItems().get(0).getLabel().equals("Zulu"), "label descending");
        board.sortByPlayer(true);
        check(board.getItems().get(0).getPlayerIndex() == 1, "player ascending");
        board.sortByPlayer(false);
        check(board.getItems().get(0).getPlayerIndex() == 3, "player descending");
        board.sortByValue(true);
        board.setLabelColor(-1, 999, 64, 128);
        check(board.getLabelColor() == 0x00FF4080, "clamped RGBA colour");
        check(board.getItems().get(0).getLabelColor() == 0x00FF4080, "board label colour updates existing rows");
        board.setValueColor(20, 40, 60, 80);
        board.addItem(null, -5, -1);
        check(board.getItems().get(3).getValueColor() == 0x14283C50, "new rows inherit value colour");
        check(board.getItems().get(3).getLabel().isEmpty() && board.getPlayerIndex(-1) == -1, "unassociated item and null label");
        board.setStyle(false, true, false, true);
        check(!board.isShowLabel() && board.isShowNames() && !board.isShowValues() && board.isShowIcons(), "board style");
        board.setSizeByItemCount(-1);
        check(board.getSizeByItemCount() == -1 && board.getItemCount() == 4, "BJ no-title size does not delete items");
        expect(UnsupportedOperationException.class, () -> board.getItems().clear(), "read-only item list");
        expect(UnsupportedOperationException.class, () -> manager.getLeaderboards().clear(), "read-only board list");
        long revision = board.getRevision();
        board.removePlayerItem(2);
        check(board.getItemCount() == 3 && board.getPlayerIndex(2) == -1 && board.getRevision() > revision, "remove associated item");
        CLeaderboard replacement = manager.createLeaderboard(101);
        manager.setPlayerLeaderboard(0, replacement);
        manager.destroyLeaderboard(board);
        check(manager.getPlayerLeaderboard(0) == replacement && manager.getPlayerLeaderboard(1) == null, "destroy clears only matching assignments");
        board.setLabel("revived");
        board.addItem("revived", 1, 0);
        board.setVisible(true);
        check(board.isDestroyed() && !board.isVisible() && board.getItemCount() == 0 && board.getLabel().isEmpty(), "destroyed handle cannot revive");
        manager.setPlayerLeaderboard(0, null);
        check(manager.getPlayerLeaderboard(0) == null, "explicit detach");
        manager.setPlayerLeaderboard(0, replacement);
        manager.clear();
        check(manager.getLeaderboards().isEmpty() && manager.getPlayerLeaderboard(0) == null && replacement.isDestroyed(), "map disposal clears state");
    }

    private static void nativesTest() {
        CapturingNatives natives = new CapturingNatives();
        CLeaderboardManager manager = new CLeaderboardManager();
        LeaderboardNatives.register(natives, manager, new AtomicInteger(1000)::incrementAndGet, BOARD);
        check(natives.functions.size() == 27, "all 27 core leaderboard natives registered");
        JassValue handle = natives.call("CreateLeaderboard");
        CLeaderboard board = handle.visit(ObjectJassValueVisitor.<CLeaderboard>getInstance());
        JassValue p0 = playerValue(0);
        JassValue p1 = playerValue(1);
        check(board.getHandleId() == 1001, "native uses map allocator");
        natives.call("LeaderboardSetLabel", handle, s("|cff00ff00中文 score|r"));
        check(natives.call("LeaderboardGetLabelText", handle).visit(StringJassValueVisitor.getInstance()).equals(board.getLabel()), "native title round trip");
        natives.call("PlayerSetLeaderboard", p0, handle);
        natives.call("PlayerSetLeaderboard", p1, handle);
        check(natives.call("PlayerGetLeaderboard", p0).visit(ObjectJassValueVisitor.getInstance()) == board, "player returns same board");
        natives.call("LeaderboardDisplay", handle, b(true));
        check(bool(natives.call("IsLeaderboardDisplayed", handle)), "display query");
        natives.call("LeaderboardAddItem", handle, s("Alice"), i(5), p0);
        natives.call("LeaderboardAddItem", handle, s("Bob"), i(10), p1);
        natives.call("LeaderboardSetSizeByItemCount", handle, i(2));
        check(integer(natives.call("LeaderboardGetItemCount", handle)) == 2 && board.getSizeByItemCount() == 2, "native count/size");
        check(bool(natives.call("LeaderboardHasPlayerItem", handle, p1)), "has player");
        natives.call("LeaderboardSortItemsByValue", handle, b(false));
        check(integer(natives.call("LeaderboardGetPlayerIndex", handle, p1)) == 0, "sort updates native index");
        natives.call("LeaderboardSetItemValue", handle, i(1), i(20));
        natives.call("LeaderboardSetItemLabel", handle, i(1), s("Zed"));
        natives.call("LeaderboardSortItemsByLabel", handle, b(true));
        check(board.getItems().get(0).getPlayerIndex() == 1, "label sort dispatch");
        natives.call("LeaderboardSortItemsByPlayer", handle, b(true));
        check(board.getItems().get(0).getPlayerIndex() == 0 && board.getItems().get(0).getValue() == 20, "value/label stay associated after sorting");
        natives.call("LeaderboardSetStyle", handle, b(false), b(true), b(false), b(true));
        natives.call("LeaderboardSetItemStyle", handle, i(0), b(false), b(true), b(false));
        check(!board.isShowLabel() && !board.isShowValues() && !board.getItems().get(0).isShowIcon(), "native styles");
        natives.call("LeaderboardSetLabelColor", handle, i(255), i(128), i(64), i(32));
        natives.call("LeaderboardSetValueColor", handle, i(1), i(2), i(3), i(4));
        check(board.getLabelColor() == 0xFF804020 && board.getValueColor() == 0x01020304, "native global colours");
        natives.call("LeaderboardSetItemLabelColor", handle, i(0), i(10), i(20), i(30), i(40));
        natives.call("LeaderboardSetItemValueColor", handle, i(0), i(50), i(60), i(70), i(80));
        check(board.getItems().get(0).getLabelColor() == 0x0A141E28 && board.getItems().get(0).getValueColor() == 0x323C4650, "native item colours");
        natives.call("LeaderboardRemovePlayerItem", handle, p1);
        check(!bool(natives.call("LeaderboardHasPlayerItem", handle, p1)), "remove player native");
        check(integer(natives.call("LeaderboardGetPlayerIndex", handle, p1)) == -1, "absent player returns -1");
        natives.call("LeaderboardRemoveItem", handle, i(0));
        check(board.getItemCount() == 0, "remove index native");
        natives.call("LeaderboardAddItem", handle, s("Again"), i(1), p0);
        natives.call("LeaderboardClear", handle);
        check(board.getItemCount() == 0, "clear native");
        expect(ClassCastException.class, () -> natives.call("LeaderboardDisplay", p0, b(true)), "wrong handle type is not swallowed");
        expect(IndexOutOfBoundsException.class, () -> natives.call("LeaderboardSetItemValue", handle), "missing arguments are not swallowed");
        natives.call("DestroyLeaderboard", handle);
        check(natives.call("PlayerGetLeaderboard", p0).visit(ObjectJassValueVisitor.getInstance()) == null, "destroy detaches player native");
        natives.call("LeaderboardDisplay", handle, b(true));
        check(!bool(natives.call("IsLeaderboardDisplayed", handle)), "destroyed display false");
        JassValue empty = BOARD.getNullValue();
        check(integer(natives.call("LeaderboardGetItemCount", empty)) == 0, "null count");
        check(integer(natives.call("LeaderboardGetPlayerIndex", empty, p0)) == -1, "null index");
        check(!bool(natives.call("IsLeaderboardDisplayed", empty)), "null display");
        check(natives.call("LeaderboardGetLabelText", empty).visit(StringJassValueVisitor.getInstance()).isEmpty(), "null label");
        natives.call("DestroyLeaderboard", empty);
        natives.call("LeaderboardDisplay", empty, b(true));
        natives.call("PlayerSetLeaderboard", PLAYER.getNullValue(), empty);
        check(natives.call("PlayerGetLeaderboard", PLAYER.getNullValue()).visit(ObjectJassValueVisitor.getInstance()) == null, "null player handle");
    }

    private static void originalBlizzardHelpers(Path root) throws Exception {
        JassProgram program = new JassProgram();
        WTSFile mapStrings = new WTSFile(root.resolve("diagnostics/map-script-audit-20261204-01/wormwar-02/war3map.wts"));
        program.setMapStringResolver(mapStrings::get);
        GlobalScope globals = program.getGlobalScope();
        HandleJassType boardType = globals.registerHandleType("leaderboard");
        HandleJassType playerType = globals.registerHandleType("player");
        HandleJassType forceType = globals.registerHandleType("force");
        CLeaderboardManager manager = new CLeaderboardManager();
        LeaderboardNatives.register(program.getJassNativeManager(), manager, new AtomicInteger(2000)::incrementAndGet, boardType);
        CPlayer[] players = new CPlayer[16];
        for (int id = 0; id < players.length; id++) players[id] = new CPlayer(null, new float[2], new War3MapConfigPlayer(id), null);
        program.getJassNativeManager().createNative("Player", (a,g,t) -> new HandleJassValue(playerType, players[integer(a.get(0))]));
        program.getJassNativeManager().createNative("GetPlayersAll", (a,g,t) -> new HandleJassValue(forceType, players));
        program.getJassNativeManager().createNative("IsPlayerInForce", (a,g,t) -> BooleanJassValue.of(
                a.get(0).visit(ObjectJassValueVisitor.<CPlayer>getInstance()).getId() < 2));
        String common = read(root.resolve("diagnostics/race-map-evidence/patch-common.j"));
        StringBuilder script = new StringBuilder();
        Matcher declarations = Pattern.compile("(?m)^native\\s+(?:CreateLeaderboard|DestroyLeaderboard|IsLeaderboardDisplayed|Leaderboard\\w+|PlayerSetLeaderboard|PlayerGetLeaderboard)\\s+.*$").matcher(common);
        int nativeCount = 0;
        while (declarations.find()) { script.append(declarations.group()).append('\n'); nativeCount++; }
        check(nativeCount == 27, "actual common.j has matching native set");
        script.append("native Player takes integer id returns player\n")
                .append("native GetPlayersAll takes nothing returns force\n")
                .append("native IsPlayerInForce takes player p, force f returns boolean\n")
                .append("globals\nconstant integer bj_MAX_PLAYERS = 12\nleaderboard bj_lastCreatedLeaderboard = null\nleaderboard lb = null\ninteger rank = 0\nendglobals\n");
        String blizzard = read(root.resolve(".tools/blizzard.j"));
        for (String helper : new String[] {"LeaderboardResizeBJ", "LeaderboardSetPlayerItemValueBJ", "LeaderboardSetPlayerItemLabelBJ",
                "LeaderboardSetPlayerItemStyleBJ", "LeaderboardSetLabelBJ", "ForceSetLeaderboardBJ", "CreateLeaderboardBJ",
                "LeaderboardAddItemBJ", "LeaderboardRemovePlayerItemBJ", "LeaderboardGetPlayerIndexBJ", "GetLastCreatedLeaderboard"}) {
            Matcher function = Pattern.compile("(?ms)^function " + helper + "\\s.*?^endfunction\\s*$").matcher(blizzard);
            check(function.find(), "original BJ exists: " + helper);
            script.append(function.group()).append('\n');
        }
        script.append(String.join("\n",
                "function setup takes nothing returns nothing",
                "set lb = CreateLeaderboardBJ(GetPlayersAll(), \"TRIGSTR_520\")",
                "call LeaderboardAddItemBJ(Player(0), lb, \"Alice\", 0)",
                "call LeaderboardAddItemBJ(Player(1), lb, \"Bob\", 0)",
                "endfunction",
                "function score takes nothing returns nothing",
                "call LeaderboardSetLabelBJ(lb, \"TRIGSTR_520\" + \": 25\")",
                "call LeaderboardSetPlayerItemValueBJ(Player(1), lb, 25)",
                "call LeaderboardSortItemsByValue(lb, false)",
                "set rank = LeaderboardGetPlayerIndexBJ(Player(1), lb)",
                "call LeaderboardSetPlayerItemValueBJ(Player(5), lb, 999)",
                "endfunction",
                "function replace takes nothing returns nothing",
                "call LeaderboardAddItemBJ(Player(1), lb, \"Bobby\", 30)",
                "call LeaderboardSetLabelBJ(lb, \"== Wave 01 ==\")",
                "endfunction",
                "function eliminate takes nothing returns nothing",
                "call LeaderboardRemovePlayerItemBJ(Player(1), lb)",
                "endfunction",
                "function teardown takes nothing returns nothing",
                "call DestroyLeaderboard(lb)",
                "endfunction", ""));
        new SmashJassParser(new StringReader(script.toString())).scanAndParse("leaderboard-common-bj-regression.j", program);
        program.initialize();
        run(globals, "setup");
        CLeaderboard board = manager.getPlayerLeaderboard(0);
        check(board != null && board.isVisible() && board.getItemCount() == 2, "CreateLeaderboardBJ creates visible populated board");
        check(board.getLabel().equals(mapStrings.get(520)) && !board.getLabel().startsWith("TRIGSTR_"), "real WormWar WTS title resolves before reaching native/model");
        check(manager.getPlayerLeaderboard(1) == board && manager.getPlayerLeaderboard(2) == null, "ForceSetLeaderboardBJ respects viewers");
        check(board.getSizeByItemCount() == 2, "BJ resize count");
        run(globals, "score");
        check(board.getLabel().equals(mapStrings.get(520) + ": 25"), "WTS title concatenation resolves before script execution");
        check(integer(globals.getGlobal("rank")) == 1, "BJ rank is one-based");
        check(board.getItems().get(0).getValue() == 25 && board.getItems().get(0).getPlayerIndex() == 1, "WormWar score + sort + absent player");
        run(globals, "replace");
        check(board.getItemCount() == 2 && board.getItems().get(board.getPlayerIndex(1)).getLabel().equals("Bobby"), "BJ duplicate add replaces item");
        check(board.getLabel().equals("== Wave 01 =="), "TD title updates");
        run(globals, "eliminate");
        check(board.getItemCount() == 1 && board.getSizeByItemCount() == 1 && board.getPlayerIndex(1) == -1, "WormWar elimination + resize");
        run(globals, "teardown");
        check(board.isDestroyed() && manager.getPlayerLeaderboard(0) == null && manager.getPlayerLeaderboard(1) == null, "JASS destroy detaches every viewer");
    }

    private static void run(GlobalScope globals, String function) {
        globals.runThreadUntilCompletion(globals.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY));
    }
    private static String read(Path path) throws Exception { return new String(Files.readAllBytes(path), StandardCharsets.UTF_8); }
    private static JassValue playerValue(int id) { return new HandleJassValue(PLAYER, new CPlayer(null, new float[2], new War3MapConfigPlayer(id), null)); }
    private static JassValue s(String value) { return new StringJassValue(value); }
    private static JassValue i(int value) { return IntegerJassValue.of(value); }
    private static JassValue b(boolean value) { return BooleanJassValue.of(value); }
    private static int integer(JassValue value) { return value.visit(IntegerJassValueVisitor.getInstance()); }
    private static boolean bool(JassValue value) { return value.visit(BooleanJassValueVisitor.getInstance()); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void expect(Class<? extends Throwable> type, Runnable call, String message) {
        try { call.run(); } catch (Throwable failure) { check(type.isInstance(failure), message + ": " + failure); return; }
        throw new AssertionError(message);
    }
    private static final class CapturingNatives extends JassNativeManager {
        final Map<String,JassFunction> functions = new LinkedHashMap<>();
        @Override public void createNative(String name, JassFunction function) {
            if (functions.put(name, function) != null) throw new AssertionError("duplicate native " + name);
        }
        JassValue call(String name, JassValue... arguments) { return functions.get(name).call(Arrays.asList(arguments), null, TriggerExecutionScope.EMPTY); }
    }
}
