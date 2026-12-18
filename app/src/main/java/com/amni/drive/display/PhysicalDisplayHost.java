package com.amni.drive.display;
import android.app.ActivityOptions;
import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.Bg;
import com.amni.drive.DriveController;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumDashFrame;
import com.amni.drive.launcher.RealApps;
public final class PhysicalDisplayHost {
    public static final StateBox<Integer> externalDisplayId = new StateBox<>(-1);
    public static final StateBox<String> externalDisplayName = new StateBox<>("");
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static DisplayManager displayMgr;
    private static DisplayManager.DisplayListener listener;
    private static DashPresentation activePresentation;
    private static boolean started = false;
    private PhysicalDisplayHost() {}
    public static synchronized void start(Context ctx) {
        if (started || ctx == null) return;
        Context app = ctx.getApplicationContext();
        displayMgr = (DisplayManager) app.getSystemService(Context.DISPLAY_SERVICE);
        if (displayMgr == null) return;
        listener = new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int displayId) { if (displayId != Display.DEFAULT_DISPLAY) scan(false); }
            @Override public void onDisplayRemoved(int displayId) { if (displayId != Display.DEFAULT_DISPLAY) scan(false); }
            @Override public void onDisplayChanged(int displayId) { if (displayId != Display.DEFAULT_DISPLAY) scan(false); }
        };
        displayMgr.registerDisplayListener(listener, main);
        started = true;
        scan(true);
    }
    public static synchronized void stop() {
        if (!started) return;
        started = false;
        if (displayMgr != null && listener != null) {
            try { displayMgr.unregisterDisplayListener(listener); } catch (Throwable ignored) {}
        }
        listener = null;
        dismissPresentation();
        externalDisplayId.set(-1);
        externalDisplayName.set("");
    }
    public static boolean isPhysicalExternalConnected() {
        Integer id = externalDisplayId.get();
        return id != null && id > Display.DEFAULT_DISPLAY;
    }
    public static boolean launchNativeL1(Context ctx, String pkg) {
        if (ctx == null || pkg == null || pkg.trim().isEmpty()) return false;
        Intent li = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (li == null) return false;
        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Integer extId = externalDisplayId.get();
        if (Build.VERSION.SDK_INT >= 26 && extId != null && extId > Display.DEFAULT_DISPLAY) {
            try {
                ActivityOptions opts = ActivityOptions.makeBasic();
                int required = Display.FLAG_SECURE | Display.FLAG_SUPPORTS_PROTECTED_BUFFERS;
                opts.setLaunchDisplayId((displayMgr.getDisplay(extId).getFlags() & required) == required ? extId : Display.DEFAULT_DISPLAY);
                ctx.startActivity(li, opts.toBundle());
                return true;
            } catch (Throwable ignored) {}
        }
        return RealApps.openOnPhone(ctx, li);
    }
    public static void showOnExternalIfPresent(Context uiCtx) {
        if (uiCtx == null || displayMgr == null) return;
        Display d = findExternalPhysical();
        if (d == null) { dismissPresentation(); return; }
        main.post(() -> {
            if (activePresentation != null && activePresentation.getDisplay().getDisplayId() == d.getDisplayId() && activePresentation.isShowing()) return;
            dismissPresentation();
            try {
                DashPresentation p = new DashPresentation(uiCtx, d);
                p.show();
                activePresentation = p;
            } catch (Throwable ignored) {}
        });
    }
    public static void dismissPresentation() {
        DashPresentation p = activePresentation;
        activePresentation = null;
        if (p != null) main.post(() -> { try { p.dismiss(); } catch (Throwable ignored) {} });
    }
    private static Display findExternalPhysical() {
        if (displayMgr == null) return null;
        Display[] list = displayMgr.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        if (list == null) return null;
        for (Display d : list) {
            if (d == null || d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
            String nm = d.getName() != null ? d.getName() : "";
            if (nm.startsWith("amni-") || nm.startsWith("Amni")) continue;
            if ((d.getFlags() & Display.FLAG_PRESENTATION) != 0) return d;
        }
        return null;
    }
    private static void scan(boolean forceDrm) {
        Display d = findExternalPhysical();
        Integer prev = externalDisplayId.get();
        int prevId = prev != null ? prev : -1;
        int newId = d != null ? d.getDisplayId() : -1;
        if (forceDrm || newId != prevId) Bg.io(CarDrmProbe::refresh);
        if (d != null) {
            externalDisplayId.set(newId);
            externalDisplayName.set(d.getName() != null ? d.getName() : "HDMI / USB-C Display");
        } else {
            externalDisplayId.set(-1);
            externalDisplayName.set("");
            dismissPresentation();
        }
    }
    private static final class DashPresentation extends Presentation {
        private HeliumDashFrame frame;
        DashPresentation(Context outerContext, Display display) { super(outerContext, display); }
        @Override protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            AmniDriveApp app = (AmniDriveApp) getContext().getApplicationContext();
            frame = new HeliumDashFrame(getContext(), new DriveController(getContext(), app.configStore), false, true, getDisplay().getDisplayId());
            setContentView(frame);
            frame.startHost();
        }
        @Override protected void onStop() {
            if (frame != null) { frame.destroyHost(); frame = null; }
            super.onStop();
        }
    }
}
