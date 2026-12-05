import java.io.*;
import java.lang.reflect.Proxy;
import java.util.*;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.ImageUtils.AnyExtensionImage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapPreviewLoader;

/** Exercises missing and corrupt custom covers without creating GL textures. */
public final class MapPreviewLoaderTest {
    private static int checks;
    private static int opened, closed;
    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
    private static byte[] tga(int red, int green, int blue) {
        byte[] data = new byte[18 + 2 * 2 * 3];
        data[2] = 2; data[12] = 2; data[14] = 2; data[16] = 24;
        for (int i = 18; i < data.length; i += 3) {
            data[i] = (byte) blue; data[i + 1] = (byte) green; data[i + 2] = (byte) red;
        }
        return data;
    }
    private static DataSource source(Map<String, byte[]> files, boolean brokenCover) {
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, (proxy, method, args) -> {
                    String name = args != null && args.length > 0 ? String.valueOf(args[0]) : "";
                    switch (method.getName()) {
                    case "has": return files.containsKey(name);
                    case "getResourceAsStream":
                        if (brokenCover && name.startsWith("war3mapPreview")) throw new IOException("damaged cover");
                        byte[] data = files.get(name);
                        if (data == null) return null;
                        opened++;
                        return new ByteArrayInputStream(data) {
                            @Override public void close() throws IOException { closed++; super.close(); }
                        };
                    case "close": return null;
                    default: throw new AssertionError("Unexpected read: " + method);
                    }
                });
    }
    private static void pixel(Map<String, byte[]> files, boolean broken, int expected, String label) {
        AnyExtensionImage image = MapPreviewLoader.loadImage(source(files, broken));
        check(image != null, label + " selected real artwork");
        check(image.getImageData().getWidth() == 2, label + " not a 1px placeholder");
        check((image.getImageData().getRGB(0, 0) & 0xFFFFFF) == expected, label + " correct artwork");
    }
    public static void main(String[] args) throws Exception {
        pixel(Map.of("war3mapMap.tga", tga(10, 20, 30)), false, 0x0A141E, "no custom cover");
        pixel(Map.of("war3mapPreview.tga", tga(50, 60, 70), "war3mapMap.tga", tga(10, 20, 30)),
                false, 0x323C46, "custom cover priority");
        pixel(Map.of("war3mapPreview.blp", new byte[] {1, 2, 3}, "war3mapMap.tga", tga(10, 20, 30)),
                false, 0x0A141E, "undecodable cover");
        pixel(Map.of("war3mapPreview.blp", new byte[] {1}, "war3mapMap.tga", tga(10, 20, 30)),
                true, 0x0A141E, "cover IO failure");
        check(MapPreviewLoader.loadImage(source(Map.of(), false)) == null, "missing artwork requests unknown-map icon");
        check(MapPreviewLoader.loadImage(source(Map.of("war3mapMap.blp", new byte[] {1}), false)) == null,
                "damaged minimap requests unknown-map icon");
        check(opened == closed, "all artwork streams closed");
        System.out.println("PASS MapPreviewLoaderTest: " + checks + " assertions");
    }
}
