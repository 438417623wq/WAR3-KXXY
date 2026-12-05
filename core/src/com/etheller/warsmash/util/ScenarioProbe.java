package com.etheller.warsmash.util;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonValue.ValueType;
import com.badlogic.gdx.utils.JsonWriter.OutputType;
import com.badlogic.gdx.utils.ScreenUtils;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.function.UserJassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.value.ArrayJassValue;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Opt-in, one instance per map. CTimer runs before the tick's JASS queue: observations
 * see the previous queue's effects. Tick 1 is reserved for main(). Screenshots are
 * taken by afterFrame(), never from inside simulation or JASS execution.
 */
public final class ScenarioProbe {
    public static final String PROPERTY = "warsmash.diag.scenario";
    private static final Pattern GLOBAL = Pattern.compile("([A-Za-z_][A-Za-z_0-9]*)(?:\\[([0-9]+)\\])?");
    private final CSimulation simulation;
    private final GlobalScope globals;
    private final String map;
    private final String name;
    private final FileHandle directory;
    private final FileHandle results;
    private final List<Action> actions;
    private final List<JsonValue> screenshots = new ArrayList<>();
    private final List<PendingCall> calls = new ArrayList<>();
    private final List<String> interventions = new ArrayList<>();
    /** Snapshots keyed by action id, so later actions can assert increments with "since". */
    private final java.util.Map<String, JsonValue> unitSnapshots = new java.util.LinkedHashMap<>();
    private final boolean exitWhenDone;
    private CTimer timer;
    private int cursor;
    private int currentTick;
    private int passed;
    private int failed;
    private boolean finished;
    private boolean closed;

    /** No file access, Gdx calls, timers, or instances when the property is absent. */
    public static ScenarioProbe loadIfEnabled(final CSimulation simulation, final GlobalScope globals,
            final String map) {
        final String path = System.getProperty(PROPERTY);
        if (path == null) {
            return null;
        }
        final FileHandle directory = Gdx.files.local("diag/scenario/" + safeName(new File(path).getName())
                + "-" + System.currentTimeMillis() + "-" + Long.toUnsignedString(System.nanoTime()));
        directory.mkdirs();
        try {
            if (path.trim().isEmpty() || !new File(path).isAbsolute()) {
                throw new IllegalArgumentException(PROPERTY + " must be an absolute JSON file path");
            }
            final String text = new FileHandle(new File(path)).readString("UTF-8");
            final JsonValue config = new JsonReader().parse(text.startsWith("\uFEFF") ? text.substring(1) : text);
            final ScenarioProbe probe = new ScenarioProbe(simulation, globals, map, config, directory);
            probe.start();
            return probe;
        }
        catch (final RuntimeException failure) {
            final JsonValue row = object();
            put(row, "event", "load");
            put(row, "status", "FAIL");
            put(row, "source", path);
            put(row, "map", map);
            put(row, "error", error(failure));
            directory.child("results.jsonl").writeString(json(row) + "\n", true, "UTF-8");
            MapCompatReport.stage("SCENARIO_FAILED");
            logError("Unable to load scenario; evidence=" + directory.file().getAbsolutePath(), failure);
            throw failure;
        }
    }

    // Package access keeps pure scheduling/global checks testable without GL or a map loader.
    ScenarioProbe(final CSimulation simulation, final GlobalScope globals, final String map,
            final JsonValue config, final FileHandle directory) {
        this.simulation = simulation;
        this.globals = globals;
        this.map = map;
        this.directory = directory;
        this.results = directory.child("results.jsonl");
        fields(config, "version", "name", "map", "exitWhenDone", "actions");
        if (integer(required(config, "version"), "version") != 1) {
            throw new IllegalArgumentException("Only scenario version 1 is supported");
        }
        this.name = config.has("name") ? string(config, "name") : "scenario";
        this.exitWhenDone = bool(config, "exitWhenDone", false);
        if (config.has("map")) {
            final String expectedMap = string(config, "map").replace('\\', '/').toLowerCase(Locale.ROOT);
            final String actualMap = map == null ? "" : map.replace('\\', '/').toLowerCase(Locale.ROOT);
            if (!actualMap.equals(expectedMap) && !actualMap.endsWith("/" + expectedMap)) {
                throw new IllegalArgumentException("Scenario map mismatch: expected=" + expectedMap + ", actual=" + actualMap);
            }
        }
        this.actions = parseActions(required(config, "actions"));
        directory.mkdirs();
        MapCompatReport.bind(this, map);
        final JsonValue row = base("start");
        put(row, "status", "RUNNING");
        put(row, "actionCount", this.actions.size());
        put(row, "stepSeconds", WarsmashConstants.SIMULATION_STEP_TIME);
        put(row, "phase", "timer_before_jass_queue; first_observation_tick_2");
        put(row, "screenshotPhase", "next_completed_frame; may include later actions from the same frame");
        row.addChild("compat", new JsonReader().parse(MapCompatReport.snapshotJson()));
        append(row);
        MapCompatReport.stage(this, "SCENARIO_LOADED");
    }

    private void start() {
        this.timer = new CTimer() {
            @Override
            public void onFire(final CSimulation game) {
                onTick(game.getGameTurnTick());
                if (!ScenarioProbe.this.closed && !ScenarioProbe.this.finished) {
                    start(game);
                }
            }
        };
        this.timer.setTimeoutTime(WarsmashConstants.SIMULATION_STEP_TIME);
        this.timer.start(this.simulation);
    }

