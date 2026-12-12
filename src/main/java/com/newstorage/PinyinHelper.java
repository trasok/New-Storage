package com.newstorage;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Small pinyin helper for search. The table is generated from the public
 * pinyin-data project and shipped as a resource, so no extra dependency is
 * needed at runtime.
 */
public final class PinyinHelper {
    private static final Map<Character, String> READINGS = new HashMap<Character, String>();
    private static boolean loaded;

    private PinyinHelper() {
    }

    private static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        InputStream in = PinyinHelper.class.getResourceAsStream("/assets/newstorage/pinyin.dat");
        if (in == null) {
            return;
        }
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0 || line.length() <= tab + 1) {
                    continue;
                }
                READINGS.put(Character.valueOf(line.charAt(0)), line.substring(tab + 1).trim());
            }
        } catch (Throwable t) {
            // Pinyin is optional; ignore any loading problem.
        } finally {
            try {
                if (reader != null) {
                    reader.close();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean matches(String text, String query) {
        if (text == null || query == null) {
            return false;
        }
        load();
        String lower = text.toLowerCase(Locale.ROOT);
        String q = query.toLowerCase(Locale.ROOT).trim();
        if (q.length() == 0) {
            return true;
        }
        if (lower.contains(q)) {
            return true;
        }
        if (READINGS.isEmpty()) {
            return false;
        }
        String full = toPinyin(lower);
        String pinyinQuery = q.replace(" ", "");
        if (full.length() > 0 && pinyinQuery.length() > 0 && full.contains(pinyinQuery)) {
            return true;
        }
        String initials = toInitials(lower);
        return initials.length() > 0 && pinyinQuery.length() > 0 && initials.contains(pinyinQuery);
    }

    private static String toPinyin(String text) {
        StringBuilder builder = new StringBuilder(text.length() * 2);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String reading = READINGS.get(Character.valueOf(c));
            if (reading != null) {
                builder.append(reading);
            } else if (isAsciiLetterOrDigit(c)) {
                builder.append(Character.toLowerCase(c));
            }
        }
        return builder.toString();
    }

    private static String toInitials(String text) {
        StringBuilder builder = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String reading = READINGS.get(Character.valueOf(c));
            if (reading != null && reading.length() > 0) {
                builder.append(reading.charAt(0));
            } else if (isAsciiLetterOrDigit(c)) {
                builder.append(Character.toLowerCase(c));
            }
        }
        return builder.toString();
    }

    private static boolean isAsciiLetterOrDigit(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }
}
