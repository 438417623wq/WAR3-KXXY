package com.etheller.warsmash.util;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.etheller.interpreter.ast.expression.ReferenceJassExpression;
import com.etheller.interpreter.ast.function.JassParameter;
import com.etheller.interpreter.ast.function.UserJassFunction;
import com.etheller.interpreter.ast.qualifier.JassQualifier;
import com.etheller.interpreter.ast.scope.DefaultScope;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.statement.JassSetStatement;
import com.etheller.interpreter.ast.value.ArrayJassType;
import com.etheller.interpreter.ast.value.ArrayJassValue;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CLeaderboard;

/** No GL, Gradle, game assets, fake orders, or shared build output. */
public final class ScenarioProbeTest {
    private static int checks;
    private static FileHandle root;

    public static void main(final String[] args) throws Exception {
        root = new FileHandle(args.length == 0 ? Files.createTempDirectory("scenario-test-").toFile() : new File(args[0]));
        root.mkdirs();
        final String oldProperty = System.getProperty(ScenarioProbe.PROPERTY);
        try {
            System.clearProperty(ScenarioProbe.PROPERTY);
            check(ScenarioProbe.loadIfEnabled(null, null, null) == null, "disabled probe needs no Gdx or simulation");
            schema();
            assertions();
            globals();
            executionAndEvidence();
            jassCalls();
            lifecycleFailures();
            leaderboard();
            for (int i = 1; i < args.length; i++) {
                final FileHandle scenario = new FileHandle(args[i]);
                final JsonValue config = new JsonReader().parse(scenario.readString("UTF-8"));
                final List<ScenarioProbe.Action> actions = ScenarioProbe.parseActions(config.get("actions"));
                check(!actions.isEmpty(), "external scenario contains valid actions");
                System.out.println("VALIDATED " + scenario.file().getAbsolutePath() + " actions=" + actions.size());
            }
        }
        finally {
            if (oldProperty == null) { System.clearProperty(ScenarioProbe.PROPERTY); }
            else { System.setProperty(ScenarioProbe.PROPERTY, oldProperty); }
        }
        System.out.println("PASS ScenarioProbeTest: " + checks + " checks; evidence=" + root.file().getAbsolutePath());
        System.out.println("Live movement/attack/build, trigger effects, timer dialogs and PNG appearance require a separate GL map run.");
    }

    private static void schema() {
        final List<ScenarioProbe.Action> sorted = ScenarioProbe.parseActions(parse("["
                + "{id:'later',tick:40,type:'read',global:'udg_n'},"
                + "{id:'first',at:1,type:'read',global:'udg_n'},"
                + "{id:'same',tick:20,type:'read',global:'udg_n'}]"));
        check(sorted.get(0).id.equals("first") && sorted.get(0).tick == 20, "seconds to simulation ticks");
        check(sorted.get(1).id.equals("same") && sorted.get(2).id.equals("later"), "stable chronological sorting");
        reject("[]", "empty action list");
        reject("[{type:'wat',tick:1}]", "unknown type");
        reject("[{type:'read',global:'x',tick:1,at:1}]", "ambiguous time");
        reject("[{type:'read',global:'x'}]", "missing time");
        reject("[{type:'read',global:'x',tick:-1}]", "negative time");
        reject("[{type:'read',global:'x',tick:1.2}]", "fractional ticks");
        reject("[{type:'read',global:'x',tick:1,screenshoot:true}]", "unknown field");
        reject("[{type:'read',global:'x',tick:1,screenshot:'false'}]", "boolean type");
        reject("[{id:'x',type:'read',global:'x',tick:1},{id:'x',type:'read',global:'x',tick:2}]", "duplicate ids");
        reject("[{type:'assert',global:'x',tick:1}]", "assert requires expectation");
        reject("[{type:'teleport',tick:2,unit:'u',x:1,y:2}]", "unmarked teleport");
        reject("[{type:'kill',tick:2,unit:'u',controlled:true,reason:''}]", "empty intervention reason");
        reject("[{type:'call',tick:2,function:'f',controlled:false,reason:'x'}]", "unmarked call");
        reject("[{type:'order',tick:2,unit:'u',order:'move',x:1,y:2,targetUnit:'v'}]", "ambiguous order target");
        reject("[{type:'order',tick:2,unit:'u',order:'build',buildType:'bad',x:1,y:2}]", "invalid rawcode");
        reject("[{type:'count',tick:2,filter:{owner:0,index:0}}]", "count cannot silently ignore selector index");
        ScenarioProbe.parseActions(parse("["
                + "{tick:2,type:'order',unit:{owner:0,type:'hpea',index:0},order:'move',x:1,y:2},"
                + "{tick:3,type:'order',unit:'u',order:'attack',targetUnit:'v'},"
                + "{tick:4,type:'order',unit:'u',order:'build',buildType:'hhou',x:1,y:2},"
                + "{tick:5,type:'teleport',unit:'u',controlled:true,reason:'region regression',x:1,y:2},"
                + "{tick:6,type:'kill',unit:'u',controlled:true,reason:'death regression'}]"));
        checks++;
    }

