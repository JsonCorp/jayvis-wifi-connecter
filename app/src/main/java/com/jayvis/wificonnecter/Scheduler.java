package com.jayvis.wificonnecter;

import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;

/**
 * 무선 디버깅 자동 활성화 트리거:
 *  1) (주) Wi-Fi 연결 시 ConnectivityManager → PendingIntent → NetworkReceiver.
 *     등록은 재부팅 시 사라지므로 BootReceiver 가 매번 재등록한다.
 *  2) (보조) Wi-Fi 연결 조건 15분 주기 감시 Job (persisted → 재부팅 후에도 유지).
 *     대기 버킷에 따라 지연될 수 있어 보조 용도로만 사용.
 */
final class Scheduler {
    private static final int JOB_PERIODIC = 2;
    private static final long PERIODIC_MS = 15 * 60 * 1000L;

    private Scheduler() {}

    private static NetworkRequest wifiRequest() {
        return new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                // 인터넷이 안 되는 AP(사내 테스트망 등)에서도 동작하도록 INTERNET capability 제거
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
    }

    static void setupAll(Context ctx) {
        registerNetworkCallback(ctx);
        schedulePeriodic(ctx);
    }

    static void registerNetworkCallback(Context ctx) {
        ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
        PendingIntent pi = networkPendingIntent(ctx);
        try {
            cm.unregisterNetworkCallback(pi);
        } catch (IllegalArgumentException ignored) {
            // 미등록 상태
        }
        cm.registerNetworkCallback(wifiRequest(), pi);
    }

    private static PendingIntent networkPendingIntent(Context ctx) {
        Intent i = new Intent(ctx, NetworkReceiver.class);
        // 시스템이 EXTRA_NETWORK 등을 채워 넣으므로 MUTABLE 필요
        return PendingIntent.getBroadcast(ctx, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
    }

    static void schedulePeriodic(Context ctx) {
        JobScheduler js = ctx.getSystemService(JobScheduler.class);
        if (js.getPendingJob(JOB_PERIODIC) != null) return;
        JobInfo job = new JobInfo.Builder(JOB_PERIODIC, new ComponentName(ctx, EnableJobService.class))
                .setRequiredNetwork(wifiRequest())
                .setPeriodic(PERIODIC_MS)
                .setPersisted(true)
                .build();
        js.schedule(job);
    }
}
