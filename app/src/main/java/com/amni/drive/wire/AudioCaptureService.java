package com.amni.drive.wire;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.IBinder;
public final class AudioCaptureService extends Service {
    public static final String CHANNEL = "amni_aap_audio";
    public static final int NOTIF_ID = 7739;
    public static final String ACTION_START = "com.amni.drive.wire.AUDIO_CAPTURE_START";
    public static final String ACTION_STOP = "com.amni.drive.wire.AUDIO_CAPTURE_STOP";
    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";
    @Override public IBinder onBind(Intent intent) { return null; }
    @SuppressWarnings("deprecation")
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            AaAudioStreamer.setProjection(null);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureChannel();
        Notification notif = buildNotif();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(NOTIF_ID, notif);
        int code = intent != null ? intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED) : Activity.RESULT_CANCELED;
        Intent data = intent == null ? null : Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? intent.getParcelableExtra(EXTRA_DATA, Intent.class) : intent.getParcelableExtra(EXTRA_DATA);
        if (code == Activity.RESULT_OK && data != null) {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            MediaProjection proj = null;
            try { proj = mpm.getMediaProjection(code, data); } catch (Throwable ignored) {}
            if (proj != null) {
                proj.registerCallback(new MediaProjection.Callback() {
                    @Override public void onStop() { AaAudioStreamer.setProjection(null); stopSelf(); }
                }, null);
                AaAudioStreamer.setProjection(proj);
            } else stopSelf();
        } else stopSelf();
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() { AaAudioStreamer.setProjection(null); super.onDestroy(); }
    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL, "Car Speaker Audio (AAP)", NotificationManager.IMPORTANCE_LOW));
    }
    @SuppressWarnings("deprecation")
    private Notification buildNotif() {
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Amni-Drive Car Audio").setContentText("Streaming media & navigation audio to car speakers").setSmallIcon(android.R.drawable.ic_lock_silent_mode_off).setOngoing(true).build();
    }
}
