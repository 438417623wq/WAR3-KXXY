import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Bytecode guard for the Android build. ART ships an older class library than the desktop JDK,
 * so a call such as java.util.Random.nextFloat(float) compiles and runs on desktop and then
 * throws NoSuchMethodError on the phone. Behavior tests cannot see that; the constant pool can.
 * Arguments: one or more jar files.
 */
public final class AndroidRuntimeApiAudit {
    /** java.util.Random members that exist on every supported Android runtime. */
    private static final Set<String> RANDOM_API = new HashSet<>(Arrays.asList(
            "<init>(J)V", "<init>()V", "setSeed(J)V", "next(I)I", "nextBytes([B)V", "nextInt()I",
            "nextInt(I)I", "nextLong()J", "nextBoolean()Z", "nextFloat()F", "nextDouble()D",
            "nextGaussian()D"));
    /** SequencedCollection methods, added long after the oldest supported runtime. */
    private static final Set<String> SEQUENCED_METHODS = new HashSet<>(Arrays.asList(
            "getFirst", "getLast", "removeFirst", "removeLast", "reversed", "addFirst", "addLast"));
    private static final Set<String> SEQUENCED_OWNERS = new HashSet<>(Arrays.asList(
            "java/util/List", "java/util/Collection", "java/util/Iterable", "java/util/ArrayList",
            "java/util/SequencedCollection", "java/util/SequencedMap"));
    /** java.util.random.RandomGenerator is absent from the oldest supported runtime. */
    private static final String RANDOM_GENERATOR_PACKAGE = "java/util/random/";

    private static String rule(final String owner, final String name, final String descriptor) {
        if (owner.equals("java/util/Random")) {
            return RANDOM_API.contains(name + descriptor) ? null : "java.util.Random member missing on ART";
        }
        if (owner.startsWith(RANDOM_GENERATOR_PACKAGE)) {
            return "java.util.random API missing on the oldest Android runtime";
        }
        if (SEQUENCED_OWNERS.contains(owner) && SEQUENCED_METHODS.contains(name)) {
            return "sequenced-collection method missing on the oldest Android runtime";
        }
        return null;
    }

    public static void main(final String[] args) throws IOException {
        int classes = 0, references = 0;
        final List<String> violations = new ArrayList<>();
        for (final String jar : args) {
            try (ZipFile zip = new ZipFile(jar)) {
                final Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    final ZipEntry entry = entries.nextElement();
                    if (!entry.getName().endsWith(".class")) {
                        continue;
                    }
                    classes++;
                    try (InputStream in = zip.getInputStream(entry)) {
                        references += scan(in, entry.getName(), violations);
                    }
                }
            }
        }
        if (classes == 0) {
            throw new IllegalStateException("No class files found; pass built jars as arguments");
        }
        for (final String violation : violations) {
            System.out.println("FAIL " + violation);
        }
        if (!violations.isEmpty()) {
            System.out.println("AndroidRuntimeApiAudit FAIL: " + violations.size() + " of " + references
                    + " method references in " + classes + " classes are unavailable on Android");
            System.exit(1);
        }
        System.out.println("AndroidRuntimeApiAudit PASS: " + references + " method references in " + classes
                + " classes from " + args.length + " jars use only java.util.Random and collection"
                + " members available on Android");
    }

    private static int scan(final InputStream in, final String file, final List<String> violations)
            throws IOException {
        final byte[] data = in.readAllBytes();
        final DataInputStream input = new DataInputStream(new ByteArrayInputStream(data));
        if (input.readInt() != 0xCAFEBABE) {
            throw new IOException("Not a class file: " + file);
        }
        input.readUnsignedShort(); // minor
        input.readUnsignedShort(); // major
        final int count = input.readUnsignedShort();
        final int[] tags = new int[count];
        final int[] nameIndex = new int[count]; // Utf8 index held by Class and by NameAndType's name
        final int[] descriptorIndex = new int[count];
        final int[] ownerIndex = new int[count]; // Class index held by Methodref and InterfaceMethodref
        final int[] typeIndex = new int[count]; // NameAndType index held by method references
        final String[] utf8 = new String[count];
        for (int i = 1; i < count; i++) {
            final int tag = input.readUnsignedByte();
            tags[i] = tag;
            switch (tag) {
                case 7: case 8: case 16: case 19: case 20: // Class, String, MethodType, Module, Package
                    nameIndex[i] = input.readUnsignedShort();
                    break;
                case 15: // MethodHandle
                    input.readUnsignedByte();
                    input.readUnsignedShort();
                    break;
                case 9: case 10: case 11: // Methodref, InterfaceMethodref, Fieldref
                    ownerIndex[i] = input.readUnsignedShort();
                    typeIndex[i] = input.readUnsignedShort();
                    break;
                case 12: // NameAndType
                    nameIndex[i] = input.readUnsignedShort();
                    descriptorIndex[i] = input.readUnsignedShort();
                    break;
                case 3: case 4: // Integer, Float
                    input.readInt();
                    break;
                case 5: case 6: // Long, Double occupy two pool slots
                    input.readLong();
                    i++;
                    break;
                case 1: // Utf8
                    final byte[] bytes = new byte[input.readUnsignedShort()];
                    input.readFully(bytes);
                    utf8[i] = new String(bytes, StandardCharsets.UTF_8);
                    break;
                case 17: case 18: // Dynamic, InvokeDynamic
                    input.readUnsignedShort();
                    input.readUnsignedShort();
                    break;
                default:
                    throw new IOException("Unknown constant pool tag " + tag + " in " + file);
            }
        }
        int references = 0;
        for (int i = 1; i < count; i++) {
            if ((tags[i] != 9 && tags[i] != 10) || ownerIndex[i] == 0) {
                continue;
            }
            references++;
            final String owner = utf8[nameIndex[ownerIndex[i]]];
            final int type = typeIndex[i];
            final String rule = rule(owner, utf8[nameIndex[type]], utf8[descriptorIndex[type]]);
            if (rule != null) {
                violations.add(file + " -> " + owner + "." + utf8[nameIndex[type]] + utf8[descriptorIndex[type]]
                        + " (" + rule + ")");
            }
        }
        return references;
    }
}
