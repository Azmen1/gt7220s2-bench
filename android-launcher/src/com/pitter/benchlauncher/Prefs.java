package com.pitter.benchlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Persistent settings and reading/video playback resume state. */
public final class Prefs {
    private static final String PREF_NAME = "bench_launcher_prefs";

    private static final String KEY_PC_IP = "pc_ip";
    private static final String KEY_PC_PORT = "pc_port";
    private static final String KEY_BRIGHTNESS = "brightness";
    private static final String KEY_ROTATION_MODE = "rotation_mode";
    private static final String KEY_READ_DARK = "read_dark";

    public static final int ROTATION_AUTO = 0;
    public static final int ROTATION_REVERSE_180 = 1;
    public static final int ROTATION_NORMAL = 2;

    public static final String GENRE_NONE_SENTINEL = "__NONE__";
    public static final String[] DEFAULT_GENRES = new String[] {
            "Cl\u00e1ssicos",
            "Fic\u00e7\u00e3o",
            "Filosofia",
            "Fantasia",
            "Mang\u00e1",
            "Hist\u00f3ria",
            "T\u00e9cnico",
            "Estudos",
            "Biografia"
    };

    private static final String KEY_CUSTOM_GENRES = "custom_genres_list";
    private static final String KEY_SELECTED_READING_GENRE = "selected_reading_genre";
    private static final String KEY_MANGA_RTL = "read_manga_rtl";
    private static final String KEY_READ_SEPIA = "read_sepia";
    private static final String KEY_READ_FONT_SP = "read_font_sp";

    private static final String KEY_LAST_READ_PATH = "last_read_path";
    private static final String KEY_LAST_READ_TITLE = "last_read_title";
    private static final String KEY_LAST_READ_TYPE = "last_read_type";
    private static final String KEY_LAST_READ_POS = "last_read_pos";

    private static final String KEY_LAST_VIDEO_PATH = "last_video_path";
    private static final String KEY_LAST_VIDEO_TITLE = "last_video_title";
    private static final String KEY_LAST_VIDEO_POS = "last_video_pos";

    private Prefs() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static String getPcIp(Context ctx) {
        return prefs(ctx).getString(KEY_PC_IP, "192.168.2.109");
    }

    public static int getPcPort(Context ctx) {
        return prefs(ctx).getInt(KEY_PC_PORT, 8765);
    }

    public static void setPcAddress(Context ctx, String ip, int port) {
        String cleanIp = ip == null ? "192.168.2.109" : ip.trim();
        if (cleanIp.length() == 0) {
            cleanIp = "192.168.2.109";
        }
        int validPort = (port > 0 && port <= 65535) ? port : 8765;
        prefs(ctx).edit()
                .putString(KEY_PC_IP, cleanIp)
                .putInt(KEY_PC_PORT, validPort)
                .commit();
    }

    public static float getBrightness(Context ctx) {
        return prefs(ctx).getFloat(KEY_BRIGHTNESS, -1.0f);
    }

    public static void setBrightness(Context ctx, float value) {
        float clamped = value;
        if (clamped >= 0.0f) {
            if (clamped < 0.08f) clamped = 0.08f;
            if (clamped > 1.0f) clamped = 1.0f;
        }
        prefs(ctx).edit().putFloat(KEY_BRIGHTNESS, clamped).commit();
    }

    public static int getRotationMode(Context ctx) {
        return prefs(ctx).getInt(KEY_ROTATION_MODE, ROTATION_AUTO);
    }

    public static void setRotationMode(Context ctx, int mode) {
        int clean = (mode >= ROTATION_AUTO && mode <= ROTATION_NORMAL) ? mode : ROTATION_AUTO;
        prefs(ctx).edit().putInt(KEY_ROTATION_MODE, clean).commit();
    }

    public static boolean isReadDark(Context ctx) {
        return prefs(ctx).getBoolean(KEY_READ_DARK, true);
    }

    public static void setReadDark(Context ctx, boolean dark) {
        prefs(ctx).edit().putBoolean(KEY_READ_DARK, dark).commit();
    }

    public static boolean isReadSepia(Context ctx) {
        return prefs(ctx).getBoolean(KEY_READ_SEPIA, false);
    }

    public static void setReadSepia(Context ctx, boolean sepia) {
        prefs(ctx).edit().putBoolean(KEY_READ_SEPIA, sepia).commit();
    }

    public static int getReadFontSp(Context ctx) {
        return prefs(ctx).getInt(KEY_READ_FONT_SP, 20);
    }

    public static void setReadFontSp(Context ctx, int sp) {
        int clamped = sp;
        if (clamped < 14) clamped = 14;
        if (clamped > 36) clamped = 36;
        prefs(ctx).edit().putInt(KEY_READ_FONT_SP, clamped).commit();
    }

    public static void saveReadProgress(Context ctx, String path, String title, String type, int pos) {
        if (path == null || path.length() == 0) return;
        String key = "read_pos_" + Integer.toHexString(path.hashCode());
        prefs(ctx).edit()
                .putString(KEY_LAST_READ_PATH, path)
                .putString(KEY_LAST_READ_TITLE, title == null ? "" : title)
                .putString(KEY_LAST_READ_TYPE, type == null ? "" : type)
                .putInt(KEY_LAST_READ_POS, pos)
                .putInt(key, pos)
                .commit();
    }

