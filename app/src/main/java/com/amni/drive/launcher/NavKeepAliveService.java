package com.amni.drive.launcher;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import com.amni.drive.MainActivity;
public final class NavKeepAliveService extends Service {
    private static final String CHANNEL = "amni_nav_keep";
    private static final int ID = 47;
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Navigation", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = (Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this)).setSmallIcon(android.R.drawable.ic_menu_compass).setContentTitle("Amni-Drive navigation active").setContentText("Keeping Amni-Map live while driving").setContentIntent(open).setOngoing(true).setCategory(Notification.CATEGORY_NAVIGATION).build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(ID, n);
        } catch (Throwable ignored) { stopSelf(); return START_NOT_STICKY; }
        return START_STICKY;
    }
    public static void setActive(Context ctx, boolean on) {
        if (ctx == null) return;
        Intent i = new Intent(ctx.getApplicationContext(), NavKeepAliveService.class);
        try {
            if (on) {
                if (Build.VERSION.SDK_INT >= 26) ctx.getApplicationContext().startForegroundService(i);
                else ctx.getApplicationContext().startService(i);
            } else ctx.getApplicationContext().stopService(i);
        } catch (Throwable ignored) {}
    }
}
