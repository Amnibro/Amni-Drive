package com.amni.drive.link;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import com.amni.drive.Bg;
import java.io.ByteArrayOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
public final class LinkHost {
    private final int width, height, fps, quality;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicReference<Socket> control = new AtomicReference<>(null), video = new AtomicReference<>(null);
    private volatile ServerSocket ctrlServer, videoServer;
    private volatile Thread readThread, pumpThread;
    private final Handler main = new Handler(Looper.getMainLooper());
    public Consumer<String> status = s -> {};
    public Consumer<Boolean> onClient = b -> {};
    public LinkHost() { this(1920, 720, 12, 55); }
    public LinkHost(int width, int height, int fps, int quality) { this.width = width; this.height = height; this.fps = fps; this.quality = quality; }
    public void start(Supplier<View> captureRoot) {
        if (!running.compareAndSet(false, true)) return;
        Bg.io(() -> {
            try {
                ServerSocket ss = new ServerSocket(LinkProto.PORT);
                ss.setReuseAddress(true);
                ctrlServer = ss;
                status.accept("HOST · control :" + LinkProto.PORT + " · video :" + LinkProto.VIDEO_PORT);
                while (running.get()) {
                    Socket s;
                    try { s = ss.accept(); } catch (Exception ignored) { break; }
                    closeQuiet(control.getAndSet(s));
                    status.accept("HOST · control " + s.getInetAddress().getHostAddress());
                    onClient.accept(true);
                    startControlSession(s, captureRoot);
                }
            } catch (Exception e) { status.accept("HOST · control error " + e.getMessage()); }
        });
        Bg.io(() -> {
            try {
                ServerSocket ss = new ServerSocket(LinkProto.VIDEO_PORT);
                ss.setReuseAddress(true);
                videoServer = ss;
                while (running.get()) {
                    Socket s;
                    try { s = ss.accept(); } catch (Exception ignored) { break; }
                    closeQuiet(video.getAndSet(s));
                    status.accept("HOST · video channel " + s.getInetAddress().getHostAddress());
                }
            } catch (Exception ignored) {}
        });
    }
    private void startControlSession(Socket s, Supplier<View> captureRoot) {
        if (readThread != null) readThread.interrupt();
        if (pumpThread != null) pumpThread.interrupt();
        Thread rt = new Thread(() -> {
            try {
                LinkProto.write(s.getOutputStream(), LinkProto.HELLO_ACK, LinkProto.helloPayload("HOST", "AmniDrive"));
                LinkProto.write(s.getOutputStream(), LinkProto.VIDEO_CFG, LinkProto.videoCfg(width, height, fps, quality));
                while (running.get() && !s.isClosed()) {
                    LinkProto.Msg msg = LinkProto.read(s.getInputStream());
                    if (msg == null) break;
                    if (msg.type == LinkProto.TOUCH) injectTouch(captureRoot.get(), msg.payload);
                    else if (msg.type == LinkProto.PING) LinkProto.write(s.getOutputStream(), LinkProto.PONG);
                    else if (msg.type == LinkProto.BYE) break;
                    else if (msg.type == LinkProto.HELLO) LinkProto.write(s.getOutputStream(), LinkProto.HELLO_ACK, LinkProto.helloPayload("HOST", "AmniDrive"));
                }
            } catch (Exception ignored) {}
            finally { closeQuiet(s); control.compareAndSet(s, null); onClient.accept(false); status.accept("HOST · control gone · waiting"); }
        }, "link-host-read");
        rt.setDaemon(true); readThread = rt; rt.start();
        Thread pt = new Thread(() -> {
            long interval = 1000L / Math.max(4, Math.min(30, fps));
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream(width * height / 4);
            while (running.get() && control.get() == s && !s.isClosed()) {
                Bitmap bmp = grabOnMain(captureRoot);
                if (bmp != null) {
                    jpeg.reset();
                    bmp.compress(Bitmap.CompressFormat.JPEG, quality, jpeg);
                    bmp.recycle();
                    Socket v = video.get();
                    Socket sink = (v != null && !v.isClosed()) ? v : s;
                    try { LinkProto.write(sink.getOutputStream(), LinkProto.FRAME, jpeg.toByteArray()); }
                    catch (Exception ignored) { if (sink != s) video.set(null); else break; }
                }
                Bg.sleepQuiet(interval);
            }
        }, "link-host-pump");
        pt.setDaemon(true); pumpThread = pt; pt.start();
    }
    private Bitmap grabOnMain(Supplier<View> captureRoot) {
        AtomicReference<Bitmap> out = new AtomicReference<>(null);
        CountDownLatch latch = new CountDownLatch(1);
        main.post(() -> {
            try {
                View view = captureRoot.get();
                if (view != null && view.getWidth() > 0 && view.getHeight() > 0) {
                    Bitmap src = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
                    view.draw(new Canvas(src));
                    Bitmap scaled = Bitmap.createScaledBitmap(src, width, height, true);
                    if (scaled != src) src.recycle();
                    out.set(scaled);
                }
            } catch (Throwable ignored) {}
            finally { latch.countDown(); }
        });
        try { latch.await(500L, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {}
        return out.get();
    }
    private void injectTouch(View view, byte[] payload) {
        if (view == null) return;
        float[] t = LinkProto.parseTouch(payload);
        int action = (int) t[0];
        float x = Math.max(0f, Math.min(1f, t[1])) * view.getWidth(), y = Math.max(0f, Math.min(1f, t[2])) * view.getHeight();
        int meAction = action == LinkProto.TOUCH_DOWN ? MotionEvent.ACTION_DOWN : action == LinkProto.TOUCH_MOVE ? MotionEvent.ACTION_MOVE : action == LinkProto.TOUCH_UP ? MotionEvent.ACTION_UP : MotionEvent.ACTION_CANCEL;
        long now = SystemClock.uptimeMillis();
        main.post(() -> { MotionEvent ev = MotionEvent.obtain(now, now, meAction, x, y, 0); view.dispatchTouchEvent(ev); ev.recycle(); });
    }
    public void stop() {
        running.set(false);
        if (readThread != null) readThread.interrupt();
        if (pumpThread != null) pumpThread.interrupt();
        closeQuiet(control.getAndSet(null));
        closeQuiet(video.getAndSet(null));
        if (ctrlServer != null) { try { ctrlServer.close(); } catch (Throwable ignored) {} ctrlServer = null; }
        if (videoServer != null) { try { videoServer.close(); } catch (Throwable ignored) {} videoServer = null; }
        status.accept("HOST · stopped");
        onClient.accept(false);
    }
    private static void closeQuiet(Socket s) { if (s != null) { try { s.close(); } catch (Throwable ignored) {} } }
}
