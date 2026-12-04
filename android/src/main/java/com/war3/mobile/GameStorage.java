package com.war3.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.StatFs;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Shared storage policy, core MPQ validation, stats, and preferences for Launcher and Engine. */
public final class GameStorage {
    public static final String[] CORE = {
            "war3.mpq",
            "War3x.mpq",
            "War3xLocal.mpq",
            "war3patch.mpq"
    };
    public static final String[] CORE_LABELS = {
            "混乱之治本体 (模型/贴图/音效)",
            "冰封王座资料片 (资料片核心资源)",
            "本地化语言包 (中文界面/语音/文本)",
            "官方补丁包 (平衡性与界面修正)"
    };
    public static final String[] CUSTOM_ASSET_DIRS = {
            "Models", "Textures", "Units", "UI", "Fonts", "Sound", "ReplaceableTextures", "Doodads", "Abilities", "TerrainArt"
    };

    private static final String PREFS = "war3_launcher_prefs";
    private static final String KEY_AUTO_LAUNCH = "auto_launch_when_ready";
    private static final String KEY_RECENT_MAPS = "recent_maps";
    private static final int MAX_RECENT_MAPS = 8;

    private GameStorage() {
    }

    public static final class CoreItem {
        public final String name;
        public final String label;
        public final boolean present;
        public final boolean readable;
        public final long sizeBytes;

        CoreItem(final String name, final String label, final boolean present, final boolean readable, final long sizeBytes) {
            this.name = name;
            this.label = label;
            this.present = present;
            this.readable = readable;
            this.sizeBytes = sizeBytes;
        }
    }

    public static final class StorageReport {
        public File gameDir;
        public boolean ready;
        public int presentCoreCount;
        public final List<CoreItem> coreItems = new ArrayList<>();
        public long coreBytes;
        public long builtinMapBytes;
        public long externalMapBytes;
        public long customAssetBytes;
        public long saveBytes;
        public long controlBytes;
        public long availableBytes;
        public int builtinMapCount;
        public int externalMapCount;
        public int campaignCount;
        public int saveCount;
        public int controlCount;
        public int customAssetCount;
    }

    public static File external(final Context context) {
        final File base = context.getExternalFilesDir(null);
        return base == null ? null : new File(base, "War3");
    }

    public static File legacy(final Context context) {
        return new File(context.getFilesDir(), "War3");
    }

    public static File savesDir(final Context context) {
        return new File(context.getFilesDir(), "Save");
    }

    public static File controlsDir(final Context context) {
        return new File(context.getFilesDir(), "control_profiles");
    }

    /**
     * Returns the active War3 data directory, preferring whichever already contains valid data.
     *
     * <p>
     * A deployment done over adb can leave {@code Android/data/<pkg>/files/War3} owned by the shell
     * user. That directory still exists, so tests that only ask "is there a directory here" pick it and
     * then fail every read. Only a directory that actually passes {@link #ready(File)} may be returned
     * as ready; an unreadable one is skipped in favour of the private copy.
     */
    public static File preferredGameDir(final Context context) {
        final File ext = external(context);
        final File leg = legacy(context);
        if (ready(ext)) {
            return ext;
        }
        if (ready(leg)) {
            return leg;
        }
        if (countCorePresent(leg) > 0 && countCorePresent(ext) == 0) {
            leg.mkdirs();
            return leg;
        }
        if (ext != null) {
            ext.mkdirs();
            return ext;
        }
        leg.mkdirs();
        return leg;
    }

    public static File externalMapsDir(final Context context) {
        final File dir = new File(new File(preferredGameDir(context), "Maps"), "Download");
        dir.mkdirs();
        return dir;
    }

    public static boolean ready(final File directory) {
        if (directory == null || !directory.isDirectory()) {
            return false;
        }
        for (final String name : CORE) {
            final File file = new File(directory, name);
            if (!isReadableNonEmptyFile(file)) {
                return false;
            }
        }
        return true;
    }

    public static File resolve(final Context context) throws IOException {
        final File ext = external(context);
        final File leg = legacy(context);
        if (ready(ext)) {
            return ext;
        }
        if (ready(leg)) {
            return leg;
        }
        final String location = ext == null ? leg.getAbsolutePath() : ext.getAbsolutePath();
        throw new IOException("未找到完整可读的游戏素材。请导入四个核心 MPQ 到：" + location);
    }