    private static void assertions() {
        matches("4", "{min:2,max:5,gt:3,lt:5,ne:0,eq:4}");
        matches("1.001", "{approx:1,tolerance:0.01}");
        matches("{exists:true,life:80,x:5}", "{exists:true,life:{min:70},x:{approx:7,tolerance:2}}");
        matches("{count:2,items:[{value:3},{value:4}]}", "{count:2,items:[{value:3}]}");
        matches("null", "null");
        matches("true", "true");
        mismatch("0", "{min:1}", "numeric mismatch");
        mismatch("true", "1", "boolean is not numeric");
        mismatch("'1'", "1", "string is not numeric");
        mismatch("null", "{gt:0}", "null never coerces to zero");
        mismatch("{exists:false}", "{life:{min:0}}", "missing observed field");
        mismatch("1", "{typo:1}", "unknown operator");
        mismatch("1", "{}", "empty scalar expectation");
        mismatch("{}", "{}", "empty object expectation");
        mismatch("1", "{tolerance:1}", "tolerance requires approx");
        mismatch("1", "{approx:1,tolerance:-1}", "negative tolerance");
        mismatch("[]", "[]", "empty arrays cannot accidentally pass");
    }

    private static void globals() {
        final GlobalScope globals = scope();
        final ScenarioProbe probe = probe("globals", globals, "[{tick:10,type:'read',global:'udg_n'}]");
        check(probe.snapshot(ScenarioProbe.readGlobal(globals, parse("{global:'udg_n'}"))).asInt() == 0, "scalar read");
        final ArrayJassValue values = (ArrayJassValue) globals.getGlobal("udg_values");
        values.set(globals, 3, IntegerJassValue.of(17));
        check(probe.snapshot(ScenarioProbe.readGlobal(globals, parse("{global:'udg_values[3]'}"))).asInt() == 17, "inline array index");
        check(probe.snapshot(ScenarioProbe.readGlobal(globals, parse("{global:'udg_values',index:3}"))).asInt() == 17, "separate array index");
        check(probe.snapshot(ScenarioProbe.readGlobal(globals, parse("{global:'udg_values[8000]'}"))).asInt() == 0, "sparse default");
        expectFailure(() -> ScenarioProbe.readGlobal(globals, parse("{global:'undefined'}")), "unknown global fails");
        expectFailure(() -> ScenarioProbe.readGlobal(globals, parse("{global:'udg_values'}")), "whole array is explicit error");
        expectFailure(() -> ScenarioProbe.readGlobal(globals, parse("{global:'udg_n',index:0}")), "index on scalar fails");
        expectFailure(() -> ScenarioProbe.readGlobal(globals, parse("{global:'udg_values[3]',index:3}")), "double index fails");
        expectFailure(() -> ScenarioProbe.readGlobal(globals, parse("{global:'udg_values',index:-1}")), "negative array index fails");
        check(probe.snapshot(new StringJassValue("line\n\"quote\"\\path")).asString().contains("\n"), "JSON string round trip");
        check(probe.snapshot(BooleanJassValue.FALSE).isBoolean(), "boolean JSON type");
        check(probe.snapshot(new HandleJassValue(new HandleJassType(null, "unit"), null)).isNull(), "typed null JSON");
        expectFailure(() -> probe.snapshot(new RealJassValue(Double.NaN)), "NaN does not become invalid JSON");
        check(ScenarioProbe.literal(parse("3"), JassType.REAL) instanceof RealJassValue, "integer JSON casts to real parameter");
        expectFailure(() -> ScenarioProbe.literal(parse("3.5"), JassType.INTEGER), "real is not truncated for integer parameter");
        probe.dispose();
    }

