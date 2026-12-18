package com.amni.drive.ui;
import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import com.amni.drive.media.AmniNotifListener;
import com.amni.drive.media.MediaSessionBridge;
import com.amni.drive.wire.CarBluetooth;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
public final class PermissionGuide {
    public enum Id { LOCATION, NOTIFICATIONS, NEARBY, MIC, PHONE, CONTACTS, OVERLAY, MEDIA_ACCESS, INSTALL, BATTERY }
    public static final class Item {
        public final Id id;
        public final String emoji, title, why;
        public final boolean optional;
        public Item(Id id, String emoji, String title, String why, boolean optional) {
            this.id = id; this.emoji = emoji; this.title = title; this.why = why; this.optional = optional;
        }
    }
    public static final class Summary {
        public final int granted, skipped, total;
        public Summary(int granted, int skipped, int total) { this.granted = granted; this.skipped = skipped; this.total = total; }
        public int pending() { return total - granted - skipped; }
        public boolean done() { return pending() <= 0; }
    }
    public static List<Item> items() { return items(Build.VERSION.SDK_INT); }
    public static List<Item> items(int sdk) {
        List<Item> out = new ArrayList<>();
        out.add(new Item(Id.LOCATION, "L", "Location", "Live map, heading and turn-by-turn need your GPS.", false));
        if (sdk >= 33) out.add(new Item(Id.NOTIFICATIONS, "N", "Notifications", "Shows active car session and update alerts.", false));
        if (sdk >= 31) out.add(new Item(Id.NEARBY, "B", "Nearby devices (Bluetooth)", "Connects with your car stereo or wireless Android Auto adapter.", false));
        out.add(new Item(Id.MIC, "M", "Microphone", "Voice calling, destination and song search from the car screen.", true));
        out.add(new Item(Id.PHONE, "H", "Phone & hands-free calls", "Place, answer, and end calls right from the Car Phone screen.", true));
        out.add(new Item(Id.CONTACTS, "C", "Contacts & call history", "Browse recents, search contacts, and say Call <name>.", true));
        out.add(new Item(Id.OVERLAY, "O", "Display over other apps", "Lets Amni-Drive appear cleanly when you plug into your car.", false));
        out.add(new Item(Id.MEDIA_ACCESS, "A", "Media & notification access", "Shows and controls Spotify, YouTube Music, and your other media apps.", false));
        out.add(new Item(Id.INSTALL, "U", "Install updates", "Lets Amni-Drive install signed updates and Amni companion apps.", true));
        out.add(new Item(Id.BATTERY, "P", "Keep running in background", "Prevents battery saver from interrupting car projection mid-drive.", true));
        return out;
    }
    public static Summary summarize(List<boolean[]> states) {
        int g = 0, s = 0;
        for (boolean[] st : states) {
            if (st[0]) g++;
            else if (st[1]) s++;
        }
        return new Summary(g, s, states.size());
    }
    public static <T> T nextPending(List<T> list, Predicate<T> granted, Predicate<T> skipped) {
        for (T item : list) if (!granted.test(item) && !skipped.test(item)) return item;
        return null;
    }
    private static boolean has(Context ctx, String perm) { return ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED; }
    public static String[] runtimePerms(Id id) { return runtimePerms(id, Build.VERSION.SDK_INT); }
    public static String[] runtimePerms(Id id, int sdk) {
        if (id == Id.LOCATION) return new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION };
        if (id == Id.NOTIFICATIONS) return sdk >= 33 ? new String[] { Manifest.permission.POST_NOTIFICATIONS } : null;
        if (id == Id.NEARBY) return sdk >= 31 ? new String[] { Manifest.permission.BLUETOOTH_CONNECT } : null;
        if (id == Id.MIC) return new String[] { Manifest.permission.RECORD_AUDIO };
        if (id == Id.PHONE) return sdk >= 26 ? new String[] { Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS } : new String[] { Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE };
        if (id == Id.CONTACTS) return new String[] { Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG };
        return null;
    }
    public static boolean isGranted(Context ctx, Id id) {
        switch (id) {
            case LOCATION: return has(ctx, Manifest.permission.ACCESS_FINE_LOCATION);
            case NOTIFICATIONS: return Build.VERSION.SDK_INT < 33 || has(ctx, Manifest.permission.POST_NOTIFICATIONS);
            case NEARBY: return Build.VERSION.SDK_INT < 31 || has(ctx, Manifest.permission.BLUETOOTH_CONNECT);
            case MIC: return has(ctx, Manifest.permission.RECORD_AUDIO);
            case PHONE: return has(ctx, Manifest.permission.CALL_PHONE) && has(ctx, Manifest.permission.READ_PHONE_STATE);
            case CONTACTS: return has(ctx, Manifest.permission.READ_CONTACTS) && has(ctx, Manifest.permission.READ_CALL_LOG);
            case OVERLAY: return Settings.canDrawOverlays(ctx);
            case MEDIA_ACCESS: return MediaSessionBridge.hasAccess(ctx);
            case INSTALL: return ctx.getPackageManager().canRequestPackageInstalls();
            case BATTERY: {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
            }
            default: return false;
        }
    }
    public static Intent settingsIntent(Context ctx, Id id) {
        switch (id) {
            case OVERLAY: return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.getPackageName()));
            case MEDIA_ACCESS: return Build.VERSION.SDK_INT >= 30
                ? new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, new ComponentName(ctx, AmniNotifListener.class).flattenToString())
                : new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            case INSTALL: return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.getPackageName()));
            case BATTERY: return new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            default: return null;
        }
    }
    private static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences("amni_perm_skip", Context.MODE_PRIVATE); }
    public static boolean isSkipped(Context ctx, Id id) { return prefs(ctx).getBoolean(id.name(), false); }
    public static void setSkipped(Context ctx, Id id, boolean v) { prefs(ctx).edit().putBoolean(id.name(), v).apply(); }
    public static void grant(Context ctx, Id id, Consumer<String[]> runtime) {
        String[] perms = runtimePerms(id);
        if (perms != null) { runtime.accept(perms); return; }
        Intent i = settingsIntent(ctx, id);
        if (i == null) return;
        if (!CarBluetooth.startOnDefaultDisplay(ctx, i)) {
            CarBluetooth.startOnDefaultDisplay(ctx, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.getPackageName())));
        }
    }
}