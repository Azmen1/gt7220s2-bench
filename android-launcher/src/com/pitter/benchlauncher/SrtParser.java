package com.pitter.benchlauncher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lightweight SubRip (.srt) parser and time lookup engine (API 15 compatible). */
public class SrtParser {
    public static class Cue {
        public final int startMs;
        public final int endMs;
        public final String text;

        public Cue(int startMs, int endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    private static final Pattern TIME_PATTERN = Pattern.compile(
            "(\\d{2}):(\\d{2}):(\\d{2})[,\\.](\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2})[,\\.](\\d{3})");
    private static final Pattern TAG_PATTERN = Pattern.compile("<[^>]+>");

    private final List<Cue> cues = new ArrayList<Cue>();

    public static SrtParser load(File file) {
        SrtParser parser = new SrtParser();
        if (file == null || !file.isFile()) return parser;
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            String line;
            int startMs = -1;
            int endMs = -1;
            StringBuilder textBuf = new StringBuilder();
            boolean inText = false;

            while ((line = reader.readLine()) != null) {
                if (line.length() > 0 && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1);
                }
                String trimmed = line.trim();
                if (trimmed.length() == 0) {
                    if (inText && startMs >= 0 && textBuf.length() > 0) {
                        parser.cues.add(new Cue(startMs, endMs, textBuf.toString().trim()));
                    }
                    startMs = -1;
                    endMs = -1;
                    textBuf.setLength(0);
                    inText = false;
                    continue;
                }

                Matcher m = TIME_PATTERN.matcher(trimmed);
                if (m.find()) {
                    startMs = toMs(m.group(1), m.group(2), m.group(3), m.group(4));
                    endMs = toMs(m.group(5), m.group(6), m.group(7), m.group(8));
                    textBuf.setLength(0);
                    inText = true;
                } else if (inText) {
                    if (textBuf.length() > 0) textBuf.append('\n');
                    textBuf.append(TAG_PATTERN.matcher(trimmed).replaceAll(""));
                }
            }
            if (inText && startMs >= 0 && textBuf.length() > 0) {
                parser.cues.add(new Cue(startMs, endMs, textBuf.toString().trim()));
            }
        } catch (Exception ignored) {
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception ignored) {}
            }
        }
        return parser;
    }

    public String getTextAt(int positionMs) {
        // Binary search for matching cue
        int lo = 0;
        int hi = cues.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Cue c = cues.get(mid);
            if (positionMs < c.startMs) {
                hi = mid - 1;
            } else if (positionMs > c.endMs) {
                lo = mid + 1;
            } else {
                return c.text;
            }
        }
        return "";
    }

    public boolean isEmpty() {
        return cues.isEmpty();
    }

    private static int toMs(String hh, String mm, String ss, String ms) {
        int h = Integer.parseInt(hh);
        int m = Integer.parseInt(mm);
        int s = Integer.parseInt(ss);
        int millis = Integer.parseInt(ms);
        return ((h * 3600) + (m * 60) + s) * 1000 + millis;
    }
}
