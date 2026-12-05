import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;

import net.warsmash.parsers.jass.SmashJassParser;

/** Parses and executes JASS; no game/UI objects or map assets are needed. */
public final class JassMapStringLiteralTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        resolvesBeforeConcatenation();
        exactReferencesAndFallbacks();
        programsKeepTheirOwnStrings();
        appendedScriptsUseTheSameMap();
        System.out.println("PASS JassMapStringLiteralTest: " + checks
                + " assertions (pre-concatenation WTS, globals, title, literal-only lookup, isolation, appended scripts)");
    }

    private static void resolvesBeforeConcatenation() throws Exception {
        Harness harness = new Harness();
        Map<Integer, String> strings = mapStrings("第", "一", "波", "下一波");
        int[] lookups = {0};
        harness.program.setMapStringResolver(key -> {
            lookups[0]++;
            return strings.get(key);
        });
        harness.parse("war3map.j", declarations()
                + "globals\n"
                + "string wave = \"TRIGSTR_1083\" + \"TRIGSTR_329\" + \"TRIGSTR_1087\"\n"
                + "string countdownTitle = \"TRIGSTR_127\"\n"
                + "endglobals\n"
                + "function relay takes string text returns string\nreturn text\nendfunction\n"
                + "function main takes nothing returns nothing\n"
                + "local string label = \"TRIGSTR_1083\" + \"TRIGSTR_329\" + \"TRIGSTR_1087\"\n"
                + "call Capture(wave)\n"
                + "call Capture(label)\n"
                + "call Capture(relay(\"TRIGSTR_127\"))\n"
                + "call Capture(countdownTitle)\n"
                + "call Capture(\"TRIGSTR_\" + \"127\")\n"
                + "call Capture(DynamicText())\n"
                + "call Capture(\"prefix TRIGSTR_127 suffix\")\n"
                + "endfunction\n");
        equal(8, lookups[0], "only full literal references are looked up while parsing");
        harness.program.initialize();
        equal("第一波", harness.globalString("wave"), "global initializer concatenates translated operands");
        equal("下一波", harness.globalString("countdownTitle"), "global countdown title resolves");
        int parsedLookups = lookups[0];
        harness.run("main");
        equal(List.of("第一波", "第一波", "下一波", "下一波", "TRIGSTR_127", "TRIGSTR_127",
                "prefix TRIGSTR_127 suffix"), harness.captured, "function literals resolve before runtime string operations");
        equal(parsedLookups, lookups[0], "execution never rescans final/runtime strings");
        harness.captured.clear();
        harness.run("main");
        equal("第一波", harness.captured.get(1), "repeated execution retains parsed translation");
        equal(parsedLookups, lookups[0], "repeated calls do not redo WTS lookup");
    }

    private static void exactReferencesAndFallbacks() throws Exception {
        Harness harness = new Harness();
        Map<Integer, String> strings = mapStrings("First", "One", "Wave", "Next wave");
        strings.put(0, "Zero");
        strings.put(Integer.MAX_VALUE, "Largest key");
        strings.put(50, "");
        strings.put(51, "TRIGSTR_127");
        strings.put(52, "contains TRIGSTR_127 inside");
        strings.put(53, "quoted \"text\"\nC:\\maps\\sample\tend");
        int[] lookups = {0};
        harness.program.setMapStringResolver(key -> {
            lookups[0]++;
            return strings.get(key);
        });
        String[][] cases = {
            {"TRIGSTR_0", "Zero"},
            {"TRIGSTR_000127", "Next wave"},
            {"TRIGSTR_2147483647", "Largest key"},
            {"TRIGSTR_50", ""},
            {"TRIGSTR_51", "TRIGSTR_127"},
            {"TRIGSTR_52", "contains TRIGSTR_127 inside"},
            {"TRIGSTR_53", "quoted \"text\"\nC:\\maps\\sample\tend"},
            {"TRIGSTR_999", "TRIGSTR_999"},
            {"TRIGSTR_2147483648", "TRIGSTR_2147483648"},
            {"TRIGSTR_99999999999999999999", "TRIGSTR_99999999999999999999"},
            {"TRIGSTR_", "TRIGSTR_"},
            {"TRIGSTR_-1", "TRIGSTR_-1"},
            {"TRIGSTR_+127", "TRIGSTR_+127"},
            {"TRIGSTR_ 127", "TRIGSTR_ 127"},
            {"TRIGSTR_127 ", "TRIGSTR_127 "},
            {" TRIGSTR_127", " TRIGSTR_127"},
            {"TRIGSTR_127x", "TRIGSTR_127x"},
            {"TRIGSTR_127.0", "TRIGSTR_127.0"},
            {"TRIGSTR_１２７", "TRIGSTR_１２７"},
            {"trigstr_127", "trigstr_127"},
            {"TRIGSTR_127TRIGSTR_329", "TRIGSTR_127TRIGSTR_329"},
            {"prefix TRIGSTR_127", "prefix TRIGSTR_127"},
            {"plain text", "plain text"},
            {"", ""}
        };
        StringBuilder script = new StringBuilder(declarations());
        script.append("function main takes nothing returns nothing\n");
        for (String[] testCase : cases) {
            script.append("call Capture(").append(quote(testCase[0])).append(")\n");
        }
        script.append("endfunction\n");
        harness.parse("literal-cases.j", script.toString());
        equal(8, lookups[0], "invalid/overflow references never reach WTS and WTS results are not recursive");
        harness.program.initialize();
        harness.run("main");
        equal(cases.length, harness.captured.size(), "every boundary case executed");
        for (int i = 0; i < cases.length; i++) {
            equal(cases[i][1], harness.captured.get(i), "literal boundary: " + cases[i][0]);
        }
        equal(null, harness.program.resolveStringLiteral(null), "null stays null");
        equal(8, lookups[0], "null and execution do not invoke resolver");

        harness.program.setMapStringResolver(null);
        equal("TRIGSTR_127", harness.program.resolveStringLiteral("TRIGSTR_127"), "clearing resolver restores raw literal");
    }

    private static void programsKeepTheirOwnStrings() throws Exception {
        Harness mapA = new Harness();
        Harness mapB = new Harness();
        Harness noMap = new Harness();
        mapA.program.setMapStringResolver(mapStrings("A", "-", "wave", "Title A")::get);
        mapB.program.setMapStringResolver(mapStrings("B", "+", "wave", "Title B")::get);
        String script = declarations()
                + "globals\nstring title = \"TRIGSTR_127\"\nendglobals\n"
                + "function main takes nothing returns nothing\n"
                + "call Capture(\"TRIGSTR_1083\" + \"TRIGSTR_329\" + \"TRIGSTR_1087\")\n"
                + "call Capture(title)\nendfunction\n";
        // Both resolvers exist before either parser runs: a static resolver would use B for A.
        mapA.parse("map-a.j", script);
        noMap.parse("standalone.j", script);
        mapB.parse("map-b.j", script);
        mapB.program.initialize();
        mapA.program.initialize();
        noMap.program.initialize();
        mapB.run("main");
        mapA.run("main");
        noMap.run("main");
        equal(List.of("A-wave", "Title A"), mapA.captured, "map A retains its WTS after map B loads");
        equal(List.of("B+wave", "Title B"), mapB.captured, "map B uses its own WTS");
        equal(List.of("TRIGSTR_1083TRIGSTR_329TRIGSTR_1087", "TRIGSTR_127"), noMap.captured,
                "unbound program is not affected by another map's resolver");
        mapA.program.setMapStringResolver(null);
        equal("Title B", mapB.program.resolveStringLiteral("TRIGSTR_127"), "resetting map A does not alter map B");
        equal("TRIGSTR_127", noMap.program.resolveStringLiteral("TRIGSTR_127"), "fresh/default program stays unbound");
    }

    private static void appendedScriptsUseTheSameMap() throws Exception {
        Harness harness = new Harness();
        harness.program.setMapStringResolver(mapStrings("A", "-", "wave", "Append title")::get);
        harness.parse("war3map.j", declarations()
                + "globals\nstring persistent = \"initial\"\nendglobals\n"
                + "function main takes nothing returns nothing\nset persistent = \"changed\"\nendfunction\n");
        harness.program.initialize();
        harness.run("main");
        Harness unrelated = new Harness();
        unrelated.program.setMapStringResolver(key -> "Other map");
        harness.parse("preload.pld", "function appended takes nothing returns nothing\n"
                + "call Capture(\"TRIGSTR_127\")\ncall Capture(persistent)\nendfunction\n");
        harness.program.initialize(false);
        harness.run("appended");
        equal(List.of("Append title", "changed"), harness.captured,
                "appended script uses owning program's WTS without resetting live globals");
    }

    private static Map<Integer, String> mapStrings(String first, String middle, String last, String title) {
        Map<Integer, String> strings = new HashMap<>();
        strings.put(1083, first);
        strings.put(329, middle);
        strings.put(1087, last);
        strings.put(127, title);
        return strings;
    }

    private static String declarations() {
        return "native Capture takes string text returns nothing\n"
                + "native DynamicText takes nothing returns string\n";
    }

    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }

    private static final class Harness {
        final JassProgram program = new JassProgram();
        final List<String> captured = new ArrayList<>();

        Harness() {
            this.program.getJassNativeManager().createNative("Capture", (arguments, scope, triggerScope) -> {
                this.captured.add(arguments.get(0).visit(StringJassValueVisitor.getInstance()));
                return null;
            });
            this.program.getJassNativeManager().createNative("DynamicText", (arguments, scope, triggerScope) ->
                    StringJassValue.of("TRIGSTR_127"));
        }

        void parse(String path, String script) throws Exception {
            new SmashJassParser(new StringReader(script)).scanAndParse(path, this.program);
        }

        void run(String name) {
            Integer pointer = this.program.getGlobalScope().getUserFunctionInstructionPtr(name);
            equal(true, pointer != null, "function exists: " + name);
            this.program.getGlobalScope().runThreadUntilCompletion(this.program.getGlobalScope().createThread(pointer));
        }

        String globalString(String name) {
            return this.program.getGlobalScope().getAssignableGlobal(name).getValue()
                    .visit(StringJassValueVisitor.getInstance());
        }
    }

    private static void equal(Object expected, Object actual, String message) {
        checks++;
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected=" + expected + ", actual=" + actual);
        }
    }
}