    private static void executionAndEvidence() {
        final GlobalScope globals = scope();
        final ScenarioProbe probe = probe("evidence", globals, "["
                + "{id:'late',tick:8,type:'assert',global:'udg_n',expect:2},"
                + "{id:'early',tick:0,type:'read',global:'udg_n'},"
                + "{id:'bad',tick:2,type:'assert',global:'udg_n',expect:1},"
                + "{id:'missing',tick:2,type:'read',global:'udg_missing'},"
                + "{id:'after',tick:2,type:'assert',global:'udg_n',expect:0}]" );
        probe.onTick(1);
        check(rows("evidence").size() == 1, "tick 1 reserved for main");
        probe.onTick(2);
        final int count = rows("evidence").size();
        probe.onTick(2);
        check(rows("evidence").size() == count, "same tick cannot duplicate actions");
        check(find("evidence", "action", "early").getString("status").equals("PASS"), "first due action executes");
        check(find("evidence", "action", "bad").getString("status").equals("FAIL"), "assertion mismatch recorded");
        check(find("evidence", "action", "missing").getString("error").contains("Undefined global"), "read failure includes cause");
        check(find("evidence", "action", "after").getString("status").equals("PASS"), "failure does not suppress later evidence");
        check(find("evidence", "action", "after").getString("flow").equals("natural"), "natural observations marked");
        globals.setGlobal("udg_n", IntegerJassValue.of(2));
        probe.onTick(8);
        probe.afterFrame();
        final JsonValue summary = find("evidence", "summary", null);
        check(summary.getString("status").equals("FAIL") && summary.getInt("failed") == 2, "failed steps prevent successful summary");
        check(summary.getBoolean("complete"), "completed with failures differs from incomplete");
        probe.dispose();
        check(rows("evidence").stream().filter(row -> row.getString("event").equals("summary")).count() == 1, "single terminal summary");
    }

    private static void jassCalls() {
        final GlobalScope globals = scope();
        globals.defineFunction(1, "scenario-test.j", "SetN", new UserJassFunction(EnumSet.noneOf(JassQualifier.class),
                Collections.singletonList(new JassSetStatement("udg_n", new ReferenceJassExpression("value"))),
                Collections.singletonList(new JassParameter(JassType.INTEGER, "value")), JassType.NOTHING), new DefaultScope(globals));
        final ArrayJassValue values = (ArrayJassValue) globals.getGlobal("udg_values");
        values.set(globals, 3, IntegerJassValue.of(9));
        final ScenarioProbe probe = probe("calls", globals, "["
                + "{id:'invoke',tick:2,type:'call',function:'SetN',args:[{global:'udg_values',index:3}],controlled:true,reason:'controlled scalar event'},"
                + "{id:'effect',tick:3,type:'assert',global:'udg_n',expect:9}]" );
        probe.onTick(2);
        check(((IntegerJassValue) globals.getGlobal("udg_n")).getValue() == 0, "call only queues, does not fake effect");
        check(find("calls", "action", "invoke").getString("status").equals("QUEUED"), "queueing is not completion");
        globals.runThreads(); // Actual interpreter executes the defined function.
        probe.onTick(3);
        probe.afterFrame();
        check(find("calls", "action", "effect").getString("status").equals("PASS"), "real JASS effect asserted next tick");
        check(find("calls", "callComplete", "invoke").getString("status").equals("PASS"), "function completion tracked");
        check(find("calls", "action", "effect").getString("flow").equals("controlled"), "subsequent observations retain intervention provenance");
        check(find("calls", "summary", null).getString("status").equals("PASS"), "successful scenario summary");
        probe.dispose();

        final ScenarioProbe timeout = probe("timeout", globals, "[{id:'neverRun',tick:2,type:'call',function:'SetN',args:[1],timeoutTicks:2,controlled:true,reason:'timeout regression'}]");
        timeout.onTick(2);
        timeout.onTick(4);
        timeout.afterFrame();
        check(find("timeout", "callComplete", "neverRun").getString("status").equals("FAIL"), "unexecuted function times out");
        check(find("timeout", "summary", null).getString("status").equals("FAIL"), "timeout prevents pass");
        timeout.dispose();

        final ScenarioProbe invalid = probe("invalid-calls", scope(), "["
                + "{id:'native',tick:2,type:'call',function:'KillUnit',args:[],controlled:true,reason:'reject native'},"
                + "{id:'missing',tick:2,type:'call',function:'MissingMapFunction',args:[],controlled:true,reason:'reject missing'}]" );
        invalid.onTick(2);
        invalid.afterFrame();
        check(find("invalid-calls", "action", "native").getString("error").contains("natives cannot be queued"), "native cannot be invoked by createThread");
        check(find("invalid-calls", "summary", null).getInt("failed") == 2, "all invalid calls fail");
        invalid.dispose();
    }

