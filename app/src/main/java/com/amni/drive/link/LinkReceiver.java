package com.amni.drive.link;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import com.amni.drive.Bg;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
public final class LinkReceiver {
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicReference<Socket> ctrl = new AtomicReference<>(null), video = new AtomicReference<>(null);
    public Consumer<String> status = s -> {};
    public Consumer<Bitmap> onFrame = b -> {};
    public BiConsumer<Integer, Integer> onVideoSize = (w, h) -> {};
    public Consumer<Boolean> connected = b -> {};
    public void connect(String host) { connect(host, LinkProto.PORT); }
    public void connect(String host, int port) {
        if (!running.compareAndSet(false, true)) return;
        Bg.io(() -> {
            try {
                status.accept("RECV · control " + host + ":" + port);
                Socket s = new Socket();
                s.setTcpNoDelay(true);
                s.connect(new InetSocketAddress(host, port), 8000);
                ctrl.set(s);
                connected.accept(true);
                status.accept("RECV · control linked");
                LinkProto.write(s.getOutputStream(), LinkProto.HELLO, LinkProto.helloPayload("RECV", Build.MODEL));
                launchVideo(host);
                Bg.io(() -> {
                    while (running.get() && !s.isClosed()) {
                        try { LinkProto.write(s.getOutputStream(), LinkProto.PING); } catch (Exception ignored) { break; }
                        Bg.sleepQuiet(3000L);
                    }
                });
                while (running.get() && !s.isClosed()) {
                    LinkProto.Msg msg = LinkProto.read(s.getInputStream());
                    if (msg == null) break;
                    if (msg.type == LinkProto.FRAME) decodeFrame(msg.payload);
                    else if (msg.type == LinkProto.VIDEO_CFG) {
                        int[] cfg = LinkProto.parseVideoCfg(msg.payload);
                        onVideoSize.accept(cfg[0], cfg[1]);
                        status.accept("RECV · video " + cfg[0] + "x" + cfg[1] + " @" + cfg[2] + "fps");
                    } else if (msg.type == LinkProto.BYE) break;
                }
            } catch (Exception e) { status.accept("RECV · " + (e.getMessage() != null ? e.getMessage() : "failed")); }
            finally {
                closeQuiet(ctrl.getAndSet(null));
                closeQuiet(video.getAndSet(null));
                connected.accept(false);
                running.set(false);
                status.accept("RECV · disconnected");
            }
        });
    }
    private void launchVideo(String host) {
        Bg.io(() -> {
            try {
                Socket vs = new Socket();
                vs.setTcpNoDelay(true);
                vs.connect(new InetSocketAddress(host, LinkProto.VIDEO_PORT), 3000);
                video.set(vs);
                status.accept("RECV · video channel linked :" + LinkProto.VIDEO_PORT);
                while (running.get() && !vs.isClosed()) {
                    LinkProto.Msg msg = LinkProto.read(vs.getInputStream());
                    if (msg == null) break;
                    if (msg.type == LinkProto.FRAME) decodeFrame(msg.payload);
                }
            } catch (Exception ignored) { status.accept("RECV · video channel optional (using control for frames)"); }
        });
    }
    private void decodeFrame(byte[] bytes) {
        Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (bmp != null) onFrame.accept(bmp);
    }
    public void sendTouch(int action, float xNorm, float yNorm) {
        Socket s = ctrl.get();
        if (s == null) return;
        Bg.io(() -> { try { LinkProto.write(s.getOutputStream(), LinkProto.TOUCH, LinkProto.touchPayload(action, xNorm, yNorm)); } catch (Exception ignored) {} });
    }
    public void stop() {
        running.set(false);
        closeQuiet(ctrl.getAndSet(null));
        closeQuiet(video.getAndSet(null));
        connected.accept(false);
        status.accept("RECV · stopped");
    }
    private static void closeQuiet(Socket s) { if (s != null) { try { s.close(); } catch (Throwable ignored) {} } }
}
