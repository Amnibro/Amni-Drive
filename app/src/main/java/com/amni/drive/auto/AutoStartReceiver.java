package com.amni.drive.auto;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.amni.drive.launcher.CarEngine;
import com.amni.drive.shell.SelfAdb;
import com.amni.drive.wire.CarSession;
public final class AutoStartReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String a = intent != null ? intent.getAction() : null;
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            CarEngine.init(context);
            SelfAdb.keepAlive(context, 4000L);
            CarSession.relinkAfterUpdate(context);
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(a)) {
            CarConnectionService.start(context);
            if (Intent.ACTION_BOOT_COMPLETED.equals(a)) {
                CarEngine.init(context);
                SelfAdb.keepAlive(context);
            }
        }
    }
}
