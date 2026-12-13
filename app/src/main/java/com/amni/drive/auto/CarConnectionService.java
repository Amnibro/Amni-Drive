package com.amni.drive.auto;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.UiModeManager;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbAccessory;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.MainActivity;
import com.amni.drive.R;
import com.amni.drive.config.DriveConfig;
import com.amni.drive.wire.CarLink;
public final class CarConnectionService extends Service {
    private static final String CH_IDLE = "amni_car_idle", CH_LAUNCH = "amni_car_launch";
    private static final int NOTE_IDLE = 4201, NOTE_LAUNCH = 4202;
    private static final long LAUNCH_COOLDOWN_MS = 1800000L;
    private volatile DriveConfig cfg = DriveConfig.DEFAULT;
    private final AutoLaunchPolicy.Gate gate = new AutoLaunchPolicy.Gate();
    private volatile long lastLaunchMs = 0L;
    private Runnable cfgUnsub, linkUnsub;
    private boolean wasProj = false;
    public static void start(Context c) {
        try {
            Intent i = new Intent(c, CarConnectionService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {}
    }
    private AutoLaunchPolicy.Opts opts() { return new AutoLaunchPolicy.Opts(cfg.autoStartOnCar, cfg.autoStartOnPower, cfg.autoStartOnBluetooth, cfg.carBtMac); }
    private void connected(AutoLaunchPolicy.Trigger t, String via, String btMac, int btClass) {
        if (!AutoLaunchPolicy.allows(t, opts(), btMac, btClass)) return;
        boolean go;
        synchronized (gate) { go = gate.connected(t, SystemClock.elapsedRealtime()); }
        if (go) launchDrive(via);
    }
    private void disconnected(AutoLaunchPolicy.Trigger t) { synchronized (gate) { gate.disconnected(t, SystemClock.elapsedRealtime()); } }
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @SuppressWarnings("deprecation")
        @Override public void onReceive(Context c, Intent i) {
            String a = i != null ? i.getAction() : null;
            if (Intent.ACTION_POWER_CONNECTED.equals(a)) connected(AutoLaunchPolicy.Trigger.POWER, "charger", "", -1);
            else if (Intent.ACTION_POWER_DISCONNECTED.equals(a)) { disconnected(AutoLaunchPolicy.Trigger.POWER); if (cfg.autoStartOnPower) onDisconnect(); }
            else if (UsbManager.ACTION_USB_ACCESSORY_ATTACHED.equals(a)) {
                UsbAccessory acc = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory.class) : i.getParcelableExtra(UsbManager.EXTRA_ACCESSORY);
                if (acc != null && AutoLaunchPolicy.isCarAccessory(acc.getManufacturer(), acc.getModel())) connected(AutoLaunchPolicy.Trigger.USB_CAR, "car usb", "", -1);
            } else if (UsbManager.ACTION_USB_ACCESSORY_DETACHED.equals(a)) disconnected(AutoLaunchPolicy.Trigger.USB_CAR);
            else if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(a)) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                String mac = d != null && d.getAddress() != null ? d.getAddress() : "";
                int cls = -1;
                try { if (d != null && d.getBluetoothClass() != null) cls = d.getBluetoothClass().getDeviceClass(); } catch (Throwable ignored) {}
                connected(AutoLaunchPolicy.Trigger.BLUETOOTH, "car bluetooth", mac, cls);
            } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(a)) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                String mac = d != null && d.getAddress() != null ? d.getAddress() : "";
                int cls = -1;
                try { if (d != null && d.getBluetoothClass() != null) cls = d.getBluetoothClass().getDeviceClass(); } catch (Throwable ignored) {}
                if (AutoLaunchPolicy.allows(AutoLaunchPolicy.Trigger.BLUETOOTH, opts(), mac, cls)) { disconnected(AutoLaunchPolicy.Trigger.BLUETOOTH); onDisconnect(); }
            }
        }
    };
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override public void onCreate() {
        super.onCreate();
        ensureChannels();
        startForeground(NOTE_IDLE, idleNote());
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        f.addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED);
        f.addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
        if (getApplication() instanceof AmniDriveApp) cfgUnsub = ((AmniDriveApp) getApplication()).configStore.config.listen(v -> cfg = v);
        linkUnsub = CarLink.type.listen(t -> {
            boolean on = t != null && t == CarLink.CONNECTION_TYPE_PROJECTION;
            if (on && !wasProj) connected(AutoLaunchPolicy.Trigger.ANDROID_AUTO, "android auto", "", -1);
            if (!on && wasProj) disconnected(AutoLaunchPolicy.Trigger.ANDROID_AUTO);
            wasProj = on;
        });
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) { return START_STICKY; }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        try { unregisterReceiver(receiver); } catch (Throwable ignored) {}
        if (cfgUnsub != null) cfgUnsub.run();
        if (linkUnsub != null) linkUnsub.run();
        super.onDestroy();
    }
    private void launchDrive(String via) {
        long now = SystemClock.elapsedRealtime();
        if (lastLaunchMs != 0L && now - lastLaunchMs < LAUNCH_COOLDOWN_MS) return;
        lastLaunchMs = now;
        if (cfg.autoEnterCarMode) { try { ((UiModeManager) getSystemService(Context.UI_MODE_SERVICE)).enableCarMode(0); } catch (Throwable ignored) {} }
        Intent nav = MainActivity.openNavIntent(this);
        if (Settings.canDrawOverlays(this)) { try { startActivity(nav); return; } catch (Throwable ignored) {} }
        PendingIntent pi = PendingIntent.getActivity(this, 42, nav, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification note = new Notification.Builder(this, CH_LAUNCH).setSmallIcon(R.drawable.ic_amni_drive).setContentTitle(getString(R.string.app_name)).setContentText("Entering drive mode (" + via + ")").setCategory(Notification.CATEGORY_CALL).setContentIntent(pi).setFullScreenIntent(pi, true).setAutoCancel(true).setOngoing(false).build();
        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(NOTE_LAUNCH, note);
    }
    @SuppressLint("WrongConstant")
    private void onDisconnect() {
        if (cfg.autoEnterCarMode) { try { ((UiModeManager) getSystemService(Context.UI_MODE_SERVICE)).disableCarMode(0); } catch (Throwable ignored) {} }
        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTE_LAUNCH);
    }
    private void ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH_IDLE, "Car connect watch", NotificationManager.IMPORTANCE_MIN));
        nm.createNotificationChannel(new NotificationChannel(CH_LAUNCH, "Drive mode launch", NotificationManager.IMPORTANCE_HIGH));
    }
    private Notification idleNote() {
        return new Notification.Builder(this, CH_IDLE).setSmallIcon(R.drawable.ic_amni_drive).setContentTitle(getString(R.string.app_name)).setContentText("Ready - starts on car connect").setOngoing(true).build();
    }
}
