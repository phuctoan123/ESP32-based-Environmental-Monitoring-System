package com.toandev.esp32_monitoring.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

public final class AppPrefs {
    private static final String PREFS_NAME = "esp32_monitoring_prefs";
    private static final String KEY_WS_URL = "ws_url";

    private AppPrefs() {}

    @NonNull
    public static String getWsUrl(@NonNull Context context, @NonNull String defaultWsUrl) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String v = prefs.getString(KEY_WS_URL, null);
        return v != null && !v.trim().isEmpty() ? v.trim() : defaultWsUrl;
    }

    public static void setWsUrl(@NonNull Context context, @NonNull String wsUrl) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_WS_URL, wsUrl.trim()).apply();
    }
}