    public static String canonicalCoreName(final String leafName) {
        if (leafName == null) {
            return null;
        }
        for (final String core : CORE) {
            if (core.equalsIgnoreCase(leafName)) {
                return core;
            }
        }
        return null;
    }

    public static StorageReport inspect(final Context context) {
        final StorageReport report = new StorageReport();
        final File gameDir = preferredGameDir(context);
        report.gameDir = gameDir;

        int readyCount = 0;
        for (int i = 0; i < CORE.length; i++) {
            final String name = CORE[i];
            final File file = new File(gameDir, name);
            final boolean present = file.isFile() && file.length() > 0;
            final boolean readable = present && isReadableNonEmptyFile(file);
            final long size = present ? file.length() : 0L;
            if (readable) {
                readyCount++;
                report.coreBytes += size;
            }
            report.coreItems.add(new CoreItem(name, CORE_LABELS[i], present, readable, size));
        }
        report.presentCoreCount = readyCount;
        report.ready = readyCount == CORE.length;

        final File mapsDir = new File(gameDir, "Maps");
        if (mapsDir.isDirectory()) {
            scanMapStats(mapsDir, gameDir, report);
        }

        final File campaignsDir = new File(gameDir, "Campaigns");
        if (campaignsDir.isDirectory()) {
            report.campaignCount = countFilesByExt(campaignsDir, ".w3n");
        }

        for (final String customDirName : CUSTOM_ASSET_DIRS) {
            final File dir = new File(gameDir, customDirName);
            if (dir.isDirectory()) {
                final long[] stats = folderStats(dir);
                report.customAssetCount += (int) stats[0];
                report.customAssetBytes += stats[1];
            }
        }

        final File saves = savesDir(context);
        if (saves.isDirectory()) {
            final long[] stats = folderStatsByExt(saves, ".wsm");
            report.saveCount = (int) stats[0];
            report.saveBytes = stats[1];
        }

        final File controls = controlsDir(context);
        if (controls.isDirectory()) {
            final long[] stats = folderStatsByExt(controls, ".json");
            report.controlCount = (int) stats[0];
            report.controlBytes = stats[1];
        }

        report.availableBytes = availableBytes(gameDir);
        return report;
    }

    public static long availableBytes(final File dir) {
        try {
            File target = dir;
            while (target != null && !target.exists()) {
                target = target.getParentFile();
            }
            if (target == null) {
                return 0L;
            }
            final StatFs stat = new StatFs(target.getAbsolutePath());
            return stat.getAvailableBytes();
        } catch (final Exception ignored) {
            return 0L;
        }
    }

    public static boolean isAutoLaunchEnabled(final Context context) {
        return prefs(context).getBoolean(KEY_AUTO_LAUNCH, false);
    }

    public static void setAutoLaunchEnabled(final Context context, final boolean enabled) {
        prefs(context).edit().putBoolean(KEY_AUTO_LAUNCH, enabled).apply();
    }

