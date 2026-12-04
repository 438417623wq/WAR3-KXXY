import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.*;
import mpq.MPQArchive;

/** Compare actual 1.27 SLK semantics and exercise interleaved MPQ decoders. */
public final class Compatibility127DataTest {
    private static byte[] read(DataSource source, String name) throws Exception {
        try (InputStream in = source.getResourceAsStream(name)) {
            if (in == null) throw new AssertionError("Missing " + name);
            return in.readAllBytes();
        }
    }
    private static String digest(byte[] data) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        if (args.length > 1 && args[1].equals("tables")) {
            int files = 0, rows = 0;
            for (String archive : new String[] {"war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq"}) {
                try (DataSource source = new StormDataSource(root.resolve(archive).toString())) {
                    for (String name : new TreeSet<>(source.getListfile())) {
                        if (!name.toLowerCase(Locale.ROOT).endsWith(".slk")) continue;
                        DataTable table = new DataTable(StringBundle.EMPTY);
                        try { table.readSLK(new ByteArrayInputStream(read(source, name))); }
                        catch (Exception ex) { System.out.println("TABLE_ERROR\t" + archive + "\t" + name + "\t" + ex.getClass().getSimpleName()); continue; }
                        StringBuilder canonical = new StringBuilder();
                        for (String id : new TreeSet<>(table.keySet())) {
                            Element element = table.get(id);
                            for (String field : new TreeSet<>(element.keySet())) {
                                canonical.append(id).append('\t').append(field).append('\t');
                                for (String value : element.getFieldAsList(field)) canonical.append(value.length()).append(':').append(value).append(';');
                                canonical.append('\n');
                            }
                        }
                        rows += table.keySet().size(); files++;
                        System.out.println("TABLE\t" + archive + "\t" + name + "\t" + table.keySet().size() + "\t" + digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
                    }
                }
            }
            System.out.println("TABLE_TOTAL files=" + files + " rows=" + rows);
            if (files < 20) throw new AssertionError("Insufficient real 1.27 tables");
            return;
        }
        Path archive = root.resolve("war3.mpq");
        try (SeekableByteChannel channel = Files.newByteChannel(archive);
             DataSource javaMpq = new MpqDataSource(new MPQArchive(channel), channel);
             DataSource nativeMpq = new StormDataSource(archive.toString())) {
            String[] names = {"Units\\UnitData.slk", "Units\\UnitBalance.slk", "Units\\AbilityData.slk", "Scripts\\common.j"};
            List<byte[]> expected = new ArrayList<>();
            for (String name : names) expected.add(read(nativeMpq, name));
            // Keep both compressed streams open and alternate tiny reads. A shared decoder corrupts unread sectors.
            for (int pass = 0; pass < 3; pass++) {
                try (InputStream a = javaMpq.getResourceAsStream(names[0]); InputStream b = javaMpq.getResourceAsStream(names[1])) {
                    ByteArrayOutputStream aa = new ByteArrayOutputStream(), bb = new ByteArrayOutputStream();
                    byte[] ba = new byte[37], bc = new byte[53]; boolean moreA = true, moreB = true;
                    while (moreA || moreB) {
                        if (moreA) { int n = a.read(ba); moreA = n >= 0; if (n > 0) aa.write(ba, 0, n); }
                        if (moreB) { int n = b.read(bc); moreB = n >= 0; if (n > 0) bb.write(bc, 0, n); }
                    }
                    if (!Arrays.equals(expected.get(0), aa.toByteArray()) || !Arrays.equals(expected.get(1), bb.toByteArray())) throw new AssertionError("Interleaved compressed streams differ from StormLib");
                }
            }
            ExecutorService pool = Executors.newFixedThreadPool(4);
            try {
                List<Callable<Void>> tasks = new ArrayList<>();
                CyclicBarrier start = new CyclicBarrier(4);
                for (int i = 0; i < 48; i++) { final int k = i % names.length; tasks.add(() -> {
                    start.await();
                    byte[] actual = read(javaMpq, names[k]);
                    if (!Arrays.equals(expected.get(k), actual)) throw new AssertionError("Concurrent MPQ mismatch " + names[k]);
                    return null;
                }); }
                for (Future<Void> task : pool.invokeAll(tasks)) task.get();
            } finally { pool.shutdownNow(); }
            if (!Arrays.equals(expected.get(0), read(javaMpq, names[0].replace('\\', '/')))) throw new AssertionError("Slash archive path differs");
            ByteBuffer data = javaMpq.read(names[0]);
            if (data.position() != data.limit() || !Arrays.equals(data.array(), expected.get(0))) throw new AssertionError("Local MPQ buffer convention changed");
            System.out.println("PASS Compatibility127DataTest: 3 interleaved rounds and 48 concurrent MPQ reads match StormLib; slash paths and local ByteBuffer convention preserved");
        }
    }
}
