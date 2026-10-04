package com.jayvis.wificonnecter;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Prefs {
    private static final String NAME = "prefs";
    private static final String KEY_AUTO = "auto_enabled";
    private static final String KEY_NO_TIMEOUT = "disable_auth_timeout";
    private static final String KEY_LOG = "log";
    private static final int MAX_LOG_LINES = 40;

    private Prefs() {}

    private static SharedPreferences sp(Context ctx) {
        return ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static boolean isAutoEnabled(Context ctx) { return sp(ctx).getBoolean(KEY_AUTO, true); }

    static void setAutoEnabled(Context ctx, boolean v) { sp(ctx).edit().putBoolean(KEY_AUTO, v).apply(); }

    static boolean isDisableAuthTimeout(Context ctx) { return sp(ctx).getBoolean(KEY_NO_TIMEOUT, true); }

    static void setDisableAuthTimeout(Context ctx, boolean v) {
        sp(ctx).edit().putBoolean(KEY_NO_TIMEOUT, v).apply();
    }

    static synchronized void appendLog(Context ctx, String msg) {
        String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
        String[] lines = (ts + "  " + msg + "\n" + sp(ctx).getString(KEY_LOG, "")).split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, MAX_LOG_LINES); i++) sb.append(lines[i]).append('\n');
        sp(ctx).edit().putString(KEY_LOG, sb.toString()).apply();
    }

    static String getLog(Context ctx) { return sp(ctx).getString(KEY_LOG, ""); }
}
