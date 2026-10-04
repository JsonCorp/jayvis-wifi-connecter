package com.jayvis.wificonnecter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * adb shell 에서의 수동 트리거 (설치 직후 초기화/테스트/복구용).
 *  - ENABLE        : 감시 작업 등록 + 즉시 켜기
 *  - SIMULATE_BOOT : BootReceiver 와 동일한 경로만 수행 (BOOT_COMPLETED 는 셸에서 보낼 수 없어서)
 */
public class CommandReceiver extends BroadcastReceiver {
    static final String ACTION_SIMULATE_BOOT = "com.jayvis.wificonnecter.SIMULATE_BOOT";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ACTION_SIMULATE_BOOT.equals(intent.getAction())) {
            Prefs.appendLog(ctx, "부팅 시뮬레이션 수신");
            Scheduler.setupAll(ctx);
            setResultData("SCHEDULED");
            return;
        }
        Scheduler.setupAll(ctx);
        AdbWifi.Result r = AdbWifi.enable(ctx, "adb 명령", true);
        setResultData(r.name());
    }
}
