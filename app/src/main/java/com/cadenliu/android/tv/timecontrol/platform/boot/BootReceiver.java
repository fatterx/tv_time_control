// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.platform.boot;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;

import com.cadenliu.android.tv.timecontrol.WatchService;
import com.cadenliu.android.tv.timecontrol.app.AppData;
import com.cadenliu.android.tv.timecontrol.platform.concurrent.AppWork;

public final class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "TvBootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        Context application = context.getApplicationContext();
        PendingResult pending = goAsync();
        AppWork.system(() -> isWatchServiceEnabled(application), enabled -> {
            if (!Boolean.TRUE.equals(enabled)) {
                pending.finish();
                return;
            }
            // Android binds the authorized service. Share the data load with its connection callback.
            AppData.load(application, data -> {
                try {
                    if (data == null) {
                        Log.w(TAG, "Could not prepare monitoring data at boot");
                    } else {
                        Log.i(TAG, "Monitoring data ready after boot");
                    }
                } finally {
                    pending.finish();
                }
            });
        });
    }

    private static boolean isWatchServiceEnabled(Context context) {
        ContentResolver resolver = context.getContentResolver();
        if (Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
            return false;
        }
        String enabled = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) {
            return false;
        }
        ComponentName watchService = new ComponentName(context, WatchService.class);
        for (String service : enabled.split(":")) {
            if (watchService.equals(ComponentName.unflattenFromString(service))) {
                return true;
            }
        }
        return false;
    }
}
