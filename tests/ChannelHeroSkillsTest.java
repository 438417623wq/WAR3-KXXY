import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.IntIntMap;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.StormDataSource;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.channel.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** Java 21, no renderer. Real registry/levels, collision, target checks, healing/mana and CBuffSlow.
 * Real CUnit.order cast/stop and spell behaviors, including real chargeMana/cooldown bookkeeping.
 * In-range stationary fixture; behavior updates use CUnit's transition, not the unrelated full unit/AI loop.
 * Spell events are recorded at dispatch; this does not execute JASS trigger callbacks or moving casts.
 * Optional argument: game directory containing war3.mpq/War3x.mpq/War3xLocal.mpq/war3patch.mpq.
 * Damage is a recording boundary; this test does not assert armor/damage-event internals. */
public final class ChannelHeroSkillsTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < 0.001f, message + ": " + actual + " != " + expected);
    }
    public static void main(String[] args) throws Exception {
        DataTable data = new DataTable(StringBundle.EMPTY);
        spell(data, "A0dr", "AHdr", List.of("air", "ground", "organic", "notself"));
        spell(data, "A0tq", "AEtq", List.of("air", "ground", "structure", "friend", "self", "vuln", "invu"));
        spell(data, "A0eq", "AOeq", List.of("ground", "structure", "tree", "debris"));
        CAbilityData registry = new CAbilityData(data, new CompoundDataSource(List.of()));
        testSiphon(registry);
        testTranquility(registry);
        testEarthquake(registry);
        testOrders(registry);
        if (args.length > 0) nativeData(Path.of(args[0]));
        System.out.println("ChannelHeroSkillsTest PASS: registry/alias/levels, enemy drain/allied transfer/caps/ranges, "
                + "periodic allied healing/filters, building DPS/mobile slow/refresh/cleanup, finite duration, "
                + "real cast/stop/expiry orders, single mana charge and interruption cleanup");
    }
    private static void spell(DataTable table, String alias, String code, List<String> targets) {
        Element data = new Element(alias, table);
        table.put(alias, data);
        data.setField("code", code);
        data.setField("levels", "2");
        data.setField("reqLevel", code.equals("AHdr") ? "1" : "6");
        for (int level = 1; level <= 2; level++) {
            data.setField("Dur" + level, level == 1 ? "1" : "2");
            data.setField("HeroDur" + level, "1");
            data.setField("Cost" + level, level == 1 ? "10" : "17");
            data.setField("Rng" + level, "100");
            data.setField("Area" + level, level == 1 ? "120" : "80");
            data.setField("BuffID" + level, "B0eq");
            data.setField("targs" + level, targets);
            if (code.equals("AHdr")) {
                data.setField("DataB" + level, level == 1 ? "20" : "40");
                data.setField("DataC" + level, "0.25");
                data.setField("DataE" + level, "60");
            }
            else if (code.equals("AEtq")) {
                data.setField("DataA" + level, level == 1 ? "12" : "30");
                data.setField("DataB" + level, "0.25");
                data.setField("DataC" + level, "0.5");
            }
            else {
                data.setField("DataA" + level, "0.25");
                data.setField("DataB" + level, level == 1 ? "40" : "80");
                data.setField("DataC" + level, "0.75");
                data.setField("DataD" + level, level == 1 ? "120" : "80");
            }
        }
    }
    private static CAbilitySpellBase ability(CAbilityData registry, String alias) {
        CAbility result = registry.createAbility(War3ID.fromString(alias), 100);
        check(result instanceof CAbilitySpellBase, alias + " missing native registration");
        check(result.getAlias().toString().equals(alias), "custom alias lost");
        return (CAbilitySpellBase) result;
    }
    private static void testSiphon(CAbilityData registry) throws Exception {
        Game game = game();
        Unit caster = unit(game, 0, 0, false, false);
        Unit enemy = unit(game, 1, 80, false, false);
        CAbilitySiphonMana skill = (CAbilitySiphonMana) ability(registry, "A0dr");
        caster.setMana(50); enemy.setMana(50);
        check(skill.doEffect(game, caster, enemy), "enemy drain did not channel");
        game.tick = 4; skill.doChannelTick(game, caster, enemy);
        near(caster.getMana(), 50, "drain fired before interval");
        game.tick = 5; skill.doChannelTick(game, caster, enemy);
        near(caster.getMana(), 55, "enemy drain rate"); near(enemy.getMana(), 45, "enemy drain cost");
        skill.doChannelTick(game, caster, enemy); near(enemy.getMana(), 45, "duplicate tick double drain");
        enemy.move(game, 110); game.tick = 10; skill.doChannelTick(game, caster, enemy);
        near(caster.getMana(), 60, "cast range incorrectly used as break range");
        enemy.move(game, 121); game.tick = 15;
        check(!skill.doChannelTick(game, caster, enemy), "break range ignored");
        near(enemy.getMana(), 40, "out-of-range unit still drained");
        game.tick = 20; skill.doChannelTick(game, caster, enemy);
        near(enemy.getMana(), 40, "terminated drain kept running");
        enemy.move(game, 80); game.tick = 30; caster.setMana(98); enemy.setMana(30);
        skill.doEffect(game, caster, enemy); game.tick = 35;
        check(!skill.doChannelTick(game, caster, enemy), "full recipient must finish");
        near(caster.getMana(), 100, "recipient cap"); near(enemy.getMana(), 28, "over-drained at cap");
        Unit ally = unit(game, 2, 70, false, false);
        caster.setMana(10); ally.setMana(97); game.tick = 40;
        check(skill.doEffect(game, caster, ally), "allied transfer rejected");
        game.tick = 45; skill.doChannelTick(game, caster, ally);
        near(ally.getMana(), 100, "allied transfer cap"); near(caster.getMana(), 7, "allied transfer conservation");
        caster.setMana(10); ally.setMana(0); game.tick = 50; skill.doEffect(game, caster, ally);
        game.tick = 55; skill.doChannelTick(game, caster, ally);
        near(caster.getMana(), 0, "donor mana not clamped"); near(ally.getMana(), 10, "donor exhausted transfer");
        caster.setMana(0); enemy.setMana(100); game.tick = 60;
        skill.doEffect(game, caster, enemy); skill.doChannelEnd(game, caster, enemy, true);
        game.tick = 65; skill.doChannelTick(game, caster, enemy);
        near(enemy.getMana(), 100, "interrupted drain continued");
        CAbilityType<?> type = registry.getAbilityType(War3ID.fromString("A0dr"));
        type.setLevel(game, caster, skill, 2);
        check(skill.getLevel() == 2 && skill.getManaCost() == 17, "siphon level fields");
        enemy.move(game, 70); game.tick = 70; skill.doEffect(game, caster, enemy);
        for (int tick = 71; tick <= 110; tick++) { game.tick = tick; skill.doChannelTick(game, caster, enemy); }
        near(caster.getMana(), 80, "leveled rate/duration");
        game.tick = 120; skill.doChannelTick(game, caster, enemy); near(caster.getMana(), 80, "duration overrun");
        enemy.move(game, 101); game.tick = 130;
        check(!skill.doEffect(game, caster, enemy), "cast began beyond initial Rng");
        check(!skill.doEffect(game, caster, caster), "self drain accepted");
        Unit mechanical = unit(game, 1, 20, false, true);
        check(!skill.doEffect(game, caster, mechanical), "mechanical drain accepted");
    }
    private static void testTranquility(CAbilityData registry) throws Exception {
        Game game = game();
        Unit caster = unit(game, 0, 0, false, false);
        Unit ally = unit(game, 2, 120, false, false);
        Unit enemy = unit(game, 1, 10, false, false);
        Unit outside = unit(game, 2, 121, false, false);
        Unit building = unit(game, 2, 10, false, false); building.building();
        Unit dead = unit(game, 2, 10, false, false); dead.rawLife(0);
        Unit hidden = unit(game, 2, 10, false, false); hidden.setHidden(true);
        CAbilityTranquility skill = (CAbilityTranquility) ability(registry, "A0tq");
        check(skill.doEffect(game, caster, null), "tranquility not channeling");
        for (int tick = 0; tick <= 20; tick++) { game.tick = tick; skill.doChannelTick(game, caster, null); }
        near(caster.getLife(), 548, "caster self heal or four pulses");
        near(ally.getLife(), 548, "allied radius boundary"); near(building.getLife(), 524, "building reduction");
        near(enemy.getLife(), 500, "enemy healed"); near(outside.getLife(), 500, "outside healed");
        near(dead.getLife(), 0, "dead target healed"); near(hidden.getLife(), 500, "hidden target healed");
        game.tick = 30; skill.doChannelTick(game, caster, null); near(ally.getLife(), 548, "healing after duration");
        game.tick = 40; skill.doEffect(game, caster, null); game.tick = 45; skill.doChannelTick(game, caster, null);
        skill.doChannelEnd(game, caster, null, true); float life = caster.getLife();
        game.tick = 50; skill.doChannelTick(game, caster, null); near(caster.getLife(), life, "heal after interruption");
        registry.getAbilityType(War3ID.fromString("A0tq")).setLevel(game, caster, skill, 2);
        game.tick = 60; caster.rawLife(990); skill.doEffect(game, caster, null);
        game.tick = 65; skill.doChannelTick(game, caster, null); near(caster.getLife(), 1000, "real heal cap");
        near(ally.getLife(), 560, "level 2 area not updated");
        skill.onRemove(game, caster); game.tick = 70; skill.doChannelTick(game, caster, null);
        near(caster.getLife(), 1000, "removed heal running");
    }
    private static void testEarthquake(CAbilityData registry) throws Exception {
        Game game = game();
        Unit caster = unit(game, 0, -200, false, false);
        Unit building = unit(game, 1, 0, false, false); building.building();
        Unit mobile = unit(game, 1, 80, false, false);
        Unit air = unit(game, 1, 10, true, false);
        Unit outside = unit(game, 1, 121, false, false);
        CAbilityEarthquake skill = (CAbilityEarthquake) ability(registry, "A0eq");
        AbilityPointTarget point = new AbilityPointTarget(0, 0);
        skill.doEffect(game, caster, point); game.tick = 5; skill.doChannelTick(game, caster, point);
        near(building.damageTotal, 10, "building DPS times interval");
        near(mobile.damageTotal, 0, "mobile damaged");
        // CBuffSlow floors the float penalty to whole speed units (140 or 141 after clamping).
        check(mobile.speed >= 140 && mobile.speed <= 141, "slow/minimum speed: " + mobile.speed);
        check(air.speed == 300 && outside.speed == 300, "air/outside slowed");
        int slowedSpeed = mobile.speed;
        game.tick = 10; skill.doChannelTick(game, caster, point);
        check(mobile.speed == slowedSpeed && mobile.getAbilities().size() == 1, "slow stacked instead of refreshing");
        mobile.move(game, 121); game.tick = 11; skill.doChannelTick(game, caster, point);
        check(mobile.speed == 300 && mobile.getAbilities().isEmpty(), "slow not removed on exit");
        mobile.move(game, 80); game.tick = 15; skill.doChannelTick(game, caster, point);
        skill.doChannelEnd(game, caster, point, true);
        check(mobile.speed == 300 && mobile.getAbilities().isEmpty(), "interruption left slow");
        float damage = building.damageTotal; game.tick = 20; skill.doChannelTick(game, caster, point);
        near(building.damageTotal, damage, "damage after interrupted channel");
        registry.getAbilityType(War3ID.fromString("A0eq")).setLevel(game, caster, skill, 2);
        game.tick = 30; skill.doEffect(game, caster, point);
        for (int tick = 31; tick <= 70; tick++) { game.tick = tick; skill.doChannelTick(game, caster, point); }
        near(building.damageTotal, damage + 160, "leveled quake DPS/duration");
        check(mobile.speed == 300 && mobile.getAbilities().isEmpty(), "natural finish left slow");
        check(building.source == caster && building.lastAttack == CAttackType.SPELLS
                && building.lastDamage == CDamageType.UNIVERSAL, "quake damage attribution/type");
    }
    private static Object get(Class<?> owner, Object object, String name) throws Exception {
        Field field = owner.getDeclaredField(name); field.setAccessible(true); return field.get(object);
    }
    private static void advance(Game game, Unit caster, int tick) throws Exception {
        game.tick = tick;
        CBehavior next = caster.getCurrentBehavior().update(game);
        // The same transition used by CUnit.update, without unrelated regeneration/AI/rendering.
        Method transition = CUnit.class.getDeclaredMethod("beginBehavior", CSimulation.class, CBehavior.class);
        transition.setAccessible(true); transition.invoke(caster, game, next);
    }
    private static boolean channelActive(CAbilitySpellBase skill) throws Exception {
        Object clock = get(skill.getClass(), skill, "clock");
        return (boolean) get(clock.getClass(), clock, "active");
    }
    private static void testOrders(CAbilityData registry) throws Exception {
        for (String alias : new String[] {"A0dr", "A0tq", "A0eq"}) {
            for (boolean stop : new boolean[] {true, false}) {
                Game game = game();
                Unit caster = unit(game, 0, 0, false, false);
                Unit enemy = unit(game, 1, 40, false, false); enemy.setMana(100);
                Unit ally = unit(game, 2, 60, false, false);
                Unit building = unit(game, 1, 20, false, false); building.building();
                CAbilitySpellBase skill = ability(registry, alias);
                caster.add(game, skill); caster.setMana(50);
                AbilityTarget target = alias.equals("A0dr") ? enemy
                        : alias.equals("A0eq") ? new AbilityPointTarget(0, 0) : null;
                check(caster.order(game, skill.getBaseOrderId(), target), alias + " real cast order rejected");
                near(caster.getMana(), 50, alias + " mana spent before cast point");
                for (int tick = 0; tick <= 5; tick++) advance(game, caster, tick);
                check(channelActive(skill), alias + " channel never activated");
                near(caster.getMana(), alias.equals("A0dr") ? 45 : 40, alias + " single real mana charge");
                if (alias.equals("A0dr")) {
                    near(enemy.getMana(), 95, "ordered drain did not pulse");
                    check(get(skill.getClass(), skill, "channelTarget") == enemy, "drain target not captured");
                }
                else if (alias.equals("A0tq")) near(ally.getLife(), 512, "ordered healing did not pulse");
                else {
                    near(building.damageTotal, 10, "ordered earthquake did not damage");
                    check(enemy.speed < 300 && enemy.getAbilities().size() == 1, "ordered earthquake no slow");
                }
                if (stop) {
                    check(caster.order(game, OrderIds.stop, null), alias + " real stop rejected");
                    check(caster.getCurrentBehavior() == caster.getStopBehavior(), alias + " stop behavior not entered");
                    check(!channelActive(skill), alias + " stop did not call doChannelEnd");
                    // A repeated stop must not emit another ENDCAST or spend mana again.
                    check(caster.order(game, OrderIds.stop, null), alias + " repeat stop rejected");
                }
                else {
                    for (int tick = 6; tick <= 20; tick++) advance(game, caster, tick);
                    check(!channelActive(skill), alias + " natural expiration did not end channel");
                    check(caster.getCurrentBehavior() == caster.getStopBehavior(), alias + " natural finish not idle");
                    near(caster.getMana(), alias.equals("A0dr") ? 60 : 40, alias + " extra mana charge during channel");
                }
                if (alias.equals("A0dr")) check(get(skill.getClass(), skill, "channelTarget") == null,
                        "ended siphon retained target");
                if (alias.equals("A0eq")) {
                    check(((Map<?, ?>) get(skill.getClass(), skill, "slows")).isEmpty(), "ended quake retained slows");
                    check(enemy.speed == 300 && enemy.getAbilities().isEmpty(), "ended quake leaked slow");
                }
                float mana = caster.getMana(), donorMana = enemy.getMana(), life = ally.getLife();
                float damage = building.damageTotal;
                game.tick = 50;
                check(!skill.doChannelTick(game, caster, target), alias + " stopped channel resumed at late tick");
                near(caster.getMana(), mana, alias + " ended channel changed mana");
                near(enemy.getMana(), donorMana, alias + " ended channel drained donor");
                near(ally.getLife(), life, alias + " ended channel healed");
                near(building.damageTotal, damage, alias + " ended channel damaged");
                List<JassGameEventsWar3> expectedEvents = new ArrayList<>(List.of(
                        JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST,
                        JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT));
                if (!stop) expectedEvents.add(JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH);
                expectedEvents.add(JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST);
                check(caster.events.equals(expectedEvents), alias + " unexpected cast lifecycle: " + caster.events);
                check(game.loops == 1 && game.stops == 1, alias + " loop sound lifecycle");
                caster.setMana(9);
                check(!caster.order(game, skill.getBaseOrderId(), target), alias + " insufficient mana order accepted");
                near(caster.getMana(), 9, alias + " rejected cast charged mana");
                System.out.println("PASS real order " + skill.getCode() + " " + (stop ? "stop" : "expiry")
                        + ": mana=" + mana + ", donorMana=" + donorMana + ", allyLife=" + life
                        + ", buildingDamage=" + damage + ", inactive/cleanup/late-tick/lifecycle checked");
            }
        }
    }
    private static void nativeData(Path root) throws Exception {
        List<DataSource> sources = new ArrayList<>();
        for (String file : new String[] {"war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq"}) {
            sources.add(new StormDataSource(root.resolve(file).toString()));
        }
        try (DataSource source = new CompoundDataSource(sources)) {
            Warcraft3MapRuntimeObjectData runtime = Warcraft3MapRuntimeObjectData.load(source, false);
            ObjectData objects = runtime.getAbilities();
            GameObject keeper = runtime.getUnits().get("Ekee");
            System.out.println("MPQ Ekee castpt=" + keeper.getFieldAsFloat("castpt", 0)
                    + ", castbsw=" + keeper.getFieldAsFloat("castbsw", 0));
            CAbilityData registry = new CAbilityData(objects, source);
            for (String id : new String[] {"AHdr", "AEtq", "AOeq"}) {
                CAbilitySpellBase skill = ability(registry, id);
                GameObject data = objects.get(id);
                System.out.println("MPQ " + id + " Dur1=" + skill.getDuration() + ", Cost1=" + skill.getManaCost()
                        + ", DataA1=" + data.getField("DataA1") + ", DataB1=" + data.getField("DataB1")
                        + ", Area1=" + data.getField("Area1"));
                check(skill.getCode().toString().equals(id), "native code mismatch");
                near(skill.getDuration(), data.getFieldAsFloat("Dur1", 0), "native duration");
                check(skill.getManaCost() == data.getFieldAsInteger("Cost1", 0), "native mana");
                check(id.equals("AHdr") ? skill instanceof CAbilitySiphonMana
                        : id.equals("AEtq") ? skill instanceof CAbilityTranquility : skill instanceof CAbilityEarthquake,
                        "native class mismatch");
            }
            System.out.println("PASS actual MPQ native AHdr/AEtq/AOeq registry and object data");
        }
    }
    private static <T> T allocate(Class<T> type) throws Exception {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field field = unsafe.getDeclaredField("theUnsafe"); field.setAccessible(true);
        return type.cast(unsafe.getMethod("allocateInstance", Class.class).invoke(field.get(null), type));
    }
    private static void set(Class<?> owner, Object object, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }
    private static Game game() throws Exception {
        Game game = allocate(Game.class);
        game.world = new CWorldCollision(new Rectangle(-1000, -1000, 2000, 2000), 16);
        game.players = new ArrayList<>();
        game.ids = new HandleIdAllocator();
        game.units = new HashMap<>(); game.abilities = new HashMap<>();
        game.constants = allocate(CGameplayConstants.class);
        set(CGameplayConstants.class, game.constants, "minUnitSpeed", 140f);
        for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++)
            game.players.add(new CPlayer(null, new float[2], new War3MapConfigPlayer(i), null));
        game.players.get(0).setAlliance(2, CAllianceType.PASSIVE, true);
        return game;
    }
    private static Unit unit(Game game, int player, float x, boolean flying, boolean mechanical) throws Exception {
        Unit unit = allocate(Unit.class); unit.rawLife(500); unit.speed = 300;
        unit.position(x, 0);
        set(CUnit.class, unit, "unitType", allocate(CUnitType.class));
        set(CUnit.class, unit, "playerIndex", player);
        set(CUnit.class, unit, "maximumLife", 1000);
        set(CUnit.class, unit, "maximumMana", 100);
        set(CUnit.class, unit, "classifications", mechanical ? EnumSet.of(CUnitClassification.MECHANICAL)
                : EnumSet.noneOf(CUnitClassification.class));
        set(CUnit.class, unit, "targetedAs", EnumSet.of(flying ? CTargetType.AIR : CTargetType.GROUND));
        set(CUnit.class, unit, "abilities", new ArrayList<>());
        set(CUnit.class, unit, "disabledAbilities", new ArrayList<>());
        set(CUnit.class, unit, "stateNotifier", new CUnitStateListener.CUnitStateNotifier());
        set(CWidget.class, unit, "handleId", game.ids.createId());
        set(CUnit.class, unit, "rawcodeToCooldownExpireTime", new IntIntMap());
        set(CUnit.class, unit, "rawcodeToCooldownStartTime", new IntIntMap());
        set(CUnit.class, unit, "orderQueue", new LinkedList<COrder>());
        set(CUnit.class, unit, "behaviorChangeListeners", new ArrayList<>());
        set(CUnit.class, unit, "acceptingOrders", true);
        set(CUnit.class, unit, "stopBehavior", new CBehaviorStop(unit));
        set(CUnit.class, unit, "defaultBehavior", unit.getStopBehavior());
        unit.events = new ArrayList<>();
        unit.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(
                CUnitAnimationListener.class.getClassLoader(), new Class<?>[] {CUnitAnimationListener.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null));
        game.units.put(unit.getHandleId(), unit);
        unit.setCollisionRectangle(new Rectangle(x - 0.001f, -0.001f, 0.002f, 0.002f));
        game.world.addUnit(unit); return unit;
    }
    public static final class Unit extends CUnit {
        int speed; float damageTotal; CUnit source; CAttackType lastAttack; CDamageType lastDamage;
        List<JassGameEventsWar3> events;
        private Unit() { super(0, 0, 0, 0, 0, War3ID.NONE, 0, 0, 0, 0, 0, 0, null); }
        void rawLife(float value) { this.life = value; }
        void position(float x, float y) { setX(x); setY(y); }
        void building() throws Exception { set(CUnit.class, this, "structure", true);
            set(CUnit.class, this, "targetedAs", EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE)); }
        void move(Game game, float x) { game.world.removeUnit(this); setX(x);
            setCollisionRectangle(new Rectangle(x - 0.001f, -0.001f, 0.002f, 0.002f)); game.world.addUnit(this); }
        @Override public MovementType getMovementType() { return MovementType.FOOT; }
        @Override public boolean isVisible(CSimulation game, int player) { return !isHidden(); }
        @Override public boolean canReach(float x, float y, float range) {
            return Math.hypot(getX() - x, getY() - y) <= range; }
        @Override public int getSpeed() { return this.speed; }
        @Override public void setSpeed(int speed) { this.speed = speed; }
        @Override public List<CUnitAttack> getUnitSpecificAttacks() { return List.of(); }
        @Override public void fireOrderEvents(CSimulation game, COrderNoTarget order) { }
        @Override public void fireOrderEvents(CSimulation game, COrderTargetPoint order) { }
        @Override public void fireOrderEvents(CSimulation game, COrderTargetWidget order) { }
        @Override public void fireSpellEvents(CSimulation game, JassGameEventsWar3 event, CAbility ability,
                AbilityTarget target) { this.events.add(event); }
        @Override public float damage(CSimulation game, CUnit source, boolean attack, boolean ranged,
                CAttackType attackType, CDamageType damageType, String sound, float amount) {
            this.damageTotal += amount; this.source = source; this.lastAttack = attackType;
            this.lastDamage = damageType; return amount;
        }
    }
    public static final class Game extends CSimulation {
        int tick, loops, stops; CWorldCollision world; List<CPlayer> players;
        HandleIdAllocator ids; CGameplayConstants constants;
        Map<Integer, CUnit> units; Map<Integer, CAbility> abilities;
        private Game() { super(null, 0, null, null, null, null, null, null, null, null, null, null, null, null, null); }
        @Override public int getGameTurnTick() { return this.tick; }
        @Override public CWorldCollision getWorldCollision() { return this.world; }
        @Override public CPlayer getPlayer(int index) { return this.players.get(index); }
        @Override public HandleIdAllocator getHandleIdAllocator() { return this.ids; }
        @Override public CGameplayConstants getGameplayConstants() { return this.constants; }
        @Override public CAbility getAbility(int id) { return this.abilities.get(id); }
        @Override public CWidget getWidget(int id) { return this.units.get(id); }
        @Override protected void onAbilityAddedToUnit(CUnit unit, CAbility ability) {
            this.abilities.put(ability.getHandleId(), ability);
        }
        @Override protected void onAbilityRemovedFromUnit(CUnit unit, CAbility ability) {
            this.abilities.remove(ability.getHandleId());
        }
        @Override public SimulationRenderComponent unitLoopSoundEffectEvent(CUnit unit, War3ID id) {
            this.loops++; return () -> { };
        }
        @Override public void unitStopSoundEffectEvent(CUnit unit, War3ID id) { this.stops++; }
        @Override public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(CUnit unit, War3ID id,
                CEffectType type) { return SimulationRenderComponentModel.DO_NOTHING; }
        @Override public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(CUnit unit, War3ID id,
                CEffectType type, int index) { return SimulationRenderComponentModel.DO_NOTHING; }
    }
}
