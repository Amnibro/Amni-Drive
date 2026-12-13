package com.amni.drive.wire;
import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbAccessory;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.config.ConfigStore;
import com.amni.drive.config.DriveConfig;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
public final class AaSessionWatchService extends Service {
    public static final String TAG = "Amni.AaWatch", CHANNEL = "amni_aa_watch";
    public static final int NOTIF_ID = 7733;
    public static final String ACTION_TICK = "com.amni.drive.wire.WATCH_TICK", ACTION_CLAIM_OWN = "com.amni.drive.wire.WATCH_CLAIM_OWN";
    private BroadcastReceiver receiver;
    private ScheduledFuture<?> tickTask;
    private volatile String lastMode = DriveConfig.PATH_AUTO;
    public static void start(Context ctx) {
        Intent i = new Intent(ctx, AaSessionWatchService.class);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }
    public static void tick(Context ctx) { start(ctx); ctx.startService(new Intent(ctx, AaSessionWatchService.class).setAction(ACTION_TICK)); }
    public static void claimOwn(Context ctx) { start(ctx); ctx.startService(new Intent(ctx, AaSessionWatchService.class).setAction(ACTION_CLAIM_OWN)); }
    @Override public IBinder onBind(Intent intent) { return null; }
    private ConfigStore store() { return getApplication() instanceof AmniDriveApp ? ((AmniDriveApp) getApplication()).configStore : new ConfigStore(this); }
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override public void onCreate() {
        super.onCreate();
        CarLink.start(this);
        ensureChannel();
        startForeground(NOTIF_ID, buildNotif("AA dual-path watch"));
        IntentFilter filter = new IntentFilter();
        filter.addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED);
        filter.addAction(AoaProbeService.ACTION_USB_STATE);
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent intent) {
                if (intent == null || intent.getAction() == null) return;
                String a = intent.getAction();
                if (UsbManager.ACTION_USB_ACCESSORY_ATTACHED.equals(a)) log("WATCH ATTACHED gearhead=" + gearheadAlive() + " mode=" + lastMode);
                else if (UsbManager.ACTION_USB_ACCESSORY_DETACHED.equals(a)) log("WATCH DETACHED gearhead=" + gearheadAlive() + " mode=" + lastMode);
                else if (AoaProbeService.ACTION_USB_STATE.equals(a)) log("WATCH USB connected=" + intent.getBooleanExtra("connected", false) + " configured=" + intent.getBooleanExtra("configured", false) + " accessory=" + intent.getBooleanExtra("accessory", false) + " gearhead=" + gearheadAlive() + " mode=" + lastMode);
            }
        };
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver, filter);
        tickTask = Bg.SCHED.scheduleAtFixedRate(() -> {
            try {
                lastMode = store().current().aaPathMode;
                boolean gh = gearheadAlive(), acc = accessoryPresent();
                log("tick mode=" + lastMode + " gearhead=" + gh + " carConn=" + CarLink.type.get() + " accessory=" + acc);
                updateNotif("PASSIVE " + lastMode + " · gh=" + gh + " · car=" + CarLink.type.get() + " · acc=" + acc);
            } catch (Throwable ignored) {}
        }, 0L, 8_000L, TimeUnit.MILLISECONDS);
        log("AaSessionWatch started passive");
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_TICK.equals(a)) Bg.io(() -> { lastMode = store().current().aaPathMode; log("forced tick mode=" + lastMode + " gearhead=" + gearheadAlive() + " accessory=" + accessoryPresent()); });
        else if (ACTION_CLAIM_OWN.equals(a)) { log("explicit OWN claim requested"); AoaProbeService.claim(this); }
        return START_STICKY;
    }
    @Override public void onDestroy() {
        if (tickTask != null) tickTask.cancel(true);
        try { unregisterReceiver(receiver); } catch (Throwable ignored) {}
        super.onDestroy();
    }
    @SuppressWarnings("deprecation")
    private boolean gearheadAlive() {
        if (CarLink.isConnected()) return true;
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> procs = am != null ? am.getRunningAppProcesses() : null;
            if (procs != null) for (ActivityManager.RunningAppProcessInfo p : procs) if (p.processName != null && p.processName.startsWith("com.google.android.projection.gearhead")) return true;
        } catch (Throwable ignored) {}
        return false;
    }
    private boolean accessoryPresent() {
        try {
            UsbAccessory[] list = ((UsbManager) getSystemService(USB_SERVICE)).getAccessoryList();
            return list != null && list.length > 0;
        } catch (Throwable ignored) { return false; }
    }
    private void log(String msg) {
        Log.i(TAG, msg);
        String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        byte[] bytes = (new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date()) + " " + msg + "\n").getBytes(StandardCharsets.UTF_8);
        try {
            File dir = new File(getFilesDir(), "aoa_probe");
            if (!dir.exists()) dir.mkdirs();
            try (FileOutputStream os = new FileOutputStream(new File(dir, "watch-" + day + ".log"), true)) { os.write(bytes); }
        } catch (Throwable ignored) {}
        try {
            File ext = getExternalFilesDir(null);
            if (ext != null) {
                File dir = new File(ext, "aoa_probe");
                if (!dir.exists()) dir.mkdirs();
                try (FileOutputStream os = new FileOutputStream(new File(dir, "watch-" + day + ".log"), true)) { os.write(bytes); }
            }
        } catch (Throwable ignored) {}
    }
    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL, "Amni AA dual-path", NotificationManager.IMPORTANCE_LOW));
    }
    @SuppressWarnings("deprecation")
    private Notification buildNotif(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Amni dual-path").setContentText(text).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setOngoing(true).build();
    }
    private void updateNotif(String text) { try { getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotif(text)); } catch (Throwable ignored) {} }
}
