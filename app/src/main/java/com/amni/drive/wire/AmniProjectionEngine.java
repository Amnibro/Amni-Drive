package com.amni.drive.wire;
import android.content.Context;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.DriveController;
import com.amni.drive.display.RearPresentation;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.helium.HeliumDashFrame;
import com.amni.drive.launcher.CarEmbed;
import com.amni.drive.link.H264Encoder;
import com.amni.drive.media.MediaBrowserHub;
import com.amni.drive.media.MediaSessionBridge;
import com.amni.drive.phone.CarPhoneBridge;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
public final class AmniProjectionEngine {
    private static final String TAG = "Amni.Projection";
    private static final class QueuedMove {
        final float x, y;
        final long downTime, eventTime;
        QueuedMove(float x, float y, long downTime, long eventTime) { this.x = x; this.y = y; this.downTime = downTime; this.eventTime = eventTime; }
    }
    private final Context context;
    private final int width, height, dpi, fps, widthMargin, heightMargin;
    private final Surface directSurface;
    private final H264Encoder encoder;
    private volatile VirtualDisplay virtualDisplay;
    private volatile RearPresentation presentation;
    private volatile HeliumDashFrame dashFrame;
    private volatile Thread drainThread;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicReference<BiConsumer<byte[], Boolean>> sink = new AtomicReference<>(null);
    private final AtomicReference<H264Encoder.TypedCallback> typedSink = new AtomicReference<>(null);
    private final AtomicReference<QueuedMove> pendingMove = new AtomicReference<>(null);
    public Consumer<String> onLog = s -> Log.i(TAG, s);
    public AmniProjectionEngine(Context context) { this(context, 1920, 720, 160, 30, 0, 0, null); }
    public AmniProjectionEngine(Context context, int width, int height, int dpi, int fps, int widthMargin, int heightMargin, Surface directSurface) {
        this.context = context; this.width = width; this.height = height; this.dpi = dpi; this.fps = fps;
        this.widthMargin = widthMargin; this.heightMargin = heightMargin; this.directSurface = directSurface;
        this.encoder = new H264Encoder(width, height, fps, 2_400_000);
    }
    public static int computeCarDpi(int width, int height) { return computeCarDpi(width, height, 0, 0); }
    public static int computeCarDpi(int width, int height, int widthMargin, int heightMargin) {
        Integer h = HeliumCore.carDpi(width, height, widthMargin, heightMargin);
        if (h != null) return h;
        int effW = Math.max(480, width - widthMargin), effH = Math.max(360, height - heightMargin);
        float dpiByH = effH * 160f / 415f, dpiByW = effW * 160f / 690f;
        return Math.max(150, Math.min(370, (int) (Math.min(dpiByH, dpiByW) + 0.5f)));
    }
    public void setFrameSink(BiConsumer<byte[], Boolean> cb) { sink.set(cb); }
    public void setFrameSinkTyped(H264Encoder.TypedCallback cb) { typedSink.set(cb); }
    public void requestKeyFrame() {
        encoder.requestKeyFrame();
        mainHandler.post(() -> { if (presentation != null && presentation.getWindow() != null) presentation.getWindow().getDecorView().invalidate(); });
    }
    private void dispatchTouchNow(float x, float y, int action, long downTime, long eventTime) {
        RearPresentation p = presentation;
        View root = p != null && p.getWindow() != null ? p.getWindow().getDecorView() : null;
        if (root == null) return;
        VirtualDisplay vd = virtualDisplay;
        int displayId = vd != null && vd.getDisplay() != null ? vd.getDisplay().getDisplayId() : -1;
        MotionEvent ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0);
        try {
            if (displayId >= 0) CarEmbed.route(root, ev, displayId);
            else root.dispatchTouchEvent(ev);
        } catch (Throwable t) { onLog.accept("touch err: " + t.getMessage()); }
        ev.recycle();
    }
    public void injectTouch(float x, float y, int action, long downTime, long eventTime) {
        if (action == MotionEvent.ACTION_MOVE) {
            QueuedMove prev = pendingMove.getAndSet(new QueuedMove(x, y, downTime, eventTime));
            if (prev == null) mainHandler.post(() -> { QueuedMove m = pendingMove.getAndSet(null); if (m != null) dispatchTouchNow(m.x, m.y, MotionEvent.ACTION_MOVE, m.downTime, m.eventTime); });
            return;
        }
        QueuedMove flushed = pendingMove.getAndSet(null);
        mainHandler.post(() -> {
            if (flushed != null && action == MotionEvent.ACTION_UP) dispatchTouchNow(flushed.x, flushed.y, MotionEvent.ACTION_MOVE, flushed.downTime, flushed.eventTime);
            dispatchTouchNow(x, y, action, downTime, eventTime);
        });
    }
    public void onLive() { MediaBrowserHub.autoPlayOnConnect(context); }
    public void dispatchKey(int keyCode, boolean down) {
        if (MediaSessionBridge.mediaKey(context, keyCode, down)) return;
        if (down && (keyCode == KeyEvent.KEYCODE_VOICE_ASSIST || keyCode == KeyEvent.KEYCODE_ASSIST || keyCode == KeyEvent.KEYCODE_SEARCH)) {
            mainHandler.post(() -> { HeliumDashFrame f = dashFrame; if (f != null) f.dash.triggerVoiceSearch(); });
            return;
        }
        if (down && keyCode == KeyEvent.KEYCODE_CALL) {
            if (Integer.valueOf(1).equals(CarPhoneBridge.callState.get())) CarPhoneBridge.answerCall(context);
            else mainHandler.post(() -> { HeliumDashFrame f = dashFrame; if (f != null) f.dash.openPhone(0); });
            return;
        }
        if (down && keyCode == KeyEvent.KEYCODE_ENDCALL) {
            CarPhoneBridge.endCall(context);
            return;
        }
        mainHandler.post(() -> {
            RearPresentation p = presentation;
            View root = p != null && p.getWindow() != null ? p.getWindow().getDecorView() : null;
            if (root == null) return;
            VirtualDisplay vd = virtualDisplay;
            int displayId = vd != null && vd.getDisplay() != null ? vd.getDisplay().getDisplayId() : -1;
            if (isNavigationKey(keyCode) && root.isInTouchMode()) { try { root.requestFocusFromTouch(); } catch (Throwable ignored) {} }
            long now = SystemClock.uptimeMillis();
            int action = down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP;
            int mapped = mapRotaryKeyCode(keyCode);
            int meta = keyCode == KeyEvent.KEYCODE_NAVIGATE_PREVIOUS ? KeyEvent.META_SHIFT_ON : 0;
            KeyEvent ev = new KeyEvent(now, now, action, mapped, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM);
            try {
                if (displayId >= 0 && CarEmbed.key(ev, displayId)) return;
                root.dispatchKeyEvent(ev);
            } catch (Throwable t) { onLog.accept("key err: " + t.getMessage()); }
        });
    }
    public void moveFocus(int keyCode, int steps) {
        int count = Math.max(1, Math.min(10, steps));
        mainHandler.post(() -> {
            RearPresentation p = presentation;
            View root = p != null && p.getWindow() != null ? p.getWindow().getDecorView() : null;
            if (root == null) return;
            if (root.isInTouchMode()) { try { root.requestFocusFromTouch(); } catch (Throwable ignored) {} }
            int mapped = mapRotaryKeyCode(keyCode);
            int meta = keyCode == KeyEvent.KEYCODE_NAVIGATE_PREVIOUS ? KeyEvent.META_SHIFT_ON : 0;
            for (int i = 0; i < count; i++) {
                long now = SystemClock.uptimeMillis();
                try {
                    root.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, mapped, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM));
                    root.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, mapped, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM));
                } catch (Throwable ignored) {}
            }
        });
    }
    private static boolean isNavigationKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_NAVIGATE_NEXT || keyCode == KeyEvent.KEYCODE_NAVIGATE_PREVIOUS;
    }
    private static int mapRotaryKeyCode(int keyCode) {
        return (keyCode == KeyEvent.KEYCODE_NAVIGATE_NEXT || keyCode == KeyEvent.KEYCODE_NAVIGATE_PREVIOUS) ? KeyEvent.KEYCODE_TAB : keyCode;
    }
    public boolean start() {
        if (!running.compareAndSet(false, true)) return true;
        try {
            encoder.onAccessUnit = (bytes, key) -> { BiConsumer<byte[], Boolean> s = sink.get(); if (s != null) s.accept(bytes, key); };
            encoder.onAccessUnitTyped = (bytes, key, cfg, pts) -> { H264Encoder.TypedCallback s = typedSink.get(); if (s != null) s.onAccessUnit(bytes, key, cfg, pts); };
            encoder.onError = e -> onLog.accept("encoder: " + e);
            Surface surface = directSurface;
            if (surface == null) {
                if (!encoder.start()) { running.set(false); return false; }
                surface = encoder.surface();
                if (surface == null) { running.set(false); return false; }
            }
            int carDpi = computeCarDpi(width, height, widthMargin, heightMargin);
            DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
            VirtualDisplay vd = dm.createVirtualDisplay("AmniDriveProjection", width, height, carDpi, surface, flags);
            virtualDisplay = vd;
            Display display = vd.getDisplay();
            if (display == null) throw new IllegalStateException("no virtual display");
            onLog.accept("VirtualDisplay id=" + display.getDisplayId() + " " + width + "x" + height + "@" + fps + " dpi=" + carDpi);
            AmniDriveApp app = (AmniDriveApp) context.getApplicationContext();
            AtomicReference<Throwable> uiErr = new AtomicReference<>(null);
            Runnable buildPresentation = () -> {
                try {
                    DriveController controller = new DriveController(context, app.configStore);
                    int padX = Math.max(0, widthMargin / 2), padY = Math.max(0, heightMargin / 2);
                    RearPresentation p = new RearPresentation(context, display, presCtx -> {
                        HeliumDashFrame frame = new HeliumDashFrame(presCtx, controller, false, true, display.getDisplayId());
                        dashFrame = frame;
                        frame.startHost();
                        FrameLayout wrap = new FrameLayout(presCtx);
                        wrap.setBackgroundColor(Color.BLACK);
                        wrap.setPadding(padX, padY, padX, padY);
                        wrap.addView(frame, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                        return wrap;
                    }, () -> { if (dashFrame != null) dashFrame.destroyHost(); dashFrame = null; });
                    if (p.getWindow() != null) p.getWindow().addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
                    presentation = p;
                    p.show();
                    onLog.accept("Helium Presentation shown displayId=" + display.getDisplayId());
                } catch (Throwable t) { uiErr.set(t); onLog.accept("Presentation fail: " + t.getMessage()); }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) buildPresentation.run();
            else {
                CountDownLatch latch = new CountDownLatch(1);
                mainHandler.post(() -> { try { buildPresentation.run(); } finally { latch.countDown(); } });
                latch.await(4, TimeUnit.SECONDS);
            }
            if (uiErr.get() != null) throw new RuntimeException(uiErr.get());
            if (directSurface == null) {
                Thread t = new Thread(() -> {
                    try { Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY); } catch (Throwable ignored) {}
                    while (running.get()) encoder.drain(15_000L);
                }, "amni-proj-drain");
                t.setDaemon(true);
                drainThread = t;
                t.start();
                encoder.requestKeyFrame();
            }
            onLog.accept("projection started - Helium UI on Presentation");
            return true;
        } catch (Exception e) {
            onLog.accept("start failed: " + e.getMessage());
            stop();
            return false;
        }
    }
    public void stop() {
        running.set(false);
        if (drainThread != null) drainThread.interrupt();
        drainThread = null;
        VirtualDisplay vd = virtualDisplay;
        int droppedId = vd != null && vd.getDisplay() != null ? vd.getDisplay().getDisplayId() : -1;
        mainHandler.post(() -> {
            if (droppedId >= 0) { try { CarEmbed.drop(droppedId); } catch (Throwable ignored) {} }
            if (dashFrame != null) { try { dashFrame.destroyHost(); } catch (Throwable ignored) {} dashFrame = null; }
            if (presentation != null) { try { presentation.dismiss(); } catch (Throwable ignored) {} presentation = null; }
        });
        if (vd != null) { try { vd.release(); } catch (Throwable ignored) {} }
        virtualDisplay = null;
        encoder.stop();
        sink.set(null);
        typedSink.set(null);
        onLog.accept("projection stopped");
    }
    public boolean isRunning() { return running.get(); }
    public void attachAoaWireSink(OutputStream out) {
        setFrameSink((nalu, key) -> {
            try {
                byte[] raw = HeliumCore.aaFrameEncode(3, 3 | (key ? 0x10 : 0), nalu);
                if (raw == null) return;
                synchronized (out) { out.write(raw); out.flush(); }
            } catch (Exception e) { onLog.accept("wire write fail: " + e.getMessage()); }
        });
    }
}
