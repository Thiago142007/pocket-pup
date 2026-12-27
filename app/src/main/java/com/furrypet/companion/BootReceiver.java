package com.furrypet.companion;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/**
 * Optionally restores the floating screen pet gently after device reboot if it was active before.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            if (PetState.isOverlayRunningFlag(context) && Settings.canDrawOverlays(context)) {
                Intent svc = new Intent(context, PetOverlayService.class);
                svc.setAction(PetOverlayService.ACTION_START);
                context.startForegroundService(svc);
            }
        }
    }
}
