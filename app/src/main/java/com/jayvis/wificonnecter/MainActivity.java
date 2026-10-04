package com.jayvis.wificonnecter;

import android.app.Activity;
import android.database.ContentObserver;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayDeque;

public class MainActivity extends Activity {

    /** adbd 가 무선 디버깅 연결 포트를 광고하는 mDNS 서비스 타입 (PC 스킬도 이걸 찾는다) */
    private static final String ADB_TLS_SERVICE = "_adb-tls-connect._tcp";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView endpoint, status, grantHelp, log;
    private NsdManager nsd;
    private NsdManager.DiscoveryListener discovery;
    private final ArrayDeque<NsdServiceInfo> resolveQueue = new ArrayDeque<>();
    private boolean resolving;
    private String foundEndpoint;

    private final ContentObserver settingsObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            // 켜진 직후 adbd 가 mDNS 광고를 시작할 때까지 약간 걸린다
            handler.postDelayed(MainActivity.this::restartDiscovery, 1500);
            refresh();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        endpoint = findViewById(R.id.endpoint);
        status = findViewById(R.id.status);
        grantHelp = findViewById(R.id.grant_help);
        log = findViewById(R.id.log);
        nsd = getSystemService(NsdManager.class);

        Switch swAuto = findViewById(R.id.sw_auto);
        swAuto.setChecked(Prefs.isAutoEnabled(this));
        swAuto.setOnCheckedChangeListener((b, on) -> {
            Prefs.setAutoEnabled(this, on);
            if (on) Scheduler.setupAll(this);
            refresh();
        });

        Switch swTimeout = findViewById(R.id.sw_timeout);
        swTimeout.setChecked(Prefs.isDisableAuthTimeout(this));
        swTimeout.setOnCheckedChangeListener((b, on) -> {
            Prefs.setDisableAuthTimeout(this, on);
            if (!on && AdbWifi.hasPermission(this)) {
                // 시스템 기본값(7일)으로 복원
                Settings.Global.putString(getContentResolver(), AdbWifi.ADB_ALLOWED_CONNECTION_TIME, null);
            }
            refresh();
        });

        Button btnEnable = findViewById(R.id.btn_enable);
        btnEnable.setOnClickListener(v -> {
            AdbWifi.enable(this, "수동 버튼", true);
            refresh();
        });
        findViewById(R.id.btn_refresh).setOnClickListener(v -> {
            restartDiscovery();
            refresh();
        });

        // 앱을 처음 실행하면(=stopped 상태 해제) 그때부터 부팅 브로드캐스트를 받을 수 있다
        Scheduler.setupAll(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(AdbWifi.ADB_WIFI_ENABLED), false, settingsObserver);
        restartDiscovery();
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        getContentResolver().unregisterContentObserver(settingsObserver);
        handler.removeCallbacksAndMessages(null);
        stopDiscovery();
    }

    private void refresh() {
        boolean perm = AdbWifi.hasPermission(this);
        boolean on = AdbWifi.isEnabled(this);
        String ip = AdbWifi.wifiIpv4(this);
        long authTime = AdbWifi.allowedConnectionTime(this);

        if (foundEndpoint != null && on) {
            endpoint.setText(foundEndpoint);
        } else if (on) {
            endpoint.setText((ip != null ? ip : "-") + " : 포트 탐색 중…");
        } else {
            endpoint.setText("무선 디버깅 꺼짐");
        }

        StringBuilder sb = new StringBuilder();
        sb.append("보안 설정 권한: ").append(perm ? "✅ 부여됨" : "❌ 없음 (아래 명령 1회 실행 필요)").append('\n');
        sb.append("무선 디버깅: ").append(on ? "✅ 켜짐" : "⬜ 꺼짐").append('\n');
        sb.append("Wi-Fi IP: ").append(ip != null ? ip : "Wi-Fi 미연결").append('\n');
        sb.append("개발자 옵션: ").append(AdbWifi.isDevOptionsEnabled(this) ? "켜짐" : "꺼짐").append('\n');
        sb.append("ADB 인증 만료: ")
                .append(authTime == 0 ? "사용 안 함" : authTime < 0 ? "기본값(7일)" : (authTime / 3600000) + "시간");
        status.setText(sb);

        grantHelp.setVisibility(perm ? View.GONE : View.VISIBLE);
        grantHelp.setText("PC(USB 연결)에서 1회 실행:\nadb shell pm grant " + getPackageName()
                + " android.permission.WRITE_SECURE_SETTINGS");

        log.setText(Prefs.getLog(this));
    }

    // ---- mDNS: 이 단말의 무선 디버깅 포트 확인 (PC 스킬이 보게 될 것과 같은 정보) ----

    private void restartDiscovery() {
        stopDiscovery();
        foundEndpoint = null;
        resolveQueue.clear();
        resolving = false;
        discovery = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int e) { discovery = null; }
            @Override public void onStopDiscoveryFailed(String t, int e) {}
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}
            @Override public void onServiceLost(NsdServiceInfo s) {}

            @Override
            public void onServiceFound(NsdServiceInfo s) {
                handler.post(() -> {
                    resolveQueue.add(s);
                    resolveNext();
                });
            }
        };
        nsd.discoverServices(ADB_TLS_SERVICE, NsdManager.PROTOCOL_DNS_SD, discovery);
    }

    private void stopDiscovery() {
        if (discovery == null) return;
        try {
            nsd.stopServiceDiscovery(discovery);
        } catch (IllegalArgumentException ignored) {
            // 이미 중지됨
        }
        discovery = null;
    }

    @SuppressWarnings("deprecation")
    private void resolveNext() {
        if (resolving || resolveQueue.isEmpty()) return;
        resolving = true;
        nsd.resolveService(resolveQueue.poll(), new NsdManager.ResolveListener() {
            @Override
            public void onResolveFailed(NsdServiceInfo s, int err) {
                handler.post(() -> { resolving = false; resolveNext(); });
            }

            @Override
            public void onServiceResolved(NsdServiceInfo s) {
                handler.post(() -> {
                    resolving = false;
                    String host = s.getHost() != null ? s.getHost().getHostAddress() : null;
                    // 같은 AP 의 다른 안드로이드 단말 광고는 무시하고 내 IP 와 일치하는 것만 사용
                    if (host != null && host.equals(AdbWifi.wifiIpv4(MainActivity.this))) {
                        foundEndpoint = host + ":" + s.getPort();
                        refresh();
                    }
                    resolveNext();
                });
            }
        });
    }
}
