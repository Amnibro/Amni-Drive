package com.amni.drive.media;
import android.annotation.SuppressLint;
import android.app.Application;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbManager;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;
import com.amni.drive.Bg;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.wire.AaAudioStreamer;
import com.amni.drive.wire.CarBluetooth;
import com.amni.drive.wire.CarSession;
import java.util.concurrent.ScheduledFuture;
public final class CarDisconnectPause {
    private static final String TAG = "Amni.CarPause";
    private static final long GRACE_MS = 4000L;
    public static final int NOISY = 1, USB = 2, BLUETOOTH = 3, SESSION = 4;
    private static boolean installed = false;
    private static boolean wasLive = false;
    private static volatile ScheduledFuture<?> pendingPause;
    private static int kindOf(String action) {
        return AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(action) ? NOISY : UsbManager.ACTION_USB_ACCESSORY_DETACHED.equals(action) ? USB : BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action) ? BLUETOOTH : 0;
    }
    public static void onEvent(Context ctx, int kind) { onEvent(ctx, kind, -1); }
    public static void onEvent(Context ctx, int kind, int majorClass) {
        boolean btActive = (kind == USB || kind == SESSION) && CarBluetooth.isAudioConnected(ctx);
        if (!HeliumCore.disconnectPauseBt(kind, majorClass, btActive, Boolean.TRUE.equals(AaAudioStreamer.streaming.get()))) return;
        Log.i(TAG, "kind=" + kind + " paused=" + CarMediaControl.pauseActive(ctx));
    }
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    public static synchronized void install(Application app) {
        if (installed) return;
        installed = true;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @SuppressWarnings("deprecation")
            @Override public void onReceive(Context c, Intent i) {
                int kind = kindOf(i != null ? i.getAction() : null);
                if (kind == 0) return;
                int major = -1;
                if (kind == BLUETOOTH) {
                    try {
                        BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                        if (d != null && d.getBluetoothClass() != null) major = d.getBluetoothClass().getMajorDeviceClass();
                    } catch (Throwable ignored) {}
                }
                onEvent(c, kind, major);
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        filter.addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        else app.registerReceiver(receiver, filter);
        CarSession.live.listen(live -> {
            boolean nowLive = Boolean.TRUE.equals(live);
            boolean ended = wasLive && !nowLive;
            wasLive = nowLive;
            ScheduledFuture<?> prev = pendingPause;
            if (prev != null) prev.cancel(false);
            if (ended) pendingPause = Bg.ioDelay(GRACE_MS, () -> onEvent(app, SESSION, -1));
        });
    }
}
