package com.jayvis.wificonnecter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        String reason = Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) ? "부팅 완료" : "앱 업데이트";
        Prefs.appendLog(ctx, reason + " 수신");
        Scheduler.setupAll(ctx);
    }
}