    public static List<String> getRecentMaps(final Context context) {
        final String raw = prefs(context).getString(KEY_RECENT_MAPS, "");
        final List<String> result = new ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            for (final String part : raw.split("\n")) {
                final String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    public static void recordRecentMap(final Context context, final String relativePath) {
        if (relativePath == null || relativePath.trim().isEmpty()) {
            return;
        }
        final String normalized = relativePath.replace('\\', '/');
        final Set<String> ordered = new LinkedHashSet<>();
        ordered.add(normalized);
        for (final String existing : getRecentMaps(context)) {
            if (ordered.size() >= MAX_RECENT_MAPS) {
                break;
            }
            ordered.add(existing);
        }
        final StringBuilder sb = new StringBuilder();
        for (final String item : ordered) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(item);
        }
        prefs(context).edit().putString(KEY_RECENT_MAPS, sb.toString()).apply();
    }

    public static int clearTempFiles(final Context context) {
        return deleteTempRecursive(preferredGameDir(context));
    }

    public static int clearExternalMaps(final Context context) {
        final File download = new File(new File(preferredGameDir(context), "Maps"), "Download");
        return deleteChildren(download);
    }

    public static int clearCustomAssets(final Context context) {
        final File gameDir = preferredGameDir(context);
        int removed = 0;
        for (final String name : CUSTOM_ASSET_DIRS) {
            final File dir = new File(gameDir, name);
            if (dir.exists()) {
                removed += deleteRecursive(dir);
            }
        }
        return removed;
    }

    public static int resetGameData(final Context context) {
        return deleteChildren(preferredGameDir(context));
    }

    public static String formatBytes(final long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        final double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format(Locale.ROOT, "%.1f KB", kb);
        }
        final double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.ROOT, "%.1f MB", mb);
        }
        return String.format(Locale.ROOT, "%.2f GB", mb / 1024.0);
    }

    private static SharedPreferences prefs(final Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static int countCorePresent(final File dir) {
        if (dir == null || !dir.isDirectory()) {
            return 0;
        }
        int count = 0;
        for (final String name : CORE) {
            if (isReadableNonEmptyFile(new File(dir, name))) {
                count++;
            }
        }
        return count;
    }

    private static boolean isReadableNonEmptyFile(final File file) {
        if (file == null || !file.isFile() || file.length() <= 0) {
            return false;
        }
        try (InputStream input = new FileInputStream(file)) {
            return input.read() >= 0;
        } catch (final IOException e) {
            return false;
        }
    }

    private static void scanMapStats(final File dir, final File gameDir, final StorageReport report) {
        final File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (final File child : children) {
            if (child.isDirectory()) {
                scanMapStats(child, gameDir, report);
            } else {
                final String lower = child.getName().toLowerCase(Locale.ROOT);
                if (lower.endsWith(".w3x") || lower.endsWith(".w3m")) {
                    final String rel = gameDir.toURI().relativize(child.toURI()).getPath();
                    if (MapCatalog.isExternalRelativePath(rel)) {
                        report.externalMapCount++;
                        report.externalMapBytes += child.length();
                    } else {
                        report.builtinMapCount++;
                        report.builtinMapBytes += child.length();
                    }
                }
            }
        }
    }

    private static int countFilesByExt(final File dir, final String ext) {
        return (int) folderStatsByExt(dir, ext)[0];
    }

    private static long[] folderStats(final File dir) {
        final long[] acc = new long[2];
        final File[] children = dir.listFiles();
        if (children == null) {
            return acc;
        }
        for (final File child : children) {
            if (child.isDirectory()) {
                final long[] sub = folderStats(child);
                acc[0] += sub[0];
                acc[1] += sub[1];
            } else {
                acc[0]++;
                acc[1] += child.length();
            }
        }
        return acc;
    }

    private static long[] folderStatsByExt(final File dir, final String ext) {
        final long[] acc = new long[2];
        final File[] children = dir.listFiles();
        if (children == null) {
            return acc;
        }
        for (final File child : children) {
            if (child.isDirectory()) {
                final long[] sub = folderStatsByExt(child, ext);
                acc[0] += sub[0];
                acc[1] += sub[1];
            } else if (child.getName().toLowerCase(Locale.ROOT).endsWith(ext)) {
                acc[0]++;
                acc[1] += child.length();
            }
        }
        return acc;
    }

    private static int deleteTempRecursive(final File dir) {
        if (dir == null || !dir.isDirectory()) {
            return 0;
        }
        int removed = 0;
        final File[] children = dir.listFiles();
        if (children == null) {
            return 0;
        }
        for (final File child : children) {
            if (child.isDirectory()) {
                removed += deleteTempRecursive(child);
            } else if (child.getName().endsWith(".tmp")) {
                if (child.delete()) {
                    removed++;
                }
            }
        }
        return removed;
    }

    private static int deleteChildren(final File dir) {
        if (dir == null || !dir.isDirectory()) {
            return 0;
        }
        int removed = 0;
        final File[] children = dir.listFiles();
        if (children == null) {
            return 0;
        }
        for (final File child : children) {
            removed += deleteRecursive(child);
        }
        return removed;
    }

    public static int deleteRecursive(final File target) {
        if (target == null || !target.exists()) {
            return 0;
        }
        int count = 0;
        if (target.isDirectory()) {
            final File[] children = target.listFiles();
            if (children != null) {
                for (final File child : children) {
                    count += deleteRecursive(child);
                }
            }
            target.delete();
            return count;
        }
        return target.delete() ? 1 : 0;
    }
}
