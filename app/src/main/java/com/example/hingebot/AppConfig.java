package com.example.hingebot;

import android.content.Context;
import android.content.SharedPreferences;

public class AppConfig {

    public static final String DEV_BACKEND_URL  = "http://192.168.1.17:5000/api/v1";
    public static final String PROD_BACKEND_URL = "https://smartdiscoverybackend.vercel.app/api/v1";

    public static String BACKEND_BASE_URL = PROD_BACKEND_URL;

    private static final String PREF_NAME    = "hingebot_prefs";
    private static final String KEY_BASE_URL = "backend_base_url";
    private static final String KEY_RUNNING  = "automation_running";
    private static final String KEY_LIKES    = "total_likes";
    private static final String KEY_SKIPS    = "total_skips";
    private static final String KEY_TOTAL    = "total_actions";

    public static String sanitizeUrl(String url) {
        if (url == null || url.trim().isEmpty()) return PROD_BACKEND_URL;
        String cleanUrl = url.trim();
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            cleanUrl = "http://" + cleanUrl;
        }
        while (cleanUrl.endsWith("/")) {
            cleanUrl = cleanUrl.substring(0, cleanUrl.length() - 1);
        }
        if (!cleanUrl.endsWith("/api/v1")) {
            cleanUrl += "/api/v1";
        }
        while (cleanUrl.endsWith("/")) {
            cleanUrl = cleanUrl.substring(0, cleanUrl.length() - 1);
        }
        return cleanUrl;
    }

    public static String getBackendBaseUrl(Context context) {
        if (context == null) return sanitizeUrl(BACKEND_BASE_URL);
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_BASE_URL, PROD_BACKEND_URL);
        if (saved != null && (saved.contains("192.168.1.17") || saved.contains("localhost") || saved.contains("127.0.0.1"))) {
            saved = PROD_BACKEND_URL;
            prefs.edit().putString(KEY_BASE_URL, PROD_BACKEND_URL).apply();
        }
        String clean = sanitizeUrl(saved);
        BACKEND_BASE_URL = clean;
        return clean;
    }

    public static void setBackendBaseUrl(Context context, String url) {
        if (url == null || url.trim().isEmpty()) return;
        String cleanUrl = sanitizeUrl(url);
        BACKEND_BASE_URL = cleanUrl;
        if (context != null) {
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_BASE_URL, cleanUrl)
                    .apply();
        }
    }

    public static boolean isRunning(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_RUNNING, false);
    }

    public static void setRunning(Context context, boolean running) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_RUNNING, running).apply();
    }

    public static int getLikes(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt(KEY_LIKES, 0);
    }

    public static int getSkips(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt(KEY_SKIPS, 0);
    }

    public static int getTotal(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt(KEY_TOTAL, 0);
    }

    public static void incrementStats(Context context, boolean isLike) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        int likes = prefs.getInt(KEY_LIKES, 0);
        int skips = prefs.getInt(KEY_SKIPS, 0);
        int total = prefs.getInt(KEY_TOTAL, 0);

        if (isLike) likes++;
        else skips++;
        total++;

        prefs.edit()
                .putInt(KEY_LIKES, likes)
                .putInt(KEY_SKIPS, skips)
                .putInt(KEY_TOTAL, total)
                .apply();
    }

    public static void resetStats(Context context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_LIKES, 0)
                .putInt(KEY_SKIPS, 0)
                .putInt(KEY_TOTAL, 0)
                .apply();
    }
}
