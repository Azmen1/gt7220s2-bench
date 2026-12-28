package com.pitter.benchlauncher;

import android.content.Context;

import java.io.File;
import java.io.FileFilter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Scans internal storage (/mnt/sdcard) and external SD (/mnt/ext_sd) for media. */
public final class MediaScannerUtil {
    public static final String TYPE_BBOOK = "BBOOK";
    public static final String TYPE_EPUB = "EPUB";
    public static final String TYPE_CBZ = "CBZ";
    public static final String TYPE_TEXT = "TEXT";
    public static final String TYPE_PDF_RAW = "PDF";

    public static class MediaItem {
        public final String title;
        public final String path;
        public final String type;
        public final String storageLabel;
        public final long sizeBytes;
        public final int pageCount;
        public final String folderGenre;

        public MediaItem(String title, String path, String type, String storageLabel, long sizeBytes, int pageCount) {
            this(title, path, type, storageLabel, sizeBytes, pageCount, "");
        }

        public MediaItem(String title, String path, String type, String storageLabel, long sizeBytes, int pageCount, String folderGenre) {
            this.title = title;
            this.path = path;
            this.type = type;
            this.storageLabel = storageLabel;
            this.sizeBytes = sizeBytes;
            this.pageCount = pageCount;
            this.folderGenre = folderGenre == null ? "" : folderGenre;
        }
    }

    public static class TrackOption {
        public final String label;
        public final String path;

        public TrackOption(String label, String path) {
            this.label = label;
            this.path = path;
        }
    }

    private MediaScannerUtil() {}

    public static List<MediaItem> scanReadingItems() {
        String[][] roots = new String[][] {
                { "/mnt/sdcard/documents", "Interno", "" },
                { "/mnt/sdcard/Books", "Interno", "" },
                { "/mnt/sdcard/Manga", "Interno", "Mang\u00e1" },
                { "/mnt/ext_sd/PDFs", "SD", "" },
                { "/mnt/ext_sd/Books", "SD", "" },
                { "/mnt/ext_sd/Manga", "SD", "Mang\u00e1" },
                { "/mnt/sdcard/Download", "Interno", "" },
                { "/mnt/ext_sd/Download", "SD", "" }
        };
        List<MediaItem> result = new ArrayList<MediaItem>();
        Set<String> seenPaths = new HashSet<String>();
        Set<String> bbookStems = new HashSet<String>();
        List<File[]> rawPdfs = new ArrayList<File[]>();
        List<String> rawPdfLabels = new ArrayList<String>();
        List<String> rawPdfGenres = new ArrayList<String>();

        for (int r = 0; r < roots.length; r++) {
            File dir = new File(roots[r][0]);
            scanReadingDir(dir, roots[r][1], roots[r][2], 0, seenPaths, bbookStems, rawPdfs, rawPdfLabels, rawPdfGenres, result);
        }

        for (int i = 0; i < rawPdfs.size(); i++) {
            File dir = rawPdfs.get(i)[0];
            File f = rawPdfs.get(i)[1];
            String stem = stripExt(f.getName());
            String key = dir.getAbsolutePath() + "/" + stem.toLowerCase(Locale.US);
            if (!bbookStems.contains(key) && seenPaths.add(f.getAbsolutePath())) {
                result.add(new MediaItem(stem, f.getAbsolutePath(), TYPE_PDF_RAW, rawPdfLabels.get(i), f.length(), 0, rawPdfGenres.get(i)));
            }
        }

        sortByTitle(result);
        return result;
    }

