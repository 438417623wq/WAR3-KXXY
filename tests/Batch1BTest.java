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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.pitlord.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.*;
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

/** Batch 1B: Alchemist Acid Bomb/Healing Spray, Pit Lord Howl of Terror, Warden Fan of Knives.
 * No GL/assets. Synthetic object data mirrors the map's real values; the optional argument loads
 * the real MPQ object data and checks the same classes and levels are built from it. */
public final class Batch1BTest {
    static int checks, nextId = 500;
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
            object("ANab", "BNab", "700", "75", "12", "200", "15", "15",
                    Arrays.asList("air", "ground", "enemy", "neutral", "organic"));
            object("ANhs", "BNhs", "800", "75", "0", "250", "0", "0",
                    Arrays.asList("ground", "air", "organic"));
            object("ANht", "BNht", "0", "75", "12", "500", "15", "5",
                    Arrays.asList("air", "ground", "enemy", "neutral"));
            object("AEfk", null, "0", "100", "9", "400", "0", "0",
                    Arrays.asList("air", "ground", "enemy", "organic"));
            registry = new CAbilityData(data, new CompoundDataSource(List.of()));
        }
        void object(String alias, String buff, String range, String cost, String cool, String area, String dur,
                String heroDur, List<String> targets) {
            Element o = new Element(alias, data);
            data.put(alias, o);
            o.setField("code", alias);
            o.setField("levels", "3");
            for (int level = 1; level <= 3; level++) {
                o.setField("Cost" + level, cost);
                o.setField("Rng" + level, range);
                o.setField("Cast" + level, "0");
                o.setField("Cool" + level, cool);
                o.setField("Area" + level, area);
                o.setField("Dur" + level, dur);
                o.setField("HeroDur" + level, heroDur);
                o.setField("targs" + level, targets);
                if (buff != null) {
                    o.setField("BuffID" + level, buff);
                    o.setField("Buff" + level, buff);
                }
            }
            if (alias.equals("ANab")) {
                // DataA/DataB are zero in this map; DataC armor, DataD primary dps, DataE splash dps.
                o.setField("DataC1", "3"); o.setField("DataC2", "4"); o.setField("DataC3", "5");
                o.setField("DataD1", "5"); o.setField("DataD2", "10"); o.setField("DataD3", "15");
                o.setField("DataE1", "3"); o.setField("DataE2", "6.5"); o.setField("DataE3", "10");
                o.setField("DataF1", "1"); o.setField("DataF2", "1"); o.setField("DataF3", "1");
            } else if (alias.equals("ANhs")) {
                // Level two uses a deliberately small cap so the per-wave cap is observable.
                o.setField("DataA1", "40"); o.setField("DataA2", "55"); o.setField("DataA3", "70");
                o.setField("DataB1", "1"); o.setField("DataB2", "1"); o.setField("DataB3", "1");
                o.setField("DataC1", "6"); o.setField("DataC3", "6");
                o.setField("DataD1", "280"); o.setField("DataD2", "100"); o.setField("DataD3", "490");
                o.setField("DataF1", "3"); o.setField("DataF2", "4"); o.setField("DataF3", "5");
            } else if (alias.equals("ANht")) {
                o.setField("DataA1", "0.3"); o.setField("DataA2", "0.4"); o.setField("DataA3", "0.5");
            } else if (alias.equals("AEfk")) {
                o.setField("DataA1", "75"); o.setField("DataA2", "125"); o.setField("DataA3", "190");
                o.setField("DataB1", "300"); o.setField("DataB2", "625"); o.setField("DataB3", "300");
                o.setField("DataC1", "0"); o.setField("DataC2", "0"); o.setField("DataC3", "0");
                o.setField("DataD1", "100"); o.setField("DataD2", "100"); o.setField("DataD3", "100");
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
    static <T> T buff(CUnit unit, Class<T> type) {
        for (CAbility a : unit.getAbilities()) if (type.isInstance(a)) return type.cast(a);
        return null;
    }
    static boolean targetable(CAbilitySpellBase spell, Fixture f, CUnit caster, CWidget target, int orderId) {
        BooleanAbilityTargetCheckReceiver<CWidget> receiver = BooleanAbilityTargetCheckReceiver.<CWidget>getInstance().reset();
        spell.checkCanTarget(f.game, caster, orderId, target, receiver);
        return receiver.isTargetable();
    }
    static boolean pointable(CAbilitySpellBase spell, Fixture f, CUnit caster, AbilityPointTarget point, int orderId) {
        BooleanAbilityTargetCheckReceiver<AbilityPointTarget> receiver =
                BooleanAbilityTargetCheckReceiver.<AbilityPointTarget>getInstance().reset();
        spell.checkCanTarget(f.game, caster, orderId, point, receiver);
        return receiver.isTargetable();
    }
    static boolean noTargetable(CAbilitySpellBase spell, Fixture f, CUnit caster, int orderId) {
        BooleanAbilityTargetCheckReceiver<Void> receiver = BooleanAbilityTargetCheckReceiver.<Void>getInstance().reset();
        spell.checkCanTargetNoTarget(f.game, caster, orderId, receiver);
        return receiver.isTargetable();
    }

    /** Fraction of weapon damage the unit deals after every STACKING pre-damage listener runs. */
    @SuppressWarnings("unchecked")
    static float outgoingDamageRatio(CUnit unit) throws Exception {
        Map<CUnitAttackPreDamageListenerPriority, List<CUnitAttackPreDamageListener>> listeners =
                (Map<CUnitAttackPreDamageListenerPriority, List<CUnitAttackPreDamageListener>>) read(unit, "preDamageListeners");
        List<CUnitAttackPreDamageListener> stacking = listeners.get(CUnitAttackPreDamageListenerPriority.STACKING);
        CUnitAttackPreDamageListenerDamageModResult result = new CUnitAttackPreDamageListenerDamageModResult(1000);
        if (stacking != null) {
            for (CUnitAttackPreDamageListener listener : stacking) {
                listener.onAttack(null, unit, null, null, null, null, result);
            }
        }
        return result.computeFinalDamage() / 1000f;
    }

    static void common() {
        Registry r = new Registry();
        check(r.ability("ANab") instanceof CAbilityAcidBomb, "acid bomb class");
        check(r.ability("ANhs") instanceof CAbilityHealingSpray, "healing spray class");
        check(r.ability("ANht") instanceof CAbilityHowlOfTerror, "howl class");
        check(r.ability("AEfk") instanceof CAbilityFanOfKnives, "fan of knives class");
        check(r.ability("ANab").getBaseOrderId() == OrderIds.acidbomb, "acid bomb order");
        check(r.ability("ANhs").getBaseOrderId() == OrderIds.healingspray, "spray order");
        check(r.ability("ANht").getBaseOrderId() == OrderIds.howlofterror, "howl order");
        check(r.ability("AEfk").getBaseOrderId() == OrderIds.fanofknives, "fan order");
        check(r.ability("ANab").getManaCost() == 75 && r.ability("ANab").getCooldown() == 12f, "acid bomb cost/cd");
        check(r.ability("ANhs").getCastRange() == 800f && r.ability("ANhs").getManaCost() == 75, "spray range/cost");
        check(r.ability("ANhs").getCooldown() == 0f, "spray has no cooldown in this data");
        check(r.ability("ANht").getManaCost() == 75 && r.ability("AEfk").getManaCost() == 100, "howl/fan cost");
        for (String alias : new String[] { "ANab", "ANhs", "ANht", "AEfk" }) {
            check(r.registry.getImplementationSource(War3ID.fromString(alias)).equals("java"), alias + " is java");
        }
    }

    static void acidBomb() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), primary = f.unit(300, 0, 1, false),
                splashA = f.unit(380, 0, 1, false), splashB = f.unit(300, 150, 1, false),
                far = f.unit(700, 0, 1, false), ally = f.unit(340, 0, 2, false), hero = f.unit(310, 60, 1, true);
        CAbilityAcidBomb spell = (CAbilityAcidBomb) r.ability("ANab");
        check(targetable(spell, f, caster, primary, OrderIds.acidbomb), "acid bomb accepts an enemy unit");
        check(!targetable(spell, f, caster, ally, OrderIds.acidbomb), "acid bomb rejects allies");
        check(!pointable(spell, f, caster, new AbilityPointTarget(100, 0), OrderIds.acidbomb),
                "acid bomb is not a point spell");
        spell.doEffect(f.game, caster, primary);
        CBuffAcidBomb primaryBuff = buff(primary, CBuffAcidBomb.class);
        check(primaryBuff != null && primaryBuff.getDurationMax() == 15f, "primary buff lasts Dur");
        near(primaryBuff.getDamagePerSecond(), 5, "primary target uses DataD");
        near(primaryBuff.getArmorReduction(), 3, "armor reduction is DataC");
        near(buff(splashA, CBuffAcidBomb.class).getDamagePerSecond(), 3, "splash uses DataE");
        near(buff(splashB, CBuffAcidBomb.class).getDamagePerSecond(), 3, "splash is radial, not only the primary");
        check(buff(hero, CBuffAcidBomb.class) != null, "heroes in the splash are soaked too");
        check(buff(far, CBuffAcidBomb.class) == null, "units outside Area are untouched");
        check(buff(ally, CBuffAcidBomb.class) == null, "allies are untouched");
        near(primary.getDefense(), -3, "armor is lowered while the acid lasts");
        near(splashA.getDefense(), -3, "splash targets lose the same armor");
        f.step(20);
        near(10000 - primary.getLife(), 5, "primary burns DataD per second");
        near(10000 - splashA.getLife(), 3, "splash burns DataE per second");
        f.step(40);
        near(10000 - primary.getLife(), 15, "burn keeps ticking");
        r.level(f, caster, spell, 2);
        CUnit newPrimary = f.unit(600, 0, 1, false);
        spell.doEffect(f.game, caster, newPrimary);
        near(buff(newPrimary, CBuffAcidBomb.class).getDamagePerSecond(), 10, "level2 DataD");
        near(newPrimary.getDefense(), -4, "level2 DataC");
        spell.doEffect(f.game, caster, primary);
        int acidBuffs = 0;
        for (CAbility ability : primary.getAbilities()) if (ability instanceof CBuffAcidBomb) acidBuffs++;
        check(acidBuffs == 1, "recast refreshes instead of stacking");
        near(primary.getDefense(), -4, "refresh does not double the armor loss");
        f.step(300);
        check(buff(primary, CBuffAcidBomb.class) == null && buff(newPrimary, CBuffAcidBomb.class) == null,
                "acid expires");
        near(primary.getDefense(), 0, "armor returns to normal");
        check(f.effects == 0, "acid bomb art cleaned");
    }

    static void acidBombSurvivesDeadCaster() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), enemy = f.unit(150, 0, 1, false);
        CAbilityAcidBomb spell = (CAbilityAcidBomb) r.ability("ANab");
        spell.doEffect(f.game, caster, enemy);
        caster.setLife(f.game, 0);
        check(caster.isDead(), "caster is dead");
        f.step(40);
        check(enemy.getLife() < 10000, "burn continues after the caster dies");
        f.step(320);
        check(buff(enemy, CBuffAcidBomb.class) == null, "burn still expires");
        check(f.effects == 0, "no leaked art after caster death");
    }

    static void healingSpray() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), first = f.unit(100, 0, 2, false), second = f.unit(150, 0, 2, false),
                third = f.unit(200, 0, 2, false), enemy = f.unit(120, 60, 1, false), far = f.unit(600, 0, 2, false);
        for (CUnit u : List.of(caster, first, second, third, enemy, far)) u.setLife(f.game, 5000);
        CAbilityHealingSpray spell = (CAbilityHealingSpray) r.ability("ANhs");
        check(pointable(spell, f, caster, new AbilityPointTarget(100, 0), OrderIds.healingspray),
                "spray accepts a point in range");
        // Out-of-range points are rejected by the cast behavior; a mobile caster's point check only
        // rejects a wrong order id, which the next line covers.
        check(!noTargetable(spell, f, caster, OrderIds.healingspray), "spray is not a no-target spell");
        check(!targetable(spell, f, caster, first, OrderIds.healingspray), "spray is not a unit spell");
        spell.doEffect(f.game, caster, new AbilityPointTarget(100, 0));
        near(first.getLife(), 5040, "first wave heals DataA immediately");
        near(second.getLife(), 5040, "every unit in Area gets the wave");
        near(enemy.getLife(), 5040, "this data has no friend flag, so the spray also heals enemies");
        near(far.getLife(), 5000, "units outside Area are untouched");
        check(buff(caster, CBuffHealingSpray.class) != null, "remaining waves live on the caster");
        f.step(18);
        near(first.getLife(), 5040, "waves are spaced, not instant");
        f.step(4);
        near(first.getLife(), 5080, "second wave lands after the interval");
        f.step(20);
        near(first.getLife(), 5120, "third wave lands");
        f.step(40);
        near(first.getLife(), 5120, "three waves total for level 1");
        check(buff(caster, CBuffHealingSpray.class) == null, "spray buff cleaned up");
        check(f.effects == 0, "spray art cleaned");

        // Level two uses a 100 point cap and 55 per wave: the nearest target drains the cap.
        r.level(f, caster, spell, 2);
        for (CUnit u : List.of(caster, first, second, third, enemy, far)) u.setLife(f.game, 5000);
        spell.doEffect(f.game, caster, new AbilityPointTarget(100, 0));
        near(first.getLife(), 5055, "level2 heals DataA");
        near(second.getLife(), 5045, "the per-wave cap stops the second heal at 100 total");
        near(third.getLife(), 5000, "the cap is spent before the third unit");
    }

    static void healingSprayStopsWhenCasterLosesBuff() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), ally = f.unit(100, 0, 2, false);
        ally.setLife(f.game, 5000);
        CAbilityHealingSpray spell = (CAbilityHealingSpray) r.ability("ANhs");
        spell.doEffect(f.game, caster, new AbilityPointTarget(100, 0));
        near(ally.getLife(), 5040, "first wave still lands");
        CBuffHealingSpray buff = buff(caster, CBuffHealingSpray.class);
        check(buff != null, "spray buff present");
        caster.remove(f.game, buff);
        f.step(60);
        near(ally.getLife(), 5040, "removing the caster's buff cancels the remaining waves");
        check(f.effects == 0, "cancel leaves no art");
    }

    static void howlOfTerror() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), enemyA = f.unit(100, 0, 1, false), enemyB = f.unit(300, 0, 1, false),
                ally = f.unit(120, 0, 2, false), far = f.unit(700, 0, 1, false), hero = f.unit(50, 0, 1, true);
        CAbilityHowlOfTerror spell = (CAbilityHowlOfTerror) r.ability("ANht");
        check(noTargetable(spell, f, caster, OrderIds.howlofterror), "howl is a no-target spell");
        check(!targetable(spell, f, caster, enemyA, OrderIds.howlofterror), "howl rejects unit targets");
        check(!pointable(spell, f, caster, new AbilityPointTarget(100, 0), OrderIds.howlofterror),
                "howl rejects point targets");
        spell.doEffect(f.game, caster, null);
        CBuffHowlOfTerror buffA = buff(enemyA, CBuffHowlOfTerror.class);
        check(buffA != null && buffA.getDurationMax() == 15f, "howl lasts Dur on units");
        near(buffA.getDamageReduction(), 0.3f, "level1 reduces damage by DataA");
        near(outgoingDamageRatio(enemyA), 0.7f, "the debuff multiplies outgoing damage");
        check(buff(enemyB, CBuffHowlOfTerror.class) != null, "whole Area is debuffed");
        check(buff(ally, CBuffHowlOfTerror.class) == null, "allies are never howled at");
        check(buff(far, CBuffHowlOfTerror.class) == null, "anything outside Area is safe");
        CBuffHowlOfTerror heroBuff = buff(hero, CBuffHowlOfTerror.class);
        check(heroBuff != null && heroBuff.getDurationMax() == 5f, "heroes use HeroDur");
        spell.doEffect(f.game, caster, null);
        int count = 0;
        for (CAbility a : enemyA.getAbilities()) if (a instanceof CBuffHowlOfTerror) count++;
        check(count == 1, "recast refreshes instead of stacking");
        near(outgoingDamageRatio(enemyA), 0.7f, "refresh does not double the reduction");
        r.level(f, caster, spell, 2);
        spell.doEffect(f.game, caster, null);
        near(buff(enemyA, CBuffHowlOfTerror.class).getDamageReduction(), 0.4f, "level2 DataA");
        near(outgoingDamageRatio(enemyA), 0.6f, "level2 multiplier");
        f.step(320);
        check(buff(enemyA, CBuffHowlOfTerror.class) == null, "howl expires");
        near(outgoingDamageRatio(enemyA), 1f, "damage returns to 100 percent");
        check(f.effects == 0, "howl art cleaned");
    }

    static void fanOfKnives() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, false), nearA = f.unit(50, 0, 1, false), nearB = f.unit(120, 0, 1, false),
                nearC = f.unit(200, 0, 1, false), ally = f.unit(60, 60, 2, false), far = f.unit(700, 0, 1, false);
        CAbilityFanOfKnives spell = (CAbilityFanOfKnives) r.ability("AEfk");
        check(noTargetable(spell, f, caster, OrderIds.fanofknives), "fan is a no-target spell");
        check(!targetable(spell, f, caster, nearA, OrderIds.fanofknives), "fan rejects unit targets");
        spell.doEffect(f.game, caster, null);
        near(10000 - nearA.getLife(), 75, "level1 DataA per target");
        near(10000 - nearB.getLife(), 75, "every enemy in Area is cut");
        near(10000 - nearC.getLife(), 75, "third target also takes DataA");
        check(ally.getLife() == 10000, "allies are not cut");
        check(far.getLife() == 10000, "units outside Area are safe");
        check(buff(nearA, CBuffHowlOfTerror.class) == null, "fan leaves no buff");
        r.level(f, caster, spell, 2);
        CUnit second = f.unit(80, 40, 1, false);
        spell.doEffect(f.game, caster, null);
        near(10000 - second.getLife(), 125, "level2 DataA");
        near((10000 - nearA.getLife()) + (10000 - nearB.getLife()) + (10000 - nearC.getLife()), 600,
                "level2 hits the same three enemies for 75 + 125 each");

        // A fresh fixture keeps the level-three damage cap independent of the earlier casts.
        Fixture capped = new Fixture();
        CUnit capCaster = capped.unit(0, 0, 0, false), capA = capped.unit(-60, 0, 1, false),
                capB = capped.unit(-120, 0, 1, false), capC = capped.unit(-180, 0, 1, false);
        CAbilityFanOfKnives cappedSpell = (CAbilityFanOfKnives) r.ability("AEfk");
        r.level(capped, capCaster, cappedSpell, 3);
        cappedSpell.doEffect(capped.game, capCaster, null);
        near(10000 - capA.getLife(), 190, "level3 nearest target takes DataA");
        near(10000 - capB.getLife(), 110, "DataB total caps the next target");
        near(10000 - capC.getLife(), 0, "the cap is spent before the third target");
        check(f.effects == 0, "fan art cleaned");
        check(capped.effects == 0, "capped fan art cleaned");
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
            for (String id : new String[] { "ANab", "ANhs", "ANht", "AEfk" }) {
                CAbilitySpellBase skill = (CAbilitySpellBase) registry.createAbility(War3ID.fromString(id), 700 + checks);
                GameObject data = objects.get(id);
                check(skill.getCode().equals(War3ID.fromString(id)), id + " native code");
                near(skill.getCastRange(), data.getFieldAsFloat("Rng1", 0), id + " native range");
                check(skill.getManaCost() == data.getFieldAsInteger("Cost1", 0), id + " native mana");
                near(skill.getCooldown(), data.getFieldAsFloat("Cool1", 0), id + " native cooldown");
                check(id.equals("ANab") ? skill instanceof CAbilityAcidBomb
                        : id.equals("ANhs") ? skill instanceof CAbilityHealingSpray
                        : id.equals("ANht") ? skill instanceof CAbilityHowlOfTerror
                        : skill instanceof CAbilityFanOfKnives, id + " native class");
                System.out.println("MPQ " + id + " cost=" + skill.getManaCost() + " range=" + skill.getCastRange()
                        + " cool=" + skill.getCooldown());
            }
            CAbilityAcidBomb acid = (CAbilityAcidBomb) registry.createAbility(War3ID.fromString("ANab"), 900);
            near((Float) read(acid, "primaryDamagePerSecond"), 5, "native acid DataD");
            near((Float) read(acid, "secondaryDamagePerSecond"), 3, "native acid DataE");
            near((Float) read(acid, "armorReduction"), 3, "native acid DataC");
            CAbilityHealingSpray spray = (CAbilityHealingSpray) registry.createAbility(War3ID.fromString("ANhs"), 901);
            near((Float) read(spray, "healPerWave"), 40, "native spray DataA");
            check((Integer) read(spray, "waves") == 3, "native spray DataF");
            near((Float) read(spray, "capPerWave"), 280, "native spray DataD");
            CAbilityHowlOfTerror howl = (CAbilityHowlOfTerror) registry.createAbility(War3ID.fromString("ANht"), 902);
            near((Float) read(howl, "damageReduction"), 0.3f, "native howl DataA");
            near((Float) read(howl, "area"), 500, "native howl Area");
            CAbilityFanOfKnives fan = (CAbilityFanOfKnives) registry.createAbility(War3ID.fromString("AEfk"), 903);
            near((Float) read(fan, "damagePerTarget"), 75, "native fan DataA");
            near((Float) read(fan, "maxTotalDamage"), 300, "native fan DataB");
        }
    }

    public static void main(String[] args) throws Exception {
        common();
        acidBomb();
        acidBombSurvivesDeadCaster();
        healingSpray();
        healingSprayStopsWhenCasterLosesBuff();
        howlOfTerror();
        fanOfKnives();
        if (args.length > 0) nativeData(args[0]);
        System.out.println("Batch1BTest PASS (" + checks + " checks): registry/aliases, acid primary+splash dps and armor,"
                + " spray waves/cap, howl damage multiplier+Dur/HeroDur, fan total damage cap");
    }
}
