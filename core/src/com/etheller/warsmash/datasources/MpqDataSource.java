package com.etheller.warsmash.datasources;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import com.etheller.warsmash.util.SharedChannelView;

import mpq.ArchivedFile;
import mpq.ArchivedFileExtractor;
import mpq.ArchivedFileStream;
import mpq.HashLookup;
import mpq.MPQArchive;
import mpq.MPQException;

public class MpqDataSource implements DataSource {

	private final MPQArchive archive;
	private final SeekableByteChannel inputChannel;
	private final String archiveName;
	private volatile Collection<String> cachedListfile;
	private volatile boolean listfileResolved;

	public MpqDataSource(final MPQArchive archive, final SeekableByteChannel inputChannel) {
		this(archive, inputChannel, inputChannel.toString());
	}

	public MpqDataSource(final MPQArchive archive, final SeekableByteChannel inputChannel, final String archiveName) {
		this.archive = archive;
		this.inputChannel = inputChannel;
		this.archiveName = archiveName;
	}

	// A decoder's scratch buffers and the archive cursor must not be shared by streams.
	private ArchivedFileStream openStream(final ArchivedFile file) {
		return new ArchivedFileStream(new SharedChannelView(this.inputChannel), new ArchivedFileExtractor(), file);
	}

	public MPQArchive getArchive() {
		return this.archive;
	}

	public SeekableByteChannel getInputChannel() {
		return this.inputChannel;
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) throws IOException {
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(new HashLookup(filepath.replace('/', '\\')));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		final ArchivedFileStream stream = openStream(file);
		final InputStream newInputStream = Channels.newInputStream(stream);
		return newInputStream;
	}

	@Override
	public ByteBuffer read(final String path) throws IOException {
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(new HashLookup(path.replace('/', '\\')));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		try (final ArchivedFileStream stream = openStream(file)) {
			final long size = stream.size();
			final ByteBuffer buffer = ByteBuffer.allocate((int) size);
			stream.read(buffer);
			return buffer;
		}
	}

	@Override
	public File getFile(final String filepath) throws IOException {
		// TODO Auto-generated method stub
		// System.out.println("getting it from the outside: " +
		// filepath);
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(new HashLookup(filepath.replace('/', '\\')));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		final ArchivedFileStream stream = openStream(file);
		final InputStream newInputStream = Channels.newInputStream(stream);
		String tmpdir = System.getProperty("java.io.tmpdir");
		if (!tmpdir.endsWith(File.separator)) {
			tmpdir += File.separator;
		}
		final String tempDir = tmpdir + "RMSExtract/";
		final File tempProduct = new File(tempDir + filepath.replace('\\', File.separatorChar));
		tempProduct.delete();
		tempProduct.getParentFile().mkdirs();
		try (InputStream input = newInputStream) {
			Files.copy(input, tempProduct.toPath());
		}
		tempProduct.deleteOnExit();
		return tempProduct;
	}

	@Override
	public File getDirectory(final String filepath) throws IOException {
		return null;
	}

	@Override
	public boolean has(final String filepath) {
		try {
			this.archive.lookupPath(filepath.replace('/', '\\'));
			return true;
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return false;
			}
			else {
				throw new RuntimeException(exc);
			}
		}
	}

	@Override
	public Collection<String> getListfile() {
		// (listfile) may be stored in a sector the java backend cannot inflate; re-reading it
		// both wastes time and can surface a RuntimeException from the exploder on later calls.
		// Resolve it once per archive and reuse the outcome.
		if (this.listfileResolved) {
			return this.cachedListfile;
		}
		synchronized (this) {
			if (!this.listfileResolved) {
				this.cachedListfile = readListfile();
				this.listfileResolved = true;
			}
			return this.cachedListfile;
		}
	}

	private Collection<String> readListfile() {
		try {
			final Set<String> listfile = new HashSet<>();
			ArchivedFile listfileContents;
			listfileContents = this.archive.lookupHash2(new HashLookup("(listfile)"));
			final ArchivedFileStream stream = openStream(listfileContents);
			final InputStream newInputStream = Channels.newInputStream(stream);
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(newInputStream))) {
				String line;
				while ((line = reader.readLine()) != null) {
					listfile.add(line);
				}
			}
			catch (final IOException exc) {
				return unavailableListfile(exc);
			}
			return listfile;
		}
		catch (final mpq.compression.DecompressionException exc) {
			return unavailableListfile(exc);
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new RuntimeException(exc);
			}
		}
		catch (final RuntimeException exc) {
			// The PKWARE exploder reports corrupt sectors as IndexOutOfBounds/BufferOverflow.
			return unavailableListfile(exc);
		}
	}


	private Collection<String> unavailableListfile(final Exception failure) {
		System.err.println("[War3Missing] listfile unavailable archive=" + this.archiveName
				+ "; map enumeration continues using other sources; direct resource lookup is unchanged");
		failure.printStackTrace(System.err);
		return java.util.Collections.emptySet();
	}

	@Override
	public void close() throws IOException {
		this.inputChannel.close();
	}

}
