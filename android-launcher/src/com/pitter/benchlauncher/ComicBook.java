package com.pitter.benchlauncher;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure Java CBZ (ZIP comic/manga) reader compatible with Android 4.0.4 (API 15) and host JVM.
 * Uses zero android.* imports and avoids Java 7+/API 19+ features (no try-with-resources or Integer.compare).
 */
public class ComicBook {
    public static final int DEFAULT_MAX_PAGE_BYTES = 12 * 1024 * 1024;

    private final ZipFile zipFile;
    public final String filePath;
    public final String title;
    public final List<String> pageEntries;

    private ComicBook(ZipFile zipFile, String filePath, String title, List<String> pageEntries) {
        this.zipFile = zipFile;
        this.filePath = filePath;
        this.title = title;
        this.pageEntries = Collections.unmodifiableList(pageEntries);
    }

    public static ComicBook open(File cbzFile) throws IOException {
        if (cbzFile == null || !cbzFile.isFile()) {
            throw new IOException("Arquivo CBZ n\u00e3o encontrado.");
        }

        ZipFile zip = new ZipFile(cbzFile);
        boolean success = false;
        try {
            List<String> pages = new ArrayList<String>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (name == null || name.length() == 0) continue;
                String norm = name.replace('\\', '/');
                if (norm.indexOf("__MACOSX/") >= 0) continue;
                String base = baseName(norm);
                if (base.startsWith(".")) continue;
                if (isImageName(base)) {
                    pages.add(name);
                }
            }

            Collections.sort(pages, new Comparator<String>() {
                @Override
                public int compare(String a, String b) {
                    return compareNatural(a, b);
                }
            });

            ComicBook book = new ComicBook(
                    zip,
                    cbzFile.getAbsolutePath(),
                    stripExtension(cbzFile.getName()),
                    pages);
            success = true;
            return book;
        } finally {
            if (!success) {
                try { zip.close(); } catch (IOException ignored) {}
            }
        }
    }

    public int getPageCount() {
        return pageEntries.size();
    }

    public synchronized byte[] readPageBytes(int pageIndex, int maxBytes) throws IOException {
        if (pageIndex < 0 || pageIndex >= pageEntries.size()) {
            throw new IndexOutOfBoundsException("P\u00e1gina inv\u00e1lida: " + pageIndex);
        }
        String entryName = pageEntries.get(pageIndex);
        ZipEntry entry = zipFile.getEntry(entryName);
        if (entry == null) {
            throw new IOException("P\u00e1gina n\u00e3o encontrada no CBZ: " + entryName);
        }
        InputStream in = null;
        try {
            in = zipFile.getInputStream(entry);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while (total < maxBytes && (n = in.read(buf, 0, Math.min(buf.length, maxBytes - total))) > 0) {
                baos.write(buf, 0, n);
                total += n;
            }
            return baos.toByteArray();
        } finally {
            if (in != null) {
                try { in.close(); } catch (IOException ignored) {}
            }
        }
    }

    public synchronized void close() {
        try {
            zipFile.close();
        } catch (IOException ignored) {}
    }

    public static int compareNatural(String a, String b) {
        if (a == b) return 0;
        if (a == null) return -1;
        if (b == null) return 1;

        int ia = 0;
        int ib = 0;
        int la = a.length();
        int lb = b.length();

        while (ia < la && ib < lb) {
            char ca = a.charAt(ia);
            char cb = b.charAt(ib);

            boolean da = isAsciiDigit(ca);
            boolean db = isAsciiDigit(cb);

            if (da && db) {
                int startA = ia;
                while (ia < la && isAsciiDigit(a.charAt(ia))) ia++;
                int startB = ib;
                while (ib < lb && isAsciiDigit(b.charAt(ib))) ib++;

                int nzA = startA;
                while (nzA < ia && a.charAt(nzA) == '0') nzA++;
                int nzB = startB;
                while (nzB < ib && b.charAt(nzB) == '0') nzB++;

                int lenA = ia - nzA;
                int lenB = ib - nzB;
                if (lenA != lenB) {
                    return lenA < lenB ? -1 : 1;
                }
                for (int k = 0; k < lenA; k++) {
                    char daChar = a.charAt(nzA + k);
                    char dbChar = b.charAt(nzB + k);
                    if (daChar != dbChar) {
                        return daChar < dbChar ? -1 : 1;
                    }
                }
                int rawLenA = ia - startA;
                int rawLenB = ib - startB;
                if (rawLenA != rawLenB) {
                    return rawLenA < rawLenB ? -1 : 1;
                }
            } else {
                char laChar = Character.toLowerCase(ca);
                char lbChar = Character.toLowerCase(cb);
                if (laChar != lbChar) {
                    return laChar < lbChar ? -1 : 1;
                }
                ia++;
                ib++;
            }
        }

        if (la != lb) {
            return la < lb ? -1 : 1;
        }
        return a.compareTo(b);
    }

    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isImageName(String name) {
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".jpg")
                || lower.endsWith(".jpeg")
                || lower.endsWith(".png")
                || lower.endsWith(".bmp")
                || lower.endsWith(".webp");
    }

    private static String baseName(String normPath) {
        int slash = normPath.lastIndexOf('/');
        return slash >= 0 ? normPath.substring(slash + 1) : normPath;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