    private static void lifecycleFailures() {
        final ScenarioProbe disposed = probe("disposed", scope(), "[{id:'future',tick:40,type:'read',global:'udg_n'}]");
        disposed.dispose();
        check(find("disposed", "action", "future").getString("status").equals("SKIPPED"), "unfinished actions explicitly skipped");
        check(!find("disposed", "summary", null).getBoolean("complete"), "dispose cannot pass unfinished scenario");

        final ScenarioProbe broken = probe("runtime", scope(), "[{tick:40,type:'read',global:'udg_n'}]");
        broken.runtimeFailure(new IllegalStateException("interpreter regression"));
        check(find("runtime", "runtime", null).getString("error").contains("interpreter regression"), "runtime cause retained");
        check(find("runtime", "summary", null).getString("status").equals("FAIL"), "runtime exception never passes");
        broken.dispose();

        final ScenarioProbe screenshot = probe("screenshot-error", scope(), "[{id:'shot',tick:2,type:'screenshot'}]");
        screenshot.onTick(2);
        screenshot.afterFrame(); // No Gdx graphics: exercise explicit failure without starting GL.
        check(find("screenshot-error", "action", "shot").getString("status").equals("FAIL"), "screenshot failure marks action failed");
        check(find("screenshot-error", "summary", null).getString("status").equals("FAIL"), "screenshot failure prevents pass");
        screenshot.dispose();
    }

    private static void leaderboard() {
        final GlobalScope globals = scope();
        final CLeaderboard board = new CLeaderboard(42);
        board.setLabel("Scores");
        board.addItem("Player One", 5, 0);
        board.setVisible(true);
        final HandleJassType type = new HandleJassType(null, "leaderboard");
        globals.createGlobal("udg_Board", type, new HandleJassValue(type, board));
        final ScenarioProbe probe = probe("leaderboard", globals, "["
                + "{id:'board',tick:2,type:'assert',global:'udg_Board',expect:{count:1,visible:true,displayed:true,destroyed:false,items:[{player:0,value:5}]}},"
                + "{id:'wrong',tick:2,type:'assert',global:'udg_Board',expect:{items:[{value:6}]}}]" );
        probe.onTick(2);
        probe.afterFrame();
        check(find("leaderboard", "action", "board").getString("status").equals("PASS"), "real leaderboard model snapshots all asserted fields");
        check(find("leaderboard", "action", "wrong").getString("status").equals("FAIL"), "leaderboard value mismatch fails");
        probe.dispose();
    }

    private static ScenarioProbe probe(final String name, final GlobalScope scope, final String actions) {
        return new ScenarioProbe(null, scope, "test-map.w3x", parse("{version:1,name:'" + name + "',actions:" + actions + "}"), root.child(name));
    }
    private static GlobalScope scope() {
        final GlobalScope scope = new GlobalScope();
        scope.createGlobal("udg_n", JassType.INTEGER, IntegerJassValue.ZERO);
        scope.createGlobalArray("udg_values", new ArrayJassType(JassType.INTEGER));
        return scope;
    }
    private static List<JsonValue> rows(final String name) {
        final List<JsonValue> rows = new ArrayList<>();
        for (final String line : root.child(name).child("results.jsonl").readString("UTF-8").split("\\r?\\n")) {
            if (!line.isEmpty()) { rows.add(new JsonReader().parse(line)); }
        }
        return rows;
    }
    private static JsonValue find(final String name, final String event, final String id) {
        for (final JsonValue row : rows(name)) {
            if (row.getString("event").equals(event) && (id == null || id.equals(row.getString("id", null)))) { return row; }
        }
        throw new AssertionError("Missing evidence: " + name + "/" + event + "/" + id);
    }
    private static JsonValue parse(final String json) { return new JsonReader().parse(json.replace('\'', '"')); }
    private static void matches(final String actual, final String expected) {
        ScenarioProbe.assertMatches(parse(actual), parse(expected), "actual"); checks++;
    }
    private static void mismatch(final String actual, final String expected, final String label) {
        expectFailure(() -> ScenarioProbe.assertMatches(parse(actual), parse(expected), "actual"), label);
    }
    private static void reject(final String json, final String label) {
        expectFailure(() -> ScenarioProbe.parseActions(parse(json)), label);
    }
    private static void expectFailure(final Runnable action, final String label) {
        try { action.run(); }
        catch (final RuntimeException expected) { checks++; return; }
        throw new AssertionError("Expected failure: " + label);
    }
    private static void check(final boolean condition, final String label) {
        checks++;
        if (!condition) { throw new AssertionError(label); }
    }
}
