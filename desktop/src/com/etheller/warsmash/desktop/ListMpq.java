package com.etheller.warsmash.desktop;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.EnumSet;

import com.etheller.warsmash.datasources.MpqDataSource;

public class ListMpq {
	public static void main(final String[] args) throws Exception {
		for (final String path : args) {
			System.out.println("=== " + path);
			SeekableByteChannel sbc = null;
			try {
				sbc = Files.newByteChannel(Paths.get(path), EnumSet.of(StandardOpenOption.READ));
				final MpqDataSource ds = new MpqDataSource(new mpq.MPQArchive(sbc), sbc);
				final Collection<String> list = ds.getListfile();
				System.out.println("  listfile entries=" + (list == null ? "null" : list.size()));
				try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(ds.getFile("(listfile)").toPath()), "UTF-8"))) {
					int n = 0;
					String line;
					while ((line = reader.readLine()) != null) {
						n++;
						if (n <= 3) {
							System.out.println("  " + line);
						}
					}
					System.out.println("  raw listfile lines=" + n);
				}
			}
			catch (final Exception e) {
				System.out.println("  FAILED: " + e);
			}
			finally {
				if (sbc != null) {
					sbc.close();
				}
			}
		}
	}
}
