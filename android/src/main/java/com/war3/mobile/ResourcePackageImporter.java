package com.war3.mobile;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Smart streaming ZIP and single-file importer with wrapper-stripping, case normalization, and atomic writes. */
public final class ResourcePackageImporter {
    public interface ProgressListener {
        void onProgress(String currentFile, long bytesDone, long totalBytes, int filesDone);
    }

    public static final class ImportSummary {
        public int coreMpqs;
        public int maps;
        public int campaigns;
        public int customAssets;
        public int saves;
        public int controls;
        public int skippedPcFiles;
        public int skippedOtherFiles;
        public long bytesWritten;
        public boolean cancelled;
        public final List<String> importedMapRelPaths = new ArrayList<>();

        public int totalImported() {
            return coreMpqs + maps + campaigns + customAssets + saves + controls;
        }
    }

    private static final int BUFFER_SIZE = 128 * 1024;
    private static final String[] PC_JUNK_EXTS = {
            ".exe", ".dll", ".ax", ".ico", ".lnk", ".dat", ".url", ".bat", ".cmd", ".msi", ".pdb", ".ini"
    };

    private ResourcePackageImporter() {
    }

    public static ImportSummary importZip(final Context context, final Uri zipUri, final boolean mapsOnlyMode,
                                          final AtomicBoolean cancelFlag, final ProgressListener listener) throws IOException {
        final ImportSummary summary = new ImportSummary();
        final File gameDir = GameStorage.preferredGameDir(context);
        gameDir.mkdirs();
        final File savesDir = GameStorage.savesDir(context);
        final File controlsDir = GameStorage.controlsDir(context);

        final ScanResult scan = scanZip(context.getContentResolver(), zipUri, cancelFlag);
        if (cancelFlag.get()) {
            summary.cancelled = true;
            return summary;
        }
        final long available = GameStorage.availableBytes(gameDir);
        if (scan.totalBytes > 0 && available > 0 && scan.totalBytes > (long) (available * 0.92)) {
            throw new IOException("手机剩余空间不足：需要约 " + GameStorage.formatBytes(scan.totalBytes)
                    + "，当前可用 " + GameStorage.formatBytes(available));
        }

        final String stripPrefix = scan.rootPrefix;
        final byte[] buffer = new byte[BUFFER_SIZE];
        long bytesDone = 0L;
        int filesDone = 0;
        long lastNotifyMs = 0L;

        try (InputStream raw = context.getContentResolver().openInputStream(zipUri)) {
            if (raw == null) {
                throw new IOException("无法读取所选 ZIP 文件");
            }
            try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(raw, BUFFER_SIZE))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (cancelFlag.get()) {
                        summary.cancelled = true;
                        break;
                    }
                    if (entry.isDirectory()) {
                        zis.closeEntry();
                        continue;
                    }
                    final String normalized = normalizeEntryPath(entry.getName(), stripPrefix);
                    if (normalized == null || normalized.isEmpty()) {
                        zis.closeEntry();
                        continue;
                    }
                    if (isIgnoredSystemEntry(normalized)) {
                        summary.skippedOtherFiles++;
                        zis.closeEntry();
                        continue;
                    }
                    if (isPcJunkFile(normalized)) {
                        summary.skippedPcFiles++;
                        zis.closeEntry();
                        continue;
                    }

                    final TargetMapping mapping = mapEntry(normalized, mapsOnlyMode, gameDir, savesDir, controlsDir);
                    if (mapping == null) {
                        summary.skippedOtherFiles++;
                        zis.closeEntry();
                        continue;
                    }

                    ensureInsideRoot(mapping.rootDir, mapping.targetFile);
                    final File parent = mapping.targetFile.getParentFile();
                    if (parent != null) {
                        parent.mkdirs();
                    }

                    final File tempFile = new File(parent, mapping.targetFile.getName() + ".tmp");
                    boolean ok = false;
                    try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(tempFile), BUFFER_SIZE)) {
                        int read;
                        while ((read = zis.read(buffer)) != -1) {
                            if (cancelFlag.get()) {
                                summary.cancelled = true;
                                break;
                            }
                            out.write(buffer, 0, read);
                            bytesDone += read;
                            summary.bytesWritten += read;
                            final long now = System.currentTimeMillis();
                            if (listener != null && now - lastNotifyMs >= 100L) {
                                lastNotifyMs = now;
                                listener.onProgress(mapping.displayName, bytesDone, scan.totalBytes, filesDone);
                            }
                        }
                        out.flush();
                        ok = !summary.cancelled;
                    } finally {
                        if (ok) {
                            replaceAtomically(tempFile, mapping.targetFile);
                        } else {
                            tempFile.delete();
                        }
                    }

                    zis.closeEntry();
                    if (summary.cancelled) {
                        break;
                    }

                    filesDone++;
                    recordImport(summary, mapping, gameDir);
                    if (listener != null) {
                        lastNotifyMs = System.currentTimeMillis();
                        listener.onProgress(mapping.displayName, bytesDone, scan.totalBytes, filesDone);
                    }
                }
            }
        }
        return summary;
    }

    public static ImportSummary importSingleFiles(final Context context, final List<Uri> uris,
                                                  final AtomicBoolean cancelFlag, final ProgressListener listener) throws IOException {
        final ImportSummary summary = new ImportSummary();
        final File gameDir = GameStorage.preferredGameDir(context);
        gameDir.mkdirs();
        final File savesDir = GameStorage.savesDir(context);
        final File controlsDir = GameStorage.controlsDir(context);
        final ContentResolver resolver = context.getContentResolver();

        long totalBytes = 0L;
        final List<String> names = new ArrayList<>(uris.size());
        for (final Uri uri : uris) {
            final FileMeta meta = queryMeta(resolver, uri);
            names.add(meta.name);
            if (meta.size > 0) {
                totalBytes += meta.size;
            }
        }

        final byte[] buffer = new byte[BUFFER_SIZE];
        long bytesDone = 0L;
        int filesDone = 0;

        for (int i = 0; i < uris.size(); i++) {
            if (cancelFlag.get()) {
                summary.cancelled = true;
                break;
            }
            final Uri uri = uris.get(i);
            final String leafName = sanitizeLeafName(names.get(i));
            final TargetMapping mapping = mapSingleFile(leafName, gameDir, savesDir, controlsDir);
            if (mapping == null) {
                summary.skippedOtherFiles++;
                continue;
            }
            ensureInsideRoot(mapping.rootDir, mapping.targetFile);
            final File parent = mapping.targetFile.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            final File tempFile = new File(parent, mapping.targetFile.getName() + ".tmp");
            boolean ok = false;
            try (InputStream in = resolver.openInputStream(uri)) {
                if (in == null) {
                    throw new IOException("无法读取文件: " + leafName);
                }
                final BufferedInputStream bin = new BufferedInputStream(in, BUFFER_SIZE);
                if (mapping.kind == Kind.MAP) {
                    bin.mark(16);
                    final byte[] head = new byte[4];
                    final int h = bin.read(head);
                    bin.reset();
                    if (!MapCatalog.hasValidMapHeader(head, h)) {
                        throw new IOException("不是有效的魔兽地图文件（缺少 HM3W 头）: " + leafName);
                    }
                }
                try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(tempFile), BUFFER_SIZE)) {
                    int read;
                    while ((read = bin.read(buffer)) != -1) {
                        if (cancelFlag.get()) {
                            summary.cancelled = true;
                            break;
                        }
                        out.write(buffer, 0, read);
                        bytesDone += read;
                        summary.bytesWritten += read;
                        if (listener != null) {
                            listener.onProgress(leafName, bytesDone, totalBytes, filesDone);
                        }
                    }
                    out.flush();
                    ok = !summary.cancelled;
                }
            } finally {
                if (ok) {
                    replaceAtomically(tempFile, mapping.targetFile);
                } else {
                    tempFile.delete();
                }
            }
            if (summary.cancelled) {
                break;
            }
            filesDone++;
            recordImport(summary, mapping, gameDir);
            if (listener != null) {
                listener.onProgress(leafName, bytesDone, totalBytes, filesDone);
            }
        }
        return summary;
    }

    private enum Kind {
        CORE_MPQ, MAP, CAMPAIGN, CUSTOM_ASSET, SAVE, CONTROL
    }

    private static final class TargetMapping {
        final Kind kind;
        final File rootDir;
        final File targetFile;
        final String displayName;

        TargetMapping(final Kind kind, final File rootDir, final File targetFile, final String displayName) {
            this.kind = kind;
            this.rootDir = rootDir;
            this.targetFile = targetFile;
            this.displayName = displayName;
        }
    }

    private static final class ScanResult {
        String rootPrefix = "";
        long totalBytes = 0L;
    }

    private static ScanResult scanZip(final ContentResolver resolver, final Uri zipUri, final AtomicBoolean cancelFlag) throws IOException {
        final ScanResult result = new ScanResult();
        final Set<String> topFolders = new HashSet<>();
        boolean hasRootLevelFile = false;
        String coreFolderPrefix = null;

        try (InputStream raw = resolver.openInputStream(zipUri)) {
            if (raw == null) {
                throw new IOException("无法打开 ZIP 文件");
            }
            try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(raw, BUFFER_SIZE))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (cancelFlag.get()) {
                        break;
                    }
                    final String name = entry.getName().replace('\\', '/');
                    if (name.startsWith("__MACOSX/") || name.endsWith("/")) {
                        zis.closeEntry();
                        continue;
                    }
                    final long size = entry.getSize();
                    if (size > 0 && !isPcJunkFile(name)) {
                        result.totalBytes += size;
                    }
                    final int slash = name.indexOf('/');
                    if (slash < 0) {
                        hasRootLevelFile = true;
                    } else {
                        topFolders.add(name.substring(0, slash + 1));
                    }
                    final String leaf = slash < 0 ? name : name.substring(name.lastIndexOf('/') + 1);
                    if (GameStorage.canonicalCoreName(leaf) != null) {
                        final int lastSlash = name.lastIndexOf('/');
                        final String prefix = lastSlash < 0 ? "" : name.substring(0, lastSlash + 1);
                        if (coreFolderPrefix == null || prefix.length() < coreFolderPrefix.length()) {
                            coreFolderPrefix = prefix;
                        }
                    }
                    zis.closeEntry();
                }
            }
        }

        if (coreFolderPrefix != null) {
            result.rootPrefix = coreFolderPrefix;
        } else if (!hasRootLevelFile && topFolders.size() == 1) {
            final String only = topFolders.iterator().next();
            final String lowerOnly = only.toLowerCase(Locale.ROOT);
            if (!lowerOnly.equals("maps/") && !lowerOnly.equals("campaigns/") && !lowerOnly.equals("save/")
                    && !lowerOnly.equals("controls/") && !lowerOnly.equals("control_profiles/")
                    && !isCustomAssetRoot(only.substring(0, only.length() - 1))) {
                result.rootPrefix = only;
            }
        }
        return result;
    }

    private static TargetMapping mapEntry(final String relPath, final boolean mapsOnlyMode,
                                          final File gameDir, final File savesDir, final File controlsDir) {
        final int lastSlash = relPath.lastIndexOf('/');
        final String leaf = lastSlash < 0 ? relPath : relPath.substring(lastSlash + 1);
        final String lower = relPath.toLowerCase(Locale.ROOT);
        final String lowerLeaf = leaf.toLowerCase(Locale.ROOT);

        final String canonicalCore = GameStorage.canonicalCoreName(leaf);
        if (canonicalCore != null) {
            if (mapsOnlyMode) {
                return null;
            }
            return new TargetMapping(Kind.CORE_MPQ, gameDir, new File(gameDir, canonicalCore), canonicalCore);
        }

        if (lowerLeaf.endsWith(".w3x") || lowerLeaf.endsWith(".w3m")) {
            if (mapsOnlyMode) {
                String sub = relPath;
                if (lower.startsWith("maps/download/")) {
                    sub = relPath.substring("maps/download/".length());
                } else if (lower.startsWith("maps/")) {
                    sub = relPath.substring("maps/".length());
                }
                final File target = new File(new File(new File(gameDir, "Maps"), "Download"), sub);
                return new TargetMapping(Kind.MAP, gameDir, target, leaf);
            }
            if (lower.startsWith("maps/")) {
                final String rest = relPath.substring("maps/".length());
                return new TargetMapping(Kind.MAP, gameDir, new File(new File(gameDir, "Maps"), rest), leaf);
            }
            final File target = new File(new File(new File(gameDir, "Maps"), "Download"), relPath);
            return new TargetMapping(Kind.MAP, gameDir, target, leaf);
        }

        if (lowerLeaf.endsWith(".w3n")) {
            return new TargetMapping(Kind.CAMPAIGN, gameDir, new File(new File(gameDir, "Campaigns"), leaf), leaf);
        }

        if (mapsOnlyMode) {
            return null;
        }

        if (lowerLeaf.endsWith(".wsm") || lower.startsWith("save/")) {
            return new TargetMapping(Kind.SAVE, savesDir, new File(savesDir, leaf), leaf);
        }

        if (lower.startsWith("controls/") || lower.startsWith("control_profiles/")) {
            final String sub = relPath.substring(relPath.indexOf('/') + 1);
            if (!sub.isEmpty()) {
                return new TargetMapping(Kind.CONTROL, controlsDir, new File(controlsDir, sub), leaf);
            }
        }

        final int firstSlash = relPath.indexOf('/');
        if (firstSlash > 0) {
            final String firstSegment = relPath.substring(0, firstSlash);
            final String canonicalAssetRoot = canonicalCustomAssetRoot(firstSegment);
            if (canonicalAssetRoot != null) {
                final String rest = relPath.substring(firstSlash + 1);
                return new TargetMapping(Kind.CUSTOM_ASSET, gameDir, new File(new File(gameDir, canonicalAssetRoot), rest), relPath);
            }
        }
        return null;
    }

    private static TargetMapping mapSingleFile(final String leafName, final File gameDir, final File savesDir, final File controlsDir) {
        final String lower = leafName.toLowerCase(Locale.ROOT);
        final String core = GameStorage.canonicalCoreName(leafName);
        if (core != null) {
            return new TargetMapping(Kind.CORE_MPQ, gameDir, new File(gameDir, core), core);
        }
        if (lower.endsWith(".w3x") || lower.endsWith(".w3m")) {
            return new TargetMapping(Kind.MAP, gameDir, new File(new File(new File(gameDir, "Maps"), "Download"), leafName), leafName);
        }
        if (lower.endsWith(".w3n")) {
            return new TargetMapping(Kind.CAMPAIGN, gameDir, new File(new File(gameDir, "Campaigns"), leafName), leafName);
        }
        if (lower.endsWith(".wsm")) {
            return new TargetMapping(Kind.SAVE, savesDir, new File(savesDir, leafName), leafName);
        }
        if (lower.endsWith(".json")) {
            return new TargetMapping(Kind.CONTROL, controlsDir, new File(controlsDir, leafName), leafName);
        }
        return null;
    }

    private static void recordImport(final ImportSummary summary, final TargetMapping mapping, final File gameDir) {
        switch (mapping.kind) {
            case CORE_MPQ:
                summary.coreMpqs++;
                break;
            case MAP:
                summary.maps++;
                final String rel = gameDir.toURI().relativize(mapping.targetFile.toURI()).getPath().replace('\\', '/');
                summary.importedMapRelPaths.add(rel);
                break;
            case CAMPAIGN:
                summary.campaigns++;
                break;
            case CUSTOM_ASSET:
                summary.customAssets++;
                break;
            case SAVE:
                summary.saves++;
                break;
            case CONTROL:
                summary.controls++;
                break;
        }
    }

    private static String normalizeEntryPath(final String rawName, final String stripPrefix) {
        String path = rawName.replace('\\', '/');
        while (path.startsWith("/")) {
            path = path.substring(1);
        }
        if (stripPrefix != null && !stripPrefix.isEmpty() && path.startsWith(stripPrefix)) {
            path = path.substring(stripPrefix.length());
        }
        if (path.contains("..")) {
            return null;
        }
        return path;
    }

    private static boolean isIgnoredSystemEntry(final String path) {
        final String lower = path.toLowerCase(Locale.ROOT);
        return lower.startsWith("__macosx/") || lower.endsWith("/.ds_store") || lower.equals(".ds_store")
                || lower.endsWith("/thumbs.db") || lower.equals("thumbs.db");
    }

    private static boolean isPcJunkFile(final String path) {
        final String lower = path.toLowerCase(Locale.ROOT);
        final int slash = lower.lastIndexOf('/');
        final String leaf = slash < 0 ? lower : lower.substring(slash + 1);
        if (leaf.startsWith("unins")) {
            return true;
        }
        for (final String ext : PC_JUNK_EXTS) {
            if (leaf.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCustomAssetRoot(final String segment) {
        return canonicalCustomAssetRoot(segment) != null;
    }

    private static String canonicalCustomAssetRoot(final String segment) {
        for (final String dir : GameStorage.CUSTOM_ASSET_DIRS) {
            if (dir.equalsIgnoreCase(segment)) {
                return dir;
            }
        }
        return null;
    }

    private static void ensureInsideRoot(final File rootDir, final File target) throws IOException {
        rootDir.mkdirs();
        final String rootCanon = rootDir.getCanonicalPath();
        final String targetCanon = target.getCanonicalPath();
        if (!targetCanon.startsWith(rootCanon + File.separator)) {
            throw new IOException("非法文件路径（已拦截路径穿越）: " + target.getName());
        }
    }

    private static void replaceAtomically(final File tempFile, final File targetFile) throws IOException {
        if (targetFile.exists() && !targetFile.delete()) {
            // Fall through to rename attempt
        }
        if (!tempFile.renameTo(targetFile)) {
            throw new IOException("无法写入目标文件: " + targetFile.getName());
        }
    }

    private static String sanitizeLeafName(final String name) throws IOException {
        if (name == null || name.trim().isEmpty()) {
            throw new IOException("无法识别文件名");
        }
        final String clean = name.replace('\\', '/');
        final int slash = clean.lastIndexOf('/');
        final String leaf = (slash >= 0 ? clean.substring(slash + 1) : clean).trim();
        if (leaf.isEmpty() || leaf.equals(".") || leaf.equals("..") || leaf.contains("..")) {
            throw new IOException("非法文件名: " + name);
        }
        return leaf;
    }

    private static final class FileMeta {
        String name;
        long size;
    }

    private static FileMeta queryMeta(final ContentResolver resolver, final Uri uri) {
        final FileMeta meta = new FileMeta();
        meta.size = -1L;
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                final int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIdx >= 0) {
                    meta.name = cursor.getString(nameIdx);
                }
                final int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    meta.size = cursor.getLong(sizeIdx);
                }
            }
        } catch (final Exception ignored) {
        }
        if (meta.name == null || meta.name.isEmpty()) {
            meta.name = uri.getLastPathSegment();
        }
        return meta;
    }
}
