package com.amni.drive.debug;
import android.app.Presentation;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.ui.TileLayout;
import com.amni.drive.update.OtaBannerHook;
import com.amni.drive.wire.AmniProjectionEngine;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
public final class CarSim extends BroadcastReceiver {
    private static volatile AmniProjectionEngine engine;
    private static volatile ImageReader reader;
    private static volatile Bitmap last;
    private static volatile Handler bgHandler;
    private static Handler bg() {
        Handler h = bgHandler;
        if (h == null) { HandlerThread t = new HandlerThread("carsim"); t.start(); h = new Handler(t.getLooper()); bgHandler = h; }
        return h;
    }
    @Override public void onReceive(Context ctx, Intent i) {
        float x = i.getFloatExtra("x", 0f), y = i.getFloatExtra("y", 0f);
        String cmd = i.getStringExtra("cmd");
        if ("start".equals(cmd)) start(ctx.getApplicationContext(), i.getIntExtra("w", 1920), i.getIntExtra("h", 1080));
        else if ("tap".equals(cmd)) { long t = SystemClock.uptimeMillis(); if (engine != null) { engine.injectTouch(x, y, MotionEvent.ACTION_DOWN, t, t); engine.injectTouch(x, y, MotionEvent.ACTION_UP, t, t + 77L); } }
        else if ("drag".equals(cmd)) {
            long t = SystemClock.uptimeMillis();
            float x2 = i.getFloatExtra("x2", x), y2 = i.getFloatExtra("y2", y);
            if (engine != null) {
                engine.injectTouch(x, y, MotionEvent.ACTION_DOWN, t, t);
                for (int k = 1; k <= 7; k++) engine.injectTouch(x + (x2 - x) * k / 7f, y + (y2 - y) * k / 7f, MotionEvent.ACTION_MOVE, t, t + k * 27L);
                engine.injectTouch(x2, y2, MotionEvent.ACTION_UP, t, t + 217L);
            }
        } else if ("shot".equals(cmd)) { String nm = i.getStringExtra("name"); shot(new File(ctx.getExternalFilesDir(null), nm != null ? nm : "carsim.png")); }
        else if ("tree".equals(cmd)) tree(new File(ctx.getExternalFilesDir(null), "tree.txt"));
        else if ("key".equals(cmd)) { if (engine != null) engine.dispatchKey(i.getIntExtra("code", 0), i.getBooleanExtra("down", true)); }
        else if ("layout".equals(cmd)) { String nm = i.getStringExtra("name"); Bg.io(() -> ((AmniDriveApp) ctx.getApplicationContext()).themeStore.setTileLayout(TileLayout.valueOf(nm != null ? nm : "MAP_FOCUS"))); }
        else if ("fontscale".equals(cmd)) { float sc = i.getFloatExtra("scale", 1f); Bg.io(() -> ((AmniDriveApp) ctx.getApplicationContext()).themeStore.setFontScale(sc)); }
        else if ("ota".equals(cmd)) OtaBannerHook.forceAvailable = i.getBooleanExtra("on", true);
        else if ("stop".equals(cmd)) { if (engine != null) { engine.stop(); engine = null; } if (reader != null) { reader.close(); reader = null; } }
        Log.i("Amni.CarSim", cmd + " " + x + "," + y);
    }
    public static void start(Context ctx, int w, int h) {
        if (engine != null) return;
        ImageReader r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        r.setOnImageAvailableListener(rd -> {
            try (Image im = rd.acquireLatestImage()) {
                if (im == null) return;
                Image.Plane pl = im.getPlanes()[0];
                Bitmap b = Bitmap.createBitmap(pl.getRowStride() / pl.getPixelStride(), h, Bitmap.Config.ARGB_8888);
                b.copyPixelsFromBuffer(pl.getBuffer());
                last = Bitmap.createBitmap(b, 0, 0, w, h);
            } catch (Throwable ignored) {}
        }, bg());
        reader = r;
        AmniProjectionEngine eng = new AmniProjectionEngine(ctx, w, h, 160, 30, 0, 0, r.getSurface());
        engine = eng;
        eng.start();
    }
    private static void walkViews(View v, StringBuilder out) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        out.append(loc[0]).append(',').append(loc[1]).append(',').append(loc[0] + v.getWidth()).append(',').append(loc[1] + v.getHeight())
            .append(" vis=").append(v.getVisibility()).append(" cls=").append(v.getClass().getSimpleName()).append(" tag=").append(v.getTag() != null ? v.getTag() : "").append('\n');
        if (v instanceof ViewGroup) { ViewGroup vg = (ViewGroup) v; for (int i = 0; i < vg.getChildCount(); i++) walkViews(vg.getChildAt(i), out); }
    }
    public static void tree(File f) {
        new Handler(Looper.getMainLooper()).post(() -> {
            StringBuilder sb = new StringBuilder();
            int cnt = Math.max(0, Math.min(256, HeliumCore.uiGetPref(11, 1)));
            for (int i = 0; i < cnt; i++) {
                int b = 100 + i * 6;
                int x = HeliumCore.uiGetPref(b, 1), y = HeliumCore.uiGetPref(b + 1, 1), w = HeliumCore.uiGetPref(b + 2, 1), h = HeliumCore.uiGetPref(b + 3, 1);
                sb.append("hit ").append(x).append(',').append(y).append(',').append(x + w).append(',').append(y + h)
                    .append(" kind=").append(HeliumCore.uiGetPref(b + 4, 1)).append(" arg=").append(HeliumCore.uiGetPref(b + 5, 1)).append('\n');
            }
            try {
                if (engine != null) {
                    Field fld = AmniProjectionEngine.class.getDeclaredField("presentation");
                    fld.setAccessible(true);
                    Presentation p = (Presentation) fld.get(engine);
                    if (p != null && p.getWindow() != null) walkViews(p.getWindow().getDecorView(), sb);
                }
            } catch (Throwable ignored) {}
            try (FileOutputStream os = new FileOutputStream(f)) { os.write(sb.toString().getBytes(StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
        });
    }
    public static void shot(File f) {
        bg().post(() -> {
            Bitmap b = last;
            if (b != null) try (FileOutputStream os = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, os); } catch (Throwable ignored) {}
        });
    }
}
