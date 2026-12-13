package com.amni.drive.launcher;
import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.MotionEvent;
import android.view.Surface;
import com.amni.drive.BuildConfig;
import com.amni.drive.StateBox;
import java.util.ArrayList;
import java.util.List;
public final class CarMirror {
    private static final String TAG = "Amni.Mirror";
    public static final StateBox<Float> aspect = new StateBox<>(0.5f);
    public static final StateBox<Boolean> live = new StateBox<>(false);
    public static final StateBox<String> pkg = new StateBox<>(null);
    public static volatile int[] area;
    public static volatile boolean closed = false;
    private static MediaProjection projection;
    private static VirtualDisplay vd;
    private static Surface surface;
    private static int sw, sh;
    private static String pending;
    private static Context app;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final List<float[]> pts = new ArrayList<>();
    private static long downAt = 0L;
    private static final DisplayManager.DisplayListener rotation = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) { if (id == Display.DEFAULT_DISPLAY && app != null) measure(app); }
    };
    @SuppressWarnings("deprecation")
    private static DisplayMetrics phone(Context ctx) {
        DisplayMetrics m = new DisplayMetrics();
        ((DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        return m;
    }
    private static void measure(Context ctx) {
        DisplayMetrics m = phone(ctx);
        aspect.set((float) m.widthPixels / Math.max(1, m.heightPixels));
    }
    public static boolean locked(Context ctx) { return ((KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked(); }
    public static boolean touchReady() { return MirrorTouch.me != null; }
    public static void setup(Context ctx) {
        if (ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != PackageManager.PERMISSION_GRANTED) return;
        String[][] pairs = { { "enabled_accessibility_services", ctx.getPackageName() + "/" + MirrorTouch.class.getName() }, { "enabled_notification_listeners", ctx.getPackageName() + "/com.amni.drive.media.AmniNotifListener" } };
        for (String[] pair : pairs) {
            try {
                String cur = Settings.Secure.getString(ctx.getContentResolver(), pair[0]);
                cur = cur != null ? cur : "";
                boolean has = false;
                for (String s : cur.split(":")) if (pair[1].equals(s)) { has = true; break; }
                if (!has) Settings.Secure.putString(ctx.getContentResolver(), pair[0], cur.trim().isEmpty() ? pair[1] : cur + ":" + pair[1]);
            } catch (Throwable t) { Log.w(TAG, "setup " + pair[0] + " failed: " + t.getMessage()); }
        }
        try { Settings.Secure.putInt(ctx.getContentResolver(), "accessibility_enabled", 1); } catch (Throwable ignored) {}
    }
    public static void open(Context ctx, String targetPkg) {
        if (BuildConfig.NON_SCREENSHARE_DRM) return;
        Context c = ctx.getApplicationContext();
        app = c; setup(c); measure(c); pkg.set(targetPkg); closed = false;
        if (projection != null) launch(c, targetPkg);
        else { pending = targetPkg; try { c.startActivity(new Intent(c, MirrorGrant.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable t) { Log.w(TAG, "grant start failed: " + t.getMessage()); } }
    }
    private static void launch(Context ctx, String targetPkg) {
        try {
            Intent i = ctx.getPackageManager().getLaunchIntentForPackage(targetPkg);
            if (i != null) ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Throwable t) { Log.w(TAG, "launch " + targetPkg + " failed: " + t.getMessage()); }
    }
    public static void granted(Context svc, int code, Intent data) {
        if (BuildConfig.NON_SCREENSHARE_DRM) return;
        Context c = svc.getApplicationContext();
        MediaProjection mp = null;
        try { mp = ((MediaProjectionManager) c.getSystemService(Context.MEDIA_PROJECTION_SERVICE)).getMediaProjection(code, data); } catch (Throwable ignored) {}
        if (mp == null) { Log.w(TAG, "no projection"); return; }
        mp.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { Log.i(TAG, "projection stopped"); drop(); c.stopService(new Intent(c, MirrorService.class)); }
        }, main);
        projection = mp;
        ((DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE)).registerDisplayListener(rotation, main);
        live.set(true);
        frame();
        if (pending != null) { launch(c, pending); pending = null; }
    }
    public static void surface(Surface s, int w, int h) { surface = s != null && s.isValid() ? s : null; sw = w; sh = h; frame(); }
    private static void frame() {
        if (projection == null || app == null) return;
        if (surface == null) { if (vd != null) { try { vd.setSurface(null); } catch (Throwable ignored) {} } return; }
        try {
            DisplayMetrics m = phone(app);
            int d = Math.max(120, m.densityDpi * sh / Math.max(1, m.heightPixels));
            if (vd != null) { vd.resize(sw, sh, d); vd.setSurface(surface); }
            else vd = projection.createVirtualDisplay("AmniDriveMirror", sw, sh, d, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, main);
        } catch (Throwable t) { Log.w(TAG, "frame failed: " + t.getMessage()); }
    }
    public static void touch(MotionEvent ev, int left, int top) {
        if (app == null || sw <= 0 || sh <= 0) return;
        DisplayMetrics m = phone(app);
        float[] p = { Math.max(0f, Math.min(m.widthPixels - 1f, (ev.getX() - left) / sw * m.widthPixels)), Math.max(0f, Math.min(m.heightPixels - 1f, (ev.getY() - top) / sh * m.heightPixels)) };
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) { pts.clear(); pts.add(p); downAt = ev.getEventTime(); }
        else if (act == MotionEvent.ACTION_MOVE) { if (!pts.isEmpty()) pts.add(p); }
        else if (act == MotionEvent.ACTION_UP) {
            if (!pts.isEmpty()) {
                pts.add(p);
                if (MirrorTouch.me != null) MirrorTouch.me.stroke(pts, Math.max(40L, Math.min(7000L, ev.getEventTime() - downAt)));
                pts.clear();
            }
        } else if (act == MotionEvent.ACTION_CANCEL) pts.clear();
    }
    public static boolean back() { return MirrorTouch.me != null && MirrorTouch.me.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); }
    public static void askTouch(Context ctx) { try { ctx.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Throwable ignored) {} }
    private static void drop() {
        if (vd != null) { try { vd.release(); } catch (Throwable ignored) {} vd = null; }
        projection = null;
        live.set(false);
        if (app != null) { try { ((DisplayManager) app.getSystemService(Context.DISPLAY_SERVICE)).unregisterDisplayListener(rotation); } catch (Throwable ignored) {} }
    }
    public static void stop(Context ctx) {
        if (projection != null) { try { projection.stop(); } catch (Throwable ignored) {} }
        drop();
        ctx.getApplicationContext().stopService(new Intent(ctx.getApplicationContext(), MirrorService.class));
    }
}
