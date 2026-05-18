package com.soundbooster.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.core.content.ContextCompat;

/**
 * BootReceiver – Listens for BOOT_COMPLETED and restarts the playback service.
 *
 * This ensures Sound Booster survives device reboots.
 * Requires: RECEIVE_BOOT_COMPLETED permission in the manifest.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)) {

            Intent serviceIntent = new Intent(context, AudioPlaybackService.class);
            serviceIntent.setAction(AudioPlaybackService.ACTION_START);

            // startForegroundService is required on API 26+
            ContextCompat.startForegroundService(context, serviceIntent);
        }
    }
}
