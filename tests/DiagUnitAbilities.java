import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.StormDataSource;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;

/** Prints the map's own ability lists for the heroes batch 1B needs, straight from the object data. */
public final class DiagUnitAbilities {
    public static void main(String[] args) throws Exception {
        List<DataSource> sources = new ArrayList<>();
        for (String file : new String[] { "war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq" }) {
            sources.add(new StormDataSource(java.nio.file.Path.of(args[0]).resolve(file).toString()));
        }
        try (DataSource source = new CompoundDataSource(sources)) {
            ObjectData units = Warcraft3MapRuntimeObjectData.load(source, false).getUnits();
            for (String code : new String[] { "Nalc", "Nplh", "Nmag", "Ewar", "Ewrd", "Ekee", "Edem" }) {
                GameObject unit = units.get(code);
                if (unit == null) {
                    System.out.println(code + " MISSING");
                    continue;
                }
                System.out.println(code + " heroAbilList=" + unit.getFieldAsList("heroAbilList")
                        + " abilList=" + unit.getFieldAsList("abilList")
                        + " range=" + unit.getFieldAsFloat("rangeN1", 0)
                        + " acquire=" + unit.getFieldAsFloat("acquire", 0)
                        + " hp=" + unit.getFieldAsFloat("HP", 0)
                        + " regen=" + unit.getFieldAsFloat("regenHP", 0)
                        + " type=" + unit.getFieldAsString("type", 0)
                        + " isBldg=" + unit.getFieldAsString("isbldg", 0)
                        + " class=" + unit.getFieldAsList("type")
                        + " targType=" + unit.getFieldAsList("targType"));
            }
            ObjectData abilities = Warcraft3MapRuntimeObjectData.load(source, false).getAbilities();
            for (String code : new String[] { "ANab", "ANhs", "ANht", "AEfk" }) {
                GameObject ability = abilities.get(code);
                if (ability == null) {
                    System.out.println("ABILITY " + code + " MISSING");
                    continue;
                }
                for (int level = 1; level <= 3; level++) {
                    System.out.println("ABILITY " + code + " lvl" + level
                            + " Dur=" + ability.getFieldAsFloat("Dur" + level, 0)
                            + " HeroDur=" + ability.getFieldAsFloat("HeroDur" + level, 0)
                            + " Area=" + ability.getFieldAsFloat("Area" + level, 0)
                            + " DataA=" + ability.getFieldAsFloat("DataA" + level, 0)
                            + " DataB=" + ability.getFieldAsFloat("DataB" + level, 0)
                            + " DataC=" + ability.getFieldAsFloat("DataC" + level, 0)
                            + " DataD=" + ability.getFieldAsFloat("DataD" + level, 0)
                            + " DataE=" + ability.getFieldAsFloat("DataE" + level, 0)
                            + " DataF=" + ability.getFieldAsFloat("DataF" + level, 0)
                            + " BuffID=" + ability.getFieldAsList("BuffID" + level)
                            + " targs=" + ability.getFieldAsList("targs" + level)
                            + " Cool=" + ability.getFieldAsFloat("Cool" + level, 0)
                            + " Cost=" + ability.getFieldAsInteger("Cost" + level, 0)
                            + " Rng=" + ability.getFieldAsFloat("Rng" + level, 0));
                }
            }
        }
    }
}