    void onTick(final int tick) {
        if (this.closed || this.finished) {
            return;
        }
        if (tick < this.currentTick) {
            runtimeFailure(new IllegalStateException("Simulation tick moved backwards during scenario"));
            return;
        }
        this.currentTick = tick;
        if (tick < 2) {
            return; // commonEnv.main() queues its initialization thread for tick 1.
        }
        checkCalls();
        while (this.cursor < this.actions.size() && this.actions.get(this.cursor).tick <= tick) {
            execute(this.actions.get(this.cursor++));
        }
    }

    private void execute(final Action action) {
        final JsonValue spec = action.spec;
        final JsonValue row = base("action");
        put(row, "id", action.id);
        put(row, "type", action.type);
        put(row, "scheduledTick", action.tick);
        put(row, "controlled", isControlled(action.type));
        row.addChild("request", copy(spec));
        try {
            if (isControlled(action.type)) {
                this.interventions.add(action.id);
            }
            switch (action.type) {
            case "read":
            case "assert":
                row.addChild("actual", snapshot(readGlobal(this.globals, spec)));
                break;
            case "unit": {
                final JsonValue snapshot = unitSnapshot(resolveUnit(required(spec, "unit")));
                row.addChild("actual", snapshot);
                this.unitSnapshots.put(action.id, snapshot);
                break;
            }
            case "player":
                row.addChild("actual", playerSnapshot(player(integer(required(spec, "player"), "player"))));
                break;
            case "count": {
                final JsonValue filter = spec.has("filter") ? spec.get("filter") : object();
                final List<CUnit> matches = matchingUnits(filter);
                put(row, "actual", matches.size());
                final JsonValue handles = array();
                for (final CUnit unit : matches) {
                    handles.addChild(new JsonValue(unit.getHandleId()));
                }
                row.addChild("handles", handles);
                break;
            }
            case "order":
                issueOrder(spec, row);
                break;
            case "teleport":
            case "kill": {
                final CUnit unit = requireLiveReference(required(spec, "unit"));
                row.addChild("before", unitSnapshot(unit)); // Includes original x/y/life/owner/type.
                if (action.type.equals("teleport")) {
                    unit.setPointAndCheckUnstuck(coordinate(spec, "x"), coordinate(spec, "y"), this.simulation);
                }
                else {
                    if (unit.isDead()) {
                        throw new IllegalArgumentException("Controlled kill target is already dead");
                    }
                    unit.kill(this.simulation);
                }
                row.addChild("actual", unitSnapshot(unit));
                break;
            }
            case "call": {
                final JassThread thread = queueCall(spec);
                final int timeout = spec.has("timeoutTicks") ? integer(spec.get("timeoutTicks"), "timeoutTicks") : 600;
                this.calls.add(new PendingCall(action.id, thread, (long) this.currentTick + timeout));
                put(row, "outcome", "queued; completion and game effects are separate observations");
                put(row, "status", "QUEUED");
                break;
            }
            case "screenshot":
                break;
            default:
                throw new IllegalArgumentException("Unsupported action type: " + action.type);
            }
            if (spec.has("expect")) {
                assertMatches(required(row, "actual"), spec.get("expect"), "actual");
            }
            if (spec.has("delta")) {
                // Ambient regen and stray map damage make absolute life a fragile reading, so an
                // assertion can instead compare against an earlier snapshot of the same unit.
                final JsonValue current = required(row, "actual");
                final String since = string(spec, "since");
                final JsonValue previous = this.unitSnapshots.get(since);
                if (previous == null) {
                    throw new IllegalArgumentException("since must name an earlier unit action: " + since);
                }
                if (current.get("handle").asLong() != previous.get("handle").asLong()) {
                    throw new IllegalArgumentException("since " + since + " observed a different unit");
                }
                final JsonValue delta = object();
                for (JsonValue child = current.child; child != null; child = child.next) {
                    final JsonValue before = previous.get(child.name);
                    if ((before == null) || !child.isNumber() || !before.isNumber()) { continue; }
                    put(delta, child.name, child.asDouble() - before.asDouble());
                }
                row.addChild("delta", delta);
                assertMatches(delta, spec.get("delta"), "delta");
            }
            if (!row.has("status")) {
                put(row, "status", "PASS");
            }
        }
        catch (final Exception failure) {
            put(row, "status", "FAIL");
            put(row, "error", error(failure));
            logError("Action " + action.id + " failed at tick " + this.currentTick, failure);
        }
        provenance(row);
        if (action.type.equals("screenshot") || bool(spec, "screenshot", false)) {
            this.screenshots.add(row);
        }
        else {
            recordResult(row);
        }
    }

    private void issueOrder(final JsonValue spec, final JsonValue row) {
        final CUnit unit = requireLiveReference(required(spec, "unit"));
        row.addChild("before", unitSnapshot(unit));
        if (unit.isDead()) {
            throw new IllegalArgumentException("Order target is dead");
        }
        final int orderId;
        if (spec.has("orderId")) {
            orderId = integer(spec.get("orderId"), "orderId");
        }
        else {
            final String order = string(spec, "order");
            orderId = order.equals("build") ? War3ID.fromString(string(spec, "buildType")).getValue()
                    : OrderIdUtils.getOrderId(order);
        }
        if (orderId == 0) {
            throw new IllegalArgumentException("Unknown or zero order id");
        }
        final AbilityTarget target;
        if (spec.has("noTarget")) {
            // No-target abilities reject any target object: the cast behavior checks for null.
            target = null;
        }
        else if (spec.has("targetUnit")) {
            final CUnit targetUnit = requireLiveReference(spec.get("targetUnit"));
            target = targetUnit;
            row.addChild("targetBefore", unitSnapshot(targetUnit));
        }
        else {
            target = new AbilityPointTarget(coordinate(spec, "x"), coordinate(spec, "y"));
        }
        put(row, "orderId", orderId);
        final boolean accepted = unit.order(this.simulation, orderId, target);
        put(row, "accepted", accepted);
        put(row, "verification", "order_acceptance_only; assert subsequent position/life/count/globals separately");
        row.addChild("actual", unitSnapshot(unit));
        if (!accepted) {
            throw new IllegalStateException("CUnit.order rejected order " + orderId + " for handle " + unit.getHandleId());
        }
    }