    private static void scanReadingDir(
            File dir,
            String label,
            String folderGenre,
            int depth,
            Set<String> seenPaths,
            Set<String> bbookStems,
            List<File[]> rawPdfs,
            List<String> rawPdfLabels,
            List<String> rawPdfGenres,
            List<MediaItem> result) {
        if (!dir.exists() || !dir.isDirectory()) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (int i = 0; i < children.length; i++) {
            File f = children[i];
            String name = f.getName();
            if (name.startsWith(".")) continue;
            String lower = name.toLowerCase(Locale.US);

            if (f.isDirectory()) {
                if (lower.endsWith(".bbook")) {
                    File[] pages = listBbookPages(f);
                    if (pages.length > 0 && seenPaths.add(f.getAbsolutePath())) {
                        String stem = stripExt(name);
                        bbookStems.add(dir.getAbsolutePath() + "/" + stem.toLowerCase(Locale.US));
                        result.add(new MediaItem(stem, f.getAbsolutePath(), TYPE_BBOOK, label, dirSize(pages), pages.length, folderGenre));
                    }
                } else if (depth == 0 && !lower.equals(".thumbnails")) {
                    scanReadingDir(f, label, name.trim(), 1, seenPaths, bbookStems, rawPdfs, rawPdfLabels, rawPdfGenres, result);
                }
            } else if (f.isFile()) {
                if (lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".html") || lower.endsWith(".htm")) {
                    if (seenPaths.add(f.getAbsolutePath())) {
                        result.add(new MediaItem(stripExt(name), f.getAbsolutePath(), TYPE_TEXT, label, f.length(), 1, folderGenre));
                    }
                } else if (lower.endsWith(".epub")) {
                    if (seenPaths.add(f.getAbsolutePath())) {
                        result.add(new MediaItem(stripExt(name), f.getAbsolutePath(), TYPE_EPUB, label, f.length(), 0, folderGenre));
                    }
                } else if (lower.endsWith(".cbz")) {
                    if (seenPaths.add(f.getAbsolutePath())) {
                        String effectiveGenre = (folderGenre != null && folderGenre.length() > 0) ? folderGenre : "Mang\u00e1";
                        result.add(new MediaItem(stripExt(name), f.getAbsolutePath(), TYPE_CBZ, label, f.length(), 0, effectiveGenre));
                    }
                } else if (lower.endsWith(".pdf")) {
                    rawPdfs.add(new File[] { dir, f });
                    rawPdfLabels.add(label);
                    rawPdfGenres.add(folderGenre);
                }
            }
        }
    }

    public static List<MediaItem> scanVideoItems() {
        String[][] roots = new String[][] {
                { "/mnt/sdcard/Movies", "Interno" },
                { "/mnt/ext_sd/Videos", "SD" },
                { "/mnt/sdcard/Download", "Interno" },
                { "/mnt/ext_sd/Download", "SD" }
        };
        List<MediaItem> result = new ArrayList<MediaItem>();
        Set<String> seen = new HashSet<String>();
        for (int r = 0; r < roots.length; r++) {
            File dir = new File(roots[r][0]);
            String label = roots[r][1];
            if (!dir.exists() || !dir.isDirectory()) continue;
            File[] files = dir.listFiles();
            if (files == null) continue;
            for (int i = 0; i < files.length; i++) {
                File f = files[i];
                if (!f.isFile() || f.getName().startsWith(".")) continue;
                String lower = f.getName().toLowerCase(Locale.US);
                if (lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi")
                        || lower.endsWith(".m4v") || lower.endsWith(".3gp") || lower.endsWith(".webm")) {
                    if (seen.add(f.getAbsolutePath())) {
                        result.add(new MediaItem(stripExt(f.getName()), f.getAbsolutePath(), "VIDEO", label, f.length(), 0));
                    }
                }
            }
        }
        sortByTitle(result);
        return result;
    }

    public static List<MediaItem> scanImageItems() {
        String[][] roots = new String[][] {
                { "/mnt/sdcard/Pictures", "Interno" },
                { "/mnt/sdcard/DCIM", "Interno" },
                { "/mnt/ext_sd/Pictures", "SD" },
                { "/mnt/sdcard/Download", "Interno" },
                { "/mnt/ext_sd/Download", "SD" }
        };
        List<MediaItem> result = new ArrayList<MediaItem>();
        Set<String> seen = new HashSet<String>();
        for (int r = 0; r < roots.length; r++) {
            File dir = new File(roots[r][0]);
            scanImageDir(dir, roots[r][1], seen, result, 0);
        }
        sortByTitle(result);
        return result;
    }

    private static void scanImageDir(File dir, String label, Set<String> seen, List<MediaItem> out, int depth) {
        if (depth > 2 || !dir.exists() || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (int i = 0; i < files.length; i++) {
            File f = files[i];
            String name = f.getName();
            if (name.startsWith(".")) continue;
            String lower = name.toLowerCase(Locale.US);
            if (f.isDirectory()) {
                if (!lower.endsWith(".bbook") && !lower.equals(".thumbnails")) {
                    scanImageDir(f, label, seen, out, depth + 1);
                }
                continue;
            }
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".bmp")) {
                if (seen.add(f.getAbsolutePath())) {
                    out.add(new MediaItem(stripExt(name), f.getAbsolutePath(), "IMAGE", label, f.length(), 0));
                }
            }
        }
    }

    public static File[] listBbookPages(File bbookDir) {
        if (bbookDir == null || !bbookDir.isDirectory()) return new File[0];
        File[] pages = bbookDir.listFiles(new FileFilter() {
            @Override
            public boolean accept(File f) {
                if (!f.isFile()) return false;
                String lower = f.getName().toLowerCase(Locale.US);
                return (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png"))
                        && !lower.startsWith(".");
            }
        });
        if (pages == null) return new File[0];
        Arrays.sort(pages, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return pages;
    }

    public static List<TrackOption> findSubtitlesForVideo(File videoFile) {
        List<TrackOption> list = new ArrayList<TrackOption>();
        if (videoFile == null || videoFile.getParentFile() == null) return list;
        String stem = stripExt(videoFile.getName());
        File[] siblings = videoFile.getParentFile().listFiles();
        if (siblings == null) return list;
        Arrays.sort(siblings, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (int i = 0; i < siblings.length; i++) {
            File f = siblings[i];
            if (!f.isFile()) continue;
            String name = f.getName();
            if (!name.toLowerCase(Locale.US).endsWith(".srt")) continue;
            if (name.equalsIgnoreCase(stem + ".srt")) {
                list.add(new TrackOption("Padrão (SRT)", f.getAbsolutePath()));
            } else if (name.length() > stem.length() + 5
                    && name.substring(0, stem.length() + 1).equalsIgnoreCase(stem + ".")) {
                String tag = name.substring(stem.length() + 1, name.length() - 4);
                list.add(new TrackOption(tag.toUpperCase(Locale.US), f.getAbsolutePath()));
            }
        }
        return list;
    }

    public static List<TrackOption> findExtraAudioForVideo(File videoFile) {
        List<TrackOption> list = new ArrayList<TrackOption>();
        if (videoFile == null || videoFile.getParentFile() == null) return list;
        String stem = stripExt(videoFile.getName());
        String prefix = stem + ".audio.";
        File[] siblings = videoFile.getParentFile().listFiles();
        if (siblings == null) return list;
        Arrays.sort(siblings, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (int i = 0; i < siblings.length; i++) {
            File f = siblings[i];
            if (!f.isFile()) continue;
            String name = f.getName();
            String lower = name.toLowerCase(Locale.US);
            if ((lower.endsWith(".m4a") || lower.endsWith(".mp3") || lower.endsWith(".aac") || lower.endsWith(".ogg"))
                    && lower.startsWith(prefix.toLowerCase(Locale.US))) {
                String label = stripExt(name.substring(prefix.length()));
                if (label.length() == 0) label = "Faixa extra";
                list.add(new TrackOption(label.toUpperCase(Locale.US), f.getAbsolutePath()));
            }
        }
        return list;
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1048576L) return (bytes / 1024L) + " KB";
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }

    public static String formatTimeMs(int ms) {
        if (ms < 0) ms = 0;
        int totalSec = ms / 1000;
        int sec = totalSec % 60;
        int min = (totalSec / 60) % 60;
        int hrs = totalSec / 3600;
        if (hrs > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hrs, min, sec);
        }
        return String.format(Locale.US, "%02d:%02d", min, sec);
    }

    public static void ensureDefaultFolders(Context ctx) {
        File[] dirs = new File[] {
                new File("/mnt/sdcard/documents"),
                new File("/mnt/sdcard/Movies"),
                new File("/mnt/sdcard/Pictures")
        };
        for (int i = 0; i < dirs.length; i++) {
            if (!dirs[i].exists()) {
                dirs[i].mkdirs();
            }
        }
    }

    private static String stripExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static long dirSize(File[] files) {
        long sum = 0L;
        for (int i = 0; i < files.length; i++) {
            sum += files[i].length();
        }
        return sum;
    }

    private static void sortByTitle(List<MediaItem> items) {
        Collections.sort(items, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                return a.title.compareToIgnoreCase(b.title);
            }
        });
    }
}
