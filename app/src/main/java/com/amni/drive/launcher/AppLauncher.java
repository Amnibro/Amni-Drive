package com.amni.drive.launcher;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
public final class AppLauncher {
    private static final String TAG = "Amni.Launch";
    private final Context context;
    public AppLauncher(Context context) { this.context = context; }
    public boolean launch(AppEntry entry) { return launch(entry, null); }
    public boolean launch(AppEntry entry, Integer displayId) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(entry.packageName);
        if (intent == null) return false;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        Integer target = null;
        if (displayId != null && displayId >= 0) {
            DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm != null ? dm.getDisplay(displayId) : null;
            if (d != null && (d.getFlags() & Display.FLAG_PRIVATE) == 0) target = displayId;
        }
        Bundle opts = null;
        if (target != null && Build.VERSION.SDK_INT >= 26) opts = ActivityOptions.makeBasic().setLaunchDisplayId(target).toBundle();
        try {
            context.startActivity(intent, opts);
            Log.i(TAG, "launch " + entry.packageName + " display=" + target + " (req=" + displayId + ")");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "launch fail " + entry.packageName + " display=" + target + " " + t.getMessage());
            return false;
        }
    }
    public static boolean openGeoQuery(Context ctx, String pkg, String query, boolean navigate) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return false;
        Context app = ctx.getApplicationContext();
        String uri = (navigate && "com.google.android.apps.maps".equals(pkg)) ? "google.navigation:q=" + Uri.encode(q) : "geo:0,0?q=" + Uri.encode(q);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (pkg != null && !pkg.isEmpty()) intent.setPackage(pkg);
        Bundle opts = Build.VERSION.SDK_INT >= 26 ? ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle() : null;
        try { app.startActivity(intent, opts); return true; } catch (Throwable ignored) {}
        try {
            Intent fb = pkg != null ? app.getPackageManager().getLaunchIntentForPackage(pkg) : null;
            if (fb != null) { app.startActivity(fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), opts); return true; }
        } catch (Throwable ignored) {}
        return false;
    }
}
