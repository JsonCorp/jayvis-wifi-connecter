package com.jayvis.wificonnecter;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.provider.Settings;

import java.net.Inet4Address;

/** 무선 디버깅(Settings.Global.adb_wifi_enabled) 상태 조회/활성화. */
final class AdbWifi {

    /** Settings.Global.ADB_WIFI_ENABLED (@hide) */
    static final String ADB_WIFI_ENABLED = "adb_wifi_enabled";
    /** Settings.Global.ADB_ALLOWED_CONNECTION_TIME (@hide), 0 = 인증 만료 비활성화 */
    static final String ADB_ALLOWED_CONNECTION_TIME = "adb_allowed_connection_time";

    enum Result { ENABLED, ALREADY_ON, NO_PERMISSION, NO_WIFI, AUTO_OFF, FAILED }

    private AdbWifi() {}

    static boolean hasPermission(Context ctx) {
        return ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean isEnabled(Context ctx) {
        return Settings.Global.getInt(ctx.getContentResolver(), ADB_WIFI_ENABLED, 0) == 1;
    }

    static boolean isDevOptionsEnabled(Context ctx) {
        return Settings.Global.getInt(ctx.getContentResolver(),
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
    }

    static long allowedConnectionTime(Context ctx) {
        return Settings.Global.getLong(ctx.getContentResolver(), ADB_ALLOWED_CONNECTION_TIME, -1);
    }

    /** 현재 연결된 Wi-Fi 네트워크 (없으면 null). */
    static Network wifiNetwork(Context ctx) {
        ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return n;
        }
        return null;
    }

    /** Wi-Fi 인터페이스의 IPv4 주소 (없으면 null). */
    static String wifiIpv4(Context ctx) {
        Network n = wifiNetwork(ctx);
        if (n == null) return null;
        LinkProperties lp = ctx.getSystemService(ConnectivityManager.class).getLinkProperties(n);
        if (lp == null) return null;
        for (LinkAddress la : lp.getLinkAddresses()) {
            if (la.getAddress() instanceof Inet4Address) return la.getAddress().getHostAddress();
        }
        return null;
    }

    /**
     * 무선 디버깅을 켠다. Wi-Fi 미연결 상태에서 켜면 시스템(AdbDebuggingManager)이 즉시 다시 끄므로
     * Wi-Fi 연결이 확인된 경우에만 시도한다.
     *
     * @param manual 사용자가 직접 요청한 경우 true (자동 유지 설정과 무관하게 수행)
     */
    static Result enable(Context ctx, String reason, boolean manual) {
        if (!manual && !Prefs.isAutoEnabled(ctx)) return log(ctx, reason, Result.AUTO_OFF);
        if (!hasPermission(ctx)) return log(ctx, reason, Result.NO_PERMISSION);
        if (wifiNetwork(ctx) == null) return log(ctx, reason, Result.NO_WIFI);

        ContentResolver cr = ctx.getContentResolver();
        try {
            if (Prefs.isDisableAuthTimeout(ctx) && allowedConnectionTime(ctx) != 0) {
                Settings.Global.putLong(cr, ADB_ALLOWED_CONNECTION_TIME, 0);
            }
            if (isEnabled(ctx)) return log(ctx, reason, Result.ALREADY_ON);
            if (!isDevOptionsEnabled(ctx)) {
                Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1);
            }
            Settings.Global.putInt(cr, ADB_WIFI_ENABLED, 1);
            return log(ctx, reason, Result.ENABLED);
        } catch (SecurityException e) {
            return log(ctx, reason + " (" + e.getMessage() + ")", Result.FAILED);
        }
    }

    private static Result log(Context ctx, String reason, Result r) {
        // 감시 작업이 15분마다 돌기 때문에 ALREADY_ON 은 로그를 남기지 않는다
        if (r != Result.ALREADY_ON) Prefs.appendLog(ctx, reason + " → " + r);
        return r;
    }
}
