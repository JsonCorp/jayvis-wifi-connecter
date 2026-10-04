package com.jayvis.wificonnecter;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** 보조 주기 감시: 무선 디버깅이 꺼져 있으면 다시 켠다. */
public class EnableJobService extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        AdbWifi.enable(this, "주기 감시", false);
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
