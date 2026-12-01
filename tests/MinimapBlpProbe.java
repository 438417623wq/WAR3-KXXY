import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.EnumSet;

import javax.imageio.ImageIO;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.MpqDataSource;

import mpq.MPQArchive;

/**
 * Decodes a BLP from a map (through the same javax.imageio SPI the game uses on desktop) and writes a PNG plus
 * channel statistics, so "the minimap is black" can be attributed to decoding or to the UI layer.
 */
public class MinimapBlpProbe {
	public static void main(final String[] args) throws Exception {
		final String mapPath = args[0];
		final String entry = args.length > 1 ? args[1] : "war3mapMap.blp";
		final String outPng = args.length > 2 ? args[2] : "minimap-decode.png";
		final SeekableByteChannel sbc = Files.newByteChannel(Paths.get(mapPath),
				EnumSet.of(StandardOpenOption.READ));
		final DataSource ds = new MpqDataSource(new MPQArchive(sbc), sbc);
		System.out.println("has(" + entry + ")=" + ds.has(entry));
		final ByteArrayOutputStream raw = new ByteArrayOutputStream();
		try (InputStream in = ds.getResourceAsStream(entry)) {
			final byte[] buf = new byte[16384];
			int n;
			while ((n = in.read(buf)) > 0) {
				raw.write(buf, 0, n);
			}
		}
		final byte[] data = raw.toByteArray();
		System.out.println("blpBytes=" + data.length);

		final BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
		if (image == null) {
			System.out.println("ImageIO.read returned null (no BLP reader registered)");
			return;
		}
		final int w = image.getWidth();
		final int h = image.getHeight();
		long sumR = 0;
		long sumG = 0;
		long sumB = 0;
		int minLum = 255;
		int maxLum = 0;
		int colored = 0;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				final int rgb = image.getRGB(x, y);
				final int r = (rgb >> 16) & 0xFF;
				final int g = (rgb >> 8) & 0xFF;
				final int b = rgb & 0xFF;
				sumR += r;
				sumG += g;
				sumB += b;
				final int lum = (r + g + b) / 3;
				minLum = Math.min(minLum, lum);
				maxLum = Math.max(maxLum, lum);
				if ((r > 40) || (g > 40) || (b > 40)) {
					colored++;
				}
			}
		}
		final int pixels = w * h;
		System.out.printf("size=%dx%d meanRGB=(%.1f,%.1f,%.1f) minLum=%d maxLum=%d brightPixels=%.2f%%%n", w, h,
				sumR / (double) pixels, sumG / (double) pixels, sumB / (double) pixels, minLum, maxLum,
				100.0 * colored / pixels);
		ImageIO.write(image, "png", new File(outPng));
		System.out.println("wrote " + outPng);
	}
}
