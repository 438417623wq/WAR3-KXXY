import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import com.etheller.warsmash.datasources.StormNative;

/** Extract fixed map metadata entries only; never parse or execute JASS. */
public final class ExtractMapScripts {
    private static String sha256(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) md.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3 || (args.length == 3 && !args[2].equals("timer-ui") && !args[2].equals("ability-data"))) {
            throw new IllegalArgumentException("archive newOutputDirectory [timer-ui|ability-data]");
        }
        String[] entries = args.length == 3
                ? (args[2].equals("timer-ui") ? new String[]{"UI\\FrameDef\\UI\\TimerDialog.fdf"} : new String[]{"Units\\AbilityData.slk", "Units\\AbilityMetaData.slk"})
                : new String[]{"war3map.j", "scripts\\war3map.j", "war3map.wts", "war3map.w3i", "war3map.w3u", "war3map.w3a", "war3map.w3t"};
        Path archive = Path.of(args[0]).toAbsolutePath();
        Path out = Path.of(args[1]).toAbsolutePath();
        Files.createDirectory(out); // Refuse existing directories.
        String before = sha256(archive);
        System.out.println("archive=" + archive + " sha256=" + before);
        long handle = StormNative.openArchive(archive.toString());
        try {
            for (String entry : entries) {
                long file = StormNative.openFile(handle, entry);
                if (file == 0) {
                    System.out.println("absent=" + entry);
                    continue;
                }
                try {
                    long size = StormNative.fileSize(file);
                    if (size < 0 || size > 32L * 1024 * 1024) throw new IllegalStateException("Unexpected metadata size: " + size);
                    Path target = out.resolve(entry.replace('\\', '_'));
                    long total = 0;
                    try (OutputStream stream = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                        byte[] buffer = new byte[65536];
                        int n;
                        while ((n = StormNative.read(file, buffer, 0, buffer.length)) > 0) {
                            total += n;
                            if (total > size) throw new IllegalStateException("Entry exceeds advertised size");
                            stream.write(buffer, 0, n);
                        }
                    }
                    if (total != size) throw new IllegalStateException("Truncated entry: " + entry);
                    System.out.println("extracted=" + target + " bytes=" + total + " sha256=" + sha256(target));
                } finally {
                    StormNative.closeFile(file);
                }
            }
        } finally {
            StormNative.closeArchive(handle);
        }
        if (!before.equals(sha256(archive))) throw new IllegalStateException("Archive changed during extraction");
        System.out.println("source_sha256_unchanged=true");
    }
}
