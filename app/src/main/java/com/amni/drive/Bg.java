package com.amni.drive;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
public final class Bg {
    public static final ExecutorService IO = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "amni-io");
        t.setDaemon(true);
        return t;
    });
    public static final ScheduledExecutorService SCHED = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "amni-sched");
        t.setDaemon(true);
        return t;
    });
    private static volatile Handler mainHandler;
    public static Handler main() {
        Handler h = mainHandler;
        if (h == null) {
            h = new Handler(Looper.getMainLooper());
            mainHandler = h;
        }
        return h;
    }
    public static void io(Runnable r) { IO.execute(r); }
    public static void ui(Runnable r) {
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) r.run();
            else main().post(r);
        } catch (Throwable ignored) {}
    }
    public static void uiDelay(long ms, Runnable r) {
        try { main().postDelayed(r, ms); } catch (Throwable ignored) {}
    }
    public static ScheduledFuture<?> ioDelay(long ms, Runnable r) {
        return SCHED.schedule(() -> IO.execute(r), ms, TimeUnit.MILLISECONDS);
    }
    public static void sleepQuiet(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}
