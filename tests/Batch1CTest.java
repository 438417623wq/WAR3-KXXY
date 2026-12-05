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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.pitlord.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.priestess.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.*;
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

/** Batch 1C: Lich Frost Armor, Priestess Searing Arrows, Dark Ranger Black Arrow, Pit Lord Cleaving
 * Attack. No GL/assets. Synthetic object data mirrors the map's real values; the optional argument
 * loads the real MPQ object data and checks the same classes and levels are built from it. */
public final class Batch1CTest {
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
    static Object read(Object object, String name) throws Exception {
        Class<?> type = object.getClass();
        while (type != null) {
            try { Field f = type.getDeclaredField(name); f.setAccessible(true); return f.get(object); }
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

    /**
     * The real CSimulation.createUnit goes through the render controller and then
     * setupCreatedUnit, which needs CUnitData. Black Arrow raises its minion through that method, so
     * the fixture overrides it and builds the minion the same way it builds every other unit. The
     * instance is allocated without running any constructor, so the super call below never executes.
     */
    static final class TestSimulation extends CSimulation {
        Fixture fixture;
        private TestSimulation() {
            super(null, 0, null, null, null, null, null, null, null, null, null, null, null, null, null);
        }
        @Override
        public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
                final float facing) {
            try {
                CUnit minion = fixture.unit(x, y, playerIndex, false, 0);
                fixture.created.add(minion);
                return minion;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }

    static final class Fixture {
        final TestSimulation game = allocate(TestSimulation.class);
        final CWorldCollision world = new CWorldCollision(new Rectangle(-4000, -4000, 8000, 8000), 32);
        final List<CUnit> units = new ArrayList<>();
        final List<CCollisionProjectile> projectiles = new ArrayList<>();
        final List<CUnit> created = new ArrayList<>();
        int tick, effects;
        Fixture() throws Exception {
            game.fixture = this;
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
        CUnit unit(float x, float y, int player, boolean hero, float mana) throws Exception {
            CUnitType type = allocate(CUnitType.class);
            set(type, "typeId", War3ID.fromString("hfoo"));
            set(type, "speed", 300);
            set(type, "collisionSize", 0.01f);
            set(type, "movementType", MovementType.FOOT);
            set(type, "hero", hero);
            set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
            set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
            set(type, "defenseType", CDefenseType.NORMAL);
            CUnit unit = new CUnit(nextId++, player, x, y, 10000, War3ID.fromString("hfoo"), 0, mana, 10000, 0,
                    (int) mana, 300, type) {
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
                for (CUnit unit : new ArrayList<>(units)) {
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
            object("AUfu", "BUfa", "800", "40", "2", "0", "5", "5",
                    Arrays.asList("air", "ground", "friend", "self", "neutral"));
            object("AUfa", "BUfa", "800", "40", "2", "0", "5", "5",
                    Arrays.asList("air", "ground", "friend", "self", "neutral"));
            object("AHfa", null, "700", "8", "0", "0", "0", "0",
                    Arrays.asList("air", "ground", "structure", "enemy", "neutral"));
            object("ANba", "BNba", "700", "6", "0", "0", "2", "0",
                    Arrays.asList("air", "ground", "enemy", "organic", "neutral"));
            object("ANca", null, "0", "0", "0", "200", "0", "0",
                    Arrays.asList("ground", "enemy", "neutral"));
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
            if (alias.equals("AUfu") || alias.equals("AUfa")) {
                // DataA is the armor duration (45 s on every level), DataB the armor bonus.
                o.setField("DataA1", "45"); o.setField("DataA2", "45"); o.setField("DataA3", "45");
                o.setField("DataB1", "3"); o.setField("DataB2", "5"); o.setField("DataB3", "7");
            } else if (alias.equals("AHfa")) {
                o.setField("DataA1", "10"); o.setField("DataA2", "20"); o.setField("DataA3", "30");
            } else if (alias.equals("ANba")) {
                o.setField("DataA1", "2"); o.setField("DataA2", "10"); o.setField("DataA3", "20");
                o.setField("DataB1", "1"); o.setField("DataB2", "1"); o.setField("DataB3", "1");
                o.setField("DataC1", "80"); o.setField("DataC2", "80"); o.setField("DataC3", "80");
                o.setField("UnitID1", "ndr1"); o.setField("UnitID2", "ndr2"); o.setField("UnitID3", "ndr3");
            } else if (alias.equals("ANca")) {
                o.setField("DataA1", "0.3"); o.setField("DataA2", "0.55"); o.setField("DataA3", "0.8");
            }
        }
        CAbility ability(String alias) {
            CAbilityType<?> type = registry.getAbilityType(War3ID.fromString(alias));
            check(type != null, "registered " + alias);
            CAbility ability = type.createAbility(nextId++);
            check(ability.getAlias().equals(War3ID.fromString(alias)), "custom alias retained for " + alias);
            return ability;
        }
        CAbilitySpellBase spell(String alias) {
            CAbility ability = ability(alias);
            check(ability instanceof CAbilitySpellBase, alias + " is an active spell");
            return (CAbilitySpellBase) ability;
        }
        void level(Fixture f, CUnit caster, CLevelingAbility ability, int level) {
            registry.getAbilityType(ability.getAlias()).setLevel(f.game, caster, ability, level);
        }
    }

    static <T> T buff(CUnit unit, Class<T> type) {
        for (CAbility a : unit.getAbilities()) if (type.isInstance(a)) return type.cast(a);
        return null;
    }
    static boolean targetable(CAbility ability, Fixture f, CUnit caster, CWidget target, int orderId) {
        BooleanAbilityTargetCheckReceiver<CWidget> receiver = BooleanAbilityTargetCheckReceiver.<CWidget>getInstance().reset();
        ability.checkCanTarget(f.game, caster, orderId, target, receiver);
        return receiver.isTargetable();
    }
    static boolean pointable(CAbility ability, Fixture f, CUnit caster, AbilityPointTarget point, int orderId) {
        BooleanAbilityTargetCheckReceiver<AbilityPointTarget> receiver =
                BooleanAbilityTargetCheckReceiver.<AbilityPointTarget>getInstance().reset();
        ability.checkCanTarget(f.game, caster, orderId, point, receiver);
        return receiver.isTargetable();
    }
    static boolean toggleable(CAbility ability, Fixture f, CUnit caster, int orderId) {
        BooleanAbilityTargetCheckReceiver<Void> receiver = BooleanAbilityTargetCheckReceiver.<Void>getInstance().reset();
        ability.checkCanTargetNoTarget(f.game, caster, orderId, receiver);
        return receiver.isTargetable();
    }

    /** Runs the STACKING attack listeners the way a hit does and returns the resulting damage. */
    @SuppressWarnings("unchecked")
    static CUnitAttackPreDamageListenerDamageModResult preDamage(CUnit attacker, float base) throws Exception {
        return preDamage(attacker, base, CWeaponType.MISSILE);
    }
    @SuppressWarnings("unchecked")
    static CUnitAttackPreDamageListenerDamageModResult preDamage(CUnit attacker, float base, CWeaponType weapon)
            throws Exception {
        Map<CUnitAttackPreDamageListenerPriority, List<CUnitAttackPreDamageListener>> listeners =
                (Map<CUnitAttackPreDamageListenerPriority, List<CUnitAttackPreDamageListener>>) read(attacker,
                        "preDamageListeners");
        CUnitAttackPreDamageListenerDamageModResult result = new CUnitAttackPreDamageListenerDamageModResult(base);
        List<CUnitAttackPreDamageListener> stacking = listeners.get(CUnitAttackPreDamageListenerPriority.STACKING);
        if (stacking != null) {
            for (CUnitAttackPreDamageListener listener : new ArrayList<>(stacking)) {
                listener.onAttack(null, attacker, null, weapon, CAttackType.NORMAL, CDamageType.NORMAL, result);
            }
        }
        return result;
    }
    static void postDamage(Fixture f, CUnit attacker, AbilityTarget target, float damage) {
        for (CUnitAttackPostDamageListener listener : new ArrayList<>(attacker.getPostDamageListeners())) {
            listener.onHit(f.game, attacker, target, damage);
        }
    }
    /** A complete swing: the pre damage listeners see the weapon, then the post damage ones see the hit. */
    static void hit(Fixture f, CUnit attacker, AbilityTarget target, float damage, CWeaponType weapon)
            throws Exception {
        preDamage(attacker, damage, weapon);
        postDamage(f, attacker, target, damage);
    }

    static void common() {
        Registry r = new Registry();
        check(r.ability("AUfu") instanceof CAbilityFrostArmor, "frost armor class");
        check(r.ability("AUfa") instanceof CAbilityFrostArmor, "frost armor without autocast is the same class");
        check(r.ability("AHfa") instanceof CAbilitySearingArrows, "searing arrows class");
        check(r.ability("ANba") instanceof CAbilityBlackArrow, "black arrow class");
        check(r.ability("ANca") instanceof CAbilityCleavingAttack, "cleaving attack class");
        check(r.spell("AUfu").getBaseOrderId() == OrderIds.frostarmor, "frost armor order");
        check(((CAbilitySearingArrows) r.ability("AHfa")).getBaseOrderId() == OrderIds.flamingarrowstarg,
                "searing arrows target order");
        check(((CAbilityBlackArrow) r.ability("ANba")).getBaseOrderId() == OrderIds.blackarrow,
                "black arrow target order");
        check(((CAbilityFrostArmor) r.spell("AUfu")).getAutoCastOnOrderId() == OrderIds.frostarmoron,
                "frost armor autocast on order");
        check(((CAbilityFrostArmor) r.spell("AUfu")).getAutoCastOffOrderId() == OrderIds.frostarmoroff,
                "frost armor autocast off order");
        check(((CAbilitySearingArrows) r.ability("AHfa")).getAutoCastOnOrderId() == OrderIds.flamingarrows,
                "searing arrows uses the flamingarrows command string");
        check(((CAbilitySearingArrows) r.ability("AHfa")).getAutoCastOffOrderId() == OrderIds.unflamingarrows,
                "searing arrows off order");
        check(((CAbilityBlackArrow) r.ability("ANba")).getAutoCastOnOrderId() == OrderIds.blackarrowon,
                "black arrow on order");
        check(((CAbilityBlackArrow) r.ability("ANba")).getAutoCastOffOrderId() == OrderIds.blackarrowoff,
                "black arrow off order");
        check(r.spell("AUfu").getManaCost() == 40 && r.spell("AUfu").getCooldown() == 2f, "frost armor cost/cooldown");
        check(r.spell("AUfu").getCastRange() == 800f, "frost armor range");
        check(((CAbilitySearingArrows) r.ability("AHfa")).getManaCost() == 8
                && ((CAbilityBlackArrow) r.ability("ANba")).getManaCost() == 6, "arrow mana per shot");
        for (String alias : new String[] { "AUfu", "AHfa", "ANba", "ANca" }) {
            check(r.registry.getImplementationSource(War3ID.fromString(alias)).equals("java"), alias + " is java");
        }
    }

    static void frostArmor() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit caster = f.unit(0, 0, 0, true, 400), ally = f.unit(100, 0, 0, false, 0),
                enemy = f.unit(200, 0, 1, false, 0), otherAlly = f.unit(0, 100, 0, false, 0);
        CAbilityFrostArmor spell = (CAbilityFrostArmor) r.spell("AUfu");
        check(targetable(spell, f, caster, ally, OrderIds.frostarmor), "frost armor accepts a friendly unit");
        check(targetable(spell, f, caster, caster, OrderIds.frostarmor), "frost armor can shield the caster");
        check(!targetable(spell, f, caster, enemy, OrderIds.frostarmor), "frost armor rejects enemies");
        check(!pointable(spell, f, caster, new AbilityPointTarget(100, 0), OrderIds.frostarmor),
                "frost armor is not a point spell");
        check(toggleable(spell, f, caster, OrderIds.frostarmoron), "frost armor accepts the autocast order");
        check(!spell.isAutoCastOn(), "autocast starts off");
        spell.checkBeforeQueue(f.game, caster, OrderIds.frostarmoron, null);
        check(spell.isAutoCastOn(), "autocast toggles on");
        spell.checkBeforeQueue(f.game, caster, OrderIds.frostarmoroff, null);
        check(!spell.isAutoCastOn(), "autocast toggles off");

        spell.doEffect(f.game, caster, ally);
        CBuffFrostArmor shield = buff(ally, CBuffFrostArmor.class);
        check(shield != null, "shield buff lands");
        near(shield.getDurationMax(), 45, "DataA is the armor duration");
        near(shield.getArmorBonus(), 3, "level1 DataB armor");
        near(ally.getDefense(), 3, "armor is applied");

        // A melee hit chills the attacker; a ranged one must not.
        ally.damage(f.game, enemy, true, false, CAttackType.NORMAL, CDamageType.NORMAL,
                CWeaponSoundTypeJass.WHOKNOWS.name(), 10);
        CBuffSpellSlow chill = buff(enemy, CBuffSpellSlow.class);
        check(chill != null, "melee attacker is chilled");
        near(chill.getDurationMax(), 5, "chill lasts Dur");
        near(((NonStackingStatBuff) read(chill, "movement")).getValue(), -0.5f, "chill slows movement by 50%");
        near(((NonStackingStatBuff) read(chill, "attack")).getValue(), -0.25f, "chill slows attack speed by 25%");
        CUnit archer = f.unit(300, 0, 1, false, 0);
        ally.damage(f.game, archer, true, true, CAttackType.NORMAL, CDamageType.NORMAL,
                CWeaponSoundTypeJass.WHOKNOWS.name(), 10);
        check(buff(archer, CBuffSpellSlow.class) == null, "ranged attackers are not chilled");
        check(buff(caster, CBuffSpellSlow.class) == null, "the caster is never chilled by its own shield");

        // A recast refreshes instead of stacking two armor bonuses.
        spell.doEffect(f.game, caster, ally);
        int shields = 0;
        for (CAbility ability : ally.getAbilities()) if (ability instanceof CBuffFrostArmor) shields++;
        check(shields == 1, "recast keeps a single shield");
        near(ally.getDefense(), 3, "refresh does not double the armor");

        r.level(f, caster, spell, 2);
        spell.doEffect(f.game, caster, otherAlly);
        near(buff(otherAlly, CBuffFrostArmor.class).getArmorBonus(), 5, "level2 armor");
        near(otherAlly.getDefense(), 5, "level2 armor applied");
        r.level(f, caster, spell, 3);
        CUnit third = f.unit(0, 200, 0, false, 0);
        spell.doEffect(f.game, caster, third);
        near(third.getDefense(), 7, "level3 armor");

        // Shield lifetime is the armor duration, not the chill duration.
        f.step(1360);
        check(buff(ally, CBuffFrostArmor.class) == null, "shield expires after 45 seconds");
        near(ally.getDefense(), 0, "armor returns to normal");
        check(buff(enemy, CBuffSpellSlow.class) == null, "the chill expires on its own");
        ally.damage(f.game, enemy, true, false, CAttackType.NORMAL, CDamageType.NORMAL,
                CWeaponSoundTypeJass.WHOKNOWS.name(), 10);
        check(buff(enemy, CBuffSpellSlow.class) == null, "an expired shield no longer chills");
        check(f.effects == 0, "frost armor art cleaned");
    }

    static void searingArrows() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit archer = f.unit(0, 0, 0, true, 400), enemy = f.unit(300, 0, 1, false, 0),
                ally = f.unit(100, 0, 0, false, 0);
        CAbilitySearingArrows spell = (CAbilitySearingArrows) r.ability("AHfa");
        check(targetable(spell, f, archer, enemy, OrderIds.flamingarrowstarg), "searing arrows accept an enemy");
        check(!targetable(spell, f, archer, ally, OrderIds.flamingarrowstarg), "searing arrows reject allies");
        spell.onAdd(f.game, archer);
        near(preDamage(archer, 100).computeFinalDamage(), 100, "off by default: no bonus damage");
        check(archer.getMana() == 400, "no mana spent while off");

        spell.checkBeforeQueue(f.game, archer, OrderIds.flamingarrows, null);
        check(spell.isAutoCastOn(), "flamingarrows turns the arrows on");
        CUnitAttackPreDamageListenerDamageModResult hit = preDamage(archer, 100);
        near(hit.computeFinalDamage(), 110, "level1 DataA bonus damage");
        check(archer.getMana() == 400, "mana is charged on the hit, not before it");
        postDamage(f, archer, enemy, hit.computeFinalDamage());
        near(archer.getMana(), 392, "each hit costs Cost mana");

        // Without enough mana the shot is a plain attack.
        archer.setMana(4);
        near(preDamage(archer, 100).computeFinalDamage(), 100, "no bonus damage below the mana cost");
        near(archer.getMana(), 4, "a failed shot spends nothing");
        archer.setMana(400);

        spell.checkBeforeQueue(f.game, archer, OrderIds.unflamingarrows, null);
        check(!spell.isAutoCastOn(), "unflamingarrows turns them off");
        near(preDamage(archer, 100).computeFinalDamage(), 100, "off again: no bonus");

        spell.checkBeforeQueue(f.game, archer, OrderIds.flamingarrows, null);
        r.level(f, archer, spell, 2);
        near(preDamage(archer, 100).computeFinalDamage(), 120, "level2 DataA");
        r.level(f, archer, spell, 3);
        near(preDamage(archer, 100).computeFinalDamage(), 130, "level3 DataA");
        spell.onRemove(f.game, archer);
        near(preDamage(archer, 100).computeFinalDamage(), 100, "removing the ability removes the bonus");
        check(buff(archer, CBuffFrostArmor.class) == null, "searing arrows leave no buff");
    }

    static void blackArrow() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit ranger = f.unit(0, 0, 0, true, 400), victim = f.unit(300, 0, 1, false, 0),
                ally = f.unit(100, 0, 0, false, 0), heroVictim = f.unit(400, 0, 1, true, 0);
        CAbilityBlackArrow spell = (CAbilityBlackArrow) r.ability("ANba");
        check(targetable(spell, f, ranger, victim, OrderIds.blackarrow), "black arrow accepts an enemy");
        check(!targetable(spell, f, ranger, ally, OrderIds.blackarrow), "black arrow rejects allies");
        check(targetable(spell, f, ranger, heroVictim, OrderIds.blackarrow), "heroes can be marked");
        spell.onAdd(f.game, ranger);
        check(spell.getMinionType().equals(War3ID.fromString("ndr1")), "level1 minion is UnitID1");
        near(spell.getMinionDuration(), 80, "minion lives DataC seconds");
        near(spell.getMarkDuration(), 2, "mark lasts Dur");
        near(spell.getMarkHeroDuration(), 2, "HeroDur 0 falls back to Dur so heroes stay marked");
        spell.checkBeforeQueue(f.game, ranger, OrderIds.blackarrowon, null);
        CUnitAttackPreDamageListenerDamageModResult hit = preDamage(ranger, 100);
        near(hit.computeFinalDamage(), 102, "level1 DataA bonus damage");
        postDamage(f, ranger, victim, hit.computeFinalDamage());
        near(ranger.getMana(), 394, "black arrow costs Cost mana per hit");
        CBuffBlackArrow mark = buff(victim, CBuffBlackArrow.class);
        check(mark != null, "the victim is marked");
        near(mark.getDurationMax(), 2, "the mark lasts Dur");

        int before = f.created.size();
        victim.kill(f.game);
        check(f.created.size() == before + 1, "a marked victim raises one minion");
        CUnit minion = f.created.get(f.created.size() - 1);
        near(minion.getX(), 300, "the minion rises where the victim died");
        check(minion.getPlayerIndex() == 0, "the minion belongs to the archer");
        CBuffTimedLife life = buff(minion, CBuffTimedLife.class);
        check(life != null, "the minion has a timed life");
        near(life.getDurationMax(), 80, "timed life is DataC");
        f.step(2450);
        check(minion.isDead(), "the minion dies when its timed life runs out");

        int afterHero = f.created.size();
        heroVictim.kill(f.game);
        check(f.created.size() == afterHero, "heroes leave no minion");

        // The mark expires on its own and then raises nothing.
        CUnit survivor = f.unit(600, 0, 1, false, 0);
        hit(f, ranger, survivor, 102, CWeaponType.MISSILE);
        check(buff(survivor, CBuffBlackArrow.class) != null, "second victim is marked");
        f.step(70);
        check(buff(survivor, CBuffBlackArrow.class) == null, "the mark expires after 2 seconds");
        int afterExpiry = f.created.size();
        survivor.kill(f.game);
        check(f.created.size() == afterExpiry, "an expired mark raises nothing");

        r.level(f, ranger, spell, 3);
        check(spell.getMinionType().equals(War3ID.fromString("ndr3")), "level3 minion is UnitID3");
        near(preDamage(ranger, 100).computeFinalDamage(), 120, "level3 DataA");
    }

    static void cleavingAttack() throws Exception {
        Registry r = new Registry();
        Fixture f = new Fixture();
        CUnit attacker = f.unit(0, 0, 0, true, 0), victim = f.unit(100, 0, 1, false, 0),
                buddy = f.unit(140, 0, 1, false, 0), far = f.unit(400, 0, 1, false, 0),
                ally = f.unit(120, 20, 0, false, 0);
        CAbilityCleavingAttack spell = (CAbilityCleavingAttack) r.ability("ANca");
        near(spell.getFactor(), 0.3f, "level1 DataA");
        near(spell.getCleaveArea(), 200, "Area is the cleave radius");
        check(!targetable(spell, f, attacker, victim, OrderIds._cleavingattack),
                "cleave is passive and accepts no order");
        spell.onAdd(f.game, attacker);
        hit(f, attacker, victim, 100, CWeaponType.NORMAL);
        near(10000 - buddy.getLife(), 30, "level1 shares 30% with the units around the victim");
        check(victim.getLife() == 10000, "the victim is not damaged twice by the splash");
        check(far.getLife() == 10000, "units outside Area are untouched");
        check(ally.getLife() == 10000, "allies are untouched");
        r.level(f, attacker, spell, 2);
        hit(f, attacker, victim, 100, CWeaponType.NORMAL);
        near(10000 - buddy.getLife(), 85, "level2 shares 55%");
        r.level(f, attacker, spell, 3);
        Fixture capped = new Fixture();
        CUnit capAttacker = capped.unit(0, 0, 0, true, 0), capVictim = capped.unit(100, 0, 1, false, 0),
                capBuddy = capped.unit(150, 0, 1, false, 0);
        CAbilityCleavingAttack level3 = (CAbilityCleavingAttack) r.ability("ANca");
        r.level(capped, capAttacker, level3, 3);
        level3.onAdd(capped.game, capAttacker);
        hit(capped, capAttacker, capVictim, 100, CWeaponType.NORMAL);
        near(10000 - capBuddy.getLife(), 80, "level3 shares 80%");
        level3.onRemove(capped.game, capAttacker);
        hit(capped, capAttacker, capVictim, 100, CWeaponType.NORMAL);
        near(10000 - capBuddy.getLife(), 80, "removing the ability stops the splash");
        spell.onRemove(f.game, attacker);
        near(attacker.getLife(), 10000, "cleave never damages its owner");

        // The splash is melee only: a ranged weapon records itself in the pre damage listener and
        // the post damage listener must then stay quiet.
        Fixture rangedFixture = new Fixture();
        CUnit rangedAttacker = rangedFixture.unit(0, 0, 0, true, 0),
                rangedVictim = rangedFixture.unit(100, 0, 1, false, 0),
                rangedBuddy = rangedFixture.unit(140, 0, 1, false, 0);
        CAbilityCleavingAttack ranged = (CAbilityCleavingAttack) r.ability("ANca");
        r.level(rangedFixture, rangedAttacker, ranged, 1);
        ranged.onAdd(rangedFixture.game, rangedAttacker);
        hit(rangedFixture, rangedAttacker, rangedVictim, 100, CWeaponType.MISSILE);
        near(10000 - rangedBuddy.getLife(), 0, "a ranged shot does not cleave");
        hit(rangedFixture, rangedAttacker, rangedVictim, 100, CWeaponType.INSTANT);
        near(10000 - rangedBuddy.getLife(), 30, "an instant melee swing still cleaves");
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
            for (String id : new String[] { "AUfu", "AHfa", "ANba", "ANca" }) {
                CAbility skill = registry.createAbility(War3ID.fromString(id), 700 + checks);
                GameObject data = objects.get(id);
                check(skill.getCode().equals(War3ID.fromString(id)), id + " native code");
                check(id.equals("AUfu") ? skill instanceof CAbilityFrostArmor
                        : id.equals("AHfa") ? skill instanceof CAbilitySearingArrows
                        : id.equals("ANba") ? skill instanceof CAbilityBlackArrow
                        : skill instanceof CAbilityCleavingAttack, id + " native class");
                if (skill instanceof CAbilitySpellBase) {
                    near(((CAbilitySpellBase) skill).getCastRange(), data.getFieldAsFloat("Rng1", 0), id + " native range");
                    check(((CAbilitySpellBase) skill).getManaCost() == data.getFieldAsInteger("Cost1", 0),
                            id + " native mana");
                }
                System.out.println("MPQ " + id + " class=" + skill.getClass().getSimpleName());
            }
            CAbilityFrostArmor armor = (CAbilityFrostArmor) registry.createAbility(War3ID.fromString("AUfu"), 900);
            near(armor.getArmorBonus(), 3, "native frost armor DataB");
            near(armor.getArmorDuration(), 45, "native frost armor DataA");
            CAbilitySearingArrows arrows = (CAbilitySearingArrows) registry.createAbility(War3ID.fromString("AHfa"), 901);
            near((Float) read(arrows, "bonusDamage"), 10, "native searing arrows DataA");
            CAbilityBlackArrow black = (CAbilityBlackArrow) registry.createAbility(War3ID.fromString("ANba"), 902);
            near((Float) read(black, "bonusDamage"), 2, "native black arrow DataA");
            near(black.getMinionDuration(), 80, "native black arrow DataC");
            check(black.getMinionType().equals(War3ID.fromString("ndr1")), "native black arrow UnitID1");
            // The map stores BuffID as the pair "BNba,BNdm": index 0 marks the victim, index 1 expires
            // the minion.
            check(black.getMinionBuffId().equals(War3ID.fromString("BNdm")),
                    "native black arrow minion buff is BNdm, not the mark");
            CAbilityCleavingAttack cleave = (CAbilityCleavingAttack) registry.createAbility(War3ID.fromString("ANca"), 903);
            near(cleave.getFactor(), 0.3f, "native cleave DataA");
            near(cleave.getCleaveArea(), 200, "native cleave Area");
        }
    }

    public static void main(String[] args) throws Exception {
        common();
        frostArmor();
        searingArrows();
        blackArrow();
        cleavingAttack();
        if (args.length > 0) nativeData(args[0]);
        System.out.println("Batch1CTest PASS (" + checks + " checks): registry/orders, frost armor DataA armor buff"
                + " +DataB armor +melee chill 50%/25%, searing arrows DataA bonus per shot for Cost mana,"
                + " black arrow mark + UnitID minion for DataC seconds, cleave DataA share in Area");
    }
}
