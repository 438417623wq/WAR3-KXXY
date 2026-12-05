import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderBolt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderClap;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.CAbilityPermanentImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.priestess.CAbilitySearingArrows;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityFrostArmor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Read-only, headless checks of actual merged scenario ability data. Argument: game directory. */
public final class ThreeScenarioAbilityTest {
    private static final String[] MAPS = {
            "Maps/Scenario/(4)WarChasers.w3m",
            "Maps/FrozenThrone/Scenario/(6)BlizzardTD.w3x",
            "Maps/FrozenThrone/Scenario/(12)WormWar.w3x"
    };

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        for (int index = 0; index < MAPS.length; index++) {
            List<DataSource> sources = new ArrayList<>();
            for (String archive : new String[] { "war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq" }) {
                sources.add(new StormDataSource(root.resolve(archive).toString()));
            }
            sources.add(new StormDataSource(root.resolve(MAPS[index]).toString()));
            try (DataSource source = new CompoundDataSource(sources)) {
                ObjectData objects = Warcraft3MapRuntimeObjectData.load(source, false).getAbilities();
                CAbilityData registry = new CAbilityData(objects, source);
                if (index == 0) {
                    verifyThunder(registry, objects, "AHtb", OrderIds.thunderbolt, true);
                    verifyThunder(registry, objects, "ACtb", OrderIds.creepthunderbolt, true);
                    verifyThunder(registry, objects, "AHtc", OrderIds.thunderclap, false);
                    verifyThunder(registry, objects, "ACtc", OrderIds.creepthunderclap, false);
                    verifyThunder(registry, objects, "ACt2", OrderIds.creepthunderclap, false);
                    verifyImmolation(registry, "ANpi", 10, 220, 1, "BNpi");
                    // Batch 1C gave these two codes real implementations, so the map aliases that inherit
                    // them must now resolve to those classes instead of staying unimplemented.
                    System.out.println("ACsa code=" + objects.get("ACsa").readSLKTag("code") + " ACfa code="
                            + objects.get("ACfa").readSLKTag("code"));
                    CAbility searing = registry.createAbility(War3ID.fromString("ACsa"), 150);
                    CAbility frost = registry.createAbility(War3ID.fromString("ACfa"), 151);
                    System.out.println("ACsa class=" + searing.getClass().getName() + " ACfa class="
                            + frost.getClass().getName());
                    check(searing instanceof CAbilitySearingArrows,
                            "searing arrows must be the real arrow ability, not cold arrows");
                    check(frost instanceof CAbilityFrostArmor,
                            "frost armor must be the real armor buff, not an armor-only passive");
                }
                else if (index == 1) {
                    check(objects.get("A00R").readSLKTag("code").equals("Apsh"), "phase shift parent changed");
                    check(objects.get("A022").readSLKTag("code").equals("Assk"), "hardened skin parent changed");
                    check(registry.getAbilityType(War3ID.fromString("A00R")) == null,
                            "phase shift must retain missing status until its behavior is implemented");
                    check(registry.getAbilityType(War3ID.fromString("A022")) == null,
                            "hardened skin must not be replaced by resistant skin");
                }
                else {
                    verifyImmolation(registry, "A003", 99999, 100, 0.1f, "B000");
                }
                System.out.println("PASS map ability data " + MAPS[index]);
            }
        }
        verifyCustomLevels();
        System.out.println("ThreeScenarioAbilityTest PASS: actual map aliases, spell data/orders, "
                + "ANpi/A003 data, custom level updates, unsupported mechanisms remain explicit");
    }

    private static void verifyThunder(CAbilityData registry, ObjectData objects, String alias, int order, boolean bolt)
            throws Exception {
        GameObject object = objects.get(alias);
        CAbility ability = registry.createAbility(War3ID.fromString(alias), 100);
        check(bolt ? ability instanceof CAbilityThunderBolt : ability instanceof CAbilityThunderClap,
                alias + " missing real thunder ability");
        CAbilitySpellBase spell = (CAbilitySpellBase) ability;
        check(spell.getAlias().toString().equals(alias), alias + " alias was replaced");
        check(spell.getCode().toString().equals(object.readSLKTag("code")), alias + " wrong code");
        check(spell.getBaseOrderId() == order, alias + " wrong cast order");
        check(spell.getManaCost() == object.getFieldAsInteger("Cost1", 0), alias + " mana from wrong object");
        check(spell.getDuration() == object.getFieldAsFloat("Dur1", 0), alias + " wrong duration");
        check(spell.getHeroDuration() == object.getFieldAsFloat("HeroDur1", 0), alias + " wrong hero duration");
        check(value(spell, "damage").equals(object.getFieldAsFloat("DataA1", 0)), alias + " wrong damage");
        if (bolt) {
            check(((CAbilityThunderBolt) spell).getBuffId().toString().equals(object.getField("BuffID1")),
                    alias + " wrong stun buff");
        }
        else {
            check(value(spell, "areaOfEffect").equals(object.getFieldAsFloat("Area1", 0)), alias + " wrong area");
            check(value(spell, "movementSpeedReductionPercent").equals(object.getFieldAsFloat("DataC1", 0)),
                    alias + " wrong movement slow");
            check(value(spell, "attackSpeedReductionPercent").equals(object.getFieldAsFloat("DataD1", 0)),
                    alias + " wrong attack slow");
        }
    }

    private static Object value(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static void verifyImmolation(CAbilityData registry, String alias, float damage, float area, float period,
            String buff) {
        CAbility ability = registry.createAbility(War3ID.fromString(alias), 200);
        check(ability instanceof CAbilityPermanentImmolation, alias + " must be permanent immolation");
        CAbilityPermanentImmolation burn = (CAbilityPermanentImmolation) ability;
        check(burn.getAlias().toString().equals(alias) && burn.getCode().toString().equals("ANpi"),
                alias + " alias/code lost");
        check(burn.getDamagePerInterval() == damage && burn.getAreaOfEffect() == area && burn.getDuration() == period,
                alias + " inherited or custom data not loaded");
        check(burn.getBuffId().toString().equals(buff), alias + " wrong custom buff");
    }

    private static void verifyCustomLevels() {
        DataTable objects = new DataTable(StringBundle.EMPTY);
        for (String code : new String[] { "ACtb", "ACtc" }) {
            String alias = code.equals("ACtb") ? "A0B1" : "A0C1";
            Element object = new Element(alias, objects);
            objects.put(alias, object);
            object.setField("code", code);
            object.setField("levels", "2");
            object.setField("DataA1", "11");
            object.setField("DataA2", "91");
            object.setField("Cost1", "5");
            object.setField("Cost2", "17");
            object.setField("Dur1", "1");
            object.setField("Dur2", "4");
            object.setField("HeroDur2", "2");
            object.setField("targs1", List.of("ground", "enemy"));
            object.setField("targs2", List.of("ground", "enemy"));
        }
        CAbilityData registry = new CAbilityData(objects, new CompoundDataSource(List.of()));
        for (String alias : new String[] { "A0B1", "A0C1" }) {
            CAbilityType<?> type = registry.getAbilityType(War3ID.fromString(alias));
            check(type.getLevelCount() == 2, "custom level count lost");
            CAbilitySpellBase spell = (CAbilitySpellBase) type.createAbility(300);
            type.setLevel(null, null, spell, 2);
            check(spell.getLevel() == 2 && spell.getManaCost() == 17 && spell.getDuration() == 4
                    && spell.getHeroDuration() == 2, "custom level data not updated");
            if (spell instanceof CAbilityThunderBolt) {
                check(((CAbilityThunderBolt) spell).getDamage() == 91, "custom bolt damage not updated");
            }
            check(spell.getAlias().toString().equals(alias), "leveling changed alias");
        }
    }
}
