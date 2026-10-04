package com.jayvis.wificonnecter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

/**
 * Wi-Fi 연결 콜백 (등록 시점에 이미 연결되어 있으면 즉시 1회 호출됨).
 * JobScheduler 는 앱 대기 버킷(RARE/NEVER)에 따라 수 시간 지연될 수 있어 여기서 직접 처리한다.
 * 시스템의 네트워크 변경 처리와 겹치지 않도록 3초 뒤에 켠다.
 */
public class NetworkReceiver extends BroadcastReceiver {
    private static final long DELAY_MS = 3000;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        Context app = ctx.getApplicationContext();
        PendingResult pending = goAsync();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                AdbWifi.enable(app, "Wi-Fi 연결", false);
            } finally {
                pending.finish();
            }
        }, DELAY_MS);
    }
}
