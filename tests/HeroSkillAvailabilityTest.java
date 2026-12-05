import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/** Registry provenance and hero learning checks without GL or map modifications. */
public final class HeroSkillAvailabilityTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        DataTable data = new DataTable(StringBundle.EMPTY);
        object(data, "A000", "AHtb");
        object(data, "A001", "ZZZZ");
        object(data, "A002", "AHfs");
        CAbilityData registry;
        try (CompoundDataSource source = new CompoundDataSource(List.of(new FolderDataSource(Path.of(args[0]))))) {
            registry = new CAbilityData(data, source);
        }
        check(registry.getImplementationSource(War3ID.fromString("A000")).equals("java"), "Java source lost");
        check(registry.getImplementationSource(War3ID.fromString("A002")).equals("ability-builder"),
                "JSON override source not tracked");
        check(registry.getImplementationSource(War3ID.fromString("A001")).equals("missing-code"),
                "missing behavior misclassified");
        check(registry.getImplementationSource(War3ID.fromString("A003")).equals("missing-object"),
                "missing object misclassified");

        TestSimulation game = allocate(TestSimulation.class);
        game.registry = registry;
        TestUnit unit = allocate(TestUnit.class);
        CAbilityHero hero = new CAbilityHero(1, List.of(War3ID.fromString("A000"),
                War3ID.fromString("A001"), War3ID.fromString("A003")));
        set(CAbilityHero.class, hero, "heroLevel", 1);
        check(canLearn(hero, game, unit, "A000"), "implemented level-one skill rejected");
        check(!canLearn(hero, game, unit, "A001"), "unimplemented skill advertised as learnable");
        check(!canLearn(hero, game, unit, "A003"), "absent skill object advertised as learnable");
        hero.selectHeroSkill(game, unit, War3ID.fromString("A001"));
        hero.selectHeroSkill(game, unit, War3ID.fromString("A003"));
        check(hero.getSkillPoints() == 1, "failed learning consumed skill points");
        unit.level = 1;
        check(!canLearn(hero, game, unit, "A000"), "hero-level requirement bypassed");
        set(CAbilityHero.class, hero, "heroLevel", 3);
        check(canLearn(hero, game, unit, "A000"), "eligible second skill level rejected");
        unit.level = 3;
        set(CAbilityHero.class, hero, "heroLevel", 10);
        check(!canLearn(hero, game, unit, "A000"), "maximum skill level bypassed");
        unit.level = 0;
        hero.setSkillPoints(0);
        check(!canLearn(hero, game, unit, "A000"), "zero skill points accepted");
        System.out.println("HeroSkillAvailabilityTest PASS: implementation sources, unsupported and absent skills, "
                + "point preservation, hero-level requirements and maximum levels");
    }

    private static void object(DataTable data, String alias, String code) {
        Element value = new Element(alias, data);
        data.put(alias, value);
        value.setField("code", code);
        value.setField("levels", "3");
        value.setField("reqLevel", "1");
        value.setField("levelSkip", "2");
        for (int level = 1; level <= 3; level++) {
            value.setField("targs" + level, List.of("ground", "enemy"));
            value.setField("BuffID" + level, "BHtb");
        }
    }

    private static boolean canLearn(CAbilityHero hero, CSimulation game, CUnit unit, String skill) {
        BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE;
        hero.checkCanUse(game, unit, War3ID.fromString(skill).getValue(), receiver);
        return receiver.isOk();
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        Field singleton = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) singleton.get(null)).allocateInstance(type));
    }

    private static void set(Class<?> owner, Object instance, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(instance, value);
    }

    public static final class TestSimulation extends CSimulation {
        CAbilityData registry;
        private TestSimulation() { super(null, 0, null, null, null, null, null, null, null, null, null, null, null, null, null); }
        @Override public CAbilityData getAbilityData() { return this.registry; }
    }

    public static final class TestUnit extends CUnit {
        int level;
        private TestUnit() { super(0, 0, 0, 0, 0, War3ID.NONE, 0, 0, 0, 0, 0, 0, null); }
        @Override public int getAbilityLevel(War3ID alias) { return this.level; }
    }
}
