import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.CAbilityPermanentImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** No GL: real ability registry, collision enumeration, and CUnit target filtering. */
public final class PermanentImmolationTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        DataTable data = new DataTable(StringBundle.EMPTY);
        Element object = new Element("A003", data);
        data.put("A003", object);
        object.setField("code", "ANpi");
        object.setField("levels", "3");
        for (int level = 1; level <= 3; level++) {
            object.setField("DataA" + level, level == 1 ? "12" : level == 2 ? "7" : "3");
            object.setField("Area" + level, level == 2 ? "50" : "100");
            object.setField("Dur" + level, level == 1 ? "0.1" : level == 2 ? "0.2" : "0");
            object.setField("BuffID" + level, "B00" + level);
            object.setField("targs" + level, Arrays.asList("ground", "enemy", "neutral", "organic"));
        }
        CAbilityData registry = new CAbilityData(data, new CompoundDataSource(List.of()));
        CAbilityType<?> type = registry.getAbilityType(War3ID.fromString("A003"));
        check(type != null && type.getLevelCount() == 3, "ANpi must be registered with alias levels");
        CAbilityPermanentImmolation ability = (CAbilityPermanentImmolation) type.createAbility(101);
        check(ability.getAlias().equals(War3ID.fromString("A003")), "alias lost");
        check(ability.getCode().equals(War3ID.fromString("ANpi")), "parent code lost");
        check(ability.getDamagePerInterval() == 12 && ability.getAreaOfEffect() == 100,
                "level 1 data not populated");

        TestSimulation game = allocate(TestSimulation.class);
        game.world = new CWorldCollision(new Rectangle(-1000, -1000, 2000, 2000), 16);
        game.players = new ArrayList<>();
        for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
            game.players.add(new CPlayer(null, new float[2], new War3MapConfigPlayer(i), null));
        }
        game.players.get(0).setAlliance(2, CAllianceType.PASSIVE, true);
        TestUnit caster = unit(game, 0, 0, false, false);
        TestUnit enemy = unit(game, 1, 40, false, false);
        TestUnit boundary = unit(game, 1, 100, false, false);
        TestUnit outside = unit(game, 1, 101, false, false);
        TestUnit ally = unit(game, 2, 10, false, false);
        TestUnit air = unit(game, 1, 10, true, false);
        TestUnit mechanical = unit(game, 1, 10, false, true);
        TestUnit immune = unit(game, 1, 10, false, false);
        set(CUnit.class, immune, "magicImmune", true);
        TestUnit invulnerable = unit(game, 1, 10, false, false);
        invulnerable.setInvulnerable(true);
        TestUnit dead = unit(game, 1, 10, false, false);
        dead.rawLife(0);
        TestUnit hidden = unit(game, 1, 10, false, false);
        hidden.setHidden(true);
        List<TestUnit> excluded = List.of(caster, outside, ally, air, mechanical, immune, invulnerable, dead, hidden);

        ability.onAdd(game, caster);
        tick(ability, game, caster, 0);
        check(enemy.damageTotal == 12 && boundary.damageTotal == 12, "first pulse/range failed");
        check(enemy.source == caster && enemy.lastAttackType == CAttackType.SPELLS
                && enemy.lastDamageType == CDamageType.FIRE && !enemy.lastIsAttack,
                "damage must retain owner and spell/fire semantics");
        for (TestUnit target : excluded) check(target.hits == 0, "invalid target damaged");
        tick(ability, game, caster, 0);
        tick(ability, game, caster, 1);
        check(enemy.hits == 1, "0.1 second period fired too often");
        tick(ability, game, caster, 2);
        check(enemy.hits == 2 && enemy.damageTotal == 24, "second interval missing or scaled damage");

        ability.onRemove(game, caster);
        tick(ability, game, caster, 4);
        check(enemy.hits == 2 && game.liveCasterEffects == 0, "removed ability kept running");
        ability.onAdd(game, caster);
        tick(ability, game, caster, 4);
        check(enemy.hits == 3 && game.liveCasterEffects == 1, "re-add did not start");
        ability.setDisabled(true, CAbilityDisableType.TRIGGER);
        tick(ability, game, caster, 6);
        check(enemy.hits == 3 && game.liveCasterEffects == 0, "disabled ability kept running");
        ability.setDisabled(false, CAbilityDisableType.TRIGGER);
        tick(ability, game, caster, 7);
        check(enemy.hits == 4, "re-enabled ability did not resume");
        caster.rawLife(0);
        ability.onDeath(game, caster);
        tick(ability, game, caster, 8);
        check(enemy.hits == 4 && game.liveCasterEffects == 0, "dead caster kept burning");
        caster.rawLife(1000);
        tick(ability, game, caster, 9);
        check(enemy.hits == 5 && game.liveCasterEffects == 1, "revived caster did not resume");
        caster.setHidden(true);
        tick(ability, game, caster, 11);
        check(enemy.hits == 5, "hidden caster kept burning");
        caster.setHidden(false);
        tick(ability, game, caster, 12);
        check(enemy.hits == 6, "unhidden caster did not resume");

        type.setLevel(game, caster, ability, 2);
        check(ability.getLevel() == 2 && ability.getDamagePerInterval() == 7
                && ability.getBuffId().equals(War3ID.fromString("B002")), "alias level 2 not populated");
        int boundaryHits = boundary.hits;
        tick(ability, game, caster, 14);
        check(enemy.hits == 7 && enemy.damageTotal == 79 && boundary.hits == boundaryHits,
                "level 2 damage/radius not applied");
        tick(ability, game, caster, 17);
        check(enemy.hits == 7, "level 2 period too short");
        tick(ability, game, caster, 18);
        check(enemy.hits == 8 && enemy.damageTotal == 86, "level 2 period missing");
        type.setLevel(game, caster, ability, 3);
        tick(ability, game, caster, 22);
        tick(ability, game, caster, 22);
        tick(ability, game, caster, 23);
        check(enemy.hits == 10 && enemy.damageTotal == 92, "zero interval must be limited to one tick");
        ability.onRemove(game, caster);
        ability.onRemove(game, caster);
        check(game.liveCasterEffects == 0, "caster effect leaked or double-removed");
        System.out.println("PermanentImmolationTest PASS: real registry/alias/levels, range/target filtering, "
                + "periodic damage/source, death/revive, disable/remove, visual cleanup");
    }

    private static void tick(CAbilityPermanentImmolation ability, TestSimulation game, TestUnit caster, int tick) {
        game.tick = tick;
        ability.onTick(game, caster);
    }

    // Skip constructors that require a whole map/render environment; initialize only the state
    // needed by real CWorldCollision and CUnit.canBeTargetedBy. Damage is a recording boundary.
    private static <T> T allocate(Class<T> type) throws Exception {
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        Field field = unsafeType.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(unsafeType.getMethod("allocateInstance", Class.class).invoke(field.get(null), type));
    }

    private static void set(Class<?> owner, Object instance, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(instance, value);
    }

    private static TestUnit unit(TestSimulation game, int player, float x, boolean flying, boolean mechanical)
            throws Exception {
        TestUnit result = allocate(TestUnit.class);
        result.rawPosition(x, 0);
        result.rawLife(1000);
        set(CUnit.class, result, "playerIndex", player);
        set(CUnit.class, result, "classifications", mechanical ? EnumSet.of(CUnitClassification.MECHANICAL)
                : EnumSet.noneOf(CUnitClassification.class));
        set(CUnit.class, result, "targetedAs", EnumSet.of(flying ? CTargetType.AIR : CTargetType.GROUND));
        set(CUnit.class, result, "abilities", new ArrayList<>());
        set(CUnit.class, result, "stateNotifier",
                new com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStateListener.CUnitStateNotifier());
        result.setCollisionRectangle(new Rectangle(x - 0.001f, -0.001f, 0.002f, 0.002f));
        game.world.addUnit(result);
        return result;
    }

    public static final class TestUnit extends CUnit {
        int hits;
        float damageTotal;
        CUnit source;
        CAttackType lastAttackType;
        CDamageType lastDamageType;
        boolean lastIsAttack;

        private TestUnit() {
            super(0, 0, 0, 0, 0, War3ID.NONE, 0, 0, 0, 0, 0, 0, null);
        }

        void rawLife(float value) { this.life = value; }
        void rawPosition(float x, float y) { setX(x); setY(y); }
        @Override public MovementType getMovementType() { return MovementType.FOOT; }
        @Override public boolean isVisible(CSimulation game, int player) { return false; }
        @Override public boolean canReach(float x, float y, float range) {
            return Math.hypot(getX() - x, getY() - y) <= range;
        }
        @Override public float damage(CSimulation game, CUnit source, boolean attack, boolean ranged,
                CAttackType attackType, CDamageType damageType, String sound, float amount) {
            this.hits++;
            this.damageTotal += amount;
            this.source = source;
            this.lastAttackType = attackType;
            this.lastDamageType = damageType;
            this.lastIsAttack = attack;
            this.life -= amount;
            return amount;
        }
    }

    public static final class TestSimulation extends CSimulation {
        int tick;
        int liveCasterEffects;
        CWorldCollision world;
        List<CPlayer> players;

        private TestSimulation() {
            super(null, 0, null, null, null, null, null, null, null, null, null, null, null, null, null);
        }

        @Override public int getGameTurnTick() { return this.tick; }
        @Override public CWorldCollision getWorldCollision() { return this.world; }
        @Override public CPlayer getPlayer(int index) { return this.players.get(index); }
        @Override public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(CUnit unit, War3ID alias,
                CEffectType effectType, int index) {
            if (effectType != CEffectType.TARGET) return SimulationRenderComponentModel.DO_NOTHING;
            this.liveCasterEffects++;
            return new SimulationRenderComponentModel() {
                private boolean removed;
                @Override public void remove() {
                    check(!this.removed, "effect removed twice");
                    this.removed = true;
                    liveCasterEffects--;
                }
                @Override public void setHeight(float value) { }
            };
        }
    }
}
