import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.google.common.io.LittleEndianDataInputStream;

/**
 * Scenario planning helpers for a map, all read-only.
 * <ul>
 * <li>extract map output-file: copies the map script out for reading</li>
 * <li>near game map project x y [radius] [context]: what the script creates around a point</li>
 * <li>clearings game map project [minDistance]: open ground far from every created unit</li>
 * <li>ability game map project alias field...: object data fields for every level</li>
 * <li>extractfiles game map project output-directory path...: copies game data files out of the MPQs</li>
 * </ul>
 */
public class AllUnitsNeighborhood {
    private static final Pattern CREATED = Pattern.compile("CreateUnit\\s*\\(\\s*([^,]+?)\\s*,\\s*'([^']{4})'\\s*,\\s*([-0-9.eE]+)\\s*,\\s*([-0-9.eE]+)");
    private static final String[] LEVEL_FIELDS = { "Cost", "Cool", "Rng", "Area", "Cast", "Dur", "HeroDur", "DataA", "DataB",
            "DataC", "DataD", "DataE", "DataF", "DataG", "DataH", "targs", "UnitID", "BuffID", "EfctID" };

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
        case "extract":
            try (DataSource source = new StormDataSource(Path.of(args[1]).toAbsolutePath().toString());
                    InputStream in = source.getResourceAsStream("war3map.j")) {
                Files.write(Path.of(args[2]).toAbsolutePath(), in.readAllBytes(), StandardOpenOption.CREATE_NEW);
            }
            return;
        case "near":
            near(args);
            return;
        case "clearings":
            clearings(args);
            return;
        case "ability":
            ability(args);
            return;
        case "extractfiles":
            // extractfiles game map project output-directory path...: copies game data files out of the MPQs
            Path out = Path.of(args[4]).toAbsolutePath();
            Files.createDirectories(out);
            try (DataSource source = new CompoundDataSource(sources(args))) {
                for (int i = 5; i < args.length; i++) {
                    Path target = out.resolve(args[i].replace('\\', '/'));
                    Files.createDirectories(target.getParent());
                    try (InputStream in = source.getResourceAsStream(args[i])) {
                        if (in == null) {
                            System.out.println("MISSING (not in any data source): " + args[i]);
                            continue;
                        }
                        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                    System.out.println(target + " " + Files.size(target));
                }
            }
            return;
        default:
            throw new IllegalArgumentException("unknown mode " + args[0]);
        }
    }

    private static List<DataSource> sources(final String[] args) throws IOException {
        Path game = Path.of(args[1]).toAbsolutePath(), project = Path.of(args[3]).toAbsolutePath();
        List<DataSource> sources = new ArrayList<>();
        for (String name : List.of("war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq")) {
            sources.add(new StormDataSource(game.resolve(name).toString()));
        }
        sources.add(new FolderDataSource(project.resolve("resources")));
        sources.add(new StormDataSource(Path.of(args[2]).toAbsolutePath().toString()));
        return sources;
    }

    private static String script(final DataSource source) throws IOException {
        try (InputStream in = source.getResourceAsStream("war3map.j")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void near(final String[] args) throws Exception {
        float x = Float.parseFloat(args[4]), y = Float.parseFloat(args[5]);
        float radius = args.length > 6 ? Float.parseFloat(args[6]) : 800f;
        int context = args.length > 7 ? Integer.parseInt(args[7]) : 24;
        try (DataSource source = new CompoundDataSource(sources(args))) {
            Warcraft3MapRuntimeObjectData data = Warcraft3MapRuntimeObjectData.load(source, true);
            ObjectData units = data.getUnits();
            String[] lines = script(source).split("\\R");
            List<int[]> near = new ArrayList<>();
            int total = 0;
            for (int ln = 0; ln < lines.length; ln++) {
                Matcher m = CREATED.matcher(lines[ln]);
                if (!m.find()) {
                    continue;
                }
                total++;
                float ux = Float.parseFloat(m.group(3)), uy = Float.parseFloat(m.group(4));
                if (Math.hypot(ux - x, uy - y) <= radius) {
                    near.add(new int[] { ln, Math.round((float) Math.hypot(ux - x, uy - y)) });
                }
            }
            System.out.println("CreateUnit calls with literal coordinates: " + total + "; within " + radius + " of (" + x + ", " + y + "): " + near.size());
            for (int[] entry : near) {
                int ln = entry[0];
                Matcher m = CREATED.matcher(lines[ln]);
                m.find();
                String id = m.group(2);
                GameObject unit = units.get(id);
                System.out.println();
                System.out.printf("line %d: %s %s owner=%s (%s, %s) distance=%d", ln + 1, id,
                        unit == null ? "<missing unit object>" : unit.getName(), m.group(1), m.group(3), m.group(4), entry[1]);
                if (unit != null) {
                    System.out.printf(" | abilList=%s heroAbilList=%s", unit.getField("abilList"), unit.getField("heroAbilList"));
                }
                for (int k = 1; k <= context && ln + k < lines.length; k++) {
                    String text = lines[ln + k].trim();
                    if (CREATED.matcher(text).find()) {
                        break;
                    }
                    if (text.isEmpty() || text.equals("call SetUnitColor(u,ConvertPlayerColor(PickRandomCreep(-1)))")) {
                        continue;
                    }
                    System.out.println();
                    System.out.print("      " + text);
                }
            }
            System.out.println();
        }
    }

    private static void clearings(final String[] args) throws Exception {
        float minDistance = args.length > 4 ? Float.parseFloat(args[4]) : 900f;
        try (DataSource source = new CompoundDataSource(sources(args))) {
            War3MapW3e terrain;
            War3MapWpm pathing;
            try (LittleEndianDataInputStream in = new LittleEndianDataInputStream(source.getResourceAsStream("war3map.w3e"))) {
                terrain = new War3MapW3e(in);
            }
            try (LittleEndianDataInputStream in = new LittleEndianDataInputStream(source.getResourceAsStream("war3map.wpm"))) {
                pathing = new War3MapWpm(in);
            }
            PathingGrid grid = new PathingGrid(pathing, terrain.getCenterOffset());
            Corner[][] corners = terrain.getCorners();
            int[] size = terrain.getMapSize();
            float[] offset = terrain.getCenterOffset();
            System.out.printf("map size %dx%d tiles, center offset (%s, %s), world x %.0f..%.0f y %.0f..%.0f%n", size[0], size[1],
                    offset[0], offset[1], offset[0], offset[0] + size[0] * 128, offset[1], offset[1] + size[1] * 128);
            List<float[]> created = new ArrayList<>();
            for (String line : script(source).split("\\R")) {
                Matcher m = CREATED.matcher(line);
                if (m.find()) {
                    created.add(new float[] { Float.parseFloat(m.group(3)), Float.parseFloat(m.group(4)) });
                }
            }
            List<float[]> found = new ArrayList<>();
            for (float x = offset[0] + 512; x < offset[0] + size[0] * 128 - 512; x += 128) {
                for (float y = offset[1] + 512; y < offset[1] + size[1] * 128 - 512; y += 128) {
                    short flags = grid.getPathing(x, y);
                    if (!grid.isPathable(x, y, MovementType.FOOT)) {
                        continue;
                    }
                    float nearest = Float.MAX_VALUE;
                    for (float[] unit : created) {
                        nearest = Math.min(nearest, (float) Math.hypot(unit[0] - x, unit[1] - y));
                        if (nearest < minDistance) {
                            break;
                        }
                    }
                    if (nearest < minDistance) {
                        continue;
                    }
                    boolean spread = true;
                    for (float[] other : found) {
                        if (Math.hypot(other[0] - x, other[1] - y) < 1500) {
                            spread = false;
                            break;
                        }
                    }
                    if (!spread) {
                        continue;
                    }
                    Corner corner = corners[(int) ((y - offset[1]) / 128)][(int) ((x - offset[0]) / 128)];
                    found.add(new float[] { x, y, nearest, flags, corner.getGroundHeight(), corner.getLayerHeight() });
                    if (found.size() >= 8) {
                        break;
                    }
                }
            }
            System.out.println("Open ground at least " + minDistance + " from every created unit (cell walkable):");
            for (float[] c : found) {
                System.out.printf("(%.0f, %.0f) nearestUnit=%.0f pathing=0x%02x groundHeight=%.1f cliffLevel=%.0f%n", c[0], c[1], c[2],
                        (short) c[3], c[4], c[5]);
            }
        }
    }

    private static void ability(final String[] args) throws Exception {
        try (DataSource source = new CompoundDataSource(sources(args))) {
            ObjectData abilities = Warcraft3MapRuntimeObjectData.load(source, true).getAbilities();
            GameObject object = abilities.get(args[4]);
            if (object == null) {
                throw new IllegalArgumentException("no ability object " + args[4]);
            }
            System.out.printf("%s %s code=%s levels=%s%n", args[4], object.getName(), object.readSLKTag("code"), object.getField("levels"));
            for (String field : args.length > 5 ? Arrays.copyOfRange(args, 5, args.length) : LEVEL_FIELDS) {
                StringBuilder row = new StringBuilder();
                row.append(String.format("%-8s", field));
                for (int level = 1; level <= 5; level++) {
                    String value = object.getField(field + level);
                    row.append(String.format("%-14s", value.isEmpty() ? "-" : value));
                }
                System.out.println(row);
            }
        }
    }
}
