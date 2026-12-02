package com.amni.drive.auto
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.amni.drive.launcher.CarEngine
import com.amni.drive.shell.SelfAdb
import com.amni.drive.wire.CarSession
class AutoStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            CarEngine.init(context)
            SelfAdb.keepAlive(context, 4000L)
            CarSession.relinkAfterUpdate(context)
        } else if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            CarConnectionService.start(context)
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                CarEngine.init(context)
                SelfAdb.keepAlive(context)
            }
        }
    }
}
