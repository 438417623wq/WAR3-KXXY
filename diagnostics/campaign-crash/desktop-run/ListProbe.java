import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;

import mpq.ArchivedFile;
import mpq.ArchivedFileExtractor;
import mpq.ArchivedFileStream;
import mpq.HashLookup;
import mpq.MPQArchive;

/** Reads the (listfile) of one MPQ with the same code path as MpqDataSource. */
public class ListProbe {
	public static void main(final String[] args) throws Exception {
		for (final String path : args) {
			final FileChannel channel = FileChannel.open(Paths.get(path), StandardOpenOption.READ);
			final MPQArchive archive = new MPQArchive(channel);
			final ArchivedFile listfile = archive.lookupHash2(new HashLookup("(listfile)"));
			System.out.println(path + " size=" + listfile.fileSize + " comp=" + listfile.compressedSize + " shift=" + listfile.blockShift);
			final ArchivedFileStream stream = new ArchivedFileStream(channel, new ArchivedFileExtractor(), listfile);
			final InputStream in = Channels.newInputStream(stream);
			final Set<String> lines = new HashSet<>();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in))) {
				String line;
				while ((line = reader.readLine()) != null) {
					lines.add(line);
				}
			}
			System.out.println(path + " LINES=" + lines.size());
			channel.close();
		}
	}
}
