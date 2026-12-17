package com.tanzeelati.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class UpdateCheckJobService extends JobService {
    public static final int JOB_ID = 7742;
    private static final long PERIOD_MS = 6L * 60L * 60L * 1000L; // 6 hours

    private volatile boolean stopRequested = false;

    public static void schedulePeriodic(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        try {
            Context appCtx = ctx.getApplicationContext();
            JobScheduler scheduler = (JobScheduler) appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                if (scheduler.getPendingJob(JOB_ID) != null) {
                    return;
                }
            }
            ComponentName serviceName = new ComponentName(appCtx, UpdateCheckJobService.class);
            JobInfo info = new JobInfo.Builder(JOB_ID, serviceName)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD_MS)
                .setPersisted(false)
                .build();
            scheduler.schedule(info);
        } catch (Throwable ignored) {}
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        stopRequested = false;
        ExecutorService single = Executors.newSingleThreadExecutor();
        single.execute(() -> {
            try {
                if (!stopRequested) {
                    TanzeelatiMediaPlugin.checkAndNotifyAppUpdateStandalone(getApplicationContext());
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    jobFinished(params, false);
                } catch (Throwable ignored) {}
                single.shutdown();
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopRequested = true;
        return true;
    }
}
