package com.tanzeelati.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    private static final int REQ_POST_NOTIFICATIONS = 1042;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(TanzeelatiMediaPlugin.class);
        super.onCreate(savedInstanceState);
        TanzeelatiMediaPlugin.handleSharedIntent(getIntent());
        UpdateCheckJobService.schedulePeriodic(this);
        TanzeelatiMediaPlugin.maybeAutoCheckUpdate(this);
        requestNotificationPermissionIfNeeded();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        TanzeelatiMediaPlugin.handleSharedIntent(intent);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    new String[] { Manifest.permission.POST_NOTIFICATIONS },
                    REQ_POST_NOTIFICATIONS
                );
            }
        }
    }
}
