package com.amni.drive.wire;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.util.Log;
import java.nio.ByteBuffer;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
public final class AacAudioEncoder {
    private final MediaCodec codec;
    private final Consumer<byte[]> onConfig;
    private final BiConsumer<byte[], Long> onAccessUnit;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    public AacAudioEncoder(int sampleRate, int channels, Consumer<byte[]> onConfig, BiConsumer<byte[], Long> onAccessUnit) {
        this.onConfig = onConfig;
        this.onAccessUnit = onAccessUnit;
        MediaCodec mc = null;
        try {
            MediaFormat fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels);
            fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            fmt.setInteger(MediaFormat.KEY_BIT_RATE, channels == 1 ? 64_000 : 128_000);
            fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384);
            mc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            mc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            mc.start();
        } catch (Throwable t) {
            Log.w("Amni.AaAudio", "AAC encoder init failed: " + t.getMessage());
            mc = null;
        }
        this.codec = mc;
    }
    public void pushPcm(byte[] pcm, long ptsUs) {
        MediaCodec c = codec;
        if (c == null) return;
        try {
            int off = 0;
            while (off < pcm.length) {
                int inIdx = c.dequeueInputBuffer(7_000L);
                if (inIdx < 0) break;
                ByteBuffer ib = c.getInputBuffer(inIdx);
                if (ib == null) break;
                ib.clear();
                int n = Math.min(ib.remaining(), pcm.length - off);
                ib.put(pcm, off, n);
                c.queueInputBuffer(inIdx, 0, n, ptsUs, 0);
                off += n;
                drain(c);
            }
            drain(c);
        } catch (Throwable ignored) {}
    }
    private void drain(MediaCodec c) {
        while (true) {
            int outIdx = c.dequeueOutputBuffer(info, 0L);
            if (outIdx < 0) break;
            ByteBuffer ob = c.getOutputBuffer(outIdx);
            if (ob != null && info.size > 0) {
                ob.position(info.offset);
                ob.limit(info.offset + info.size);
                byte[] bytes = new byte[info.size];
                ob.get(bytes);
                if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) onConfig.accept(bytes);
                else onAccessUnit.accept(bytes, info.presentationTimeUs);
            }
            c.releaseOutputBuffer(outIdx, false);
        }
    }
    public void release() {
        if (codec != null) {
            try { codec.stop(); } catch (Throwable ignored) {}
            try { codec.release(); } catch (Throwable ignored) {}
        }
    }
}