    public static int getReadPosition(Context ctx, String path) {
        if (path == null) return 0;
        String key = "read_pos_" + Integer.toHexString(path.hashCode());
        return prefs(ctx).getInt(key, 0);
    }

    public static void saveEpubScroll(Context ctx, String path, int scrollY) {
        if (path == null || path.length() == 0) return;
        String key = "read_epub_scroll_" + Integer.toHexString(path.hashCode());
        prefs(ctx).edit().putInt(key, Math.max(0, scrollY)).commit();
    }

    public static int getEpubScroll(Context ctx, String path) {
        if (path == null) return 0;
        String key = "read_epub_scroll_" + Integer.toHexString(path.hashCode());
        return prefs(ctx).getInt(key, 0);
    }

    public static String getLastReadPath(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_READ_PATH, "");
    }

    public static String getLastReadTitle(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_READ_TITLE, "");
    }

    public static String getLastReadType(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_READ_TYPE, "");
    }

    public static int getLastReadPos(Context ctx) {
        return prefs(ctx).getInt(KEY_LAST_READ_POS, 0);
    }

    public static void saveVideoProgress(Context ctx, String path, String title, int posMs) {
        if (path == null || path.length() == 0) return;
        String key = "video_pos_" + Integer.toHexString(path.hashCode());
        prefs(ctx).edit()
                .putString(KEY_LAST_VIDEO_PATH, path)
                .putString(KEY_LAST_VIDEO_TITLE, title == null ? "" : title)
                .putInt(KEY_LAST_VIDEO_POS, posMs)
                .putInt(key, posMs)
                .commit();
    }

    public static int getVideoPosition(Context ctx, String path) {
        if (path == null) return 0;
        String key = "video_pos_" + Integer.toHexString(path.hashCode());
        return prefs(ctx).getInt(key, 0);
    }

    public static String getLastVideoPath(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_VIDEO_PATH, "");
    }

    public static String getLastVideoTitle(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_VIDEO_TITLE, "");
    }

    public static int getLastVideoPos(Context ctx) {
        return prefs(ctx).getInt(KEY_LAST_VIDEO_POS, 0);
    }

    public static String getBookGenreOverride(Context ctx, String path) {
        if (path == null || path.length() == 0) return "";
        String key = "book_genre_" + Integer.toHexString(path.hashCode());
        return prefs(ctx).getString(key, "");
    }

    public static void setBookGenreOverride(Context ctx, String path, String genre) {
        if (path == null || path.length() == 0) return;
        String key = "book_genre_" + Integer.toHexString(path.hashCode());
        String clean = genre == null ? "" : genre.trim();
        if (clean.length() == 0) {
            prefs(ctx).edit().putString(key, GENRE_NONE_SENTINEL).commit();
        } else {
            prefs(ctx).edit().putString(key, clean).commit();
            addCustomGenre(ctx, clean);
        }
    }

    public static String resolveBookGenre(Context ctx, MediaScannerUtil.MediaItem item) {
        if (item == null) return "";
        String override = getBookGenreOverride(ctx, item.path);
        if (GENRE_NONE_SENTINEL.equals(override)) {
            return "";
        }
        if (override.length() > 0) {
            return override;
        }
        return item.folderGenre == null ? "" : item.folderGenre.trim();
    }

    public static List<String> getCustomGenres(Context ctx) {
        String raw = prefs(ctx).getString(KEY_CUSTOM_GENRES, "");
        List<String> list = new ArrayList<String>();
        if (raw == null || raw.length() == 0) return list;
        String[] parts = raw.split("\n");
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i].trim();
            if (p.length() > 0) {
                list.add(p);
            }
        }
        return list;
    }

    public static void addCustomGenre(Context ctx, String genre) {
        if (genre == null) return;
        String clean = genre.replace('\n', ' ').trim();
        if (clean.length() == 0 || GENRE_NONE_SENTINEL.equals(clean)) return;
        for (int i = 0; i < DEFAULT_GENRES.length; i++) {
            if (DEFAULT_GENRES[i].equalsIgnoreCase(clean)) {
                return;
            }
        }
        List<String> existing = getCustomGenres(ctx);
        for (int i = 0; i < existing.size(); i++) {
            if (existing.get(i).equalsIgnoreCase(clean)) {
                return;
            }
        }
        existing.add(clean);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < existing.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(existing.get(i));
        }
        prefs(ctx).edit().putString(KEY_CUSTOM_GENRES, sb.toString()).commit();
    }

    public static String getSelectedReadingGenre(Context ctx) {
        return prefs(ctx).getString(KEY_SELECTED_READING_GENRE, "");
    }

    public static void setSelectedReadingGenre(Context ctx, String genre) {
        prefs(ctx).edit().putString(KEY_SELECTED_READING_GENRE, genre == null ? "" : genre).commit();
    }

    public static boolean isMangaRtl(Context ctx) {
        return prefs(ctx).getBoolean(KEY_MANGA_RTL, true);
    }

    public static void setMangaRtl(Context ctx, boolean rtl) {
        prefs(ctx).edit().putBoolean(KEY_MANGA_RTL, rtl).commit();
    }
}
