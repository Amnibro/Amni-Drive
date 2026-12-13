package com.amni.drive.launcher;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.shell.SelfAdb;
import com.amni.drive.shell.ShellAngel;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import rikka.shizuku.Shizuku;
public final class CarEngine {
    private static final String TAG = "Amni.Engine";
    public static final String HELPER = "moe.shizuku.privileged.api";
    public enum Step {
        RUNNING("READY", "Apps open inside the car windows."),
        PAIR("SET UP ONCE", "Optional one-time Wireless debugging setup to mirror full app windows. Native music apps and video already play without this."),
        NO_HELPER("SET UP ONCE", "Optional one-time Wireless debugging setup to mirror full app windows. Native music apps and video already play without this."),
        HELPER_OFF("OPEN SHIZUKU", "Shizuku is installed but stopped. Start it once, then come back."),
        NEEDS_OK("ALLOW IN SHIZUKU", "Tap Allow so apps can open inside the car windows."),
        WIRELESS_ON("PAIR ONCE", "Wireless debugging is ON - tap to pair Amni-Drive once with a 6-digit pairing code (works over VPN)."),
        READY("CONNECT NOW", "Wireless debugging is paired - tap to start car windows."),
        STARTING("STARTING", "Getting the car windows ready.");
        public final String button, hint;
        Step(String button, String hint) { this.button = button; this.hint = hint; }
    }
    public static final StateBox<Step> step = new StateBox<>(Step.NO_HELPER);
    private static volatile Context app;
    private static volatile boolean hooked = false;
    private static boolean installed(Context ctx) { try { ctx.getPackageManager().getPackageInfo(HELPER, 0); return true; } catch (Throwable ignored) { return false; } }
    private static boolean alive() { try { return Shizuku.pingBinder(); } catch (Throwable ignored) { return false; } }
    private static boolean allowed() { try { return !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; } catch (Throwable ignored) { return false; } }
    public static Step refresh(Context ctx) {
        Step s = Boolean.TRUE.equals(CarApps.ready.get()) ? Step.RUNNING
            : (step.get() == Step.STARTING || SelfAdb.state.get() == SelfAdb.State.CONNECTING) ? Step.STARTING
            : ((alive() && allowed()) || SelfAdb.paired(ctx)) ? Step.READY
            : alive() ? Step.NEEDS_OK
            : installed(ctx) ? Step.HELPER_OFF
            : SelfAdb.wirelessSettingOn(ctx) ? Step.WIRELESS_ON
            : Step.PAIR;
        step.set(s);
        return s;
    }
    public static void ensure(Context ctx) { ensure(ctx, null); }
    public static void ensure(Context ctx, Consumer<Boolean> onDone) {
        init(ctx);
        Context c = ctx.getApplicationContext();
        Bg.io(() -> {
            int ver = CarApps.angelVersion();
            boolean usable = HeliumCore.angelVersionUsable(ver, ShellAngel.MIN_COMPAT);
            if (ver >= ShellAngel.VERSION) { CarApps.probe(); if (onDone != null) onDone.accept(true); return; }
            if (usable) CarApps.probe();
            if (alive() && allowed()) {
                start(c, ver >= 0 && ver < ShellAngel.VERSION);
                for (int i = 0; i < 17 && !Boolean.TRUE.equals(CarApps.ready.get()); i++) Bg.sleepQuiet(400L);
                if (onDone != null) onDone.accept(Boolean.TRUE.equals(CarApps.ready.get()) || usable);
                return;
            }
            boolean wantUpgrade = HeliumCore.adbShouldUpgradeAngel(ver, ShellAngel.VERSION, ShellAngel.MIN_COMPAT, SelfAdb.wifiConnected(c), SelfAdb.wirelessSettingOn(c), false);
            if (wantUpgrade && (SelfAdb.paired(c) || SelfAdb.wirelessSettingOn(c))) {
                SelfAdb.startAngel(c, ok -> { CarApps.probe(); refresh(c); if (onDone != null) onDone.accept(ok || usable); });
            } else { refresh(c); if (onDone != null) onDone.accept(usable); }
        });
    }
    public static void init(Context ctx) {
        app = ctx.getApplicationContext();
        if (hooked) return;
        hooked = true;
        try {
            Shizuku.addBinderReceivedListenerSticky(CarEngine::autoStart);
            Shizuku.addBinderDeadListener(() -> { if (app != null) refresh(app); });
            Shizuku.addRequestPermissionResultListener((code, r) -> { if (app != null) refresh(app); if (r == PackageManager.PERMISSION_GRANTED) autoStart(); });
        } catch (Throwable t) { Log.w(TAG, "helper hooks: " + t.getMessage()); }
        CarApps.ready.listen(r -> { if (app != null) refresh(app); });
        SelfAdb.state.listen(s -> { if (app != null) refresh(app); });
        if (app != null && SelfAdb.paired(app)) SelfAdb.keepAlive(app);
    }
    public static void autoStart() {
        Context c = app;
        if (c == null) return;
        CarApps.probe();
        Bg.ioDelay(700L, () -> {
            Step s = refresh(c);
            if (s == Step.READY || s == Step.WIRELESS_ON) {
                if (alive() && allowed()) start(c);
                else SelfAdb.startAngel(c);
            }
        });
    }
    public static void turnOn(Context ctx) {
        init(ctx);
        Step s = refresh(ctx);
        if (s == Step.PAIR || s == Step.NO_HELPER) SelfAdb.beginPairing(ctx);
        else if (s == Step.WIRELESS_ON) { if (SelfAdb.paired(ctx)) ensure(ctx, null); else SelfAdb.beginPairing(ctx); }
        else if (s == Step.HELPER_OFF) { Intent li = ctx.getPackageManager().getLaunchIntentForPackage(HELPER); if (li != null) RealApps.openOnPhone(ctx, li); }
        else if (s == Step.NEEDS_OK) { try { Shizuku.requestPermission(7); } catch (Throwable ignored) {} }
        else if (s == Step.READY) {
            if (alive() && allowed()) start(ctx);
            else ensure(ctx, ok -> { if (!ok && !SelfAdb.wirelessSettingOn(ctx)) SelfAdb.beginPairing(ctx); });
        } else CarApps.probe();
    }
    private static void start(Context ctx) { start(ctx, false); }
    private static void start(Context ctx, boolean killOld) {
        step.set(Step.STARTING);
        Bg.io(() -> {
            try {
                Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
                m.setAccessible(true);
                String cmd = (killOld ? "kill $(cat /data/local/tmp/amni_angel.pid 2>/dev/null) $(ps -ef | awk '/ShellAngel/{print $2}') 2>/dev/null; rm -f /data/local/tmp/amni_angel.pid; sleep 1; " : "") + ShellAngel.launchSh(ctx.getPackageName());
                Process p = (Process) m.invoke(null, new String[] { "sh", "-c", cmd }, null, null);
                if (p != null) { p.waitFor(); Log.i(TAG, "engine start via helper: " + p.exitValue()); }
            } catch (Throwable t) { Log.i(TAG, "engine start via helper: " + t); }
            for (int i = 0; i < 14; i++) if (!Boolean.TRUE.equals(CarApps.ready.get())) { CarApps.probe(); Bg.sleepQuiet(500L); }
            step.set(Step.READY);
            refresh(ctx);
        });
    }
}
