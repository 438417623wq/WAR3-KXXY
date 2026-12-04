package net.warsmash.parsers.jass;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.value.visitor.*;
import com.etheller.warsmash.save.*;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.units.custom.*;
import com.etheller.warsmash.util.*;
import net.warsmash.parsers.jass.*;

/** Regression checks for the selectively adapted 1.27 backports. No game assets required. */
public final class Compatibility127Test {
    private static int checks;
    private static void equal(Object expected, Object actual, String name) {
        checks++;
        if (!Objects.equals(expected, actual)) throw new AssertionError(name + ": expected=" + expected + ", actual=" + actual);
    }
    private static void check(boolean condition, String name) { equal(true, condition, name); }
    private static ByteArrayInputStream input(String text) { return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)); }
    private static DataTable slk(String... rows) throws Exception {
        DataTable table = new DataTable(StringBundle.EMPTY);
        table.readSLK(input(String.join("\r\n", rows)));
        return table;
    }
    private static String literal(String content) throws Exception {
        SmashJassLexer lexer = new SmashJassLexer(new StringReader("\"" + content + "\""));
        equal(SmashJassParser.Lexer.STRING_LITERAL, lexer.yylex(), "literal token");
        String value = (String) lexer.getLVal();
        equal(0, lexer.yylex(), "literal ends");
        return value;
    }
    public static void main(String[] args) throws Exception {
        // Handles retain typed nulls, including unallocated entries at the upper bound.
        HandleJassType unit = new HandleJassType(null, "unit");
        ArrayJassValue handles = new ArrayJassValue(new ArrayJassType(unit));
        for (int i : new int[] {0, 8191, JassSettings.MAX_ARRAY_SIZE - 1}) {
            JassValue value = handles.get(i);
            equal(unit, value.visit(JassTypeGettingValueVisitor.getInstance()), "typed null");
            equal(null, value.visit(ObjectJassValueVisitor.getInstance()), "null handle");
        }
        equal(0, handles.storedLength(), "reads do not allocate");
        handles.set(null, 2, null);
        equal(unit, handles.get(2).visit(JassTypeGettingValueVisitor.getInstance()), "explicit null");
        for (int i = 0; i < 1000; i++) equal(0, new ArrayJassValue(new ArrayJassType(JassType.INTEGER)).storedLength(), "empty array");
        ArrayJassValue integers = new ArrayJassValue(new ArrayJassType(JassType.INTEGER));
        integers.set(null, 3, IntegerJassValue.of(91));
        equal(16, integers.storedLength(), "small write stays small");
        equal(91, ((IntegerJassValue) integers.get(3)).getValue(), "small write");
        equal(IntegerJassValue.ZERO, integers.get(1000), "unallocated zero");
        integers.set(null, JassSettings.MAX_ARRAY_SIZE - 1, IntegerJassValue.of(12345));
        equal(12345, ((IntegerJassValue) integers.get(JassSettings.MAX_ARRAY_SIZE - 1)).getValue(), "last index");
        equal(91, ((IntegerJassValue) integers.get(3)).getValue(), "growth retains values");
        try { integers.set(new GlobalScope(), JassSettings.MAX_ARRAY_SIZE, IntegerJassValue.ZERO); throw new AssertionError("overflow write accepted"); }
        catch (com.etheller.interpreter.ast.debug.JassException expected) { checks++; }
        try { integers.get(-1); throw new AssertionError("negative index accepted"); }
        catch (ArrayIndexOutOfBoundsException expected) { checks++; }
        integers.clear(); equal(0, integers.storedLength(), "clear releases storage");
        equal(IntegerJassValue.ZERO, integers.get(3), "clear resets values");
        equal(BooleanJassValue.FALSE, new ArrayJassValue(new ArrayJassType(JassType.BOOLEAN)).get(55), "false default");
        equal(RealJassValue.ZERO, new ArrayJassValue(new ArrayJassType(JassType.REAL)).get(55), "real default");
        for (int n : new int[] {-129, -128, 0, 1024, 1025, Integer.MIN_VALUE, Integer.MAX_VALUE}) equal(n, IntegerJassValue.of(n).getValue(), "integer unchanged");
        check(IntegerJassValue.of(500) == IntegerJassValue.of(500), "integer cache reuse");
        check(IntegerJassValue.of(0) == IntegerJassValue.ZERO, "canonical integer zero");

        GlobalScope scope = new GlobalScope();
        scope.createGlobalArray("udg_values", new ArrayJassType(JassType.INTEGER));
        scope.createGlobalArray("udg_empty", new ArrayJassType(unit));
        ArrayJassValue saved = (ArrayJassValue) scope.getAssignableGlobal("udg_values").getValue();
        saved.set(scope, 3, IntegerJassValue.of(72));
        saved.set(scope, 8191, IntegerJassValue.of(93));
        SaveSnapshot snapshot = new SaveSnapshot();
        JassGlobalSnapshot.capture(scope, snapshot, null);
        saved.set(scope, 20000, IntegerJassValue.of(999));
        JassGlobalSnapshot.restore(scope, snapshot, Collections.emptyMap(), null);
        equal(72, ((IntegerJassValue) saved.get(3)).getValue(), "save low value");
        equal(93, ((IntegerJassValue) saved.get(8191)).getValue(), "save high value");
        equal(0, ((IntegerJassValue) saved.get(20000)).getValue(), "save clears stale values");
        equal(8192, saved.storedLength(), "save preserves sparse capacity");
        equal(0, ((ArrayJassValue) scope.getAssignableGlobal("udg_empty").getValue()).storedLength(), "empty save remains empty");

        equal("a\nb\tc\r\b\f\"'\\", literal("a\\nb\\tc\\r\\b\\f\\\"\\'\\\\"), "all string escapes");
        equal("Maps\\new.txt", literal("Maps\\\\new.txt"), "asset path backslash");
        equal("a\\nb", literal("a\\\\nb"), "one pass escape decoding");
        equal("a\\\nb", literal("a\\\\\\nb"), "mixed escapes");
        try { literal("a\\qb"); throw new AssertionError("invalid escape accepted"); }
        catch (IllegalStateException expected) { check(expected.getMessage().contains("Invalid string escape"), "escape error context"); }

        WTSFile wts = new WTSFile(input("\uFEFFSTRING\t42 // label\n{\n地图名称\n}\nSTRING 42\n{\nsecond\n}\nSTRING 99999999999999999999999\n{\nbad\n}\nSTRING   7 \n{\nnext\n}\n"));
        equal("地图名称", wts.get(42), "tabbed WTS header and first duplicate");
        equal("next", wts.get(7), "WTS recovers after overflowing header");
        equal(null, wts.get(99), "missing WTS stays missing");

        DataTable reverse = slk("ID;PWXL;N;E", "B;X4;Y4;D0", "C;X1;Y1;K\"unitBalanceID\"", "C;X2;K\"HP\"", "C;X3;K\"spd\"", "C;X4;K\"type\"", "C;X4;Y2;K\"_\"", "C;X3;K270", "C;X2;K420", "C;X1;K\"hfoo\"", "C;Y3;K\"u00Z\"", "C;X2;K220", "C;X4;K\"Peon,undead\"", "C;Y4;K\"x\"", "C;X2;K150", "C;X1;K\"n01F\"", "E");
        equal("420", reverse.get("hfoo").getField("HP"), "reverse row HP");
        equal("270", reverse.get("hfoo").getField("spd"), "reverse row speed");
        equal("undead", reverse.get("u00Z").getField("type", 1), "SLK list value");
        equal("", reverse.get("u00Z").getField("spd"), "SLK omitted cell");
        equal("150", reverse.get("n01F").getField("HP"), "alternating SLK row");
        DataTable classic = slk("\uFEFFID;PWXL;N;E", "B;X3;Y4;D0", "C;X1;Y1;K\"alias\"", "C;X2;K\"Cool1\"", "C;X3;K\"Rng1\"", "C;X1;Y2;K\"ANvc\"", "C;X2;K90", "C;X3;K800", "C;X3;Y3;K\"-\"", "C;X1;Y4;K\"ANin\"", "C;X2;K180", "E");
        equal("90", classic.get("ANvc").getField("Cool1"), "classic cooldown");
        equal("-", classic.get("ANvc").getField("Rng1"), "classic keyless row");
        equal("180", classic.get("ANin").getField("Cool1"), "classic next row");
        equal(0, slk("").keySet().size(), "empty SLK");

        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            Map<StringKey,String> keys = new HashMap<>(); keys.put(new StringKey("ITEMID"), "item");
            equal("item", keys.get(new StringKey("itemid")), "Turkish locale object lookup");
            for (String[] pair : new String[][] {{"I", "ı"}, {"Σ", "ς"}, {"ITEM", "item"}}) {
                StringKey a = new StringKey(pair[0]), b = new StringKey(pair[1]);
                check(a.equals(b), "case insensitive equality"); equal(a.hashCode(), b.hashCode(), "equal keys hash equally");
            }
            equal(new StringKey(null).hashCode(), new StringKey(null).hashCode(), "null key hash");
        } finally { Locale.setDefault(previous); }
        System.out.println("PASS Compatibility127Test: " + checks + " assertions (arrays, saves, integers, strings, WTS, SLK, locale)");
    }
}
