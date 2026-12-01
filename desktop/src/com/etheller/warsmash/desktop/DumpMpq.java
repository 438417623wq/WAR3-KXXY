package com.etheller.warsmash.desktop;

import java.io.File;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;

import com.etheller.warsmash.datasources.MpqDataSource;

public class DumpMpq {
	public static void main(final String[] args) throws Exception {
		final String mpqPath = args[0];
		final String contains = args[1].toLowerCase(Locale.ROOT);
		final Path outDir = Paths.get(args[2]);
		Files.createDirectories(outDir);
		final SeekableByteChannel sbc = Files.newByteChannel(Paths.get(mpqPath), EnumSet.of(StandardOpenOption.READ));
		final MpqDataSource ds = new MpqDataSource(new mpq.MPQArchive(sbc), sbc);
		final Collection<String> list = ds.getListfile();
		int dumped = 0;
		int matched = 0;
		for (final String entry : list) {
			if (!entry.toLowerCase(Locale.ROOT).contains(contains)) {
				continue;
			}
			matched++;
			try {
				final File f = ds.getFile(entry);
				if (f != null) {
					final Path target = outDir.resolve(entry.replace('\\', '/'));
					Files.createDirectories(target.getParent());
					Files.copy(f.toPath(), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
					dumped++;
				}
			}
			catch (final Exception e) {
				System.out.println("skip " + entry + " : " + e);
			}
		}
		System.out.println("matched=" + matched + " dumped=" + dumped);
		sbc.close();
	}
}
