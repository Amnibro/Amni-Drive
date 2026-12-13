package com.amni.drive.wire;
import android.util.Log;
import com.amni.drive.StateBox;
import java.util.Arrays;
import java.util.function.Consumer;
public final class CarMic {
    private static final String TAG = "Amni.CarMic";
    public static final StateBox<Boolean> available = new StateBox<>(false);
    public static volatile int sampleRate = 16000;
    public static volatile int channels = 1;
    public static volatile long bytes = 0L;
    private static volatile Consumer<Boolean> request;
    private static volatile Consumer<byte[]> listener;
    static void attach(int rate, int ch, Consumer<Boolean> send) {
        sampleRate = rate;
        channels = ch;
        request = send;
        available.set(true);
        Log.i(TAG, "car mic ready " + rate + "Hz/" + ch + "ch");
    }
    static void detach() {
        request = null;
        listener = null;
        available.set(false);
    }
    static void onPcm(byte[] pcm) {
        bytes += pcm.length;
        Consumer<byte[]> l = listener;
        if (l != null) l.accept(pcm);
    }
    public static boolean start(Consumer<byte[]> sink) {
        Consumer<Boolean> req = request;
        if (req == null) return false;
        listener = sink;
        bytes = 0L;
        try { req.accept(true); return true; } catch (Throwable t) { Log.w(TAG, "open: " + t.getMessage()); return false; }
    }
    public static void stop() {
        boolean was = listener != null;
        listener = null;
        Consumer<Boolean> req = request;
        if (was && req != null) { try { req.accept(false); } catch (Throwable ignored) {} }
        Log.i(TAG, "car mic stop, received " + bytes + " bytes");
    }
    public static byte[] payload(int msgId, byte[] body) {
        return msgId == 0 && body.length > 8 ? Arrays.copyOfRange(body, 8, body.length) : msgId == 1 ? body : null;
    }
}
