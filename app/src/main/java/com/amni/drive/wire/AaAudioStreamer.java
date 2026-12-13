package com.amni.drive.wire;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import com.amni.drive.BuildConfig;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
public final class AaAudioStreamer {
    private static final String TAG = "Amni.AaAudio";
    private static final int SILENCE_THRESHOLD = 96;
    private static final long SILENCE_STOP_MS = 3_200L;
    public static final class Sink {
        public final int sampleRate, channels, bits;
        public final Runnable onStart, onStop;
        public final BiConsumer<byte[], Long> onPcm;
        public Sink(int sampleRate, int channels, int bits, Runnable onStart, BiConsumer<byte[], Long> onPcm, Runnable onStop) {
            this.sampleRate = sampleRate; this.channels = channels; this.bits = bits;
            this.onStart = onStart; this.onPcm = onPcm; this.onStop = onStop;
        }
    }
    public static final StateBox<Boolean> armed = new StateBox<>(false);
    public static final StateBox<Boolean> streaming = new StateBox<>(false);
    private static final AtomicReference<MediaProjection> projectionRef = new AtomicReference<>(null);
    private static final AtomicReference<Sink> sinkRef = new AtomicReference<>(null);
    private static final AtomicBoolean workerRunning = new AtomicBoolean(false);
    private static volatile Thread workerThread;
    public static boolean isCarAudio() { return streaming.get() || (armed.get() && sinkRef.get() != null); }
    public static void setProjection(MediaProjection proj) {
        if (BuildConfig.NON_SCREENSHARE_DRM) {
            if (proj != null) { try { proj.stop(); } catch (Throwable ignored) {} }
            armed.set(false);
            return;
        }
        MediaProjection old = projectionRef.getAndSet(proj);
        if (old != null && old != proj) { try { old.stop(); } catch (Throwable ignored) {} }
        armed.set(proj != null);
        if (proj != null && sinkRef.get() != null) ensureWorker();
        else if (proj == null) stopWorker();
        PhoneAudioMute.sync();
    }
    public static void attachSink(Sink sink) {
        sinkRef.set(sink);
        if (projectionRef.get() != null) ensureWorker();
        PhoneAudioMute.sync();
    }
    public static void detachSink(Sink sink) {
        if (sinkRef.compareAndSet(sink, null)) stopWorker();
        PhoneAudioMute.sync();
    }
    public static void stopAll(Context ctx) {
        stopWorker();
        MediaProjection old = projectionRef.getAndSet(null);
        if (old != null) { try { old.stop(); } catch (Throwable ignored) {} }
        armed.set(false);
        if (ctx != null) { try { ctx.stopService(new Intent(ctx, AudioCaptureService.class)); } catch (Throwable ignored) {} }
    }
    private static void ensureWorker() {
        if (!workerRunning.compareAndSet(false, true)) return;
        Thread t = new Thread(AaAudioStreamer::runCaptureLoop, "aa-pcm-audio");
        t.setDaemon(true);
        workerThread = t;
        t.start();
    }
    private static void stopWorker() {
        workerRunning.set(false);
        Thread t = workerThread;
        if (t != null) t.interrupt();
        workerThread = null;
        streaming.set(false);
    }
    @SuppressLint("MissingPermission")
    private static void runCaptureLoop() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) { workerRunning.set(false); return; }
        MediaProjection proj = projectionRef.get();
        Sink sink = sinkRef.get();
        if (proj == null || sink == null) { workerRunning.set(false); return; }
        int sampleRate = Math.max(16_000, Math.min(48_000, sink.sampleRate));
        int chCount = sink.channels == 1 ? 1 : 2;
        int chMask = chCount == 1 ? AudioFormat.CHANNEL_IN_MONO : AudioFormat.CHANNEL_IN_STEREO;
        int chunkBytes = (sampleRate / 50) * chCount * 2;
        int minBuf = Math.max(AudioRecord.getMinBufferSize(sampleRate, chMask, AudioFormat.ENCODING_PCM_16BIT), chunkBytes * 4);
        AudioRecord record = null;
        boolean started = false;
        try {
            AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(proj)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build();
            AudioFormat fmt = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(chMask)
                .build();
            record = new AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(minBuf).setAudioPlaybackCaptureConfig(cfg).build();
            if (record.getState() != AudioRecord.STATE_INITIALIZED) { Log.w(TAG, "AudioRecord init failed state=" + record.getState()); return; }
            record.startRecording();
            byte[] buf = new byte[chunkBytes];
            long lastSoundMs = 0L;
            Log.i(TAG, "AAP audio capture loop active " + sampleRate + "Hz ch=" + chCount + " chunk=" + chunkBytes + "B");
            while (workerRunning.get() && sinkRef.get() == sink && projectionRef.get() == proj) {
                int n = record.read(buf, 0, buf.length, AudioRecord.READ_BLOCKING);
                if (n <= 0) { if (n < 0) break; continue; }
                long nowMs = SystemClock.uptimeMillis();
                boolean audible = hasAudibleSignal(buf, n);
                if (audible) {
                    lastSoundMs = nowMs;
                    if (!started) {
                        started = true;
                        streaming.set(true);
                        try { sink.onStart.run(); } catch (Throwable ignored) {}
                    }
                }
                if (started) {
                    byte[] pcm = n == buf.length ? Arrays.copyOf(buf, buf.length) : Arrays.copyOfRange(buf, 0, n);
                    long ptsUs = SystemClock.elapsedRealtimeNanos() / 1000L;
                    try { sink.onPcm.accept(pcm, ptsUs); } catch (Throwable ignored) {}
                    if (!audible && nowMs - lastSoundMs > SILENCE_STOP_MS) {
                        started = false;
                        streaming.set(false);
                        try { sink.onStop.run(); } catch (Throwable ignored) {}
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "AAP audio capture ended: " + e.getMessage());
        } finally {
            if (started) { try { sink.onStop.run(); } catch (Throwable ignored) {} }
            streaming.set(false);
            if (record != null) {
                try { record.stop(); } catch (Throwable ignored) {}
                try { record.release(); } catch (Throwable ignored) {}
            }
            workerRunning.set(false);
        }
    }
    public static boolean hasAudibleSignal(byte[] pcm16Le) { return hasAudibleSignal(pcm16Le, pcm16Le.length); }
    public static boolean hasAudibleSignal(byte[] pcm16Le, int len) {
        if (HeliumCore.available) return HeliumCore.aapxHasAudible(pcm16Le, len);
        int limit = len - 1;
        for (int i = 0; i < limit; i += 8) {
            short s = (short) (((pcm16Le[i + 1] & 0xFF) << 8) | (pcm16Le[i] & 0xFF));
            if (Math.abs(s) >= SILENCE_THRESHOLD) return true;
        }
        return false;
    }
}
