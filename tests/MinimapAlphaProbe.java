import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.EnumSet;
import java.nio.file.StandardOpenOption;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.util.ImageUtils;

import mpq.MPQArchive;

/**
 * Read-only diagnostic: decode war3mapMap.blp through exactly the path the UI uses
 * (ImageUtils.getAnyExtensionImageFixRGB -> ImageIO) and report the raw ARGB stats,
 * so we can tell whether the minimap thumbnail is being drawn fully transparent.
 */
public class MinimapAlphaProbe {
	public static void main(final String[] args) throws Exception {
		final String mpqPath = args[0];
		final String entry = args.length > 1 ? args[1] : "war3mapMap.blp";
		final SeekableByteChannel sbc = Files.newByteChannel(Paths.get(mpqPath),
				EnumSet.of(StandardOpenOption.READ));
		final DataSource ds = new MpqDataSource(new MPQArchive(sbc), sbc);
		System.out.println("[Probe] has(" + entry + ")=" + ds.has(entry));

		final ImageUtils.AnyExtensionImage info = ImageUtils.getAnyExtensionImageFixRGB(ds, entry, "texture");
		final BufferedImage raw = info.getImageData();
		final BufferedImage img = info.getRGBCorrectImageData();
		System.out.println("[Probe] needsSRGBFix=" + info.isNeedsSRGBFix());
		System.out.println("[Probe] rawType=" + raw.getType() + " rawHasAlpha=" + raw.getColorModel().hasAlpha());
		System.out.println("[Probe] imgType=" + img.getType() + " imgHasAlpha=" + img.getColorModel().hasAlpha()
				+ " size=" + img.getWidth() + "x" + img.getHeight());

		final int w = img.getWidth(), h = img.getHeight();
		long aSum = 0, aMin = 255, aMax = 0, transparent = 0, opaque = 0;
		long rSum = 0, gSum = 0, bSum = 0;
		int sampleR = -1, sampleG = -1, sampleB = -1, sampleA = -1;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				final int p = img.getRGB(x, y);
				final int a = (p >>> 24) & 0xFF;
				aSum += a;
				if (a < aMin) aMin = a;
				if (a > aMax) aMax = a;
				if (a == 0) transparent++;
				if (a == 255) opaque++;
				rSum += (p >>> 16) & 0xFF;
				gSum += (p >>> 8) & 0xFF;
				bSum += p & 0xFF;
				if (x == w / 2 && y == h / 2) {
					sampleA = a;
					sampleR = (p >>> 16) & 0xFF;
					sampleG = (p >>> 8) & 0xFF;
					sampleB = p & 0xFF;
				}
			}
		}
		final long n = (long) w * h;
		System.out.printf("[Probe] alpha mean=%.1f min=%d max=%d transparent=%d opaque=%d%n", aSum / (double) n,
				aMin, aMax, transparent, opaque);
		System.out.printf("[Probe] rgb mean=(%.1f,%.1f,%.1f)%n", rSum / (double) n, gSum / (double) n,
				bSum / (double) n);
		System.out.println("[Probe] center rgba=(" + sampleR + "," + sampleG + "," + sampleB + "," + sampleA + ")");

		// What the engine packs into the Pixmap (see ImageUtils.getTexture)
		final int packed = (img.getRGB(w / 2, h / 2) << 8) | (img.getRGB(w / 2, h / 2) >>> 24);
		System.out.println("[Probe] packedRGBA8888@center=0x" + Integer.toHexString(packed));

		try (InputStream s = ds.getResourceAsStream(entry)) {
			System.out.println("[Probe] streamNull=" + (s == null));
		}
	}
}
