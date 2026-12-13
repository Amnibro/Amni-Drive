package com.amni.drive.link;
import android.graphics.Bitmap;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Surface;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
public final class H264Encoder {
    public interface TypedCallback { void onAccessUnit(byte[] bytes, boolean keyFrame, boolean codecConfig, long ptsUs); }
    private final int width, height, fps, bitrate;
    private volatile MediaCodec codec;
    private volatile Surface inputSurface;
    private final AtomicBoolean running = new AtomicBoolean(false);
    public BiConsumer<byte[], Boolean> onAccessUnit = (a, b) -> {};
    public TypedCallback onAccessUnitTyped = (a, b, c, d) -> {};
    public Consumer<String> onError = s -> {};
    public H264Encoder() { this(1920, 720, 30, 4_000_000); }
    public H264Encoder(int width, int height, int fps, int bitrate) { this.width = width; this.height = height; this.fps = fps; this.bitrate = bitrate; }
    public boolean start() {
        int targetFps = Math.max(15, Math.min(30, fps));
        float maxInFps = (float) Math.min(targetFps, 24);
        List<Set<String>> dropSets = Arrays.asList(
            Collections.emptySet(),
            new HashSet<>(Collections.singletonList(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES)),
            new HashSet<>(Arrays.asList(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES, MediaFormat.KEY_MAX_FPS_TO_ENCODER, MediaFormat.KEY_MAX_B_FRAMES, MediaFormat.KEY_LATENCY, MediaFormat.KEY_PRIORITY)),
            new HashSet<>(Arrays.asList(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES, MediaFormat.KEY_MAX_FPS_TO_ENCODER, MediaFormat.KEY_MAX_B_FRAMES, MediaFormat.KEY_LATENCY, MediaFormat.KEY_PRIORITY, MediaFormat.KEY_PROFILE, MediaFormat.KEY_LEVEL, MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER))
        );
        Exception lastErr = null;
        for (Set<String> dropped : dropSets) {
            MediaCodec c = null;
            try {
                MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
                format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
                format.setInteger(MediaFormat.KEY_FRAME_RATE, targetFps);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 3);
                if (!dropped.contains(MediaFormat.KEY_MAX_FPS_TO_ENCODER)) format.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, maxInFps);
                if (!dropped.contains(MediaFormat.KEY_PROFILE)) format.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline);
                if (!dropped.contains(MediaFormat.KEY_LEVEL)) format.setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel4);
                if (!dropped.contains(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER)) format.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 333_333L);
                if (!dropped.contains(MediaFormat.KEY_PRIORITY)) format.setInteger(MediaFormat.KEY_PRIORITY, 0);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !dropped.contains(MediaFormat.KEY_LATENCY)) format.setInteger(MediaFormat.KEY_LATENCY, 1);
                if (!dropped.contains(MediaFormat.KEY_MAX_B_FRAMES)) format.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
                if (!dropped.contains(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES)) format.setInteger(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES, 1);
                c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
                c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                Surface surf = c.createInputSurface();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) { try { surf.setFrameRate(maxInFps, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT); } catch (Throwable ignored) {} }
                c.start();
                inputSurface = surf;
                codec = c;
                running.set(true);
                return true;
            } catch (Exception e) {
                lastErr = e;
                if (c != null) { try { c.release(); } catch (Throwable ignored) {} }
            }
        }
        onError.accept(lastErr != null && lastErr.getMessage() != null ? lastErr.getMessage() : "encoder start failed");
        return false;
    }
    public Surface surface() { return inputSurface; }
    public void requestKeyFrame() {
        MediaCodec c = codec;
        if (c == null) return;
        try { Bundle p = new Bundle(); p.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0); c.setParameters(p); } catch (Throwable ignored) {}
    }
    public void drain(long timeoutUs) {
        MediaCodec c = codec;
        if (c == null || !running.get()) return;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (true) {
            int outIx;
            try { outIx = c.dequeueOutputBuffer(info, timeoutUs); } catch (Exception ignored) { break; }
            if (outIx == MediaCodec.INFO_TRY_AGAIN_LATER) break;
            if (outIx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue;
            if (outIx < 0) break;
            ByteBuffer buf = c.getOutputBuffer(outIx);
            if (buf != null && info.size > 0) {
                byte[] bytes = new byte[info.size];
                buf.position(info.offset);
                buf.get(bytes);
                boolean isCfg = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                boolean isKey = (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                long ptsUs = SystemClock.elapsedRealtimeNanos() / 1000L;
                onAccessUnit.accept(bytes, isKey || isCfg);
                onAccessUnitTyped.onAccessUnit(bytes, isKey, isCfg, ptsUs);
            }
            c.releaseOutputBuffer(outIx, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
        }
    }
    public void stop() {
        running.set(false);
        if (codec != null) { try { codec.stop(); } catch (Throwable ignored) {} try { codec.release(); } catch (Throwable ignored) {} }
        if (inputSurface != null) { try { inputSurface.release(); } catch (Throwable ignored) {} }
        codec = null;
        inputSurface = null;
    }
    public byte[] encodeBitmapFallback(Bitmap bmp, int quality) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        return bos.toByteArray();
    }
}
