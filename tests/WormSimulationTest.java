import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.*;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.*;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.value.visitor.*;
import com.etheller.warsmash.parsers.jass.UnitSimulationNatives;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorHoldPosition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CFogMaskSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.*;

/** No GL or game assets: exercise real simulation timers, spatial indices, movement and JASS callbacks. */
public final class WormSimulationTest {
    private static final sun.misc.Unsafe UNSAFE;
    private static int checks;
    private static int nextId = 100;
    private static final HandleJassType HANDLE = new HandleJassType(null, "handle");
    static {
        try {
            Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (sun.misc.Unsafe) field.get(null);
        }
        catch (Exception e) { throw new ExceptionInInitializerError(e); }
    }
    private static void require(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static Field field(Class<?> type, String name) throws Exception {
        while (type != null) {
            try { Field f = type.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException ignored) { type = type.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }
    private static void set(Object object, String name, Object value) throws Exception {
        field(object.getClass(), name).set(object, value);
    }
    private static Object get(Object object, String name) throws Exception {
        return field(object.getClass(), name).get(object);
    }
    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) throws Exception { return (T) UNSAFE.allocateInstance(type); }
    @SuppressWarnings("unchecked")
    private static <T> T renderStub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == float.class) return 0f;
            if (method.getReturnType() == int.class) return 0;
            return null;
        });
    }
    private static class CountingCollision extends CWorldCollision {
        int candidates;
        int queries;
        CountingCollision() { super(new Rectangle(-2048, -2048, 4096, 4096), 64); }
        @Override public void enumUnitsInRect(Rectangle rect, CUnitEnumFunction callback) {
            queries++;
            super.enumUnitsInRect(rect, unit -> { candidates++; return callback.call(unit); });
        }
    }
    private static class Natives extends JassNativeManager {
        final Map<String,JassFunction> functions = new HashMap<>();
        @Override public void createNative(String name, JassFunction function) { functions.put(name, function); }
    }
    private static final class Fixture {
        final CSimulation game = allocate(CSimulation.class);
        final GlobalScope global = new GlobalScope();
        final CountingCollision collision = new CountingCollision();
        final PathingGrid grid;
        final Natives natives = new Natives();
        Fixture() throws Exception {
            // Only the asset-driven constructor is bypassed. All tested methods are production code.
            for (Field f : CSimulation.class.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                if (f.getType() == List.class) f.set(game, new ArrayList<>());
                else if (f.getType() == LinkedList.class) f.set(game, new LinkedList<>());
                else if (f.getType() == Map.class) f.set(game, new HashMap<>());
                else if (f.getType() == Set.class) f.set(game, new HashSet<>());
            }
            War3MapWpm wpm = new War3MapWpm(null);
            wpm.getSize()[0] = 128; wpm.getSize()[1] = 128;
            wpm.setPathing(new short[128 * 128]);
            grid = new PathingGrid(wpm, new float[]{-2048, -2048});
            set(game, "pathingGrid", grid);
            set(game, "worldCollision", collision);
            set(game, "regionManager", new CRegionManager(new Rectangle(-2048,-2048,4096,4096), grid));
            set(game, "unitRangeEvents", new CUnitRangeEvents(game));
            set(game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
            set(game, "simulationRenderController", renderStub(SimulationRenderController.class));
            set(game, "handleIdAllocator", new HandleIdAllocator());
            set(game, "seededRandom", new Random(1));
            CGameplayConstants constants = allocate(CGameplayConstants.class);
            set(constants, "gameDayHours", 24f); set(constants, "gameDayLength", 1000f);
            set(constants, "maxHeroLevel", 1); set(constants, "heroExpRange", 1000);
            set(constants, "grantNormalXp", new int[]{100}); set(constants, "heroFactorXp", new int[]{100});
            set(game, "gameplayConstants", constants);
            game.setGlobalScope(global);
            War3MapConfig config = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
            List<CPlayer> players = new ArrayList<>();
            for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
                players.add(new CPlayer(null, new float[]{0,0}, config.getPlayer(i), null));
            }
            set(game, "players", players);
            CPathfindingProcessor[] processors = new CPathfindingProcessor[WarsmashConstants.MAX_PLAYERS];
            for (int i = 0; i < processors.length; i++) processors[i] = new CPathfindingProcessor(grid, collision);
            set(game, "pathfindingProcessors", processors);
            UnitSimulationNatives.register(natives, game, HANDLE);
        }
        CUnit unit(float x, float y) throws Exception { return unit(x,y,0,MovementType.FOOT); }
        CUnit unit(float x, float y, int player, MovementType movement) throws Exception {
            CUnitType type = allocate(CUnitType.class);
            set(type, "typeId", War3ID.fromString("hfoo")); set(type, "speed", 300);
            set(type, "collisionSize", 16f); set(type, "movementType", movement);
            set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
            set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
            set(type, "defenseType", CDefenseType.NORMAL); set(type, "propWindow", 180f);
            set(type, "turnRate", 1f); set(type, "level", 1);
            CUnit unit = new CUnit(nextId++, player, x,y,100,War3ID.fromString("hfoo"),0,0,100,0,0,300,type);
            unit.setMoveBehavior(new CBehaviorMove(unit));
            unit.setUnitAnimationListener(renderStub(CUnitAnimationListener.class));
            collision.addUnit(unit);
            @SuppressWarnings("unchecked") Map<Integer,CUnit> units = (Map<Integer,CUnit>) get(game,"handleIdToUnit");
            units.put(unit.getHandleId(), unit);
            return unit;
        }
        void move(CUnit unit, float x, float y) { unit.setPoint(x,y,collision,game.getRegionManager()); }
        void tick() { game.update(); }
        JassValue call(String name, JassValue... args) { return natives.functions.get(name).call(Arrays.asList(args),global,TriggerExecutionScope.EMPTY); }
        void pathing(CUnit unit, boolean enabled) { call("SetUnitPathing",h(unit),BooleanJassValue.of(enabled)); }
        RemovableTriggerEvent range(Trigger trigger, CUnit center, double radius, TriggerBooleanExpression filter) {
            return call("TriggerRegisterUnitInRange",h(trigger),h(center),new RealJassValue(radius),h(filter))
                    .visit(ObjectJassValueVisitor.<RemovableTriggerEvent>getInstance());
        }
        CAbilityHero hero(CUnit unit) throws Exception {
            CAbilityHero hero = new CAbilityHero(nextId++,Collections.emptyList());
            set(hero,"heroLevel",1);
            unit.getAbilities().add(hero);
            set(unit.getUnitType(),"hero",true);
            game.getPlayerHeroes(unit.getPlayerIndex()).add(unit);
            return hero;
        }
        boolean visible(CUnit unit) {
            List<CUnit> units = new ArrayList<>();
            collision.enumUnitsInRect(new Rectangle(unit.getX()-1,unit.getY()-1,2,2),u -> { units.add(u); return false; });
            return units.contains(unit);
        }
    }
    private static HandleJassValue h(Object object) { return new HandleJassValue(HANDLE,object); }
    private static void ranges() throws Exception {
        Fixture f = new Fixture();
        CUnit center = f.unit(0,0), entering = f.unit(300,0), existing = f.unit(0,50);
        Trigger trigger = new Trigger(); int[] actions = {0}, filters = {0};
        boolean[] allow = {true};
        trigger.addCondition((global,scope) -> {
            CommonTriggerExecutionScope s = (CommonTriggerExecutionScope)scope;
            require(s.getTriggeringUnit() == entering, "condition must see entering unit");
            require(s.getFilterUnit() == null, "filter scope must not leak into conditions");
            return true;
        });
        trigger.addAction((args,global,scope) -> {
            CommonTriggerExecutionScope s = (CommonTriggerExecutionScope)scope;
            require(s.getTriggeringUnit() == entering, "action must see entering unit");
            require(s.getTriggeringTrigger() == trigger, "trigger identity");
            require(s.getTriggerEventId() == JassGameEventsWar3.EVENT_UNIT_TARGET_IN_RANGE, "range event id");
            actions[0]++; return null;
        });
        require(f.range(trigger,center,100,(global,scope) -> {
            CommonTriggerExecutionScope s = (CommonTriggerExecutionScope)scope;
            require(s.getFilterUnit() == entering && s.getTriggeringUnit() == entering, "filter scope identity");
            require(s.getTriggeringTrigger() == trigger, "filter trigger identity");
            CommonTriggerExecutionScope nested = CommonTriggerExecutionScope.filterScope(s,existing);
            require(nested.getFilterUnit() == existing && s.getFilterUnit() == entering, "nested filter isolation");
            filters[0]++; return allow[0];
        }) != null, "event handle");
        f.pathing(center,false); f.pathing(entering,false);
        f.tick(); require(actions[0] == 0 && filters[0] == 0, "self/existing occupant not an entry");
        f.move(existing,1000,1000);
        f.move(entering,100,0); f.tick(); require(actions[0] == 1, "inclusive radius boundary entry");
        f.tick(); require(actions[0] == 1 && filters[0] == 1, "one fire per entry");
        f.move(entering,100,100); f.tick(); require(actions[0] == 1, "circle rather than bounding square");
        f.move(entering,99,0); f.tick(); require(actions[0] == 2, "leave then reenter");
        f.move(center,-400,0); f.tick(); f.move(center,0,0); f.tick();
        require(actions[0] == 3, "moving center creates entry");
        f.move(entering,400,0); f.tick(); trigger.setEnabled(false);
        f.move(entering,10,0); f.tick(); trigger.setEnabled(true); f.tick();
        require(actions[0] == 3 && filters[0] == 3, "disabled entry must not replay on enable");
        f.move(entering,400,0); f.tick(); allow[0] = false; f.move(entering,20,0); f.tick();
        allow[0] = true; f.tick(); require(actions[0] == 3 && filters[0] == 4, "rejected filter does not poll inside");
        f.move(entering,400,0); f.tick(); f.move(entering,20,0); f.tick();
        require(actions[0] == 4, "filtered entry rearms after exit");
        trigger.destroy(); f.move(entering,400,0); f.tick(); f.move(entering,20,0); f.tick();
        require(actions[0] == 4 && ((List<?>)get(f.game,"activeTimers")).isEmpty(), "destroy releases timer and event");
    }
    private static void lifecycle() throws Exception {
        Fixture f = new Fixture(); CUnit center = f.unit(0,0);
        CUnit a = f.unit(300,0), b = f.unit(400,0); Trigger trigger = new Trigger(); int[] actions = {0};
        f.range(trigger,center,100,null);
        trigger.addAction((args,g,s) -> { actions[0]++; trigger.destroy(); return null; });
        f.move(a,10,0); f.move(b,20,0); f.tick(); f.tick();
        require(actions[0] == 1, "destroy during callback cancels remaining entrants");
        require(((List<?>)get(f.game,"activeTimers")).isEmpty(), "self-destroy stops scheduling");
        Trigger removing = new Trigger(); f.range(removing,center,100,null);
        f.move(a,300,0); f.move(b,400,0); f.tick();
        removing.addAction((args,g,s) -> { actions[0]++; f.game.removeUnit(center); return null; });
        f.move(a,10,0); f.move(b,20,0); f.tick(); f.tick();
        require(actions[0] == 2 && center.isRemoved(), "center removal cancels remaining entrants");
        require(((List<?>)get(removing,"events")).isEmpty(), "center removal detaches trigger registration");
        require(((List<?>)get(f.game,"activeTimers")).isEmpty(), "center removal stops timer");
        require(!f.visible(center), "removed center leaves index");
        require(f.range(new Trigger(),center,100,null) == null, "removed center cannot register");

        Fixture other = new Fixture(); CUnit c = other.unit(0,0), u = other.unit(300,0);
        Trigger remover = new Trigger(), observer = new Trigger(); int[] later = {0};
        other.range(remover,c,100,(g,s) -> { other.game.removeUnit(((CommonTriggerExecutionScope)s).getFilterUnit()); return true; });
        other.range(observer,c,100,null); observer.addAction((x,g,s) -> { later[0]++; return null; });
        remover.addAction((x,g,s) -> { throw new AssertionError("removed filter candidate executed"); });
        other.move(u,10,0); other.tick(); other.tick();
        require(later[0] == 0 && u.isRemoved() && !other.visible(u), "filter removal suppresses current and sibling events");
        remover.destroy(); observer.destroy(); other.tick();

        Fixture hidden = new Fixture(); CUnit hc = hidden.unit(0,0); Trigger ht = new Trigger(); int[] seen = {0};
        hidden.range(ht,hc,100,null); ht.addAction((x,g,s) -> { seen[0]++; return null; });
        CUnit hu = hidden.unit(20,0); hu.setHidden(true); CUnit dead = hidden.unit(30,0); set(dead,"life",0f);
        hidden.tick(); require(seen[0] == 0, "hidden/dead entrants excluded");
        hu.setHidden(false); hidden.tick(); require(seen[0] == 1, "newly visible entrant included");
        hc.setHidden(true); hidden.tick(); hc.setHidden(false); hidden.tick();
        require(seen[0] == 2, "center visibility rearms range");
        ht.destroy(); hidden.tick();
    }
    private static void locality() throws Exception {
        Fixture f = new Fixture(); CUnit center = f.unit(0,0), near = f.unit(300,0);
        for (int i = 0; i < 1024; i++) f.unit(600+(i%32)*32,600+(i/32)*32);
        Trigger trigger = new Trigger(); int[] count = {0};
        f.range(trigger,center,100,null); trigger.addAction((a,g,s) -> { count[0]++; return null; });
        f.collision.candidates = 0; f.collision.queries = 0;
        f.move(near,20,0); f.tick();
        require(count[0] == 1, "entry among far units");
        require(f.collision.queries == 1 && f.collision.candidates <= 2, "one local query, no full-map enumeration");
        trigger.destroy(); f.tick();
    }
    /** A snared unit keeps its move order but waits in place, and continues once the snare ends. */
    private static void snaredHold() throws Exception {
        Fixture f = new Fixture(); CUnit a = f.unit(0,0);
        StateModBuff snare = new StateModBuff(StateModBuffType.SNARED, 1);
        f.pathing(a,false);
        a.addStateModBuff(snare); a.computeUnitState(f.game, StateModBuffType.SNARED);
        require(a.isMovementDisabled(), "fixture: snare reports movement disabled");
        a.getMoveBehavior().reset(851986,new AbilityPointTarget(1000,0));
        for (int i = 0; i < 8; i++) a.getMoveBehavior().update(f.game);
        require(a.getX() == 0 && a.getY() == 0, "snared unit must hold its move order in place");
        a.removeStateModBuff(snare); a.computeUnitState(f.game, StateModBuffType.SNARED);
        for (int i = 0; i < 8; i++) a.getMoveBehavior().update(f.game);
        require(a.getX() > 100 && a.getY() == 0, "move order resumes when the snare ends");
        require(f.visible(a), "moving unit stays spatially indexed");
    }
    /** A unit relocated while snared must keep every collision layer in step for its later movement. */
    private static void snaredRelocation() throws Exception {
        Fixture f = new Fixture();
        // Enough units in the north-east to split the quadtree there.
        for (int i = 0; i < 64; i++) f.unit(400 + (i % 8) * 32, 400 + (i / 8) * 32);
        CUnit a = f.unit(-1000,-1000);
        StateModBuff snare = new StateModBuff(StateModBuffType.SNARED, 1);
        a.addStateModBuff(snare); a.computeUnitState(f.game, StateModBuffType.SNARED);
        f.move(a,1000,1000);
        a.removeStateModBuff(snare); a.computeUnitState(f.game, StateModBuffType.SNARED);
        f.pathing(a,false);
        a.getMoveBehavior().reset(851986,new AbilityPointTarget(1200,1000));
        for (int i = 0; i < 8; i++) a.getMoveBehavior().update(f.game);
        require(a.getX() > 1100 && f.visible(a), "unit moves after a relocation during the snare and stays indexed");
    }
    /** A unit holding position returns fire where it stands; an idle unit walks at its attacker. */
    private static void returnFire() throws Exception {
        Fixture f = new Fixture();
        // The attacker is only targetable while the victim's player sees it.
        set(f.game.getPlayer(0),"fogOfWar",new OpenFog(f.grid));
        CUnit holder = f.unit(0,0), idle = f.unit(0,600), enemy = f.unit(-300,0,1,MovementType.FOOT);
        for (CUnit unit : new CUnit[]{holder,idle}) {
            unit.setAttackBehavior(new CBehaviorAttack(unit));
            unit.setHoldPositionBehavior(new CBehaviorHoldPosition(unit));
            CUnitAttack attack = allocate(CUnitAttackNormal.class);
            attack.setTargetsAllowed(CTargetType.parseTargetTypeSet("ground,enemy,vulnerable,organic"));
            set(unit,"unitSpecificCurrentAttacks",new ArrayList<>(List.of(attack)));
            unit.setInvulnerable(true); // exercises the response only, not the damage arithmetic
        }
        holder.setDefaultBehavior(holder.getHoldPositionBehavior());
        holder.performDefaultBehavior(f.game);
        require(holder.getCurrentBehavior() == holder.getHoldPositionBehavior() && idle.getCurrentBehavior() == null,
                "fixture: one unit holds position and one is idle");
        holder.damage(f.game,enemy,true,true,CAttackType.NORMAL,CDamageType.NORMAL,
                CWeaponSoundTypeJass.WHOKNOWS.name(),5);
        require(holder.getCurrentBehavior() == holder.getHoldPositionBehavior(),
                "a unit holding position must return fire without moving");
        idle.damage(f.game,enemy,true,true,CAttackType.NORMAL,CDamageType.NORMAL,
                CWeaponSoundTypeJass.WHOKNOWS.name(),5);
        require(idle.getCurrentBehavior() == idle.getMoveBehavior(), "an idle unit walks at its attacker");
    }
    private static final class OpenFog extends CPlayerFogOfWar {
        OpenFog(PathingGrid grid) { super(grid); }
        @Override public boolean isVisible(CFogMaskSettings settings, PathingGrid grid, float x, float y) { return true; }
    }
    private static void pathing() throws Exception {
        Fixture f = new Fixture(); CUnit a = f.unit(0,0), b = f.unit(0,0);
        Rectangle destination = new Rectangle(-8,-8,16,16);
        require(f.collision.intersectsAnythingOtherThan(destination,a,MovementType.FOOT,false), "ordinary units block");
        f.pathing(b,false);
        require(!f.collision.intersectsAnythingOtherThan(destination,a,MovementType.FOOT,false), "unpathed target does not block");
        require(f.visible(b) && b.getMovementType() == MovementType.FOOT, "pathing false preserves identity and enumeration");
        f.pathing(b,true); f.pathing(a,false);
        require(!f.collision.intersectsAnythingOtherThan(destination,a,MovementType.FOOT,false), "unpathed source crosses other unit");
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) f.grid.setCellPathing(x,y,(short)2);
        require(!f.grid.isPathable(0,0,MovementType.FOOT,16), "terrain blocked fixture");
        a.setPointAndCheckUnstuck(0,0,f.game);
        require(a.getX() == 0 && a.getY() == 0, "unpathed reposition avoids unstuck displacement");
        a.getMoveBehavior().reset(851986,new AbilityPointTarget(1000,0));
        for (int i = 0; i < 8; i++) a.getMoveBehavior().update(f.game);
        require(a.getX() > 100 && a.getY() == 0, "real move behavior crosses blocked terrain");
        require(f.visible(a), "moving unpathed unit remains spatially indexed");
        f.pathing(a,true); require(a.isPathing(), "pathing restores");
        CUnit air = f.unit(200,200,0,MovementType.FLY);
        f.pathing(air,false); f.move(air,300,300); f.pathing(air,true);
        require(air.getMovementType() == MovementType.FLY && f.visible(air), "air layer preserved across toggles");
        require(f.collision.intersectsAnythingOtherThan(new Rectangle(292,292,16,16),null,MovementType.FLY,false), "restored air collision at new position");
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) f.grid.setCellPathing(x,y,(short)0);
        CUnit building = f.unit(512,512); building.setStructure(true);
        BufferedImage footprint = new BufferedImage(2,2,BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 2; y++) for (int x = 0; x < 2; x++) footprint.setRGB(x,y,0xffff0000);
        building.regeneratePathingInstance(f.game,footprint);
        require(!f.grid.isPathable(512,512,MovementType.FOOT), "building footprint blocks terrain");
        f.pathing(building,false); f.pathing(building,false);
        require(f.grid.isPathable(512,512,MovementType.FOOT), "building pathing disabled");
        f.pathing(building,true); f.pathing(building,true);
        require(!f.grid.isPathable(512,512,MovementType.FOOT), "building footprint restored once");
    }
    private static void kill(CUnit victim, CSimulation game, CUnit source) throws Exception {
        set(victim,"life",0f);
        java.lang.reflect.Method method = CUnit.class.getDeclaredMethod("kill",CSimulation.class,CUnit.class);
        method.setAccessible(true);
        method.invoke(victim,game,source);
    }
    private static void speedAndXp() throws Exception {
        Fixture f = new Fixture(); CUnit u = f.unit(0,0), ordinary = f.unit(500,0);
        CAbilityHero hero = f.hero(u);
        u.setSpeed(90);
        require(f.call("GetUnitDefaultMoveSpeed",h(u)).visit(RealJassValueVisitor.getInstance()) == 300d, "default speed ignores runtime override");
        require(f.call("GetUnitDefaultMoveSpeed",h(null)).visit(RealJassValueVisitor.getInstance()) == 0d, "null speed");
        f.call("SuspendHeroXP",h(u),BooleanJassValue.TRUE);
        require(f.call("IsSuspendedXP",h(u)).visit(BooleanJassValueVisitor.getInstance()), "suspended query");
        hero.addXpFromKill(f.game,u,50); require(hero.getXp() == 0, "suspended kill xp blocked");
        hero.addXp(f.game,u,10,false); require(hero.getXp() == 10, "explicit XP grant remains explicit");
        f.call("SuspendHeroXP",h(u),BooleanJassValue.FALSE);
        hero.addXpFromKill(f.game,u,50); require(hero.getXp() == 60, "resume kill xp");
        f.call("SuspendHeroXP",h(ordinary),BooleanJassValue.TRUE); f.call("SuspendHeroXP",h(null),BooleanJassValue.TRUE);
        require(!f.call("IsSuspendedXP",h(ordinary)).visit(BooleanJassValueVisitor.getInstance()), "nonhero is not suspended");
        require(!f.call("IsSuspendedXP",h(null)).visit(BooleanJassValueVisitor.getInstance()), "null is not suspended");
        f.pathing(null,false);
        CUnit second = f.unit(30,0); CAbilityHero h2 = f.hero(second);
        hero.setXpSuspended(true); hero.setXp(0);
        CUnit victim = f.unit(40,0,1,MovementType.FOOT);
        kill(victim,f.game,ordinary);
        require(hero.getXp() == 0 && h2.getXp() == 100, "suspended hero excluded from local XP share denominator");
        set(f.game.getGameplayConstants(),"globalExperience",true);
        f.move(u,-1500,-1500); f.move(second,-1500,-1500);
        kill(f.unit(1000,1000,1,MovementType.FOOT),f.game,ordinary);
        require(hero.getXp() == 0 && h2.getXp() == 200, "global XP distribution excludes suspended heroes");
    }
    private static void neutralTargets() throws Exception {
        Fixture f = new Fixture(); CUnit source = f.unit(0,0), friendly = f.unit(10,0,1,MovementType.FOOT);
        CUnit enemy = f.unit(20,0,2,MovementType.FOOT);
        CUnit food = f.unit(30,0,WarsmashConstants.MAX_PLAYERS-1,MovementType.FOOT);
        f.game.getPlayer(0).setAlliance(1,CAllianceType.PASSIVE,true);
        f.game.getPlayer(0).setAlliance(food.getPlayerIndex(),CAllianceType.PASSIVE,true);
        AbilityTargetCheckReceiver<CWidget> receiver = renderStub(AbilityTargetCheckReceiver.class);
        EnumSet<CTargetType> targets = CTargetType.parseTargetTypeSet("ground,enemy,neutral,organic");
        require(food.canBeTargetedBy(f.game,source,false,targets,receiver), "A003 enemy+neutral must admit neutral passive food");
        require(enemy.canBeTargetedBy(f.game,source,false,targets,receiver), "enemy+neutral admits enemies");
        require(!friendly.canBeTargetedBy(f.game,source,false,targets,receiver), "enemy+neutral excludes allied players");
        require(!source.canBeTargetedBy(f.game,source,false,targets,receiver), "enemy+neutral excludes owner");
        targets.remove(CTargetType.NEUTRAL);
        require(!food.canBeTargetedBy(f.game,source,false,targets,receiver), "enemy alone still excludes passive neutral");
        targets.remove(CTargetType.ENEMIES); targets.add(CTargetType.NEUTRAL);
        require(food.canBeTargetedBy(f.game,source,false,targets,receiver), "neutral alone admits food");
        require(!friendly.canBeTargetedBy(f.game,source,false,targets,receiver), "neutral alone excludes allied player");
        require(!enemy.canBeTargetedBy(f.game,source,false,targets,receiver), "neutral alone excludes enemy player");
        food.addClassification(CUnitClassification.MECHANICAL);
        require(!food.canBeTargetedBy(f.game,source,false,targets,receiver), "neutral does not bypass organic restriction");
    }
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("neutral")) neutralTargets();
        else if (args.length > 0 && args[0].equals("snared-hold")) snaredHold();
        else {
            ranges(); lifecycle(); locality(); pathing(); snaredRelocation(); snaredHold(); returnFire(); speedAndXp();
            if (args.length == 0 || !args[0].equals("core")) neutralTargets();
        }
        System.out.println("WORM_SIMULATION_TEST PASS checks="+checks);
    }
}
