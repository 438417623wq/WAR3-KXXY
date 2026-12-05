import java.lang.reflect.*;
import java.util.*;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.naga.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.*;

/** Batch 1A: Shadow Hunter Hex/Healing Wave, Fire Lord Soul Burn, Naga Forked Lightning.
 * No GL/assets. Synthetic object data mirrors the map's real values; optional argument loads the
 * real MPQ object data and checks the same classes are built from it.
 * Damage is a recording boundary; this test does not assert armor or damage-event internals. */
public final class Batch1ATest {
    static int checks, nextId = 100;
    static final float STEP = WarsmashConstants.SIMULATION_STEP_TIME;

    static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < 0.02f, message + " actual=" + actual + " expected=" + expected);
    }
    static void set(Object object, String name, Object value) throws Exception {
        Class<?> type = object.getClass();
        while (type != null) {
            try { Field f = type.getDeclaredField(name); f.setAccessible(true); f.set(object, value); return; }
            catch (NoSuchFieldException e) { type = type.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }
    static <T> T allocate(Class<T> type) throws Exception {
        Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe"); f.setAccessible(true);
        return type.cast(f.getType().getMethod("allocateInstance", Class.class).invoke(f.get(null), type));
    }
    static <T> T stub(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (p, m, a) -> {
            if (m.getReturnType() == boolean.class) return false;
            if (m.getReturnType() == float.class) return 0f;
            if (m.getReturnType() == int.class) return 0;
            return null;
        }));
    }
    static final class Fixture {
        final CSimulation game = allocate(CSimulation.class);
        final CWorldCollision world = new CWorldCollision(new Rectangle(-2000, -2000, 4000, 4000), 16);
        final List<CUnit> units = new ArrayList<>();
        final List<CCollisionProjectile> projectiles = new ArrayList<>();
        int tick, effects;
        Fixture() throws Exception {
            for (Field f : CSimulation.class.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                if (f.getType() == List.class) f.set(game, new ArrayList<>());
                else if (f.getType() == Map.class) f.set(game, new HashMap<>());
                else if (f.getType() == Set.class) f.set(game, new HashSet<>());
            }
            set(game, "worldCollision", world);
            set(game, "handleIdAllocator", new HandleIdAllocator());
            set(game, "seededRandom", new Random(1));
            CGameplayConstants constants = allocate(CGameplayConstants.class);
            float[][] ratios = new float[CAttackType.values().length][CDefenseType.values().length];
            for (float[] row : ratios) Arrays.fill(row, 1);
            set(constants, "damageBonusTable", ratios);
            set(constants, "defenseArmor", 0.06f);
            set(game, "gameplayConstants", constants);
            List<CPlayer> players = new ArrayList<>();
            for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
                players.add(new CPlayer(null, new float[2], new War3MapConfigPlayer(i), null));
            }
            set(game, "players", players);
            players.get(0).setAlliance(2, CAllianceType.PASSIVE, true);
            SimulationRenderController render = (SimulationRenderController) Proxy.newProxyInstance(
                    SimulationRenderController.class.getClassLoader(), new Class<?>[] { SimulationRenderController.class },
                    (p, m, a) -> {
                        if (m.getName().equals("createCollisionProjectile")) {
                            CCollisionProjectile missile = new CCollisionProjectile((float) a[1], (float) a[2], (float) a[4],
                                    (AbilityTarget) a[8], (boolean) a[5], (CUnit) a[6], (int) a[9], (int) a[10],
                                    (float) a[11], (float) a[12], (float) a[13],
                                    (CAbilityCollisionProjectileListener) a[14], (boolean) a[15]);
                            projectiles.add(missile);
                            return missile;
                        }
                        if (m.getReturnType() == SimulationRenderComponentModel.class) {
                            effects++;
                            return new SimulationRenderComponentModel() {
                                boolean removed;
                                public void remove() { check(!removed, "effect removed twice"); removed = true; effects--; }
                                public void setHeight(float h) { }
                            };
                        }
                        if (m.getReturnType() == boolean.class) return false;
                        if (m.getReturnType() == int.class) return 0;
                        if (m.getReturnType() == float.class) return 0f;
                        return null;
                    });
            set(game, "simulationRenderController", render);
        }
        CUnit unit(float x, float y, int player, boolean hero) throws Exception {
            CUnitType type = allocate(CUnitType.class);
            set(type, "typeId", War3ID.fromString("hfoo"));
            set(type, "speed", 300);
            set(type, "collisionSize", 0.01f);
            set(type, "movementType", MovementType.FOOT);
            set(type, "hero", hero);
            set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
            set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
            set(type, "defenseType", CDefenseType.NORMAL);
            CUnit unit = new CUnit(nextId++, player, x, y, 10000, War3ID.fromString("hfoo"), 0, 0, 10000, 0, 0, 300, type) {
                @Override public boolean isVisible(CSimulation game, int playerIndex) { return true; }
            };
            unit.setUnitAnimationListener(stub(CUnitAnimationListener.class));
            set(unit, "moveBehavior",
                    new com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove(unit));
            check(!unit.isMovementDisabled(), "fixture unit starts movable");
            set(unit, "unitSpecificAttacks", new ArrayList<>());
            if (hero) {
                unit.getAbilities().add(
                        new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero(nextId + 100000,
                                new ArrayList<>()));
            }
            world.addUnit(unit);
            units.add(unit);
            return unit;
        }
        void step(int count) throws Exception {
            for (int n = 0; n < count; n++) {
                set(game, "gameTurnTick", ++tick);
                for (CCollisionProjectile p : new ArrayList<>(projectiles)) if (p.update(game)) projectiles.remove(p);
                for (CUnit unit : units) {
                    for (CAbility a : new ArrayList<>(unit.getAbilities())) {
                        if (unit.getAbilities().contains(a)) a.onTick(game, unit);
                    }
                }
            }
        }
    }
    static final class Registry {
        final DataTable data = new DataTable(StringBundle.EMPTY);
        final CAbilityData registry;
        Registry() {
            object("AOhx", "BOhx", null, 0, 0, 0, 0, 0, "800", "70", "15", "4",
                    Arrays.asList("air", "ground", "enemy", "organic", "neutral"));
            object("ANso", "BNso", null, 7.14f, 1, 0.5f, 0, 0, "700", "85", "14", "6",
                    Arrays.asList("air", "ground", "enemy", "neutral", "organic"));
            object("ANfl", null, null, 85, 3, 900, 300, 0, "600", "110", "0.7", "0",
                    Arrays.asList("air", "ground", "enemy", "neutral", "organic"));
            object("AOhw", null, null, 130, 3, 0.25f, 0, 0, "700", "90", "0", "0",
                    Arrays.asList("air", "ground", "friend", "self", "vuln", "invu", "organic"));
            registry = new CAbilityData(data, new CompoundDataSource(List.of()));
        }
        void object(String alias, String buff, String unused, float a, float b, float c, float d, float e, String range,
                String cost, String dur, String heroDur, List<String> targets) {
            Element o = new Element(alias, data);
            data.put(alias, o);
            o.setField("code", alias);
            o.setField("levels", "2");
            o.setField("Cost1", cost);
            o.setField("Cost2", cost);
            o.setField("Rng1", range);
            o.setField("Rng2", range);
            o.setField("Cast1", "0");
            o.setField("Cast2", "0");
            o.setField("Cool1", "7");
            o.setField("Cool2", "7");
            o.setField("Area1", alias.equals("AOhw") ? "500" : alias.equals("ANfl") ? "125" : "0");
            o.setField("Area2", o.getField("Area1"));
            for (int level = 1; level <= 2; level++) {
                float scale = level;
                o.setField("DataA" + level, Float.toString(alias.equals("ANso") ? a * (level == 1 ? 1 : 1.97f) : a * scale));
                o.setField("DataB" + level, alias.equals("AOhw") ? (level == 1 ? "3" : "4") : Integer.toString((int) b));
                o.setField("DataC" + level, Float.toString(c));
                o.setField("DataD" + level, Float.toString(d));
                o.setField("DataE" + level, Float.toString(e));
                o.setField("Dur" + level, level == 1 ? dur : Float.toString(Float.parseFloat(dur) + 1));
                o.setField("HeroDur" + level, level == 1 ? heroDur : Float.toString(Float.parseFloat(heroDur) + 1));
                if (buff != null) {
                    o.setField("BuffID" + level, buff);
                    o.setField("Buff" + level, buff);
                }
                o.setField("targs" + level, targets);
            }
        }
        CAbilitySpellBase ability(String alias) {
            CAbilityType<?> type = registry.getAbilityType(War3ID.fromString(alias));
            check(type != null, "registered " + alias);
            CAbilitySpellBase ability = (CAbilitySpellBase) type.createAbility(nextId++);
            check(ability.getAlias().equals(War3ID.fromString(alias)), "custom alias retained for " + alias);
            return ability;
        }
        void level(Fixture f, CUnit caster, CAbilitySpellBase ability, int level) {
            registry.getAbilityType(ability.getAlias()).setLevel(f.game, caster, ability, level);
        }
    }
    static Object read(Object object, String name) throws Exception {
        Class<?> type = object.getClass();
        while (type != null) {
            try { Field f = type.getDeclaredField(name); f.setAccessible(true); return f.get(object); }
            catch (NoSuchFieldException e) { type = type.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }
    static <T> T buff(CUnit unit, Class<T> type) {        for (CAbility a : unit.getAbilities()) if (type.isInstance(a)) return type.cast(a);
        return null;
    }
    static boolean targetable(CAbilitySpellBase spell, Fixture f, CUnit caster, CWidget target, int orderId) {
        BooleanAbilityTargetCheckReceiver<CWidget> receiver = BooleanAbilityTargetCheckReceiver.<CWidget>getInstance().reset();
        spell.checkCanTarget(f.game, caster, orderId, target, receiver);
        return receiver.isTargetable();
    }

    static void common() {
        Registry r = new Registry();
        for (String alias : new String[] { "AOhx", "ANso", "ANfl", "AOhw" }) {
            CAbilitySpellBase skill = r.ability(alias);
            check(skill.getCode().equals(War3ID.fromString(alias)), alias + " code");
            check(skill.getCooldown() == 7f, alias + " cooldown");
            if (alias.equals("AOhx")) check(skill.getCastRange() == 800f && skill.getManaCost() == 70, "hex range/mana");
            if (alias.equals("ANso")) check(skill.getCastRange() == 700f && skill.getManaCost() == 85, "soul burn range/mana");
            if (alias.equals("ANfl")) check(skill.getCastRange() == 600f && skill.getManaCost() == 110, "forked range/mana");
            if (alias.equals("AOhw")) check(skill.getCastRange() == 700f && skill.getManaCost() == 90, "heal range/mana");
        }
        check(r.ability("AOhx") instanceof CAbilityHex, "hex class");
        check(r.ability("ANso") instanceof CAbilitySoulBurn, "soul burn class");
        check(r.ability("ANfl") instanceof CAbilityForkedLightning, "forked lightning class");
        check(r.ability("AOhw") instanceof CAbilityHealingWave, "healing wave class");
        check(r.registry.getImplementationSource(War3ID.fromString("AOhx")).equals("java"), "hex registered as java");
        check(r.registry.getImplementationSource(War3ID.fromString("AOhw")).equals("java"), "heal registered as java");
    }

    static void hex() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), enemy = f.unit(100, 0, 1, false), hero = f.unit(150, 0, 1, true),
                ally = f.unit(60, 0, 2, false);
        CAbilityHex spell = (CAbilityHex) r.ability("AOhx");
        check(targetable(spell, f, caster, enemy, OrderIds.hex), "hex order accepts an enemy unit");
        check(!targetable(spell, f, caster, ally, OrderIds.hex), "hex order rejects an ally");
        check(!targetable(spell, f, caster, caster, OrderIds.hex), "hex order rejects self");
        CAbilityHex dummy = (CAbilityHex) r.ability("AOhx");
        enemy.getAbilities().add(dummy);
        check(!dummy.isDisabled(), "target spell starts enabled");
        spell.doEffect(f.game, caster, enemy);
        CBuffHex hexBuff = buff(enemy, CBuffHex.class);
        check(hexBuff != null && hexBuff.getDurationMax() == 15f, "hex applies its buff for Dur");
        check(dummy.isDisabled(), "hex disables the target's spells");
        check(buff(ally, CBuffHex.class) == null, "hex never lands on allies");
        spell.doEffect(f.game, caster, hero);
        CBuffHex heroBuff = buff(hero, CBuffHex.class);
        check(heroBuff != null && heroBuff.getDurationMax() == 4f, "heroes get HeroDur");
        spell.doEffect(f.game, caster, enemy);
        int hexBuffs = 0;
        for (CAbility ability : enemy.getAbilities()) if (ability instanceof CBuffHex) hexBuffs++;
        check(hexBuffs == 1, "recast refreshes instead of stacking");
        f.step(80);
        check(buff(hero, CBuffHex.class) == null && hero.getAbilities().size() >= 1, "hero hex expires");
        check(buff(enemy, CBuffHex.class) != null, "normal hex outlasts hero hex");
        f.step(230);
        check(buff(enemy, CBuffHex.class) == null, "hex expires at 15s");
        check(!dummy.isDisabled(), "expiry re-enables the target's spells");
        check(f.effects == 0, "hex art cleaned");
    }

    static void soulBurn() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), enemy = f.unit(100, 0, 1, false), ally = f.unit(40, 0, 2, false);
        CAbilitySoulBurn spell = (CAbilitySoulBurn) r.ability("ANso");
        check(targetable(spell, f, caster, enemy, OrderIds.soulburn), "soul burn accepts an enemy unit");
        check(!targetable(spell, f, caster, ally, OrderIds.soulburn), "soul burn rejects an ally");
        CAbilityHex dummy = (CAbilityHex) r.ability("AOhx");
        enemy.getAbilities().add(dummy);
        spell.doEffect(f.game, caster, enemy);
        CBuffSoulBurn burn = buff(enemy, CBuffSoulBurn.class);
        check(burn != null && burn.getDurationMax() == 14f, "soul burn buff duration");
        check(dummy.isDisabled(), "soul burn silences");
        f.step(20);
        near(enemy.getLife(), 10000 - 7.14f, "soul burn 1s of DataA damage");
        f.step(20);
        near(enemy.getLife(), 10000 - 14.28f, "soul burn keeps ticking");
        f.step(300);
        check(buff(enemy, CBuffSoulBurn.class) == null, "soul burn expires");
        check(!dummy.isDisabled(), "silence ends with the buff");
        final float integrated = 10000 - enemy.getLife();
        // Damage integrates over the buff's remaining time; allow a fraction of one 50ms tick.
        check(Math.abs(integrated - 7.14f * 14) < 0.5f, "soul burn integrated about Dur: " + integrated);
        r.level(f, caster, spell, 2);
        enemy.setLife(f.game, 10000);
        spell.doEffect(f.game, caster, enemy);
        f.step(20);
        near(10000 - enemy.getLife(), 14.06f, "soul burn level2 DataA");
        f.step(340);
        check(buff(enemy, CBuffSoulBurn.class) == null, "level2 soul burn expires");
        check(f.effects == 0, "soul burn art cleaned");
    }

    static void healingWave() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), first = f.unit(100, 0, 2, false), second = f.unit(180, 0, 2, false),
                third = f.unit(260, 0, 2, false), fourth = f.unit(340, 0, 2, false), far = f.unit(900, 0, 2, false),
                enemy = f.unit(140, 0, 1, false);
        for (CUnit u : List.of(first, second, third, fourth, far)) u.setLife(f.game, 5000);
        enemy.setLife(f.game, 5000);
        CAbilityHealingWave spell = (CAbilityHealingWave) r.ability("AOhw");
        check(!targetable(spell, f, caster, enemy, OrderIds.healingwave), "healing wave rejects enemies");
        check(targetable(spell, f, caster, first, OrderIds.healingwave), "healing wave accepts allies");
        spell.doEffect(f.game, caster, first);
        near(first.getLife(), 5000 + 130, "primary heal is DataA");
        near(second.getLife(), 5000 + 97.5f, "second jump decays by DataC");
        near(third.getLife(), 5000 + 73.125f, "third jump keeps decaying");
        near(fourth.getLife(), 5000, "DataB caps the wave at three units");
        near(far.getLife(), 5000, "no bounce outside Area");
        near(enemy.getLife(), 5000, "healing never hits enemies");
        r.level(f, caster, spell, 2);
        for (CUnit u : List.of(first, second, third, fourth, far)) u.setLife(f.game, 5000);
        spell.doEffect(f.game, caster, first);
        near(first.getLife(), 5260, "level2 primary heal");
        check(second.getLife() > 5000 && third.getLife() > 5000 && fourth.getLife() > 5000, "level2 heals four targets");
        near(second.getLife(), 5000 + 195f, "level2 decay");
        near(far.getLife(), 5000, "level2 still respects Area");
        check(f.effects == 0, "healing wave art cleaned");
    }

    static void forkedLightning() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), primary = f.unit(300, 0, 1, false),
                nearA = f.unit(250, 60, 1, false), nearB = f.unit(200, -60, 1, false),
                wide = f.unit(250, 400, 1, false), behind = f.unit(-100, 0, 1, false),
                ally = f.unit(150, 0, 2, false), second = f.unit(100, 10, 1, false);
        CAbilityForkedLightning spell = (CAbilityForkedLightning) r.ability("ANfl");
        check(targetable(spell, f, caster, primary, OrderIds.forkedlightning), "forked lightning accepts a unit");
        check(!targetable(spell, f, caster, ally, OrderIds.forkedlightning), "forked lightning rejects allies");
        spell.doEffect(f.game, caster, primary);
        near(primary.getLife(), 9915, "primary takes DataA");
        int damaged = 0;
        float total = 0;
        for (CUnit u : List.of(primary, nearA, nearB, second, wide, behind, ally)) {
            final float loss = 10000 - u.getLife();
            total += loss;
            if (loss > 0) damaged++;
        }
        near(total, 85 * 3, "at most DataB units are hit");
        check(damaged == 3, "exactly DataB targets are damaged");
        check(wide.getLife() == 10000, "cone width limit");
        check(behind.getLife() == 10000, "nothing behind the caster");
        check(ally.getLife() == 10000, "cone excludes allies");
        r.level(f, caster, spell, 2);
        CUnit secondCast = f.unit(350, 0, 1, false);
        spell.doEffect(f.game, caster, secondCast);
        near(secondCast.getLife(), 10000 - 170, "level2 DataA damage");
        check(f.effects == 0, "forked lightning art cleaned");
    }

    static void nativeData(String root) throws Exception {
        List<DataSource> sources = new ArrayList<>();
        for (String file : new String[] { "war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq" }) {
            sources.add(new StormDataSource(java.nio.file.Path.of(root).resolve(file).toString()));
        }
        try (DataSource source = new CompoundDataSource(sources)) {
            Warcraft3MapRuntimeObjectData runtime = Warcraft3MapRuntimeObjectData.load(source, false);
            ObjectData objects = runtime.getAbilities();
            CAbilityData registry = new CAbilityData(objects, source);
            for (String id : new String[] { "AOhx", "ANso", "ANfl", "AOhw" }) {
                CAbilitySpellBase skill = (CAbilitySpellBase) registry.createAbility(War3ID.fromString(id), 500 + checks);
                GameObject data = objects.get(id);
                check(skill.getCode().equals(War3ID.fromString(id)), id + " native code");
                near(skill.getDuration(), data.getFieldAsFloat("Dur1", 0), id + " native duration");
                check(skill.getManaCost() == data.getFieldAsInteger("Cost1", 0), id + " native mana");
                near(skill.getCastRange(), data.getFieldAsFloat("Rng1", 0), id + " native range");
                check(id.equals("AOhx") ? skill instanceof CAbilityHex
                        : id.equals("ANso") ? skill instanceof CAbilitySoulBurn
                        : id.equals("ANfl") ? skill instanceof CAbilityForkedLightning
                        : skill instanceof CAbilityHealingWave, id + " native class");
                System.out.println("MPQ " + id + " cost=" + skill.getManaCost() + " range=" + skill.getCastRange()
                        + " dur=" + skill.getDuration() + " heroDur=" + skill.getHeroDuration());
            }
        }
    }

    public static void main(String[] args) throws Exception {
        common();
        hex();
        soulBurn();
        healingWave();
        forkedLightning();
        if (args.length > 0) nativeData(args[0]);
        System.out.println("Batch1ATest PASS (" + checks + " checks): registry/aliases/levels, target filters, "
                + "real hex silence+expiry, soul burn DoT+silence, healing wave bounce decay/radius, cone target cap");
    }
}
