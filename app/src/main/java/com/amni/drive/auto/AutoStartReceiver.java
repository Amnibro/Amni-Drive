package com.amni.drive.auto;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
public final class AutoStartReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String a = intent != null ? intent.getAction() : null;
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(a)) {
            CarConnectionService.start(context);
        }
    }
}