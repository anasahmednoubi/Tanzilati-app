package com.tanzeelati.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class DownloadActionReceiver extends BroadcastReceiver {
    public static final String ACTION_PAUSE = "com.tanzeelati.app.ACTION_DL_PAUSE";
    public static final String ACTION_RESUME = "com.tanzeelati.app.ACTION_DL_RESUME";
    public static final String ACTION_CANCEL = "com.tanzeelati.app.ACTION_DL_CANCEL";
    public static final String EXTRA_JOB_ID = "jobId";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        String jobId = intent.getStringExtra(EXTRA_JOB_ID);
        if (jobId == null || jobId.trim().isEmpty()) return;

        if (ACTION_PAUSE.equals(action)) {
            TanzeelatiMediaPlugin.pauseJobFromNotification(context, jobId);
        } else if (ACTION_RESUME.equals(action)) {
            TanzeelatiMediaPlugin.resumeJobFromNotification(context, jobId);
        } else if (ACTION_CANCEL.equals(action)) {
            TanzeelatiMediaPlugin.cancelJobFromNotification(context, jobId);
        }
    }
}
