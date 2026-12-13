package com.amni.drive.wire;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
public final class AaPostTlsTest {
    private static byte[] videoConfigBytes(int resType, int fpsType, int wMargin, int hMargin, int density) {
        return AaPb.cat(AaPb.u32(1, resType), AaPb.u32(2, fpsType), AaPb.u32(3, wMargin), AaPb.u32(4, hMargin), AaPb.u32(5, density));
    }
    private static byte[] buildFrame(int ch, int flags, byte[] payload, Integer totalLen) {
        int hdrLen = totalLen != null ? 8 : 4;
        byte[] out = new byte[hdrLen + payload.length];
        out[0] = (byte) ch; out[1] = (byte) flags;
        out[2] = (byte) ((payload.length >>> 8) & 0xFF); out[3] = (byte) (payload.length & 0xFF);
        if (totalLen != null) {
            out[4] = (byte) ((totalLen >>> 24) & 0xFF); out[5] = (byte) ((totalLen >>> 16) & 0xFF);
            out[6] = (byte) ((totalLen >>> 8) & 0xFF); out[7] = (byte) (totalLen & 0xFF);
        }
        System.arraycopy(payload, 0, out, hdrLen, payload.length);
        return out;
    }
    private static byte[] int32Field(int field, int value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(field << 3);
        long v = value;
        while ((v & -128L) != 0L) { out.write(((int) v & 0x7F) | 0x80); v >>>= 7; }
        out.write((int) v & 0x7F);
        return out.toByteArray();
    }
    @Test public void parseChannelsExtractsAllVideoConfigsAndSelectsBestUnder1080p() {
        byte[] mediaSink = AaPb.cat(
            AaPb.u32(1, 3),
            AaPb.emb(4, videoConfigBytes(1, 1, 0, 0, 160)),
            AaPb.emb(4, videoConfigBytes(2, 1, 0, 0, 200)),
            AaPb.emb(4, videoConfigBytes(3, 1, 0, 360, 240)),
            AaPb.emb(4, videoConfigBytes(5, 1, 0, 0, 320))
        );
        byte[] sdResp = AaPb.emb(1, AaPb.cat(AaPb.u32(1, 1), AaPb.emb(3, mediaSink)));
        List<AaPostTls.ChanInfo> chans = AaPostTls.parseChannels(sdResp);
        assertEquals(1, chans.size());
        AaPostTls.ChanInfo av = chans.get(0);
        assertEquals("av", av.kind);
        assertEquals(4, av.videoSpecs.size());
        AaPostTls.SelectedVideo sv = AaPostTls.selectVideoConfig(av.videoSpecs, Arrays.asList(0, 1, 2, 3));
        assertEquals(2, sv.index);
        assertEquals(1920, sv.spec.width);
        assertEquals(1080, sv.spec.height);
        assertEquals(360, sv.spec.heightMargin);
        AaPostTls.SelectedVideo sv720 = AaPostTls.selectVideoConfig(av.videoSpecs, Arrays.asList(0, 1));
        assertEquals(1, sv720.index);
        assertEquals(1280, sv720.spec.width);
        assertEquals(720, sv720.spec.height);
    }
    @Test public void parseKeyEventsAndRelativeEvents() {
        byte[] report = AaPb.cat(
            AaPb.emb(4, AaPb.emb(1, AaPb.cat(AaPb.u32(1, 23), AaPb.bool(2, true)))),
            AaPb.emb(6, AaPb.emb(1, AaPb.cat(AaPb.u32(1, 261), AaPb.u32(2, 2))))
        );
        List<AaPostTls.KeyEvt> keys = AaPostTls.parseKeyEvents(report);
        assertEquals(1, keys.size());
        assertEquals(23, keys.get(0).keycode);
        assertTrue(keys.get(0).down);
        List<AaPostTls.RelEvt> rels = AaPostTls.parseRelativeEvents(report);
        assertEquals(1, rels.size());
        assertEquals(261, rels.get(0).keycode);
        assertEquals(2, rels.get(0).delta);
    }
    @Test public void cappedVersionReplyHandlesLegacyAndModernHeadUnits() {
        assertArrayEquals(new int[] { 1, 5 }, AaAapVersion.cappedVersionReply(1, 5));
        assertArrayEquals(new int[] { 1, 7 }, AaAapVersion.cappedVersionReply(1, 7));
        assertArrayEquals(new int[] { 1, 7 }, AaAapVersion.cappedVersionReply(1, 8));
        assertArrayEquals(new int[] { 1, 7 }, AaAapVersion.cappedVersionReply(4, 1));
        assertArrayEquals(new int[] { 1, 7 }, AaAapVersion.cappedVersionReply(6, 5));
    }
    @Test public void certAuthRefusalTriggersFallbackFlagAndClearsOnZero() {
        AaCertStore.noteAuthRefusal(0);
        assertFalse(AaCertStore.preferFallbackThisBoot);
        assertEquals(Integer.valueOf(0), AaCertStore.lastAuthStatus);
        AaCertStore.noteAuthRefusal(-3);
        assertTrue(AaCertStore.preferFallbackThisBoot);
        assertEquals(Integer.valueOf(-3), AaCertStore.lastAuthStatus);
        AaCertStore.noteAuthRefusal(0);
        assertFalse(AaCertStore.preferFallbackThisBoot);
        assertEquals(Integer.valueOf(0), AaCertStore.lastAuthStatus);
    }
    @Test public void selectVideoConfigSupportsPortraitDisplaysLikeSubaruAndRam() {
        List<AaPostTls.VideoSpec> specs = Arrays.asList(
            new AaPostTls.VideoSpec(800, 480, 30, 160, 0, 0),
            new AaPostTls.VideoSpec(720, 1280, 30, 240, 0, 0),
            new AaPostTls.VideoSpec(1080, 1920, 30, 320, 0, 0),
            new AaPostTls.VideoSpec(2160, 3840, 30, 420, 0, 0)
        );
        AaPostTls.SelectedVideo sv = AaPostTls.selectVideoConfig(specs, Arrays.asList(0, 1, 2, 3));
        assertEquals(2, sv.index);
        assertEquals(1080, sv.spec.width);
        assertEquals(1920, sv.spec.height);
    }
    @Test public void parseChannelsDistinguishesVideoMediaAudioSpeechAudioSensorAndBt() {
        byte[] videoSink = AaPb.cat(AaPb.u32(1, AaPostTls.CODEC_H264_BP), AaPb.emb(4, videoConfigBytes(7, 1, 0, 0, 320)));
        byte[] mediaAudioSink = AaPb.cat(AaPb.u32(1, AaPostTls.CODEC_PCM), AaPb.u32(2, AaPostTls.AUDIO_STREAM_MEDIA), AaPb.emb(3, AaPb.cat(AaPb.u32(1, 48_000), AaPb.u32(2, 16), AaPb.u32(3, 2))));
        byte[] speechAudioSink = AaPb.cat(AaPb.u32(1, AaPostTls.CODEC_PCM), AaPb.u32(2, AaPostTls.AUDIO_STREAM_SPEECH), AaPb.emb(3, AaPb.cat(AaPb.u32(1, 16_000), AaPb.u32(2, 16), AaPb.u32(3, 1))));
        byte[] sensorSvc = AaPb.cat(AaPb.emb(1, AaPb.u32(1, AaPostTls.SENSOR_DRIVING_STATUS)), AaPb.emb(1, AaPb.u32(1, AaPostTls.SENSOR_NIGHT_MODE)), AaPb.emb(1, AaPb.u32(1, AaPostTls.SENSOR_PARKING_BRAKE)));
        byte[] btSvc = AaPb.cat(AaPb.str(1, "AA:BB:CC:DD:EE:FF"), AaPb.u32(2, 2));
        byte[] sdResp = AaPb.cat(
            AaPb.emb(1, AaPb.cat(AaPb.u32(1, 1), AaPb.emb(3, videoSink))),
            AaPb.emb(1, AaPb.cat(AaPb.u32(1, 3), AaPb.emb(3, mediaAudioSink))),
            AaPb.emb(1, AaPb.cat(AaPb.u32(1, 4), AaPb.emb(3, speechAudioSink))),
            AaPb.emb(1, AaPb.cat(AaPb.u32(1, 5), AaPb.emb(2, sensorSvc))),
            AaPb.emb(1, AaPb.cat(AaPb.u32(1, 6), AaPb.emb(6, btSvc)))
        );
        List<AaPostTls.ChanInfo> chans = AaPostTls.parseChannels(sdResp);
        assertEquals(5, chans.size());
        AaPostTls.ChanInfo v = null, ma = null, sa = null, s = null, bt = null;
        for (AaPostTls.ChanInfo c : chans) {
            if (c.isVideoSink()) v = c;
            else if (c.isAudioSink() && c.audioType == AaPostTls.AUDIO_STREAM_MEDIA) ma = c;
            else if (c.isAudioSink() && c.audioType == AaPostTls.AUDIO_STREAM_SPEECH) sa = c;
            else if ("sensor".equals(c.kind)) s = c;
            else if ("bt".equals(c.kind)) bt = c;
        }
        assertNotNull(v); assertEquals(1, v.id); assertEquals(1080, v.videoSpec().width); assertEquals(1920, v.videoSpec().height);
        assertNotNull(ma); assertEquals(3, ma.id); assertEquals(48_000, ma.audioSpec().sampleRate); assertEquals(2, ma.audioSpec().channels);
        assertNotNull(sa); assertEquals(4, sa.id); assertEquals(16_000, sa.audioSpec().sampleRate);
        assertNotNull(s); assertEquals(Arrays.asList(AaPostTls.SENSOR_DRIVING_STATUS, AaPostTls.SENSOR_NIGHT_MODE, AaPostTls.SENSOR_PARKING_BRAKE), s.sensorTypes);
        assertNotNull(bt); assertEquals("AA:BB:CC:DD:EE:FF", bt.btAddress); assertEquals(Collections.singletonList(2), bt.btPairingMethods);
    }
    @Test public void aapRxReassemblerReassemblesExtendedMultiFragmentMessages() {
        byte[] fullPayload = new byte[40_000];
        fullPayload[0] = 0x00; fullPayload[1] = 0x06;
        for (int i = 2; i < fullPayload.length; i++) fullPayload[i] = (byte) (i & 0xFF);
        byte[] f1 = buildFrame(0, AaAapVersion.ENC_ENCRYPTED | AaAapVersion.FRAME_FIRST, Arrays.copyOfRange(fullPayload, 0, 16_000), fullPayload.length);
        byte[] f2 = buildFrame(0, AaAapVersion.ENC_ENCRYPTED | AaAapVersion.FRAME_MIDDLE, Arrays.copyOfRange(fullPayload, 16_000, 32_000), null);
        byte[] f3 = buildFrame(0, AaAapVersion.ENC_ENCRYPTED | AaAapVersion.FRAME_LAST, Arrays.copyOfRange(fullPayload, 32_000, 40_000), null);
        byte[] wire = AaPb.cat(f1, f2, f3);
        AaPostTls.AapRxReassembler reassembler = new AaPostTls.AapRxReassembler(b -> b, null);
        List<AaPostTls.ReassembledMsg> received = new ArrayList<>();
        int consumed = reassembler.process(wire, "TEST", received::add);
        assertEquals(wire.length, consumed);
        assertEquals(1, received.size());
        assertEquals(0, received.get(0).channel);
        assertEquals(AaPostTls.MSG_SERVICE_DISCOVERY_RESPONSE, received.get(0).msgId);
        assertEquals(fullPayload.length - 2, received.get(0).body.length);
        assertEquals(fullPayload[35_000], received.get(0).body[34_998]);
    }
    @Test public void parseSensorEventExtractsNightModeBrakeAndDrivingStatus() {
        byte[] ev = AaPb.cat(
            AaPb.emb(AaPostTls.SENSOR_NIGHT_MODE, AaPb.bool(1, true)),
            AaPb.emb(AaPostTls.SENSOR_PARKING_BRAKE, AaPb.bool(1, true)),
            AaPb.emb(AaPostTls.SENSOR_DRIVING_STATUS, AaPb.u32(1, 0))
        );
        AaPostTls.CarSensorState state = AaPostTls.parseSensorEvent(ev, new AaPostTls.CarSensorState());
        assertEquals(Boolean.TRUE, state.nightMode);
        assertEquals(Boolean.TRUE, state.parkingBrake);
        assertEquals(Integer.valueOf(0), state.drivingStatus);
    }
    @Test public void audioStreamerSilenceDetectorDistinguishesSilenceFromSignal() {
        assertFalse(AaAudioStreamer.hasAudibleSignal(new byte[128]));
        byte[] loud = new byte[128];
        loud[16] = 0x00; loud[17] = 0x08;
        assertTrue(AaAudioStreamer.hasAudibleSignal(loud));
    }
    @Test public void parseMediaAckCountHandlesBatchedAndDefaultAcks() {
        assertEquals(1, AaPostTls.parseMediaAckCount(AaPb.u32(1, 0)));
        assertEquals(4, AaPostTls.parseMediaAckCount(AaPb.cat(AaPb.u32(1, 0), AaPb.u32(2, 4))));
        assertEquals(1, AaPostTls.parseMediaAckCount(new byte[0]));
    }
    @Test public void parseSensorEventDecodesCarGpsLocationWithNegativeLongitude() {
        byte[] locMsg = AaPb.cat(int32Field(2, 407_128_000), int32Field(3, -740_060_000), int32Field(4, 4_500), int32Field(6, 15_000), int32Field(7, 270_000_000));
        AaPostTls.CarSensorState state = AaPostTls.parseSensorEvent(AaPb.emb(AaPostTls.SENSOR_LOCATION, locMsg), new AaPostTls.CarSensorState());
        AaPostTls.CarLocation loc = state.location;
        assertNotNull(loc);
        assertEquals(40.7128, loc.lat, 1e-4);
        assertEquals(-74.0060, loc.lon, 1e-4);
        assertEquals(4.5f, loc.accuracyM, 0.01f);
        assertEquals(15.0f, loc.speedMps, 0.01f);
        assertEquals(270.0f, loc.bearingDeg, 0.01f);
    }
    @Test public void aapPreservesCarBluetoothA2dpWhenUsbAudioBridgeIsOffAndParsesCarMicSpec() {
        assertFalse(AaPostTls.shouldOpenAapAudioSink(false));
        assertTrue(AaPostTls.shouldOpenAapAudioSink(true));
        assertEquals(3, AaPostTls.audioFocusReplyState(false, AaPostTls.AUDIO_FOCUS_GAIN));
        assertEquals(3, AaPostTls.audioFocusReplyState(false, AaPostTls.AUDIO_FOCUS_GAIN_TRANSIENT));
        assertEquals(1, AaPostTls.audioFocusReplyState(true, AaPostTls.AUDIO_FOCUS_GAIN));
        assertEquals(2, AaPostTls.audioFocusReplyState(true, AaPostTls.AUDIO_FOCUS_GAIN_TRANSIENT));
        assertEquals(7, AaPostTls.audioFocusReplyState(true, 3));
        assertEquals(3, AaPostTls.audioFocusReplyState(true, AaPostTls.AUDIO_FOCUS_RELEASE));
        byte[] avInSvc = AaPb.cat(AaPb.u32(1, 1), AaPb.emb(2, AaPb.cat(AaPb.u32(1, 16_000), AaPb.u32(2, 16), AaPb.u32(3, 1))));
        byte[] sdResp = AaPb.emb(1, AaPb.cat(AaPb.u32(1, 7), AaPb.emb(5, avInSvc)));
        List<AaPostTls.ChanInfo> chans = AaPostTls.parseChannels(sdResp);
        assertEquals(1, chans.size());
        assertEquals("avin", chans.get(0).kind);
        assertEquals(16_000, chans.get(0).audioSpec().sampleRate);
        assertEquals(1, chans.get(0).audioSpec().channels);
    }
}