    private JassThread queueCall(final JsonValue spec) {
        final String function = string(spec, "function");
        final UserJassFunction definition = this.globals.getFunctionDefinitionByName(function);
        if (definition == null || this.globals.getUserFunctionInstructionPtr(function) == null) {
            throw new IllegalArgumentException("Not a defined map/BJ function (natives cannot be queued): " + function);
        }
        final JsonValue args = spec.has("args") ? spec.get("args") : array();
        if (!args.isArray() || args.size != definition.getParameters().size()) {
            throw new IllegalArgumentException("Function argument count mismatch: " + function);
        }
        final List<JassValue> values = new ArrayList<>();
        int index = 0;
        for (JsonValue arg = args.child; arg != null; arg = arg.next) {
            values.add(argument(arg, definition.getParameters().get(index++).getType()));
        }
        final JassThread thread = this.globals.createThread(function, values, TriggerExecutionScope.EMPTY);
        this.globals.queueThread(thread);
        return thread;
    }

    private JassValue argument(final JsonValue arg, final JassType expected) {
        if (arg.isObject()) {
            if (arg.has("global")) {
                fields(arg, "global", "index");
                return readGlobal(this.globals, arg);
            }
            if (arg.has("unit")) {
                fields(arg, "unit");
                return new HandleJassValue(this.globals.getHandleType("unit"), requireLiveReference(arg.get("unit")));
            }
            if (arg.has("player")) {
                fields(arg, "player");
                return new HandleJassValue(this.globals.getHandleType("player"), player(integer(arg.get("player"), "player")));
            }
            fields(arg, "value", "type");
            final JsonValue value = required(arg, "value");
            final JassType type = arg.has("type") ? this.globals.parseType(string(arg, "type")) : expected;
            return literal(value, type);
        }
        return literal(arg, expected);
    }

    static JassValue literal(final JsonValue value, final JassType type) {
        if (value.isNull() && type.isNullable()) {
            return type.getNullValue();
        }
        if (type == JassType.INTEGER) {
            return IntegerJassValue.of(integer(value, "integer argument"));
        }
        if (type == JassType.REAL && value.isNumber()) {
            return new RealJassValue(number(value, "real argument"));
        }
        if (type == JassType.BOOLEAN && value.isBoolean()) {
            return value.asBoolean() ? BooleanJassValue.TRUE : BooleanJassValue.FALSE;
        }
        if (type == JassType.STRING && value.isString()) {
            return new StringJassValue(value.asString());
        }
        throw new IllegalArgumentException("Invalid literal for JASS " + type.getName() + ": " + json(value));
    }

