import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.*;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.*;

/** No GL: real corpse collision, CUnit revival/death, buffs, aliases and level data.
 * AOmi intentionally has no fake summon implementation. Optional argument: Warcraft 1.27 MPQ directory.
 */
public final class AdvancedHeroSkillsTest {
    private static int checks;
    private static int nextId = 100;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static Field field(Class<?> owner, String name) throws Exception {
        while (owner != null) {
            try { Field result = owner.getDeclaredField(name); result.setAccessible(true); return result; }
            catch (NoSuchFieldException ignored) { owner = owner.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }
    private static void set(Object object, String name, Object value) throws Exception {
        field(object.getClass(), name).set(object, value);
    }
    private static <T> T allocate(Class<T> owner) throws Exception {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafe.getDeclaredField("theUnsafe"); singleton.setAccessible(true);
        return owner.cast(unsafe.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), owner));
    }
    private static <T> T stub(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, values) -> {
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            if (method.getReturnType() == float.class) return 0f;
            return null;
        }));
    }
    private static Element object() {
        DataTable table = new DataTable(StringBundle.EMPTY);
        Element object = new Element("A0an", table); table.put("A0an", object);
        object.setField("code", "AUan"); object.setField("levels", "2"); object.setField("reqLevel", "6");
        for (int level = 1; level <= 2; level++) {
            object.setField("DataA" + level, level == 1 ? "6" : "1");
            object.setField("DataB" + level, level == 1 ? "1" : "0");
            object.setField("Area" + level, level == 1 ? "900" : "100");
            object.setField("Dur" + level, level == 1 ? "40" : "0.15");
            object.setField("Cost" + level, level == 1 ? "175" : "20");
            object.setField("Cool" + level, level == 1 ? "180" : "10");
            object.setField("BuffID" + level, level == 1 ? "BUan" : "B0an");
            object.setField("targs" + level, Arrays.asList("air", "ground", "dead", "organic"));
        }
        return object;
    }
    private static CAbilityType<?> type(Element object) {
        return new CAbilityTypeDefinitionSpellBase(CAbilityAnimateDead::new)
                .createAbilityType(War3ID.fromString(object.getId()), object);
    }
    public static void main(String[] args) throws Exception {
        dataAndCorpses();
        expiryAndEarlyDeath();
        originalDeathAccounting();
        noCorpseCheck();
        if (args.length > 0) originalData(Path.of(args[0]));
        System.out.println("AdvancedHeroSkillsTest PASS (" + checks + " checks): AUan aliases/levels, corpse eligibility, "
                + "six-unit cap, ownership/identity, actual CUnit.resurrect/death, 40-second expiry, invulnerability, "
                + "early death/removal, consumed corpses, food/technology; AOmi explicitly unimplemented");
    }
    private static void dataAndCorpses() throws Exception {
        Fixture f = new Fixture();
        CAbilityType<?> type = type(object());
        CAbilityAnimateDead spell = (CAbilityAnimateDead) type.createAbility(1);
        check(type.getLevelCount() == 2 && spell.getCode().toString().equals("AUan")
                && spell.getAlias().toString().equals("A0an"), "alias, parent or level count lost");
        check(spell.getBaseOrderId() == OrderIds.animatedead && spell.getNumberOfCorpsesRaised() == 6
                && spell.isRaisedUnitsAreInvulnerable() && spell.getAreaOfEffect() == 900
                && spell.getDuration() == 40 && spell.getBuffId().toString().equals("BUan")
                && spell.getManaCost() == 175 && spell.getCooldown() == 180, "AUan level-one data");
        TestUnit caster = f.unit(0, 0, false);
        List<TestUnit> eligible = new ArrayList<>();
        for (int i = 0; i < 8; i++) eligible.add(f.unit(i % 2, 100 + 10 * i, true));
        List<TestUnit> excluded = new ArrayList<>();
        excluded.add(f.unit(1, 1000, true));
        TestUnit mechanical = f.unit(1, 30, true); mechanical.addClassification(CUnitClassification.MECHANICAL);
        excluded.add(mechanical);
        TestUnit hidden = f.unit(1, 40, true); hidden.setHidden(true); excluded.add(hidden);
        TestUnit noRaise = f.unit(1, 50, true); noRaise.setRaisable(false); excluded.add(noRaise);
        TestUnit noDecay = f.unit(1, 60, true); noDecay.setDecays(false); excluded.add(noDecay);
        TestUnit hero = f.unit(1, 70, true); set(hero.getUnitType(), "hero", true);
        hero.getAbilities().add(new CAbilityHero(15, Collections.emptyList())); excluded.add(hero);
        TestUnit building = f.unit(1, 80, true); set(building, "structure", true); excluded.add(building);
        TestUnit alive = f.unit(1, 90, false);
        // Preserve actual unit/ability/item identity instead of recreating a generic summon.
        CAbilityInventory inventory = new CAbilityInventory(16, War3ID.fromString("AInv"),
                War3ID.fromString("AInv"), true, true, true, false, 6);
        eligible.get(0).getAbilities().add(inventory);
        CItem item = allocate(CItem.class);
        ((CItem[]) field(CAbilityInventory.class, "itemsHeld").get(inventory))[0] = item;
        Map<TestUnit, Integer> originalOwners = new IdentityHashMap<>();
        for (TestUnit unit : eligible) originalOwners.put(unit, unit.getPlayerIndex());
        spell.doEffect(f.game, caster, null);
        long raised = eligible.stream().filter(unit -> !unit.isDead()).count();
        check(raised == 6 && !alive.isDead() && buff(alive) == null, "must raise six corpses, never living units");
        for (TestUnit unit : eligible) {
            if (!unit.isDead()) {
                check(unit.getPlayerIndex() == caster.getPlayerIndex() && unit.getLife() == unit.getMaximumLife()
                        && !unit.isCorpse() && !unit.isBoneCorpse() && unit.isInvulnerable(), "revival/control/immunity");
                check(!unit.isRaisable() && !unit.isDecays() && buff(unit) != null, "corpse not consumed");
                check(!unit.isUnitType(CUnitTypeJass.SUMMONED), "animated corpse must not become dispellable summon");
                check(f.indexContains(unit, false) && !f.indexContains(unit, true), "stale corpse or missing live collision");
            }
            else check(unit.getPlayerIndex() == originalOwners.get(unit), "unselected corpse ownership changed");
        }
        check(eligible.get(0).getInventoryData() == inventory && inventory.getItemInSlot(0) == item,
                "revival lost ability or item identity");
        for (TestUnit unit : excluded) check(unit.isDead() && buff(unit) == null, "invalid corpse revived");
        spell.doEffect(f.game, caster, null);
        check(eligible.stream().noneMatch(CUnit::isDead), "second cast should consume remaining two corpses");
        check(f.liveEffects == 8, "same corpse selected more than once; liveEffects=" + f.liveEffects);
        spell.doEffect(f.game, caster, null);
        check(f.liveEffects == 8, "third cast duplicated already animated unit");
        type.setLevel(f.game, caster, spell, 2);
        check(spell.getLevel() == 2 && spell.getNumberOfCorpsesRaised() == 1 && !spell.isRaisedUnitsAreInvulnerable()
                && spell.getAreaOfEffect() == 100 && spell.getDuration() == 0.15f
                && spell.getBuffId().toString().equals("B0an") && spell.getManaCost() == 20,
                "custom level-two data or alias lost");
    }
    private static void expiryAndEarlyDeath() throws Exception {
        Fixture f = new Fixture();
        TestUnit caster = f.unit(0, 0, false), corpse = f.unit(1, 100, true);
        CAbilityAnimateDead spell = (CAbilityAnimateDead) type(object()).createAbility(1);
        f.game.getPlayer(0).setTechtreeUnlocked(f.game, corpse.getTypeId(), 2);
        spell.doEffect(f.game, caster, null);
        CBuffAnimateDead life = buff(corpse);
        check(life != null && life.getDurationMax() == 40 && life.isTimedLifeBar()
                && life.isPhysical() && life.isUniversal(), "lifetime/dispel classification");
        int food = f.game.getPlayer(0).getFoodUsed();
        float hp = corpse.getLife();
        corpse.damage(f.game, caster, true, false, CAttackType.NORMAL, CDamageType.NORMAL, "", 50);
        check(corpse.getLife() == hp, "real damage bypassed animated invulnerability");
        f.tick = 799; life.onTick(f.game, corpse);
        check(!corpse.isDead() && life.getDurationRemaining(f.game, corpse) > 0, "expired before 40 seconds");
        caster.kill(f.game);
        check(!corpse.isDead() && buff(corpse) == life, "caster death cancelled independent animated unit");
        check(f.game.getPlayer(0).getTechtreeUnlocked(corpse.getTypeId()) == 1,
                "normal caster death must decrement its own hfoo technology count");
        int technologyAfterCasterDeath = f.game.getPlayer(0).getTechtreeUnlocked(corpse.getTypeId());
        f.tick = 800; life.onTick(f.game, corpse);
        check(corpse.isDead() && buff(corpse) == null && !corpse.isRaisable() && !corpse.isDecays()
                && !corpse.isInvulnerable() && f.liveEffects == 0, "expiry did not kill/consume/clean up");
        check(f.game.getPlayer(0).getFoodUsed() == food
                && f.game.getPlayer(0).getTechtreeUnlocked(corpse.getTypeId()) == technologyAfterCasterDeath,
                "temporary reanimation changed food or double-decremented technology");

        Fixture early = new Fixture();
        TestUnit owner = early.unit(0, 0, false), killed = early.unit(1, 50, true);
        spell.doEffect(early.game, owner, null);
        killed.kill(early.game);
        check(killed.isDead() && buff(killed) == null && early.liveEffects == 0
                && !killed.isRaisable(), "scripted early kill recursed, leaked or left reusable corpse");

        Fixture removed = new Fixture();
        TestUnit owner2 = removed.unit(0, 0, false), unit2 = removed.unit(1, 50, true);
        spell.doEffect(removed.game, owner2, null);
        unit2.remove(removed.game, buff(unit2));
        check(unit2.isDead() && removed.liveEffects == 0, "explicit buff removal made revival permanent");

        Fixture custom = new Fixture();
        TestUnit owner3 = custom.unit(0, 0, false), unit3 = custom.unit(1, 50, true);
        CAbilityType<?> customType = type(object());
        CAbilityAnimateDead customSpell = (CAbilityAnimateDead) customType.createAbility(9);
        customType.setLevel(custom.game, owner3, customSpell, 2);
        customSpell.doEffect(custom.game, owner3, null);
        check(!unit3.isDead() && !unit3.isInvulnerable(), "DataB false ignored");
        CBuffAnimateDead shortLife = buff(unit3);
        custom.tick = 2; shortLife.onTick(custom.game, unit3);
        check(!unit3.isDead(), "custom duration expired early");
        custom.tick = 3; shortLife.onTick(custom.game, unit3);
        check(unit3.isDead() && custom.liveEffects == 0, "custom duration ignored");
    }
    private static void originalDeathAccounting() throws Exception {
        for (int removal = 0; removal < 3; removal++) {
            Fixture f = new Fixture();
            TestUnit caster = f.unit(0, 0, false), corpse = f.unit(1, 50, false);
            CPlayer originalOwner = f.game.getPlayer(1), animator = f.game.getPlayer(0);
            originalOwner.setTechtreeUnlocked(f.game, corpse.getTypeId(), 1);
            animator.setTechtreeUnlocked(f.game, corpse.getTypeId(), 2);
            originalOwner.setUnitFoodUsed(corpse, 2);
            originalOwner.setUnitFoodMade(corpse, 5);
            check(originalOwner.getFoodUsed() == 2 && originalOwner.getFoodCap() == 5,
                    "fixture starts with nonzero food accounting");
            corpse.kill(f.game);
            check(originalOwner.getFoodUsed() == 0 && originalOwner.getFoodCap() == 0
                    && originalOwner.getTechtreeUnlocked(corpse.getTypeId()) == 0,
                    "original death must release food and technology exactly once");
            // Advance corpse decay state without a renderer or the full map update loop.
            f.world.removeUnit(corpse);
            set(corpse, "corpse", true); set(corpse, "boneCorpse", true);
            f.world.addUnit(corpse);
            CAbilityAnimateDead spell = (CAbilityAnimateDead) type(object()).createAbility(nextId++);
            spell.doEffect(f.game, caster, null);
            CBuffAnimateDead life = buff(corpse);
            check(life != null && !corpse.isDead() && corpse.getPlayerIndex() == 0,
                    "actually killed corpse must be animated under the caster's control");
            check(originalOwner.getFoodUsed() == 0 && originalOwner.getFoodCap() == 0
                    && animator.getFoodUsed() == 0 && animator.getFoodCap() == 0,
                    "temporary animation must not restore food charges or capacity");
            if (removal == 0) { f.tick = 800; life.onTick(f.game, corpse); }
            else if (removal == 1) corpse.kill(f.game);
            else corpse.remove(f.game, life);
            check(corpse.isDead() && buff(corpse) == null && f.liveEffects == 0,
                    "expiry, early death and explicit removal must clean the animated unit");
            check(originalOwner.getTechtreeUnlocked(corpse.getTypeId()) == 0
                    && animator.getTechtreeUnlocked(corpse.getTypeId()) == 2
                    && originalOwner.getFoodUsed() == 0 && originalOwner.getFoodCap() == 0
                    && animator.getFoodUsed() == 0 && animator.getFoodCap() == 0,
                    "animated death must preserve both players' technology and food totals");
            spell.doEffect(f.game, caster, null);
            check(corpse.isDead() && buff(corpse) == null, "consumed corpse must not be reusable");
        }
    }
    private static void noCorpseCheck() throws Exception {
        Fixture f = new Fixture(); TestUnit caster = f.unit(0, 0, false);
        CAbilityAnimateDead spell = (CAbilityAnimateDead) type(object()).createAbility(1);
        field(CUnit.class, "mana").set(caster, 500f);
        BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
        spell.checkCanUse(f.game, caster, OrderIds.animatedead, receiver);
        check(!receiver.isOk(), "empty area allowed mana/cooldown spend");
        f.unit(1, 100, true);
        receiver = new BooleanAbilityActivationReceiver(); spell.checkCanUse(f.game, caster, OrderIds.animatedead, receiver);
        check(receiver.isOk(), "usable enemy corpse rejected");
    }
    private static CBuffAnimateDead buff(CUnit unit) {
        for (CAbility ability : unit.getAbilities()) if (ability instanceof CBuffAnimateDead) return (CBuffAnimateDead) ability;
        return null;
    }
    private static void originalData(Path root) throws Exception {
        List<DataSource> sources = new ArrayList<>();
        for (String name : new String[] {"war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq"})
            sources.add(new StormDataSource(root.resolve(name).toString()));
        try (DataSource source = new CompoundDataSource(sources)) {
            ObjectData objects = Warcraft3MapRuntimeObjectData.load(source, false).getAbilities();
            GameObject original = objects.get("AUan");
            CAbilityData registry = new CAbilityData(objects, source);
            CAbility ability = registry.createAbility(War3ID.fromString("AUan"), 1);
            check(ability instanceof CAbilityAnimateDead, "AUan not registered in actual Java data path");
            CAbilityAnimateDead spell = (CAbilityAnimateDead) ability;
            check(spell.getNumberOfCorpsesRaised() == original.getFieldAsInteger("DataA1", 0)
                    && spell.isRaisedUnitsAreInvulnerable() == (original.getFieldAsInteger("DataB1", 0) != 0)
                    && spell.getDuration() == original.getFieldAsFloat("Dur1", 0)
                    && spell.getAreaOfEffect() == original.getFieldAsFloat("Area1", 0), "1.27 field mapping");
            check(spell.getNumberOfCorpsesRaised() == 6 && spell.isRaisedUnitsAreInvulnerable()
                    && spell.getDuration() == 40 && spell.getAreaOfEffect() == 900, "unexpected 1.27 AUan baseline");
            check(!(registry.createAbility(War3ID.fromString("AOmi"), 2) instanceof CAbilityAnimateDead),
                    "mirror image aliased to unrelated skill");
            System.out.println("PASS actual 1.27 AUan data/registry: count=6 invulnerable=true duration=40 area=900");
        }
    }
    private static final class Fixture {
        final TestSimulation game = allocate(TestSimulation.class);
        final CWorldCollision world = new CWorldCollision(new Rectangle(-2048, -2048, 4096, 4096), 16);
        int tick, liveEffects;
        Fixture() throws Exception {
            game.fixture = this;
            for (Field value : CSimulation.class.getDeclaredFields()) {
                if (Modifier.isStatic(value.getModifiers())) continue;
                value.setAccessible(true);
                if (value.getType() == List.class) value.set(game, new ArrayList<>());
                else if (value.getType() == LinkedList.class) value.set(game, new LinkedList<>());
                else if (value.getType() == Map.class) value.set(game, new HashMap<>());
                else if (value.getType() == Set.class) value.set(game, new HashSet<>());
            }
            set(game, "worldCollision", world);
            set(game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
            set(game, "simulationRenderController", stub(SimulationRenderController.class));
            set(game, "handleIdAllocator", new HandleIdAllocator());
            set(game, "seededRandom", new Random(1));
            set(game, "gameplayConstants", allocate(CGameplayConstants.class));
            game.setGlobalScope(new GlobalScope());
            War3MapConfig config = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
            List<CPlayer> players = new ArrayList<>();
            for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++)
                players.add(new CPlayer(null, new float[2], config.getPlayer(i), null));
            set(game, "players", players);
        }
        TestUnit unit(int player, float x, boolean dead) throws Exception {
            CUnitType type = allocate(CUnitType.class);
            set(type, "typeId", War3ID.fromString("hfoo")); set(type, "speed", 300);
            set(type, "collisionSize", 0f); set(type, "movementType", MovementType.FOOT);
            set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
            set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
            set(type, "defenseType", CDefenseType.NORMAL); set(type, "propWindow", 180f);
            set(type, "turnRate", 1f); set(type, "level", 1); set(type, "raise", true); set(type, "decay", true);
            TestUnit unit = new TestUnit(nextId++, player, x, type);
            unit.setUnitAnimationListener(stub(CUnitAnimationListener.class));
            if (dead) { set(unit, "life", 0f); set(unit, "corpse", true); set(unit, "boneCorpse", true); }
            world.addUnit(unit);
            return unit;
        }
        boolean indexContains(CUnit target, boolean dead) {
            boolean[] found = {false};
            CUnitEnumFunction callback = unit -> { if (unit == target) found[0] = true; return false; };
            Rectangle all = new Rectangle(-2048, -2048, 4096, 4096);
            if (dead) world.enumCorpsesInRect(all, callback); else world.enumUnitsInRect(all, callback);
            return found[0];
        }
    }
    public static final class TestUnit extends CUnit {
        TestUnit(int id, int player, float x, CUnitType type) {
            super(id, player, x, 0, 100, War3ID.fromString("hfoo"), 0, 0, 100, 0, 0, 300, type);
        }
        @Override public boolean isVisible(CSimulation game, int player) { return true; }
    }
    public static final class TestSimulation extends CSimulation {
        Fixture fixture;
        private TestSimulation() { super(null, 0, null, null, null, null, null, null, null, null, null, null, null, null, null); }
        @Override public int getGameTurnTick() { return fixture.tick; }
        @Override public void createTemporarySpellEffectOnUnit(CUnit unit, War3ID id, CEffectType type) { }
        @Override public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(CUnit unit, War3ID id,
                CEffectType type) {
            return createPersistentSpellEffectOnUnit(unit, id, type, 0);
        }
        @Override public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(CUnit unit, War3ID id,
                CEffectType type, int index) {
            fixture.liveEffects++;
            return new SimulationRenderComponentModel() {
                boolean removed;
                @Override public void remove() {
                    check(!removed, "effect disposed twice"); removed = true; fixture.liveEffects--;
                }
                @Override public void setHeight(float value) { }
            };
        }
    }
}
