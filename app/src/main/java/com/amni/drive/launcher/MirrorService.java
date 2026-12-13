package com.amni.drive.launcher;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
public final class MirrorService extends Service {
    @Override public IBinder onBind(Intent i) { return null; }
    @SuppressWarnings("deprecation")
    @Override public int onStartCommand(Intent i, int flags, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("amni_mirror", "Apps on the car screen", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "amni_mirror").setContentTitle("Amni-Drive").setContentText("Showing your phone's app on the car screen").setSmallIcon(android.R.drawable.ic_menu_slideshow).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(77, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(77, n);
        Intent data = i != null ? (Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra("data", Intent.class) : i.getParcelableExtra("data")) : null;
        if (i != null && data != null) CarMirror.granted(this, i.getIntExtra("code", 0), data);
        else stopSelf();
        return START_NOT_STICKY;
    }
}