    static JassValue readGlobal(final GlobalScope globals, final JsonValue reference) {
        final String text = reference.isString() ? reference.asString() : string(reference, "global");
        final Matcher matcher = GLOBAL.matcher(text);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid global reference: " + text);
        }
        final JassValue value = globals.getGlobal(matcher.group(1)); // Undefined is an error, never a null pass.
        final boolean explicitIndex = reference.isObject() && reference.has("index");
        if (explicitIndex && matcher.group(2) != null) {
            throw new IllegalArgumentException("Specify array index only once: " + text);
        }
        if (explicitIndex || matcher.group(2) != null) {
            if (!(value instanceof ArrayJassValue)) {
                throw new IllegalArgumentException("Global is not an array: " + text);
            }
            final int index = explicitIndex ? integer(reference.get("index"), "index") : Integer.parseInt(matcher.group(2));
            return ((ArrayJassValue) value).get(index);
        }
        if (value instanceof ArrayJassValue) {
            throw new IllegalArgumentException("Array global requires an index: " + text);
        }
        return value;
    }

    private CUnit resolveUnit(final JsonValue reference) {
        if (reference.isString() || (reference.isObject() && reference.has("global"))) {
            if (reference.isObject()) {
                fields(reference, "global", "index");
            }
            final JassValue value = readGlobal(this.globals, reference);
            if (!(value instanceof HandleJassValue)) {
                throw new IllegalArgumentException("Unit reference is not a handle: " + json(reference));
            }
            final HandleJassValue handle = (HandleJassValue) value;
            if (!handle.getType().getName().equals("unit")) {
                throw new IllegalArgumentException("Expected unit handle, got " + handle.getType().getName());
            }
            return (CUnit) handle.getJavaValue();
        }
        fields(reference, "owner", "type", "alive", "handle", "index", "ordinal");
        if (reference.has("index") && reference.has("ordinal")) {
            throw new IllegalArgumentException("Unit selector accepts index OR ordinal");
        }
        final List<CUnit> units = matchingUnits(reference);
        final boolean indexed = reference.has("index") || reference.has("ordinal");
        if (!indexed && units.size() > 1) {
            throw new IllegalArgumentException("Ambiguous unit selector matched " + units.size() + "; specify index");
        }
        final int index = indexed ? integer(reference.get(reference.has("index") ? "index" : "ordinal"), "unit index") : 0;
        if (index < 0) {
            throw new IllegalArgumentException("Unit index must be nonnegative");
        }
        return index < units.size() ? units.get(index) : null;
    }

    private List<CUnit> matchingUnits(final JsonValue filter) {
        fields(filter, "owner", "type", "alive", "handle", "index", "ordinal");
        final Integer owner = filter.has("owner") ? integer(filter.get("owner"), "owner") : null;
        if (owner != null) {
            player(owner); // Invalid player filters must not turn into a successful zero count.
        }
        final String type = filter.has("type") ? string(filter, "type") : null;
        if (type != null && type.length() != 4) {
            throw new IllegalArgumentException("Unit type must be a four-character rawcode");
        }
        final Boolean alive = filter.has("alive") ? bool(filter, "alive", false) : null;
        final Integer handle = filter.has("handle") ? integer(filter.get("handle"), "handle") : null;
        final List<CUnit> matches = new ArrayList<>();
        for (final CUnit unit : this.simulation.getUnits()) {
            if (this.simulation.getUnit(unit.getHandleId()) == unit
                    && (owner == null || unit.getPlayerIndex() == owner)
                    && (type == null || unit.getTypeId().asStringValue().equals(type))
                    && (alive == null || !unit.isDead() == alive)
                    && (handle == null || unit.getHandleId() == handle)) {
                matches.add(unit);
            }
        }
        matches.sort(Comparator.comparingInt(CUnit::getHandleId));
        return matches;
    }

    private CUnit requireLiveReference(final JsonValue reference) {
        final CUnit unit = resolveUnit(reference);
        if (unit == null || this.simulation.getUnit(unit.getHandleId()) != unit) {
            throw new IllegalArgumentException("Unit does not exist in this simulation: " + json(reference));
        }
        return unit;
    }

    private CPlayer player(final int index) {
        if (index < 0 || index >= WarsmashConstants.MAX_PLAYERS) {
            throw new IllegalArgumentException("Invalid player slot: " + index);
        }
        return this.simulation.getPlayer(index);
    }

    JsonValue snapshot(final JassValue value) {
        if (value == null) {
            return new JsonValue(ValueType.nullValue);
        }
        if (value instanceof IntegerJassValue) {
            return new JsonValue(((IntegerJassValue) value).getValue());
        }
        if (value instanceof RealJassValue) {
            final double real = ((RealJassValue) value).getValue();
            if (!Double.isFinite(real)) {
                throw new IllegalArgumentException("Non-finite JASS real cannot be represented in JSON");
            }
            return new JsonValue(real);
        }
        if (value instanceof BooleanJassValue) {
            return new JsonValue(((BooleanJassValue) value).getValue());
        }
        if (value instanceof StringJassValue) {
            return new JsonValue(((StringJassValue) value).getValue());
        }
        if (value instanceof HandleJassValue) {
            final HandleJassValue handle = (HandleJassValue) value;
            final Object object = handle.getJavaValue();
            if (object == null) {
                return new JsonValue(ValueType.nullValue);
            }
            if (object instanceof CUnit) {
                return unitSnapshot((CUnit) object);
            }
            if (object instanceof CPlayer) {
                return playerSnapshot((CPlayer) object);
            }
            final JsonValue result = object();
            put(result, "handleType", handle.getType().getName());
            if (object instanceof CHandle) {
                put(result, "handle", ((CHandle) object).getHandleId());
            }
            // Deliberately limited reflection: UI models evolve independently of this diagnostic.
            // A missing getter fails the action; it never silently invents a default.
            final String className = object.getClass().getName();
            if (className.equals("com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CLeaderboard")) {
                put(result, "count", (Integer) getter(object, "getItemCount"));
                put(result, "visible", (Boolean) getter(object, "isVisible"));
                put(result, "displayed", (Boolean) getter(object, "isVisible"));
                put(result, "destroyed", (Boolean) getter(object, "isDestroyed"));
                put(result, "label", (String) getter(object, "getLabel"));
                final JsonValue items = array();
                for (final Object item : (List<?>) getter(object, "getItems")) {
                    final JsonValue entry = object();
                    put(entry, "label", (String) getter(item, "getLabel"));
                    put(entry, "value", (Integer) getter(item, "getValue"));
                    put(entry, "player", (Integer) getter(item, "getPlayerIndex"));
                    put(entry, "showLabel", (Boolean) getter(item, "isShowLabel"));
                    put(entry, "showValue", (Boolean) getter(item, "isShowValue"));
                    put(entry, "showIcon", (Boolean) getter(item, "isShowIcon"));
                    items.addChild(entry);
                }
                result.addChild("items", items);
            }
            else if (className.equals("com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog")) {
                put(result, "visible", (Boolean) getter(object, "isVisible"));
                put(result, "displayed", (Boolean) getter(object, "isVisible"));
                put(result, "destroyed", (Boolean) getter(object, "isDestroyed"));
                put(result, "title", (String) getter(object, "getTitle"));
                put(result, "value", (String) getter(object, "getValue"));
            }
            else if (!(object instanceof CHandle)) {
                throw new IllegalArgumentException("Unsupported handle snapshot: " + className);
            }
            return result;
        }
        throw new IllegalArgumentException("Unsupported JASS value snapshot: " + value.getClass().getName());
    }

    private static Object getter(final Object target, final String method) {
        try {
            return target.getClass().getMethod(method).invoke(target);
        }
        catch (final ReflectiveOperationException failure) {
            final Throwable cause = failure instanceof InvocationTargetException ? failure.getCause() : failure;
            throw new IllegalStateException("Cannot read diagnostic getter " + target.getClass().getName() + "." + method, cause);
        }
    }

    private JsonValue unitSnapshot(final CUnit unit) {
        final JsonValue result = object();
        final boolean exists = unit != null && this.simulation.getUnit(unit.getHandleId()) == unit;
        put(result, "exists", exists);
        put(result, "alive", exists && !unit.isDead());
        if (unit != null) {
            put(result, "handle", unit.getHandleId());
            put(result, "type", unit.getTypeId().asStringValue());
            put(result, "owner", unit.getPlayerIndex());
            put(result, "life", unit.getLife());
            put(result, "maxLife", unit.getMaximumLife());
            put(result, "mana", unit.getMana());
            put(result, "maxMana", unit.getMaximumMana());
            put(result, "constructing", unit.isConstructing());
            put(result, "x", unit.getX());
            put(result, "y", unit.getY());
            put(result, "orderId", unit.getCurrentOrder() == null ? 0 : unit.getCurrentOrder().getOrderId());
            // The started order stays visible after the behavior changes, so report what runs now as well.
            final CBehavior behavior = unit.getCurrentBehavior();
            put(result, "behavior", behavior == null ? null : behavior.getClass().getSimpleName());
            final CUnit behaviorTarget = behavior == null ? null : behavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
            put(result, "behaviorOrder", behavior == null ? 0 : behavior.getHighlightOrderId());
            put(result, "behaviorTarget", behaviorTarget == null ? 0 : behaviorTarget.getHandleId());
            final JsonValue buffs = array();
            for (final CAbility ability : unit.getAbilities()) {
                if (ability instanceof CBuff) {
                    final JsonValue buff = object();
                    put(buff, "alias", ability.getAlias().asStringValue());
                    put(buff, "remaining", ((CBuff) ability).getDurationRemaining(this.simulation, unit));
                    buffs.addChild(buff);
                }
            }
            result.addChild("buffs", buffs);
            // Numeric mirror of the list, so "since"/"delta" can assert that a buff was added or dropped.
            put(result, "buffCount", buffs.size);
            // Ability list with levels: a hero's heroAbilList entry can exist at level zero, and every
            // data driven ability then reads its "Area0"/"DataA0" placeholders and does nothing.
            final JsonValue known = array();
            for (final CAbility ability : unit.getAbilities()) {
                final JsonValue entry = object();
                put(entry, "alias", ability.getAlias().asStringValue());
                put(entry, "level", (ability instanceof com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility)
                        ? ((com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility) ability).getLevel()
                        : -1);
                put(entry, "disabled", ability.isDisabled());
                known.addChild(entry);
            }
            result.addChild("abilities", known);
        }
        return result;
    }

    private static JsonValue playerSnapshot(final CPlayer player) {
        final JsonValue result = object();
        put(result, "player", player.getId());
        put(result, "name", player.getName());
        put(result, "controller", player.getController().name());
        put(result, "slotState", player.getSlotState().name());
        put(result, "team", player.getTeam());
        put(result, "race", player.getRace() == null ? null : new JsonValue(player.getRace().getId()));
        put(result, "gold", player.getGold());
        put(result, "lumber", player.getLumber());
        put(result, "foodUsed", player.getFoodUsed());
        put(result, "foodCap", player.getFoodCap());
        return result;
    }

    /** Partial object/array expectations; missing fields and empty expectations fail. */
    static void assertMatches(final JsonValue actual, final JsonValue expected, final String path) {
        if (expected.isObject()) {
            if (expected.size == 0) {
                throw new IllegalArgumentException("Empty expectation at " + path);
            }
            if (expected.size == 1 && expected.has("contains") && actual.isArray()) {
                // "at least one element matches": buff lists are unordered and carry expiring entries,
                // so an index based array expectation cannot name one specific buff.
                final JsonValue wanted = expected.get("contains");
                for (JsonValue element = actual.child; element != null; element = element.next) {
                    try {
                        assertMatches(element, wanted, path + ".contains");
                        return;
                    }
                    catch (final IllegalStateException | IllegalArgumentException ignored) {
                        // try the next element
                    }
                }
                throw new IllegalStateException(
                        "No element matched at " + path + ": actual=" + json(actual) + ", expect=" + json(expected));
            }
            if (actual.isObject()) {
                for (JsonValue field = expected.child; field != null; field = field.next) {
                    final JsonValue observed = actual.get(field.name);
                    if (observed == null) {
                        throw new IllegalArgumentException("Missing observed field " + path + "." + field.name);
                    }
                    assertMatches(observed, field, path + "." + field.name);
                }
                return;
            }
            fields(expected, "eq", "ne", "min", "max", "gt", "lt", "approx", "tolerance");
            if (expected.has("tolerance") && !expected.has("approx")) {
                throw new IllegalArgumentException("tolerance requires approx at " + path);
            }
            for (JsonValue operator = expected.child; operator != null; operator = operator.next) {
                boolean ok;
                switch (operator.name) {
                case "eq": ok = equal(actual, operator); break;
                case "ne": ok = !equal(actual, operator); break;
                case "min": ok = number(actual, path) >= number(operator, path); break;
                case "max": ok = number(actual, path) <= number(operator, path); break;
                case "gt": ok = number(actual, path) > number(operator, path); break;
                case "lt": ok = number(actual, path) < number(operator, path); break;
                case "approx": {
                    final double tolerance = expected.has("tolerance") ? number(expected.get("tolerance"), path) : 0.001;
                    if (tolerance < 0) {
                        throw new IllegalArgumentException("Negative tolerance at " + path);
                    }
                    ok = Math.abs(number(actual, path) - number(operator, path)) <= tolerance;
                    break;
                }
                case "tolerance": continue;
                default: throw new IllegalArgumentException("Unknown assertion operator " + operator.name);
                }
                if (!ok) {
                    throw new IllegalStateException("Assertion failed at " + path + ": actual=" + json(actual) + ", expect=" + json(expected));
                }
            }
            return;
        }
        if (expected.isArray()) {
            if (!actual.isArray() || expected.size == 0 || actual.size < expected.size) {
                throw new IllegalStateException("Array expectation mismatch at " + path);
            }
            for (int i = 0; i < expected.size; i++) {
                assertMatches(actual.get(i), expected.get(i), path + "[" + i + "]");
            }
            return;
        }
        if (!equal(actual, expected)) {
            throw new IllegalStateException("Assertion failed at " + path + ": actual=" + json(actual) + ", expect=" + json(expected));
        }
    }

    private static boolean equal(final JsonValue actual, final JsonValue expected) {
        if (actual.isNumber() && expected.isNumber()) {
            return number(actual, "actual") == number(expected, "expected");
        }
        if (actual.isNull() || expected.isNull()) {
            return actual.isNull() && expected.isNull();
        }
        return actual.type() == expected.type() && json(actual).equals(json(expected));
    }

    public void afterFrame() {
        if (this.closed || this.finished) {
            return;
        }
        if (this.simulation != null) {
            this.currentTick = this.simulation.getGameTurnTick();
        }
        for (final JsonValue row : this.screenshots) {
            try {
                final int width = Gdx.graphics.getBackBufferWidth();
                final int height = Gdx.graphics.getBackBufferHeight();
                if (width <= 0 || height <= 0) {
                    throw new IllegalStateException("No drawable framebuffer for scenario screenshot");
                }
                final String filename = safeName(row.getString("id")) + "-tick-" + row.getInt("tick") + ".png";
                final Pixmap image = ScreenUtils.getFrameBufferPixmap(0, 0, width, height);
                try {
                    PixmapIO.writePNG(this.directory.child(filename), image, -1, true);
                }
                finally {
                    image.dispose();
                }
                put(row, "screenshot", filename);
                put(row, "captureTick", this.currentTick);
                put(row, "width", width);
                put(row, "height", height);
            }
            catch (final Exception failure) {
                put(row, "status", "FAIL");
                put(row, "screenshotError", error(failure));
                logError("Scenario screenshot failed", failure);
            }
            recordResult(row);
        }
        this.screenshots.clear();
        checkCalls();
        if (this.cursor == this.actions.size() && this.calls.isEmpty()) {
            finish(false, null);
        }
    }

    private void checkCalls() {
        for (int i = this.calls.size() - 1; i >= 0; i--) {
            final PendingCall call = this.calls.get(i);
            final boolean complete = call.thread.instructionPtr == -1;
            if (complete || this.currentTick >= call.deadline) {
                final JsonValue row = base("callComplete");
                put(row, "id", call.id);
                put(row, "type", "call");
                put(row, "status", complete ? "PASS" : "FAIL");
                put(row, "verification", "function_returned; game effects require subsequent assertions");
                if (!complete) {
                    put(row, "error", "JASS function did not finish before timeout; sleeping=" + call.thread.isSleeping());
                    logError("Scenario function timed out: " + call.id, null);
                }
                provenance(row);
                recordResult(row);
                this.calls.remove(i);
            }
        }
    }

    public void runtimeFailure(final Throwable failure) {
        if (this.closed || this.finished) {
            return;
        }
        final JsonValue row = base("runtime");
        put(row, "status", "FAIL");
        put(row, "error", error(failure));
        recordResult(row);
        finish(true, "Simulation/render failed before scenario completion");
    }

    public void dispose() {
        if (this.closed) {
            return;
        }
        if (!this.finished) {
            finish(true, "Map disposed before scenario completion");
        }
        this.closed = true;
        if (this.timer != null) {
            this.simulation.unregisterTimer(this.timer);
        }
    }

    private void finish(final boolean incomplete, final String reason) {
        if (this.finished) {
            return;
        }
        if (incomplete) {
            for (final JsonValue pending : this.screenshots) {
                put(pending, "status", "FAIL");
                put(pending, "screenshotError", "No completed frame: " + reason);
                recordResult(pending);
            }
            this.screenshots.clear();
            for (final PendingCall call : this.calls) {
                final JsonValue row = base("callComplete");
                put(row, "id", call.id);
                put(row, "status", "FAIL");
                put(row, "error", reason);
                recordResult(row);
            }
            this.calls.clear();
            while (this.cursor < this.actions.size()) {
                final Action action = this.actions.get(this.cursor++);
                final JsonValue row = base("action");
                put(row, "id", action.id);
                put(row, "type", action.type);
                put(row, "scheduledTick", action.tick);
                put(row, "status", "SKIPPED");
                put(row, "error", reason);
                append(row);
                this.failed++;
            }
        }
        this.finished = true;
        final boolean success = !incomplete && this.failed == 0;
        final JsonValue summary = base("summary");
        put(summary, "status", success ? "PASS" : "FAIL");
        put(summary, "passed", this.passed);
        put(summary, "failed", this.failed);
        put(summary, "complete", !incomplete);
        put(summary, "error", reason);
        provenance(summary);
        append(summary);
        MapCompatReport.stage(this, success ? "SCENARIO_PASSED" : "SCENARIO_FAILED");
        if (!incomplete) {
            MapCompatReport.stage(this, "SCENARIO_COMPLETE");
        }
        if (Gdx.app != null) {
            Gdx.app.log("War3Scenario", (success ? "PASS" : "FAIL") + " " + this.results.file().getAbsolutePath());
            if (this.exitWhenDone && !incomplete) {
                Gdx.app.exit();
            }
        }
    }

    private void recordResult(final JsonValue row) {
        final String status = row.getString("status");
        if (status.equals("PASS")) {
            this.passed++;
        }
        else if (status.equals("FAIL")) {
            this.failed++;
            MapCompatReport.stage(this, "SCENARIO_FAILED");
        }
        append(row);
    }

    private JsonValue base(final String event) {
        final JsonValue row = object();
        put(row, "event", event);
        put(row, "scenario", this.name);
        put(row, "map", this.map);
        put(row, "tick", this.currentTick);
        put(row, "seconds", this.currentTick * (double) WarsmashConstants.SIMULATION_STEP_TIME);
        put(row, "wallMillis", System.currentTimeMillis());
        return row;
    }

    private void provenance(final JsonValue row) {
        put(row, "flow", this.interventions.isEmpty() ? "natural" : "controlled");
        final JsonValue ids = array();
        for (final String id : this.interventions) {
            ids.addChild(new JsonValue(id));
        }
        row.addChild("interventions", ids);
    }

    private void append(final JsonValue row) {
        // I/O failures deliberately escape: a run with no evidence cannot claim success.
        this.results.writeString(json(row) + "\n", true, "UTF-8");
    }

    static List<Action> parseActions(final JsonValue list) {
        if (!list.isArray() || list.size == 0) {
            throw new IllegalArgumentException("actions must be a nonempty array");
        }
        final List<Action> actions = new ArrayList<>();
        final Set<String> ids = new HashSet<>();
        int sequence = 0;
        for (JsonValue spec = list.child; spec != null; spec = spec.next) {
            final String type = string(spec, "type");
            final String id = spec.has("id") ? string(spec, "id") : "action-" + (++sequence);
            if (!ids.add(id) || id.trim().isEmpty()) {
                throw new IllegalArgumentException("Action id must be unique and nonempty: " + id);
            }
            if (spec.has("tick") == spec.has("at")) {
                throw new IllegalArgumentException("Action " + id + " requires tick OR at");
            }
            final int tick;
            if (spec.has("tick")) {
                tick = integer(spec.get("tick"), "tick");
            }
            else {
                final double seconds = number(spec.get("at"), "at");
                final double ticks = Math.ceil(seconds / (double) WarsmashConstants.SIMULATION_STEP_TIME - 0.00001);
                if (seconds < 0 || ticks > Integer.MAX_VALUE) {
                    throw new IllegalArgumentException("Invalid scenario time: " + seconds);
                }
                tick = (int) ticks;
            }
            if (tick < 0) {
                throw new IllegalArgumentException("Action tick must be nonnegative");
            }
            final Set<String> allowed = new HashSet<>();
            Collections.addAll(allowed, "id", "type", "tick", "at", "screenshot");
            switch (type) {
            case "read": case "assert":
                Collections.addAll(allowed, "global", "index", "expect");
                string(spec, "global");
                if (type.equals("assert")) { required(spec, "expect"); }
                break;
            case "unit":
                Collections.addAll(allowed, "unit", "expect", "since", "delta");
                required(spec, "unit");
                if (spec.has("delta")) {
                    required(spec, "since");
                    if (!spec.get("delta").isObject()) { throw new IllegalArgumentException("delta must be an object"); }
                }
                else if (spec.has("since")) { throw new IllegalArgumentException("since requires delta"); }
                break;
            case "player":
                Collections.addAll(allowed, "player", "expect"); integer(required(spec, "player"), "player"); break;
            case "count":
                Collections.addAll(allowed, "filter", "expect");
                if (spec.has("filter")) { fields(spec.get("filter"), "owner", "type", "alive", "handle"); }
                break;
            case "order":
                Collections.addAll(allowed, "unit", "order", "orderId", "buildType", "x", "y", "targetUnit",
                        "noTarget");
                required(spec, "unit");
                if (spec.has("order") == spec.has("orderId")) { throw new IllegalArgumentException("Specify order OR orderId"); }
                if (spec.has("noTarget")) {
                    if (spec.has("targetUnit") || spec.has("x") || spec.has("y")) {
                        throw new IllegalArgumentException("Specify noTarget OR targetUnit OR x/y");
                    }
                }
                else if (spec.has("targetUnit")) {
                    if (spec.has("x") || spec.has("y")) { throw new IllegalArgumentException("Specify targetUnit OR x/y"); }
                }
                else { coordinate(spec, "x"); coordinate(spec, "y"); }
                if (spec.has("order") && string(spec, "order").equals("build")) {
                    if (string(spec, "buildType").length() != 4 || spec.has("targetUnit")) {
                        throw new IllegalArgumentException("build requires a four-character buildType and x/y");
                    }
                }
                else if (spec.has("buildType")) { throw new IllegalArgumentException("buildType requires order=build"); }
                break;
            case "teleport":
                Collections.addAll(allowed, "x", "y"); coordinate(spec, "x"); coordinate(spec, "y");
                // fall through
            case "kill":
                Collections.addAll(allowed, "unit", "controlled", "reason"); required(spec, "unit"); break;
            case "call":
                Collections.addAll(allowed, "function", "args", "timeoutTicks", "controlled", "reason");
                string(spec, "function");
                if (spec.has("args") && !spec.get("args").isArray()) { throw new IllegalArgumentException("args must be an array"); }
                if (spec.has("timeoutTicks") && integer(spec.get("timeoutTicks"), "timeoutTicks") <= 0) {
                    throw new IllegalArgumentException("timeoutTicks must be positive");
                }
                break;
            case "screenshot": break;
            default: throw new IllegalArgumentException("Unknown action type: " + type);
            }
            fields(spec, allowed.toArray(new String[0]));
            bool(spec, "screenshot", false);
            if (isControlled(type) && (!bool(spec, "controlled", false) || string(spec, "reason").trim().isEmpty())) {
                throw new IllegalArgumentException(type + " requires controlled:true and a nonempty reason");
            }
            actions.add(new Action(id, type, tick, spec));
        }
        // TimSort is stable: same-tick actions retain source order.
        actions.sort(Comparator.comparingInt(action -> action.tick));
        return actions;
    }

    static final class Action {
        final String id;
        final String type;
        final int tick;
        final JsonValue spec;
        Action(final String id, final String type, final int tick, final JsonValue spec) {
            this.id = id; this.type = type; this.tick = tick; this.spec = spec;
        }
    }

    private static final class PendingCall {
        final String id;
        final JassThread thread;
        final long deadline;
        PendingCall(final String id, final JassThread thread, final long deadline) {
            this.id = id; this.thread = thread; this.deadline = deadline;
        }
    }

    private static boolean isControlled(final String type) {
        return type.equals("call") || type.equals("teleport") || type.equals("kill");
    }
    private static void fields(final JsonValue value, final String... allowed) {
        if (value == null || !value.isObject()) { throw new IllegalArgumentException("Expected a JSON object"); }
        final Set<String> seen = new HashSet<>();
        for (JsonValue child = value.child; child != null; child = child.next) {
            boolean known = false;
            for (final String key : allowed) { if (key.equals(child.name)) { known = true; break; } }
            if (!known || !seen.add(child.name)) { throw new IllegalArgumentException("Unknown/duplicate field: " + child.name); }
        }
    }
    private static JsonValue required(final JsonValue object, final String key) {
        final JsonValue value = object.get(key);
        if (value == null) { throw new IllegalArgumentException("Missing required field: " + key); }
        return value;
    }
    private static String string(final JsonValue object, final String key) {
        final JsonValue value = required(object, key);
        if (!value.isString()) { throw new IllegalArgumentException(key + " must be a string"); }
        return value.asString();
    }
    private static boolean bool(final JsonValue object, final String key, final boolean fallback) {
        if (!object.has(key)) { return fallback; }
        final JsonValue value = object.get(key);
        if (!value.isBoolean()) { throw new IllegalArgumentException(key + " must be a boolean"); }
        return value.asBoolean();
    }
    private static int integer(final JsonValue value, final String context) {
        final double number = number(value, context);
        if (number != Math.rint(number) || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(context + " must be a 32-bit integer");
        }
        return (int) number;
    }
    private static double number(final JsonValue value, final String context) {
        if (!value.isNumber() || !Double.isFinite(value.asDouble())) {
            throw new IllegalArgumentException(context + " must be a finite number");
        }
        return value.asDouble();
    }
    private static float coordinate(final JsonValue object, final String key) {
        final double number = number(required(object, key), key);
        if (!Float.isFinite((float) number)) { throw new IllegalArgumentException("Coordinate is outside float range: " + key); }
        return (float) number;
    }
    private static JsonValue object() { return new JsonValue(ValueType.object); }
    private static JsonValue array() { return new JsonValue(ValueType.array); }
    private static String json(final JsonValue value) { return value.toJson(OutputType.json); }
    private static JsonValue copy(final JsonValue value) { return new JsonReader().parse(json(value)); }
    private static void put(final JsonValue object, final String key, final String value) { put(object, key, new JsonValue(value)); }
    private static void put(final JsonValue object, final String key, final boolean value) { put(object, key, new JsonValue(value)); }
    private static void put(final JsonValue object, final String key, final long value) { put(object, key, new JsonValue(value)); }
    private static void put(final JsonValue object, final String key, final double value) { put(object, key, new JsonValue(value)); }
    private static void put(final JsonValue object, final String key, final JsonValue value) {
        object.remove(key);
        object.addChild(key, value == null ? new JsonValue(ValueType.nullValue) : value);
    }
    private static String safeName(final String name) {
        final String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isEmpty() ? "scenario" : safe.substring(0, Math.min(80, safe.length()));
    }
    private static String error(final Throwable failure) { return failure.getClass().getName() + ": " + failure.getMessage(); }
    private static void logError(final String message, final Throwable failure) {
        if (Gdx.app != null) { Gdx.app.error("War3Scenario", message, failure); }
        else { System.err.println("[War3Scenario] " + message + (failure == null ? "" : ": " + error(failure))); }
    }
}
