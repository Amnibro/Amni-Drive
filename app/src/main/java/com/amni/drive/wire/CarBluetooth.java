package com.amni.drive.wire;
import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityOptions;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.launcher.CarApps;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
public final class CarBluetooth {
    private static final String TAG = "Amni.Bt";
    private static volatile long lastReconnectMs = 0L;
    public static boolean hasPermission(Context ctx) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }
    @SuppressLint("MissingPermission")
    public static int profileMask(Context ctx) {
        if (!hasPermission(ctx)) return 0;
        BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
        if (adapter == null) return 0;
        try { if (!adapter.isEnabled()) return 0; } catch (Throwable ignored) { return 0; }
        int a2dp = 0, hfp = 0, le = 0;
        try { if (adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED) a2dp = 1; } catch (Throwable ignored) {}
        try { if (adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED) hfp = 2; } catch (Throwable ignored) {}
        try { if (Build.VERSION.SDK_INT >= 33 && adapter.getProfileConnectionState(BluetoothProfile.LE_AUDIO) == BluetoothProfile.STATE_CONNECTED) le = 4; } catch (Throwable ignored) {}
        return a2dp | hfp | le;
    }
    @SuppressWarnings("deprecation")
    public static boolean isAudioConnected(Context ctx) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        int[] types = outputTypes(am, false);
        boolean legacy = false;
        try { legacy = am != null && (am.isBluetoothA2dpOn() || am.isBluetoothScoOn()); } catch (Throwable ignored) {}
        return HeliumCore.btAudioConnected(types, profileMask(ctx), legacy);
    }
    public static boolean isA2dpActive(AudioManager am) { return isA2dpActive(am, null); }
    @SuppressWarnings("deprecation")
    public static boolean isA2dpActive(AudioManager am, Context ctx) {
        int[] types = outputTypes(am, true);
        int mask = ctx != null ? (profileMask(ctx) & 5) : 0;
        boolean legacy = false;
        try { legacy = am.isBluetoothA2dpOn(); } catch (Throwable ignored) {}
        return HeliumCore.btAudioConnected(types, mask, legacy);
    }
    private static int[] outputTypes(AudioManager am, boolean skipSco) {
        if (am == null) return new int[0];
        try {
            AudioDeviceInfo[] devs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            if (devs == null) return new int[0];
            List<Integer> out = new ArrayList<>(devs.length);
            for (AudioDeviceInfo d : devs) {
                int t = d.getType();
                if (!skipSco || t != 7) out.add(t);
            }
            int[] arr = new int[out.size()];
            for (int i = 0; i < out.size(); i++) arr[i] = out.get(i);
            return arr;
        } catch (Throwable ignored) { return new int[0]; }
    }
    public static void ensureCarAudioConnected(Context ctx) { ensureCarAudioConnected(ctx, "", false); }
    public static void ensureCarAudioConnected(Context ctx, String carBtHint) { ensureCarAudioConnected(ctx, carBtHint, false); }
    @SuppressLint("MissingPermission")
    public static void ensureCarAudioConnected(Context ctx, String carBtHint, boolean force) {
        Context c = ctx != null ? ctx.getApplicationContext() : null;
        if (c == null || AaAudioStreamer.armed.get() || !hasPermission(c)) return;
        long now = SystemClock.elapsedRealtime();
        if (!force && lastReconnectMs != 0L && now - lastReconnectMs < 15_000L) return;
        lastReconnectMs = now;
        String hint = carBtHint == null ? "" : carBtHint.trim();
        Bg.io(() -> {
            BluetoothManager bm = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
            if (adapter == null) return;
            try { if (!adapter.isEnabled()) return; } catch (Throwable ignored) { return; }
            if (hint.isEmpty() && (profileMask(c) & 5) != 0) return;
            String savedMac = "";
            try { if (c instanceof AmniDriveApp) savedMac = ((AmniDriveApp) c).configStore.current().carBtMac; } catch (Throwable ignored) {}
            Set<BluetoothDevice> bonded;
            try { bonded = adapter.getBondedDevices(); } catch (Throwable ignored) { bonded = null; }
            if (bonded == null || bonded.isEmpty()) return;
            BluetoothDevice target = null;
            for (BluetoothDevice d : bonded) if (!hint.isEmpty() && hint.equalsIgnoreCase(d.getAddress())) { target = d; break; }
            if (target == null && savedMac != null && !savedMac.trim().isEmpty()) {
                for (BluetoothDevice d : bonded) if (savedMac.equalsIgnoreCase(d.getAddress())) { target = d; break; }
            }
            if (target == null) {
                for (BluetoothDevice d : bonded) {
                    try { if (d.getBluetoothClass() != null && d.getBluetoothClass().getMajorDeviceClass() == 0x0400) { target = d; break; } } catch (Throwable ignored) {}
                }
            }
            if (target == null) return;
            BluetoothDevice picked = target;
            try {
                adapter.getProfileProxy(c, new BluetoothProfile.ServiceListener() {
                    @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                        try {
                            if (proxy.getConnectionState(picked) == BluetoothProfile.STATE_DISCONNECTED) {
                                boolean ok = false;
                                try { proxy.getClass().getMethod("connect", BluetoothDevice.class).invoke(proxy, picked); ok = true; } catch (Throwable ignored) {}
                                Log.i(TAG, "car A2DP reconnect " + picked.getAddress() + " invoked=" + ok);
                            }
                        } finally {
                            try { adapter.closeProfileProxy(profile, proxy); } catch (Throwable ignored) {}
                        }
                    }
                    @Override public void onServiceDisconnected(int profile) {}
                }, BluetoothProfile.A2DP);
            } catch (Throwable ignored) {}
        });
    }
    public static boolean startOnDefaultDisplay(Context ctx, Intent intent) {
        Context cur = ctx;
        Activity act = null;
        while (cur instanceof ContextWrapper) {
            if (cur instanceof Activity) { act = (Activity) cur; break; }
            cur = ((ContextWrapper) cur).getBaseContext();
        }
        boolean actOnPhone = false;
        if (act != null) {
            try {
                Display d = Build.VERSION.SDK_INT >= 30 ? act.getDisplay() : null;
                actOnPhone = d == null || d.getDisplayId() == Display.DEFAULT_DISPLAY;
            } catch (Throwable ignored) { actOnPhone = true; }
        }
        if (actOnPhone && act != null) {
            try { act.startActivity(intent); return true; } catch (Throwable ignored) {}
        }
        Context appCtx = ctx.getApplicationContext();
        Intent full = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startActivity(full, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            else appCtx.startActivity(full);
            return true;
        } catch (Throwable ignored) {}
        String action = full.getAction() != null ? full.getAction() : "";
        String data = full.getDataString() != null ? full.getDataString() : "";
        String pkg = full.getPackage() != null ? full.getPackage() : "";
        return CarApps.openIntentOnDisplay(Display.DEFAULT_DISPLAY, action, data, pkg);
    }
    public static void openSettings(Context ctx) {
        ensureCarAudioConnected(ctx, "", true);
        startOnDefaultDisplay(ctx, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }
}
