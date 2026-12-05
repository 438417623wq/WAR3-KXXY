import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStateListener.CUnitStateNotifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.CAbilityPermanentImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** Headless regression using real CUnit.resurrect, collision, positioning, and population accounting. */
public final class HeroReviveTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        for (int phase = 0; phase < 5; phase++) {
            for (boolean eyecandy : new boolean[] { false, true }) {
                verify(phase, eyecandy);
            }
        }
        System.out.println("HeroReviveTest PASS: immediate death/corpse/bones/hidden/false-death, "
                + "collision and position, hero/skill/item identity, food/resources, eyecandy, rejection paths");
    }

    private static void verify(int phase, boolean eyecandy) throws Exception {
        TestSimulation game = allocate(TestSimulation.class);
        Rectangle bounds = new Rectangle(-1024, -1024, 2048, 2048);
        game.world = new CWorldCollision(bounds, 16);
        War3MapWpm wpm = new War3MapWpm(null);
        wpm.getSize()[0] = 64;
        wpm.getSize()[1] = 64;
        wpm.setPathing(new short[4096]);
        game.regions = new CRegionManager(bounds, new PathingGrid(wpm, new float[] { -1024, -1024 }));
        game.player = new CPlayer(new CRace(1), new float[2], new War3MapConfigPlayer(0), null);
        game.player.setGold(77);
        game.player.setLumber(88);
        game.units = new ArrayList<>();
        game.constants = allocate(CGameplayConstants.class);
        set(CGameplayConstants.class, game.constants, "heroReviveLifeFactor", 0.5f);
        set(CGameplayConstants.class, game.constants, "heroReviveManaFactor", 0.25f);
        set(CGameplayConstants.class, game.constants, "heroReviveManaStart", 1f);

        CUnitType type = allocate(CUnitType.class);
        set(CUnitType.class, type, "typeId", War3ID.fromString("U000"));
        set(CUnitType.class, type, "hero", true);
        set(CUnitType.class, type, "movementType", MovementType.FOOT);
        set(CUnitType.class, type, "collisionSize", 8f);
        set(CUnitType.class, type, "manaInitial", 100);
        set(CUnitType.class, type, "foodUsed", 5);
        set(CUnitType.class, type, "foodMade", 1);

        CUnit hero = allocate(CUnit.class);
        set(CUnit.class, hero, "unitType", type);
        set(CUnit.class, hero, "typeId", War3ID.fromString("U000"));
        set(CUnit.class, hero, "maximumLife", 1000);
        set(CUnit.class, hero, "maximumMana", 200);
        set(CUnit.class, hero, "stateNotifier", new CUnitStateNotifier());
        set(CUnit.class, hero, "pathingDisabled", true);
        set(CUnit.class, hero, "containingRegions", new LinkedHashSet<>());
        set(CUnit.class, hero, "priorContainingRegions", new LinkedHashSet<>());
        set(CUnit.class, hero, "buildQueue", new War3ID[0]);
        set(CUnit.class, hero, "buildQueueTypes", new CUnit.QueueItemType[0]);
        set(CUnit.class, hero, "unitAnimationListener", Proxy.newProxyInstance(
                HeroReviveTest.class.getClassLoader(), new Class<?>[] { CUnitAnimationListener.class },
                (proxy, method, values) -> {
                    if (method.getName().equals("playAnimation")) game.animations++;
                    if (method.getReturnType() == boolean.class) return false;
                    return null;
                }));
        set(CWidget.class, hero, "life", 0f);
        set(CUnit.class, hero, "corpse", phase == 1 || phase == 2 || phase == 3);
        set(CUnit.class, hero, "boneCorpse", phase == 2 || phase == 3);
        set(CUnit.class, hero, "deathTurnTick", 123);
        set(CUnit.class, hero, "hidden", phase == 3);
        set(CUnit.class, hero, "falseDeath", phase == 4);
        set(CUnit.class, hero, "explodesOnDeath", true);
        set(CUnit.class, hero, "explodesOnDeathBuffId", War3ID.fromString("B000"));

        CAbilityHero heroData = new CAbilityHero(10, List.of(War3ID.fromString("A003")));
        heroData.setXp(1234);
        heroData.setSkillPoints(4);
        heroData.setAwaitingRevive(phase == 3);
        set(CAbilityHero.class, heroData, "heroLevel", 7);
        CAbilityPermanentImmolation skill = new CAbilityPermanentImmolation(11, War3ID.fromString("A003"));
        skill.setLevel(null, null, 2);
        CAbilityInventory inventory = new CAbilityInventory(12, War3ID.fromString("AInv"),
                War3ID.fromString("AInv"), true, true, true, false, 6);
        CItem item = allocate(CItem.class);
        ((CItem[]) get(CAbilityInventory.class, inventory, "itemsHeld"))[0] = item;
        List<CAbility> abilities = new ArrayList<>(List.of(heroData, skill, inventory));
        set(CUnit.class, hero, "abilities", abilities);
        game.units.add(hero);
        if (phase != 1) game.world.addUnit(hero);

        check(!CAbilityHero.reviveHero(game, null, 160, 96, eyecandy), "null accepted");
        set(CUnit.class, hero, "removed", true);
        check(!CAbilityHero.reviveHero(game, hero, 160, 96, eyecandy), "removed accepted");
        set(CUnit.class, hero, "removed", false);
        abilities.remove(heroData);
        check(!CAbilityHero.reviveHero(game, hero, 160, 96, eyecandy), "nonhero accepted");
        abilities.add(0, heroData);
        check(CAbilityHero.reviveHero(game, hero, 160, 96, eyecandy), "dead hero rejected phase " + phase);
        check(!hero.isDead() && !hero.isCorpse() && !hero.isBoneCorpse() && !hero.isHidden()
                && !hero.isFalseDeath(), "death phase flags retained");
        check((int) get(CUnit.class, hero, "deathTurnTick") == 0 && !hero.isExplodesOnDeath(),
                "death clock/explosion retained");
        check(!heroData.isAwaitingRevive() && !heroData.isReviving(), "hero revive flags retained");
        check(hero.getLife() == 500 && hero.getMana() == 150, "revive life/mana constants ignored");
        check(hero.getX() == 160 && hero.getY() == 96, "revive position ignored");
        check(hero.getAbilities() == abilities && hero.getHeroData() == heroData
                && hero.getInventoryData() == inventory && inventory.getItemInSlot(0) == item,
                "unit abilities or inventory replaced");
        check(heroData.getHeroLevel() == 7 && heroData.getXp() == 1234 && heroData.getSkillPoints() == 4
                && skill.getLevel() == 2, "hero/skill progress reset");
        check(game.player.getGold() == 77 && game.player.getLumber() == 88, "script revival charged resources");
        check(game.player.getFoodUsed() == 5 && game.player.getFoodCap() == 1, "population not restored");
        check(game.effects == (eyecandy ? 1 : 0) && game.removedEffects == game.effects,
                "eyecandy flag ignored or effect not released");
        check(game.typeRefreshes == 1 && game.animations == 1 && game.repositions == 1,
                "revived render/animation state not reset");
        int[] live = { 0 }, dead = { 0 }, old = { 0 };
        game.world.enumUnitsInRect(new Rectangle(140, 80, 40, 40), unit -> { if (unit == hero) live[0]++; return false; });
        game.world.enumCorpsesInRect(bounds, unit -> { if (unit == hero) dead[0]++; return false; });
        game.world.enumUnitsInRect(new Rectangle(-20, -20, 40, 40), unit -> { if (unit == hero) old[0]++; return false; });
        check(live[0] == 1 && dead[0] == 0 && old[0] == 0, "stale or duplicate collision registration");
        check(!CAbilityHero.reviveHero(game, hero, 0, 0, true), "alive hero accepted");
        check(game.player.getFoodUsed() == 5 && game.player.getFoodCap() == 1 && hero.getX() == 160,
                "rejected revival changed population/position");
    }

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

    private static Object get(Class<?> owner, Object instance, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(instance);
    }

    public static final class TestSimulation extends CSimulation {
        CWorldCollision world;
        CRegionManager regions;
        CPlayer player;
        CGameplayConstants constants;
        List<CUnit> units;
        int effects, removedEffects, typeRefreshes, animations, repositions;
        private TestSimulation() {
            super(null, 0, null, null, null, null, null, null, null, null, null, null, null, null, null);
        }
        @Override public CWorldCollision getWorldCollision() { return this.world; }
        @Override public CRegionManager getRegionManager() { return this.regions; }
        @Override public CPlayer getPlayer(int index) { return this.player; }
        @Override public List<CUnit> getUnits() { return this.units; }
        @Override public CGameplayConstants getGameplayConstants() { return this.constants; }
        @Override public void unitUpdatedType(CUnit unit, War3ID id) { this.typeRefreshes++; }
        @Override public void unitRepositioned(CUnit unit) { this.repositions++; }
        @Override public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(CUnit unit, War3ID alias,
                CEffectType effectType, int index) {
            check(alias.toString().equals("Arev") && effectType == CEffectType.TARGET && index == 0,
                    "wrong revival effect");
            this.effects++;
            return new SimulationRenderComponentModel() {
                @Override public void remove() { removedEffects++; }
                @Override public void setHeight(float value) { }
            };
        }
    }
}
