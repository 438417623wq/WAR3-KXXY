package com.war3.mobile;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fast map catalog scanner with HM3W header metadata parser for built-in and external maps. */
public final class MapCatalog {
    public enum Category {
        OFFICIAL_MELEE("官方对战"),
        OFFICIAL_SCENARIO("官方场景/战役"),
        EXTERNAL("外部导入");

        public final String label;

        Category(final String label) {
            this.label = label;
        }
    }

    public static final class MapEntry {
        public final String relativePath;
        public final File file;
        public final String fileName;
        public final String title;
        public final Category category;
        public final boolean external;
        public final boolean expansion;
        public final int maxPlayers;
        public final long sizeBytes;
        public final long lastModified;
        public final boolean recent;

        MapEntry(final String relativePath, final File file, final String fileName, final String title,
                 final Category category, final boolean external, final boolean expansion, final int maxPlayers,
                 final long sizeBytes, final long lastModified, final boolean recent) {
            this.relativePath = relativePath;
            this.file = file;
            this.fileName = fileName;
            this.title = title;
            this.category = category;
            this.external = external;
            this.expansion = expansion;
            this.maxPlayers = maxPlayers;
            this.sizeBytes = sizeBytes;
            this.lastModified = lastModified;
            this.recent = recent;
        }

        public String versionBadge() {
            return expansion ? "TFT" : "ROC";
        }
    }

    private static final Pattern COLOR_TAG = Pattern.compile("(?i)\\|c[0-9a-f]{8}|\\|r");
    private static final Pattern PLAYER_PREFIX = Pattern.compile("^\\((\\d{1,2})\\)");

    private MapCatalog() {
    }

    public static boolean isExternalRelativePath(final String relativePath) {
        if (relativePath == null) {
            return false;
        }
        final String lower = relativePath.replace('\\', '/').toLowerCase(Locale.ROOT);
        return lower.startsWith("maps/download/")
                || lower.startsWith("maps/imported/")
                || lower.startsWith("maps/custom/");
    }

    public static Category classify(final String relativePath) {
        if (isExternalRelativePath(relativePath)) {
            return Category.EXTERNAL;
        }
        final String lower = relativePath.replace('\\', '/').toLowerCase(Locale.ROOT);
        if (lower.startsWith("maps/scenario/") || lower.startsWith("maps/campaign/")) {
            return Category.OFFICIAL_SCENARIO;
        }
        return Category.OFFICIAL_MELEE;
    }

    public static List<MapEntry> scan(final Context context, final File gameDir) {
        final List<MapEntry> result = new ArrayList<>();
        if (gameDir == null || !gameDir.isDirectory()) {
            return result;
        }
        final File mapsDir = new File(gameDir, "Maps");
        if (!mapsDir.isDirectory()) {
            return result;
        }
        final Set<String> recentSet = new HashSet<>(GameStorage.getRecentMaps(context));
        collect(mapsDir, gameDir, recentSet, result);
        Collections.sort(result, new Comparator<MapEntry>() {
            @Override
            public int compare(final MapEntry a, final MapEntry b) {
                if (a.external != b.external) {
                    return a.external ? -1 : 1;
                }
                return a.title.compareToIgnoreCase(b.title);
            }
        });
        return result;
    }

    public static boolean hasValidMapHeader(final byte[] bytes, final int length) {
        return length >= 4 && bytes[0] == 'H' && bytes[1] == 'M' && bytes[2] == '3' && bytes[3] == 'W';
    }

    private static void collect(final File dir, final File gameDir, final Set<String> recentSet, final List<MapEntry> out) {
        final File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (final File child : children) {
            if (child.isDirectory()) {
                collect(child, gameDir, recentSet, out);
            } else {
                final String name = child.getName();
                final String lower = name.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".w3x") || lower.endsWith(".w3m")) {
                    final String rel = gameDir.toURI().relativize(child.toURI()).getPath().replace('\\', '/');
                    final Category category = classify(rel);
                    final boolean external = category == Category.EXTERNAL;
                    final boolean expansion = lower.endsWith(".w3x");
                    final ParsedHeader header = parseHeader(child, name);
                    out.add(new MapEntry(
                            rel,
                            child,
                            name,
                            header.title,
                            category,
                            external,
                            expansion,
                            header.maxPlayers,
                            child.length(),
                            child.lastModified(),
                            recentSet.contains(rel)
                    ));
                }
            }
        }
    }

    private static final class ParsedHeader {
        String title;
        int maxPlayers;
    }

    private static ParsedHeader parseHeader(final File file, final String fileName) {
        final ParsedHeader result = new ParsedHeader();
        final String fallbackTitle = stripExtension(fileName);
        result.title = fallbackTitle;
        result.maxPlayers = parsePlayersFromFileName(fileName);

        final byte[] buf = new byte[512];
        int read = 0;
        try (FileInputStream in = new FileInputStream(file)) {
            read = in.read(buf);
        } catch (final IOException ignored) {
            return result;
        }
        if (!hasValidMapHeader(buf, read)) {
            return result;
        }

        int pos = 8;
        int end = pos;
        while (end < read && buf[end] != 0) {
            end++;
        }
        if (end > pos) {
            final String rawTitle = new String(buf, pos, end - pos, StandardCharsets.UTF_8);
            final String clean = stripColorCodes(rawTitle).trim();
            if (!clean.isEmpty() && !clean.startsWith("TRIGSTR_")) {
                result.title = clean;
            }
        }
        final int playersOffset = end + 1 + 4; // null terminator + 4-byte flags
        if (playersOffset + 4 <= read) {
            final int players = (buf[playersOffset] & 0xFF)
                    | ((buf[playersOffset + 1] & 0xFF) << 8)
                    | ((buf[playersOffset + 2] & 0xFF) << 16)
                    | ((buf[playersOffset + 3] & 0xFF) << 24);
            if (players >= 1 && players <= 24) {
                result.maxPlayers = players;
            }
        }
        return result;
    }

    public static String stripColorCodes(final String input) {
        if (input == null) {
            return "";
        }
        return COLOR_TAG.matcher(input).replaceAll("");
    }

    private static String stripExtension(final String fileName) {
        final int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private static int parsePlayersFromFileName(final String fileName) {
        final Matcher matcher = PLAYER_PREFIX.matcher(fileName);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (final NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }
}
