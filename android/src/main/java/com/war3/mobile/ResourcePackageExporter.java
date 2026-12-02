package com.war3.mobile;

import android.content.Context;
import android.net.Uri;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Selective streaming ZIP exporter for saves, controls, external maps, custom assets, and core MPQs. */
public final class ResourcePackageExporter {
    public static final class ExportOptions {
        public boolean includeSaves = true;
        public boolean includeControls = true;
        public boolean includeExternalMaps = true;
        public boolean includeCustomAssets = false;
        public boolean includeCoreMpqs = false;

        public boolean hasAny() {
            return includeSaves || includeControls || includeExternalMaps || includeCustomAssets || includeCoreMpqs;
        }
    }

    public static final class ExportSummary {
        public int fileCount;
        public long bytesWritten;
        public boolean cancelled;
    }

    private static final class ExportItem {
        final File file;
        final String entryPath;

        ExportItem(final File file, final String entryPath) {
            this.file = file;
            this.entryPath = entryPath;
        }
    }

    private static final int BUFFER_SIZE = 128 * 1024;

    private ResourcePackageExporter() {
    }

    public static String defaultBackupFileName() {
        final String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(new Date());
        return "War3Mobile_Backup_" + BuildConfig.VERSION_NAME + "_" + stamp + ".zip";
    }

    public static ExportSummary exportZip(final Context context, final Uri destUri, final ExportOptions options,
                                          final AtomicBoolean cancelFlag,
                                          final ResourcePackageImporter.ProgressListener listener) throws IOException {
        final ExportSummary summary = new ExportSummary();
        final List<ExportItem> items = collectItems(context, options);
        if (items.isEmpty()) {
            throw new IOException("所选导出范围内暂无文件");
        }

        long totalBytes = 0L;
        for (final ExportItem item : items) {
            totalBytes += item.file.length();
        }

        final byte[] buffer = new byte[BUFFER_SIZE];
        long bytesDone = 0L;
        int filesDone = 0;
        long lastNotifyMs = 0L;

        try (OutputStream raw = context.getContentResolver().openOutputStream(destUri)) {
            if (raw == null) {
                throw new IOException("无法创建导出目标文件");
            }
            try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(raw, BUFFER_SIZE))) {
                zos.setLevel(Deflater.BEST_SPEED);
                for (final ExportItem item : items) {
                    if (cancelFlag.get()) {
                        summary.cancelled = true;
                        break;
                    }
                    zos.putNextEntry(new ZipEntry(item.entryPath));
                    try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(item.file), BUFFER_SIZE)) {
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            if (cancelFlag.get()) {
                                summary.cancelled = true;
                                break;
                            }
                            zos.write(buffer, 0, read);
                            bytesDone += read;
                            summary.bytesWritten += read;
                            final long now = System.currentTimeMillis();
                            if (listener != null && now - lastNotifyMs >= 100L) {
                                lastNotifyMs = now;
                                listener.onProgress(item.file.getName(), bytesDone, totalBytes, filesDone);
                            }
                        }
                    }
                    zos.closeEntry();
                    if (summary.cancelled) {
                        break;
                    }
                    filesDone++;
                    summary.fileCount++;
                    if (listener != null) {
                        lastNotifyMs = System.currentTimeMillis();
                        listener.onProgress(item.file.getName(), bytesDone, totalBytes, filesDone);
                    }
                }
                zos.finish();
            }
        }
        return summary;
    }

    public static void exportSingleFile(final Context context, final File sourceFile, final Uri destUri) throws IOException {
        if (sourceFile == null || !sourceFile.isFile()) {
            throw new IOException("源文件不存在");
        }
        final byte[] buffer = new byte[BUFFER_SIZE];
        try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(sourceFile), BUFFER_SIZE);
             OutputStream raw = context.getContentResolver().openOutputStream(destUri)) {
            if (raw == null) {
                throw new IOException("无法写入导出目标");
            }
            try (BufferedOutputStream out = new BufferedOutputStream(raw, BUFFER_SIZE)) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }
        }
    }

    private static List<ExportItem> collectItems(final Context context, final ExportOptions options) {
        final List<ExportItem> items = new ArrayList<>();
        final File gameDir = GameStorage.preferredGameDir(context);

        if (options.includeSaves) {
            addDirectory(GameStorage.savesDir(context), "Save", items);
        }
        if (options.includeControls) {
            addDirectory(GameStorage.controlsDir(context), "controls", items);
        }
        if (options.includeExternalMaps) {
            final File download = new File(new File(gameDir, "Maps"), "Download");
            addDirectory(download, "Maps/Download", items);
        }
        if (options.includeCustomAssets) {
            for (final String dirName : GameStorage.CUSTOM_ASSET_DIRS) {
                addDirectory(new File(gameDir, dirName), dirName, items);
            }
        }
        if (options.includeCoreMpqs) {
            for (final String core : GameStorage.CORE) {
                final File file = new File(gameDir, core);
                if (file.isFile() && file.length() > 0) {
                    items.add(new ExportItem(file, core));
                }
            }
        }
        return items;
    }

    private static void addDirectory(final File dir, final String zipPrefix, final List<ExportItem> out) {
        if (dir == null || !dir.isDirectory()) {
            return;
        }
        final File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (final File child : children) {
            if (child.getName().endsWith(".tmp")) {
                continue;
            }
            if (child.isDirectory()) {
                addDirectory(child, zipPrefix + "/" + child.getName(), out);
            } else if (child.isFile()) {
                out.add(new ExportItem(child, zipPrefix + "/" + child.getName()));
            }
        }
    }
}
