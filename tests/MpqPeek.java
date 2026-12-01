import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.EnumSet;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.MpqDataSource;

import mpq.MPQArchive;

/**
 * Read-only helper over the pure-Java MPQ backend.
 * Usage: MpqPeek &lt;archive&gt; &lt;entry&gt; [outputFile]
 * Without outputFile the entry is printed to stdout (capped).
 */
public class MpqPeek {
	public static void main(final String[] args) throws Exception {
		final String mpqPath = args[0];
		final String entry = args[1];
		final SeekableByteChannel sbc = Files.newByteChannel(Paths.get(mpqPath),
				EnumSet.of(StandardOpenOption.READ));
		final DataSource ds = new MpqDataSource(new MPQArchive(sbc), sbc);
		System.out.println("has(" + entry + ")=" + ds.has(entry));
		if (!ds.has(entry)) {
			System.out.println("NOT_FOUND");
			return;
		}
		try (InputStream in = ds.getResourceAsStream(entry)) {
			final ByteArrayOutputStream out = new ByteArrayOutputStream();
			final byte[] buf = new byte[16384];
			int n;
			while ((n = in.read(buf)) > 0) {
				out.write(buf, 0, n);
			}
			final byte[] data = out.toByteArray();
			System.out.println("size=" + data.length);
			if (args.length > 2) {
				try (FileOutputStream fos = new FileOutputStream(args[2])) {
					fos.write(data);
				}
				System.out.println("written=" + args[2]);
			}
			else {
				System.out.println(new String(data, "UTF-8"));
			}
		}
	}
}
