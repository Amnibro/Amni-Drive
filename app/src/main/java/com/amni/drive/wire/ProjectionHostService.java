package com.amni.drive.wire;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import com.amni.drive.map.LocationTracker;
import com.amni.drive.voice.VoiceSearch;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
public final class ProjectionHostService extends Service {
    public static final String TAG = "Amni.ProjectionHost", CHANNEL = "amni_projection", ACTION_STOP = "com.amni.drive.wire.STOP_PROJECTION";
    public static final int NOTIF_ID = 7733;
    public static volatile AmniProjectionEngine active;
    private AmniProjectionEngine engine;
    public static void start(Context ctx) {
        Intent i = new Intent(ctx, ProjectionHostService.class);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    public static void stop(Context ctx) { ctx.startService(new Intent(ctx, ProjectionHostService.class).setAction(ACTION_STOP)); }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onCreate() {
        super.onCreate();
        ensureChannel();
        if (Build.VERSION.SDK_INT >= 34) {
            int t = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE | (LocationTracker.hasLocationPermission(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0) | (VoiceSearch.hasMicPermission(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0);
            try { startForeground(NOTIF_ID, notif("Projection idle"), t); } catch (Throwable ignored) { startForeground(NOTIF_ID, notif("Projection idle"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE); }
        } else startForeground(NOTIF_ID, notif("Projection idle"));
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            if (engine != null) engine.stop();
            engine = null;
            update("Projection stopped");
            stopSelf();
        } else startProjection();
        return START_STICKY;
    }
    private void startProjection() {
        if (engine != null && engine.isRunning()) { update("Projection already live"); return; }
        AmniProjectionEngine eng = new AmniProjectionEngine(getApplicationContext());
        eng.onLog = s -> { Log.i(TAG, s); appendLog(s); };
        if (eng.start()) { engine = eng; update("FULL UI projecting"); active = eng; }
        else { update("Projection failed"); stopSelf(); }
    }
    @Override public void onDestroy() {
        if (engine != null) engine.stop();
        if (active == engine) active = null;
        engine = null;
        super.onDestroy();
    }
    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL, "Amni Projection", NotificationManager.IMPORTANCE_LOW));
    }
    @SuppressWarnings("deprecation")
    private Notification notif(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Amni Projection").setContentText(text).setSmallIcon(android.R.drawable.ic_menu_compass).setOngoing(true).build();
    }
    private void update(String text) { getSystemService(NotificationManager.class).notify(NOTIF_ID, notif(text)); }
    private void appendLog(String msg) {
        try {
            File f = new File(getFilesDir(), "aoa_probe/projection.log");
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            try (FileOutputStream os = new FileOutputStream(f, true)) { os.write((System.currentTimeMillis() + " " + msg + "\n").getBytes(StandardCharsets.UTF_8)); }
        } catch (Throwable ignored) {}
    }
}
