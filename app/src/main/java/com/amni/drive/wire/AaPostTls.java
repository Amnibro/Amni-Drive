package com.amni.drive.wire;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
public final class AaPostTls {
    public static final int MSG_AUTH_COMPLETE = 0x0004, MSG_SERVICE_DISCOVERY_REQUEST = 0x0005, MSG_SERVICE_DISCOVERY_RESPONSE = 0x0006;
    public static final int MSG_CHANNEL_OPEN_REQUEST = 0x0007, MSG_CHANNEL_OPEN_RESPONSE = 0x0008, MSG_CHANNEL_CLOSE_NOTIFICATION = 0x0009;
    public static final int MSG_PING_REQUEST = 0x000b, MSG_PING_RESPONSE = 0x000c, MSG_NAV_FOCUS_REQUEST = 0x000d, MSG_NAV_FOCUS_RESPONSE = 0x000e;
    public static final int MSG_SHUTDOWN_REQUEST = 0x000f, MSG_SHUTDOWN_RESPONSE = 0x0010, MSG_AUDIO_FOCUS_REQUEST = 0x0012, MSG_AUDIO_FOCUS_RESPONSE = 0x0013, MSG_UNKNOWN_FF = 0x00ff;
    public static final int MEDIA_DATA = 0x0000, MEDIA_CODEC_CONFIG = 0x0001, MEDIA_SETUP = 0x8000, MEDIA_START = 0x8001, MEDIA_STOP = 0x8002, MEDIA_CONFIG = 0x8003, MEDIA_ACK = 0x8004;
    public static final int MIC_REQUEST = 0x8005, MIC_RESPONSE = 0x8006, MEDIA_VIDEO_FOCUS_REQUEST = 0x8007, MEDIA_VIDEO_FOCUS_NOTIFICATION = 0x8008, MEDIA_UI_CONFIG_REQUEST = 0x8009, MEDIA_UI_CONFIG_REPLY = 0x800A;
    public static final int INPUT_REPORT = 0x8001, INPUT_KEY_BINDING_REQUEST = 0x8002, INPUT_KEY_BINDING_RESPONSE = 0x8003;
    public static final int SENSOR_START_REQUEST = 0x8001, SENSOR_START_RESPONSE = 0x8002, SENSOR_EVENT_INDICATION = 0x8003;
    public static final int SENSOR_LOCATION = 1, SENSOR_SPEED = 3, SENSOR_PARKING_BRAKE = 7, SENSOR_GEAR = 8, SENSOR_NIGHT_MODE = 10, SENSOR_DRIVING_STATUS = 13;
    public static final int BT_PAIRING_REQUEST = 0x8001, BT_PAIRING_RESPONSE = 0x8002, BT_AUTH_DATA = 0x8003, BT_AUTH_RESULT = 0x8004;
    public static final int AUDIO_FOCUS_GAIN = 1, AUDIO_FOCUS_GAIN_TRANSIENT = 2, AUDIO_FOCUS_RELEASE = 4;
    public static final int CODEC_PCM = 1, CODEC_AAC_LC = 2, CODEC_H264_BP = 3;
    public static final int AUDIO_STREAM_SPEECH = 1, AUDIO_STREAM_SYSTEM = 2, AUDIO_STREAM_MEDIA = 3;
    public static final int CH_CONTROL = 0, CH_VIDEO = 1, CH_INPUT = 2, CH_SENSOR = 3, STATUS_OK = 0;
    public static final class VideoSpec {
        public final int width, height, fps, dpi, widthMargin, heightMargin;
        public VideoSpec() { this(1920, 720, 30, 160, 0, 0); }
        public VideoSpec(int width, int height, int fps, int dpi, int widthMargin, int heightMargin) {
            this.width = width; this.height = height; this.fps = fps; this.dpi = dpi; this.widthMargin = widthMargin; this.heightMargin = heightMargin;
        }
    }
    public static final class AudioSpec {
        public final int sampleRate, bits, channels;
        public AudioSpec() { this(48_000, 16, 2); }
        public AudioSpec(int sampleRate, int bits, int channels) { this.sampleRate = sampleRate; this.bits = bits; this.channels = channels; }
    }
    public static final class TouchSpec {
        public final int width, height;
        public TouchSpec(int width, int height) { this.width = width; this.height = height; }
    }
    public static final class KeyEvt {
        public final int keycode;
        public final boolean down;
        public KeyEvt(int keycode, boolean down) { this.keycode = keycode; this.down = down; }
    }
    public static final class RelEvt {
        public final int keycode, delta;
        public RelEvt(int keycode, int delta) { this.keycode = keycode; this.delta = delta; }
    }
    public static final class CarLocation {
        public final double lat, lon;
        public final Float accuracyM, speedMps, bearingDeg;
        public final Double altitudeM;
        public final long receivedAtMs;
        public CarLocation(double lat, double lon, Float accuracyM, Float speedMps, Float bearingDeg, Double altitudeM, long receivedAtMs) {
            this.lat = lat; this.lon = lon; this.accuracyM = accuracyM; this.speedMps = speedMps; this.bearingDeg = bearingDeg; this.altitudeM = altitudeM; this.receivedAtMs = receivedAtMs;
        }
    }
    public static final class CarSensorState {
        public final Boolean nightMode, parkingBrake;
        public final Integer drivingStatus;
        public final Float speedMps;
        public final CarLocation location;
        public final long updatedAtMs;
        public CarSensorState() { this(null, null, null, null, null, 0L); }
        public CarSensorState(Boolean nightMode, Boolean parkingBrake, Integer drivingStatus, Float speedMps, CarLocation location, long updatedAtMs) {
            this.nightMode = nightMode; this.parkingBrake = parkingBrake; this.drivingStatus = drivingStatus; this.speedMps = speedMps; this.location = location; this.updatedAtMs = updatedAtMs;
        }
    }
    public static final class ChanInfo {
        public final int id, codecType, audioType;
        public final String kind, btAddress;
        public final List<VideoSpec> videoSpecs;
        public final TouchSpec touchSpec;
        public final List<Integer> keys, sensorTypes, btPairingMethods;
        public final List<AudioSpec> audioSpecs;
        public ChanInfo(int id, String kind, List<VideoSpec> videoSpecs, TouchSpec touchSpec, List<Integer> keys, int codecType, int audioType, List<AudioSpec> audioSpecs, List<Integer> sensorTypes, String btAddress, List<Integer> btPairingMethods) {
            this.id = id; this.kind = kind; this.videoSpecs = videoSpecs; this.touchSpec = touchSpec; this.keys = keys;
            this.codecType = codecType; this.audioType = audioType; this.audioSpecs = audioSpecs; this.sensorTypes = sensorTypes;
            this.btAddress = btAddress; this.btPairingMethods = btPairingMethods;
        }
        public VideoSpec videoSpec() { return videoSpecs.isEmpty() ? null : videoSpecs.get(0); }
        public AudioSpec audioSpec() { return audioSpecs.isEmpty() ? null : audioSpecs.get(0); }
        public boolean isVideoSink() { return "av".equals(kind) && (!videoSpecs.isEmpty() || codecType == CODEC_H264_BP); }
        public boolean isAudioSink() { return "av".equals(kind) && videoSpecs.isEmpty() && (audioType > 0 || !audioSpecs.isEmpty() || codecType == CODEC_PCM || codecType == CODEC_AAC_LC); }
    }
    public static final class ReassembledMsg {
        public final int channel, flags, msgId;
        public final byte[] body;
        public ReassembledMsg(int channel, int flags, int msgId, byte[] body) { this.channel = channel; this.flags = flags; this.msgId = msgId; this.body = body; }
    }
    public static final class Result {
        public final boolean discovery;
        public final int videoChannel, rxFrames;
        public final String notes;
        public Result(boolean discovery, int videoChannel, int rxFrames, String notes) { this.discovery = discovery; this.videoChannel = videoChannel; this.rxFrames = rxFrames; this.notes = notes; }
    }
    public static final class PerfStats {
        public final int videoFps, videoUnacked, avgFrameBytes;
        public final long videoDrops, touches;
        public PerfStats() { this(0, 0L, 0, 0, 0L); }
        public PerfStats(int videoFps, long videoDrops, int videoUnacked, int avgFrameBytes, long touches) {
            this.videoFps = videoFps; this.videoDrops = videoDrops; this.videoUnacked = videoUnacked; this.avgFrameBytes = avgFrameBytes; this.touches = touches;
        }
    }
    public static final class SelectedVideo {
        public final int index;
        public final VideoSpec spec;
        public SelectedVideo(int index, VideoSpec spec) { this.index = index; this.spec = spec; }
    }
    public static final StateBox<CarSensorState> carSensors = new StateBox<>(new CarSensorState());
    public static final StateBox<PerfStats> perfStats = new StateBox<>(new PerfStats());
    public static int parseMediaAckCount(byte[] body) {
        Integer h = HeliumCore.aapParseMediaAck(body);
        if (h != null) return h;
        int[] pos = { 0 };
        int ack = 0;
        while (pos[0] < body.length) {
            int tag = (int) readVarint(body, pos);
            int field = tag >>> 3, wire = tag & 7;
            if (wire == 0) { int v = (int) readVarint(body, pos); if (field == 2) ack = v; }
            else if (!skipField(body, pos, wire)) break;
        }
        return Math.max(1, ack);
    }
    public static byte[] authCompleteBody() { return AaPb.u32(1, STATUS_OK); }
    public static byte[] serviceDiscoveryRequestBody() { return serviceDiscoveryRequestBody("Android Auto", "Google", "Amni-Drive"); }
    public static byte[] serviceDiscoveryRequestBody(String name, String brand) { return serviceDiscoveryRequestBody(name, brand, "Amni-Drive"); }
    public static byte[] serviceDiscoveryRequestBody(String name, String brand, String label) { return AaPb.cat(AaPb.str(4, name), AaPb.str(5, brand), AaPb.str(6, label)); }
    public static byte[] channelOpenRequestBody(int channelId, int priority) {
        byte[] h = HeliumCore.aapBuildChannelOpen(channelId, priority);
        return h != null ? h : AaPb.cat(AaPb.u32(1, priority), AaPb.u32(2, channelId));
    }
    public static byte[] sensorStartRequestBody(int sensorType, long minUpdatePeriodMs) {
        byte[] h = HeliumCore.aapBuildSensorStart(sensorType, (int) minUpdatePeriodMs);
        return h != null ? h : AaPb.cat(AaPb.u32(1, sensorType), AaPb.u32(2, (int) minUpdatePeriodMs));
    }
    public static byte[] btPairingResponseBody(int status, boolean alreadyPaired) {
        byte[] h = HeliumCore.aapBuildBtPairing(status, alreadyPaired);
        return h != null ? h : AaPb.cat(AaPb.u32(1, status), AaPb.bool(2, alreadyPaired));
    }
    public static boolean shouldOpenAapAudioSink(boolean usbAudioArmed) { return HeliumCore.aapShouldOpenAudioSink(usbAudioArmed); }
    public static int audioFocusReplyState(boolean usbAudioArmed, int requestedFocus) { return HeliumCore.aapAudioFocusReply(usbAudioArmed, requestedFocus); }
    public static final class AapRxReassembler {
        private final UnaryOperator<byte[]> decrypt;
        private final Consumer<String> log;
        private final HashMap<Integer, ByteArrayOutputStream> pendingByChannel = new HashMap<>();
        public AapRxReassembler(UnaryOperator<byte[]> decrypt, Consumer<String> log) { this.decrypt = decrypt; this.log = log != null ? log : s -> {}; }
        public int process(byte[] buf, String via, Consumer<ReassembledMsg> onMessage) {
            int off = 0, consumed = 0;
            while (off + 4 <= buf.length) {
                int channel = buf[off] & 0xFF, flags = buf[off + 1] & 0xFF;
                int size = ((buf[off + 2] & 0xFF) << 8) | (buf[off + 3] & 0xFF);
                int fragType = flags & 3;
                boolean first = (fragType & AaAapVersion.FRAME_FIRST) != 0, last = (fragType & AaAapVersion.FRAME_LAST) != 0;
                int hdrLen = (first && !last) ? 8 : 4;
                if (size < 0 || size > 1_000_000 || buf.length - off < hdrLen + size) break;
                byte[] rawPayload = size > 0 ? Arrays.copyOfRange(buf, off + hdrLen, off + hdrLen + size) : new byte[0];
                int frameLen = hdrLen + size;
                byte[] plainChunk;
                if ((flags & AaAapVersion.ENC_ENCRYPTED) != 0) {
                    try { plainChunk = decrypt.apply(rawPayload); } catch (Exception e) { log.accept("POST-TLS " + via + " decrypt fail ch=" + channel + " " + e.getMessage()); off += frameLen; consumed = off; continue; }
                } else plainChunk = rawPayload;
                byte[] complete = null;
                if (first && last) { pendingByChannel.remove(channel); complete = plainChunk; }
                else if (first) { ByteArrayOutputStream acc = new ByteArrayOutputStream(Math.max(plainChunk.length * 2, 16_384)); acc.write(plainChunk, 0, plainChunk.length); pendingByChannel.put(channel, acc); }
                else if (!last) { ByteArrayOutputStream acc = pendingByChannel.get(channel); if (acc != null && acc.size() < 512_000) acc.write(plainChunk, 0, plainChunk.length); }
                else {
                    ByteArrayOutputStream acc = pendingByChannel.remove(channel);
                    if (acc != null) { acc.write(plainChunk, 0, plainChunk.length); complete = acc.toByteArray(); }
                    else complete = plainChunk;
                }
                if (complete != null && complete.length >= 2) {
                    int msgId = ((complete[0] & 0xFF) << 8) | (complete[1] & 0xFF);
                    byte[] body = complete.length > 2 ? Arrays.copyOfRange(complete, 2, complete.length) : new byte[0];
                    onMessage.accept(new ReassembledMsg(channel, flags, msgId, body));
                }
                off += frameLen;
                consumed = off;
            }
            return consumed;
        }
        public void clear() { pendingByChannel.clear(); }
    }
    private static long readVarint(byte[] buf, int[] pos) {
        int i = pos[0], shift = 0;
        long n = 0L;
        while (i < buf.length) {
            int x = buf[i++] & 0xFF;
            n |= (long) (x & 0x7F) << shift;
            if ((x & 0x80) == 0) break;
            shift += 7;
        }
        pos[0] = i;
        return n;
    }
    private static boolean skipField(byte[] buf, int[] pos, int wire) {
        if (wire == 0) readVarint(buf, pos);
        else if (wire == 1) pos[0] += 8;
        else if (wire == 2) { int len = (int) readVarint(buf, pos); if (len < 0 || pos[0] + len > buf.length) return false; pos[0] += len; }
        else if (wire == 5) pos[0] += 4;
        else return false;
        return pos[0] <= buf.length;
    }
    private static int parseVarintField(byte[] body, int target, int def) {
        int[] pos = { 0 };
        while (pos[0] < body.length) {
            int tag = (int) readVarint(body, pos);
            int field = tag >>> 3, wire = tag & 7;
            if (wire == 0) { int v = (int) readVarint(body, pos); if (field == target) return v; }
            else if (!skipField(body, pos, wire)) break;
        }
        return def;
    }
    public static int parseStatus(byte[] body) { return parseVarintField(body, 1, -1); }
    public static int parseChannelId(byte[] body) { return parseVarintField(body, 2, -1); }
    private static List<Integer> parseCsvInts(String s, boolean dedup) {
        if (s == null || s.isEmpty()) return Collections.emptyList();
        String[] parts = s.split(",");
        if (dedup) {
            LinkedHashSet<Integer> set = new LinkedHashSet<>();
            for (String p : parts) { try { if (!p.isEmpty()) set.add(Integer.parseInt(p)); } catch (Throwable ignored) {} }
            return new ArrayList<>(set);
        }
        List<Integer> out = new ArrayList<>(parts.length);
        for (String p : parts) { try { if (!p.isEmpty()) out.add(Integer.parseInt(p)); } catch (Throwable ignored) {} }
        return out;
    }
    public static List<ChanInfo> parseChannels(byte[] body) {
        String raw = HeliumCore.aapxParseDiscovery(body);
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        List<ChanInfo> out = new ArrayList<>();
        for (String row : raw.split("\n")) {
            if (row.isEmpty()) continue;
            String[] cols = row.split("\t", -1);
            if (cols.length < 11) continue;
            try {
                int id = Integer.parseInt(cols[0]), codecType = Integer.parseInt(cols[2]), audioType = Integer.parseInt(cols[3]);
                List<VideoSpec> vSpecs = new ArrayList<>();
                if (!cols[4].isEmpty()) {
                    for (String vs : cols[4].split(";")) {
                        String[] f = vs.split(",");
                        if (f.length >= 6) vSpecs.add(new VideoSpec(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]), Integer.parseInt(f[5])));
                    }
                }
                List<AudioSpec> aSpecs = new ArrayList<>();
                if (!cols[5].isEmpty()) {
                    for (String as : cols[5].split(";")) {
                        String[] f = as.split(",");
                        if (f.length >= 3) aSpecs.add(new AudioSpec(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2])));
                    }
                }
                TouchSpec touch = null;
                String[] tf = cols[6].split(",");
                if (tf.length >= 2) {
                    int tw = Integer.parseInt(tf[0]), th = Integer.parseInt(tf[1]);
                    if (tw > 0 && th > 0) touch = new TouchSpec(tw, th);
                }
                out.add(new ChanInfo(id, cols[1], vSpecs, touch, parseCsvInts(cols[7], false), codecType, audioType, aSpecs, parseCsvInts(cols[8], true), cols[9], parseCsvInts(cols[10], false)));
            } catch (Throwable ignored) {}
        }
        return out;
    }
    public static CarSensorState parseSensorEvent(byte[] body) { return parseSensorEvent(body, carSensors.get()); }
    public static CarSensorState parseSensorEvent(byte[] body, CarSensorState prev) {
        int[] r = HeliumCore.aapxParseSensor(body);
        if (r == null || r.length < 11) return new CarSensorState(prev.nightMode, prev.parkingBrake, prev.drivingStatus, prev.speedMps, prev.location, System.currentTimeMillis());
        int m = r[0];
        Boolean night = (m & 1) != 0 ? Boolean.valueOf(r[1] != 0) : prev.nightMode;
        Boolean brake = (m & 2) != 0 ? Boolean.valueOf(r[2] != 0) : prev.parkingBrake;
        Integer driving = (m & 4) != 0 ? Integer.valueOf(r[3]) : prev.drivingStatus;
        Float speed = (m & 8) != 0 ? Float.valueOf(Math.max(0f, r[4] / 1000f)) : prev.speedMps;
        CarLocation loc = prev.location;
        if ((m & 16) != 0) {
            Float acc = (m & 32) != 0 ? Float.valueOf(r[7] / 1000f) : null;
            Double alt = (m & 64) != 0 ? Double.valueOf(r[8] / 100.0) : null;
            Float locSpd = (m & 128) != 0 ? Float.valueOf(r[9] / 1000f) : null;
            Float brg = null;
            if ((m & 256) != 0) {
                int raw = r[10];
                float deg = Math.abs(raw) > 360_000 ? raw / 1e6f : (raw >= 0 && raw <= 360) ? (float) raw : raw / 1e3f;
                brg = ((deg % 360f) + 360f) % 360f;
            }
            loc = new CarLocation(r[5] / 1e7, r[6] / 1e7, acc, locSpd, brg, alt, System.currentTimeMillis());
            if (locSpd != null) speed = locSpd;
        }
        return new CarSensorState(night, brake, driving, speed, loc, System.currentTimeMillis());
    }
    public static SelectedVideo selectVideoConfig(List<VideoSpec> specs, List<Integer> indices) {
        if (specs.isEmpty()) return new SelectedVideo(indices.isEmpty() ? 0 : indices.get(0), new VideoSpec());
        List<Integer> cands = new ArrayList<>();
        if (!indices.isEmpty()) {
            for (int idx : indices) if (idx >= 0 && idx < specs.size()) cands.add(idx);
        } else {
            for (int i = 0; i < specs.size(); i++) cands.add(i);
        }
        if (cands.isEmpty()) return new SelectedVideo(0, specs.get(0));
        int bestIdx = -1;
        long bestArea = -1L;
        for (int idx : cands) {
            VideoSpec s = specs.get(idx);
            if (Math.max(s.width, s.height) <= 1920 && Math.min(s.width, s.height) <= 1080) {
                long area = (long) s.width * (long) s.height;
                if (area > bestArea) { bestArea = area; bestIdx = idx; }
            }
        }
        int chosen = bestIdx >= 0 ? bestIdx : cands.get(0);
        return new SelectedVideo(chosen, specs.get(chosen));
    }
    public static byte[] keyBindingRequestBody(List<Integer> keycodes) {
        List<Integer> list = keycodes != null && !keycodes.isEmpty() ? keycodes : Arrays.asList(3, 4, 19, 20, 21, 22, 23, 66, 79, 85, 86, 87, 88, 89, 90, 126, 127, 260, 261);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int code : new LinkedHashSet<>(list)) { byte[] b = AaPb.u32(1, code); out.write(b, 0, b.length); }
        return out.toByteArray();
    }
    public static List<KeyEvt> parseKeyEvents(byte[] body) {
        int[] r = HeliumCore.aapxParseKeys(body);
        if (r == null || r.length < 2) return Collections.emptyList();
        List<KeyEvt> out = new ArrayList<>(r.length / 2);
        for (int i = 0; i + 1 < r.length; i += 2) out.add(new KeyEvt(r[i], r[i + 1] != 0));
        return out;
    }
    public static List<RelEvt> parseRelativeEvents(byte[] body) {
        int[] r = HeliumCore.aapxParseRels(body);
        if (r == null || r.length < 2) return Collections.emptyList();
        List<RelEvt> out = new ArrayList<>(r.length / 2);
        for (int i = 0; i + 1 < r.length; i += 2) out.add(new RelEvt(r[i], r[i + 1]));
        return out;
    }
    public static Integer mapTouchAction(int act) {
        Integer h = HeliumCore.aapMapTouchAction(act);
        if (h != null) return h < 0 ? null : h;
        return act == 0 ? MotionEvent.ACTION_DOWN : act == 1 ? MotionEvent.ACTION_UP : act == 2 ? MotionEvent.ACTION_MOVE : (act == 5 || act == 6) ? null : MotionEvent.ACTION_CANCEL;
    }
    public static Result runLiveSession(AaByteIo io, AoaSslSession ssl, Consumer<String> log, long maxDurationMs, Function<VideoSpec, AmniProjectionEngine> createProjection) {
        final boolean[] discovery = { false };
        final int[] ch = { -1, -1, -1, -1, -1, -1, -1 };
        final int[] audioCodec = { CODEC_PCM, CODEC_PCM };
        final AudioSpec[] audioSpecs = { new AudioSpec(48_000, 16, 2), new AudioSpec(16_000, 16, 1) };
        final boolean[] audioOpened = { false, false };
        final int[] micSessionId = { 0 };
        final List<Integer>[] sensorTypes = new List[] { Collections.emptyList() };
        final int[] counters = { 0, 0, 0 };
        final StringBuilder notes = new StringBuilder();
        final VideoSpec[] videoSpec = { new VideoSpec() };
        final List<VideoSpec>[] videoSpecs = new List[] { Collections.emptyList() };
        final List<Integer>[] inputKeys = new List[] { Collections.emptyList() };
        final TouchSpec[] touchSpec = { null };
        final AmniProjectionEngine[] engine = { null };
        final AaAudioStreamer.Sink[] audioSinkHandle = { null };
        final boolean[] videoFlags = { false, false };
        final int[] pendingStartIdx = { -1 };
        final long[] timers = { 0L, 0L, System.currentTimeMillis(), System.currentTimeMillis() };
        final AtomicReference<byte[]> codecConfigBytes = new AtomicReference<>(null);
        final AtomicInteger unacked = new AtomicInteger(0), maxUnacked = new AtomicInteger(2), fpsFrameCount = new AtomicInteger(0);
        final AtomicBoolean ackSeen = new AtomicBoolean(false), awaitingKeyFrame = new AtomicBoolean(false), audioAckSeen = new AtomicBoolean(false);
        final AtomicLong lastAckMs = new AtomicLong(0L), lastKeyReqMs = new AtomicLong(0L), videoDrops = new AtomicLong(0L), touchCounter = new AtomicLong(0L), fpsWindowStartMs = new AtomicLong(SystemClock.uptimeMillis()), fpsBytesTotal = new AtomicLong(0L), lastAudioAckMs = new AtomicLong(0L);
        final AtomicInteger audioUnacked = new AtomicInteger(0), audioMaxUnacked = new AtomicInteger(4), audioSessionId = new AtomicInteger(1);
        final Object txLock = new Object();
        final int maxPayload = 16384;
        final class Helper {
            void txAapPayload(int chId, byte[] plain, boolean control, String tag, boolean quiet) {
                int baseFlags = AaAapVersion.ENC_ENCRYPTED | (control ? AaAapVersion.TYPE_CONTROL : 0);
                try {
                    int offset = 0, totalLen = plain.length;
                    synchronized (txLock) {
                        do {
                            int chunkLen = Math.min(maxPayload, totalLen - offset);
                            boolean first = offset == 0, last = offset + chunkLen == totalLen, ext = first && !last;
                            int flags = baseFlags | (first ? AaAapVersion.FRAME_FIRST : 0) | (last ? AaAapVersion.FRAME_LAST : 0);
                            byte[] chunk = (offset == 0 && chunkLen == totalLen) ? plain : Arrays.copyOfRange(plain, offset, offset + chunkLen);
                            byte[] cipher = ssl.encryptApp(chunk);
                            int hdrLen = ext ? 8 : 4;
                            byte[] frame = new byte[hdrLen + cipher.length];
                            frame[0] = (byte) (chId & 0xFF); frame[1] = (byte) (flags & 0xFF);
                            frame[2] = (byte) ((cipher.length >>> 8) & 0xFF); frame[3] = (byte) (cipher.length & 0xFF);
                            if (ext) {
                                frame[4] = (byte) ((totalLen >>> 24) & 0xFF); frame[5] = (byte) ((totalLen >>> 16) & 0xFF);
                                frame[6] = (byte) ((totalLen >>> 8) & 0xFF); frame[7] = (byte) (totalLen & 0xFF);
                            }
                            System.arraycopy(cipher, 0, frame, hdrLen, cipher.length);
                            io.write(frame);
                            offset += chunkLen;
                        } while (offset < totalLen);
                    }
                    if (!quiet) log.accept("POST-TLS TX ch=" + chId + " flags=0x" + Integer.toHexString(baseFlags | AaAapVersion.FRAME_BULK) + " " + tag + " plain=" + totalLen);
                } catch (Exception e) { log.accept("POST-TLS TX fail ch=" + chId + " " + tag + " " + e.getMessage()); }
            }
            void txEncrypted(int chId, int msgId, byte[] body, boolean control, String tag, boolean quiet) {
                byte[] b = body == null ? new byte[0] : body;
                byte[] plain = new byte[2 + b.length];
                plain[0] = (byte) ((msgId >>> 8) & 0xFF); plain[1] = (byte) (msgId & 0xFF);
                if (b.length > 0) System.arraycopy(b, 0, plain, 2, b.length);
                txAapPayload(chId, plain, control, tag, quiet);
            }
            void sendMediaData(int chId, byte[] nalu, boolean isKey, boolean isCfg, long ptsUs) {
                if (!io.isAlive()) return;
                if (isCfg) { codecConfigBytes.set(Arrays.copyOf(nalu, nalu.length)); txEncrypted(chId, MEDIA_CODEC_CONFIG, nalu, false, "CodecConfig", false); return; }
                if (!videoFlags[0]) return;
                long nowMs = SystemClock.uptimeMillis();
                int gate = HeliumCore.videoSendGate(unacked.get(), maxUnacked.get(), isKey, ackSeen.get(), nowMs - lastAckMs.get());
                if (gate == 2) { unacked.set(0); lastAckMs.set(nowMs); }
                boolean held = gate == 1 || gate == 3;
                if (held) awaitingKeyFrame.set(true);
                else if (isKey) awaitingKeyFrame.set(false);
                if (held || awaitingKeyFrame.get()) {
                    if (nowMs - lastKeyReqMs.get() > 400L && engine[0] != null) { lastKeyReqMs.set(nowMs); engine[0].requestKeyFrame(); }
                    videoDrops.incrementAndGet();
                    return;
                }
                byte[] plain = new byte[10 + nalu.length];
                plain[0] = (byte) (MEDIA_DATA >>> 8); plain[1] = (byte) (MEDIA_DATA & 0xFF);
                ByteBuffer.wrap(plain, 2, 8).order(ByteOrder.BIG_ENDIAN).putLong(ptsUs);
                System.arraycopy(nalu, 0, plain, 10, nalu.length);
                txAapPayload(chId, plain, false, "VideoData", true);
                int curU = unacked.incrementAndGet(), fCnt = fpsFrameCount.incrementAndGet();
                long fBytes = fpsBytesTotal.addAndGet(nalu.length), elapsed = nowMs - fpsWindowStartMs.get();
                if (elapsed >= 1_000L && fpsWindowStartMs.compareAndSet(nowMs - elapsed, nowMs)) {
                    int fpsNow = (int) ((fCnt * 1000L) / Math.max(1L, elapsed));
                    int avgB = fCnt > 0 ? (int) (fBytes / fCnt) : 0;
                    fpsFrameCount.set(0); fpsBytesTotal.set(0L);
                    perfStats.set(new PerfStats(fpsNow, videoDrops.get(), curU, avgB, touchCounter.get()));
                }
            }
            void sendAudioPcm(int chId, byte[] pcm, long ptsUs) {
                if (!io.isAlive() || chId <= 0) return;
                int cap = Math.max(audioMaxUnacked.get() * 3, 8);
                if (audioAckSeen.get() && audioUnacked.get() >= cap) {
                    if (SystemClock.uptimeMillis() - lastAudioAckMs.get() > 350L) audioUnacked.set(0);
                    else return;
                }
                byte[] plain = new byte[10 + pcm.length];
                plain[0] = (byte) (MEDIA_DATA >>> 8); plain[1] = (byte) (MEDIA_DATA & 0xFF);
                ByteBuffer.wrap(plain, 2, 8).order(ByteOrder.BIG_ENDIAN).putLong(ptsUs);
                System.arraycopy(pcm, 0, plain, 10, pcm.length);
                txAapPayload(chId, plain, false, "AudioData", true);
                audioUnacked.incrementAndGet();
            }
            void wireAudioSink(int chId, AudioSpec spec, int cfgIdx, int codecType) {
                if (audioSinkHandle[0] != null || chId <= 0) return;
                AacAudioEncoder[] aac = { null };
                AaAudioStreamer.Sink sink = new AaAudioStreamer.Sink(spec.sampleRate, spec.channels, spec.bits, () -> {
                    int sid = audioSessionId.getAndIncrement();
                    audioUnacked.set(0);
                    CarSession.speakers = true;
                    PhoneAudioMute.sync();
                    txEncrypted(CH_CONTROL, MSG_AUDIO_FOCUS_REQUEST, AaPb.u32(1, AUDIO_FOCUS_GAIN), false, "AudioFocusGain", false);
                    txEncrypted(chId, MEDIA_START, AaPb.cat(AaPb.u32(1, sid), AaPb.u32(2, cfgIdx)), false, "AudioStart ch=" + chId + " idx=" + cfgIdx, false);
                    if (codecType == CODEC_AAC_LC) {
                        if (aac[0] != null) aac[0].release();
                        aac[0] = new AacAudioEncoder(Math.max(16_000, Math.min(48_000, spec.sampleRate)), spec.channels == 1 ? 1 : 2,
                            csd -> txEncrypted(chId, MEDIA_CODEC_CONFIG, csd, false, "AudioCodecConfig", false),
                            (au, pts) -> sendAudioPcm(chId, au, pts));
                    }
                }, (pcm, ptsUs) -> {
                    if (codecType == CODEC_AAC_LC) { if (aac[0] != null) aac[0].pushPcm(pcm, ptsUs); }
                    else sendAudioPcm(chId, pcm, ptsUs);
                }, () -> {
                    if (aac[0] != null) { aac[0].release(); aac[0] = null; }
                    CarSession.speakers = false;
                    PhoneAudioMute.sync();
                    txEncrypted(chId, MEDIA_STOP, new byte[0], false, "AudioStop ch=" + chId, false);
                    txEncrypted(CH_CONTROL, MSG_AUDIO_FOCUS_REQUEST, AaPb.u32(1, AUDIO_FOCUS_RELEASE), false, "AudioFocusRelease", false);
                });
                audioSinkHandle[0] = sink;
                AaAudioStreamer.attachSink(sink);
                CarSession.speakers = AaAudioStreamer.armed.get();
                PhoneAudioMute.sync();
                log.accept("POST-TLS audio sink armed ch=" + chId + " codec=" + codecType + " " + spec.sampleRate + "Hz/" + spec.bits + "b/" + spec.channels + "ch");
            }
            void startProjectionIfNeeded() {
                if (engine[0] != null || ch[0] <= 0) return;
                AmniProjectionEngine eng = createProjection.apply(videoSpec[0]);
                if (eng == null) return;
                eng.setFrameSinkTyped((bytes, key, cfg, pts) -> sendMediaData(ch[0], bytes, key, cfg, pts));
                if (eng.start()) {
                    engine[0] = eng;
                    notes.append("proj-ok;");
                    log.accept("POST-TLS projection started " + videoSpec[0].width + "x" + videoSpec[0].height + " ch=" + ch[0]);
                    CarSession.live.set(true);
                    CarSession.selfCheck();
                    PhoneAudioMute.sync();
                    eng.onLive();
                    byte[] cfg = codecConfigBytes.get();
                    if (cfg != null) txEncrypted(ch[0], MEDIA_CODEC_CONFIG, cfg, false, "CodecConfig-resend", false);
                    eng.requestKeyFrame();
                } else log.accept("POST-TLS projection engine failed to start");
            }
            void beginVideoStream(int cfgIndex) {
                if (videoFlags[0] || ch[0] <= 0) return;
                videoFlags[0] = true;
                pendingStartIdx[0] = -1;
                timers[0] = 0L;
                txEncrypted(ch[0], MEDIA_START, AaPb.cat(AaPb.u32(1, 0), AaPb.u32(2, cfgIndex)), false, "VideoStart idx=" + cfgIndex, false);
                txEncrypted(ch[0], MEDIA_VIDEO_FOCUS_REQUEST, AaPb.cat(AaPb.u32(2, 1), AaPb.u32(3, 0)), false, "VideoFocusRequest", false);
                startProjectionIfNeeded();
            }
            void sendDiscovery(String why) {
                String[][] variants = { { "Android Auto", "Google" }, { "AmniDrive", "Amni" } };
                int idx = Math.min(counters[1]++, variants.length - 1);
                discovery[0] = true;
                notes.append("sd-req-").append(why).append(';');
                txEncrypted(CH_CONTROL, MSG_SERVICE_DISCOVERY_REQUEST, serviceDiscoveryRequestBody(variants[idx][0], variants[idx][1]), false, "ServiceDiscoveryRequest-" + variants[idx][0], false);
            }
            void openChannel(int chId, String kind) {
                if (chId <= 0) return;
                notes.append("open-").append(kind).append('-').append(chId).append(';');
                txEncrypted(chId, MSG_CHANNEL_OPEN_REQUEST, channelOpenRequestBody(chId, 0), true, "ChannelOpenRequest-" + kind + "-" + chId, false);
                counters[2]++;
            }
            void maybeOpenUsbAudioSinks() {
                if (!shouldOpenAapAudioSink(AaAudioStreamer.armed.get())) return;
                if (!audioOpened[0] && ch[4] > 0) { audioOpened[0] = true; openChannel(ch[4], "audio-media"); }
                if (!audioOpened[1] && ch[5] > 0) { audioOpened[1] = true; openChannel(ch[5], "audio-speech"); }
            }
            void handleMsg(int channel, int msgId, byte[] body, String via) {
                counters[0]++;
                timers[2] = System.currentTimeMillis();
                boolean quiet = msgId == MSG_PING_REQUEST || msgId == MSG_PING_RESPONSE || msgId == MEDIA_ACK || (channel == ch[1] && msgId == INPUT_REPORT) || (channel == ch[2] && msgId == SENSOR_EVENT_INDICATION);
                if (!quiet) log.accept("POST-TLS RX " + via + " ch=" + channel + " msg=0x" + Integer.toHexString(msgId) + " body=" + body.length + " hex=" + AaAapVersion.hexHead(body, 20));
                if (channel == CH_CONTROL) {
                    if (msgId == MSG_AUTH_COMPLETE) {
                        int st = parseStatus(body);
                        AaCertStore.noteAuthRefusal(st);
                        notes.append("auth-st").append(st).append(';');
                        log.accept("POST-TLS AuthComplete status=" + st);
                        if (counters[1] == 0) sendDiscovery("after-auth");
                    } else if (msgId == MSG_SERVICE_DISCOVERY_RESPONSE) {
                        notes.append("sd-rsp;");
                        discovery[0] = true;
                        List<ChanInfo> chans = parseChannels(body);
                        ChanInfo av = null, inp = null, sens = null, bt = null, mediaAud = null, speechAud = null, mic = null;
                        for (ChanInfo c : chans) if (c.isVideoSink()) { av = c; break; }
                        if (av == null) for (ChanInfo c : chans) if ("av".equals(c.kind)) { av = c; break; }
                        for (ChanInfo c : chans) {
                            if (inp == null && "input".equals(c.kind)) inp = c;
                            if (sens == null && "sensor".equals(c.kind)) sens = c;
                            if (bt == null && "bt".equals(c.kind)) bt = c;
                            if (mic == null && "avin".equals(c.kind)) mic = c;
                        }
                        int avId = av != null ? av.id : -1;
                        for (ChanInfo c : chans) if (c.isAudioSink() && c.audioType == AUDIO_STREAM_MEDIA && c.codecType == CODEC_PCM) { mediaAud = c; break; }
                        if (mediaAud == null) for (ChanInfo c : chans) if (c.isAudioSink() && c.audioType == AUDIO_STREAM_MEDIA) { mediaAud = c; break; }
                        if (mediaAud == null) for (ChanInfo c : chans) if (c.isAudioSink() && c.codecType == CODEC_PCM && c.id != avId) { mediaAud = c; break; }
                        if (mediaAud == null) for (ChanInfo c : chans) if (c.isAudioSink() && c.id != avId) { mediaAud = c; break; }
                        int maId = mediaAud != null ? mediaAud.id : -1;
                        for (ChanInfo c : chans) if (c.isAudioSink() && c.audioType == AUDIO_STREAM_SPEECH && c.id != maId) { speechAud = c; break; }
                        if (av != null) {
                            ch[0] = av.id; videoSpecs[0] = av.videoSpecs;
                            if (av.videoSpec() != null) videoSpec[0] = av.videoSpec();
                            openChannel(ch[0], "av");
                        } else { ch[0] = CH_VIDEO; openChannel(ch[0], "av"); }
                        if (inp != null) { ch[1] = inp.id; touchSpec[0] = inp.touchSpec; inputKeys[0] = inp.keys; openChannel(ch[1], "input"); }
                        if (sens != null) { ch[2] = sens.id; sensorTypes[0] = sens.sensorTypes; openChannel(ch[2], "sensor"); }
                        if (bt != null) {
                            ch[3] = bt.id;
                            openChannel(ch[3], "bt");
                            if (!shouldOpenAapAudioSink(AaAudioStreamer.armed.get())) CarBluetooth.ensureCarAudioConnected(CarSession.app, bt.btAddress);
                        }
                        if (mediaAud != null) {
                            ch[4] = mediaAud.id;
                            audioCodec[0] = mediaAud.codecType == CODEC_AAC_LC ? CODEC_AAC_LC : CODEC_PCM;
                            audioSpecs[0] = mediaAud.audioSpec() != null ? mediaAud.audioSpec() : new AudioSpec(48_000, 16, 2);
                        }
                        if (speechAud != null) { ch[5] = speechAud.id; audioCodec[1] = speechAud.codecType == CODEC_AAC_LC ? CODEC_AAC_LC : CODEC_PCM; }
                        maybeOpenUsbAudioSinks();
                        if (mic != null) {
                            ch[6] = mic.id;
                            audioSpecs[1] = mic.audioSpec() != null ? mic.audioSpec() : new AudioSpec(16_000, 16, 1);
                            openChannel(ch[6], "avin");
                        }
                    } else if (msgId == MSG_PING_REQUEST) txEncrypted(CH_CONTROL, MSG_PING_RESPONSE, body, false, "PingResponse", true);
                    else if (msgId == MSG_NAV_FOCUS_REQUEST) txEncrypted(CH_CONTROL, MSG_NAV_FOCUS_RESPONSE, AaPb.u32(1, 2), false, "NavFocusNotification", false);
                    else if (msgId == MSG_AUDIO_FOCUS_REQUEST) {
                        int reqFocus = parseVarintField(body, 1, AUDIO_FOCUS_RELEASE);
                        int reply = audioFocusReplyState(AaAudioStreamer.armed.get(), reqFocus);
                        txEncrypted(CH_CONTROL, MSG_AUDIO_FOCUS_RESPONSE, AaPb.u32(1, reply), false, "AudioFocusNotification-" + reply, false);
                    } else if (msgId == MSG_SHUTDOWN_REQUEST) { notes.append("byebye;"); txEncrypted(CH_CONTROL, MSG_SHUTDOWN_RESPONSE, new byte[0], false, "ByeByeResponse", false); }
                    else if (msgId == MSG_UNKNOWN_FF) {
                        notes.append("ff;");
                        if (counters[2] == 0 && counters[1] < 3) {
                            int attempt = counters[1]++;
                            if (attempt == 1) { notes.append("sd-retry-ctl;"); txEncrypted(CH_CONTROL, MSG_SERVICE_DISCOVERY_REQUEST, serviceDiscoveryRequestBody("Android Auto", "Google"), true, "ServiceDiscoveryRequest-ctl", false); }
                            else { notes.append("sd-retry-empty;"); txEncrypted(CH_CONTROL, MSG_SERVICE_DISCOVERY_REQUEST, new byte[0], false, "ServiceDiscoveryRequest-min", false); }
                        }
                    } else if (msgId != MSG_PING_RESPONSE) notes.append("ctl-0x").append(Integer.toHexString(msgId)).append(';');
                    return;
                }
                if (msgId == MSG_CHANNEL_OPEN_RESPONSE) {
                    int st = parseStatus(body);
                    notes.append("ch").append(channel).append("-open-st").append(st).append(';');
                    if (st == 0) {
                        if (channel == ch[0]) txEncrypted(ch[0], MEDIA_SETUP, AaPb.u32(1, CODEC_H264_BP), false, "VideoSetup", false);
                        else if (channel == ch[1]) txEncrypted(ch[1], INPUT_KEY_BINDING_REQUEST, keyBindingRequestBody(inputKeys[0]), false, "KeyBindingRequest", false);
                        else if (channel == ch[2]) {
                            List<Integer> wanted = Arrays.asList(SENSOR_LOCATION, SENSOR_DRIVING_STATUS, SENSOR_NIGHT_MODE, SENSOR_PARKING_BRAKE, SENSOR_SPEED, SENSOR_GEAR);
                            List<Integer> toStart = new ArrayList<>();
                            if (!sensorTypes[0].isEmpty()) {
                                for (int w : wanted) if (sensorTypes[0].contains(w)) toStart.add(w);
                                if (toStart.isEmpty()) for (int i = 0; i < Math.min(4, sensorTypes[0].size()); i++) toStart.add(sensorTypes[0].get(i));
                            } else toStart.addAll(Arrays.asList(SENSOR_LOCATION, SENSOR_DRIVING_STATUS, SENSOR_NIGHT_MODE));
                            for (int stype : toStart) txEncrypted(ch[2], SENSOR_START_REQUEST, sensorStartRequestBody(stype, stype == SENSOR_LOCATION ? 500_000L : 0L), false, "SensorStart-" + stype, false);
                        } else if (channel == ch[4]) txEncrypted(ch[4], MEDIA_SETUP, AaPb.u32(1, audioCodec[0]), false, "MediaAudioSetup", false);
                        else if (channel == ch[5]) txEncrypted(ch[5], MEDIA_SETUP, AaPb.u32(1, audioCodec[1]), false, "SpeechAudioSetup", false);
                        else if (channel == ch[6]) txEncrypted(ch[6], MEDIA_SETUP, AaPb.u32(1, CODEC_PCM), false, "MicAudioSetup", false);
                    }
                    return;
                }
                if (msgId == MSG_CHANNEL_CLOSE_NOTIFICATION) { notes.append("ch").append(channel).append("-closed;"); return; }
                if (channel == ch[0]) {
                    if (msgId == MEDIA_CONFIG) {
                        int[] mc = HeliumCore.aapxParseMediaCfg(body);
                        int cfgStatus = mc != null && mc.length >= 3 ? mc[0] : 2;
                        int cfgMaxU = mc != null && mc.length >= 3 ? mc[1] : 2;
                        List<Integer> idxs = new ArrayList<>();
                        if (mc != null && mc.length >= 3) for (int i = 0; i < mc[2] && 3 + i < mc.length; i++) idxs.add(mc[3 + i]);
                        SelectedVideo sel = selectVideoConfig(videoSpecs[0], idxs);
                        videoSpec[0] = sel.spec;
                        maxUnacked.set(Math.max(1, cfgMaxU));
                        notes.append("vcfg-st").append(cfgStatus).append(';');
                        if (!videoFlags[0]) {
                            if (cfgStatus == 1) { pendingStartIdx[0] = sel.index; timers[0] = System.currentTimeMillis() + 1_200L; }
                            else beginVideoStream(sel.index);
                        }
                    } else if (msgId == MEDIA_ACK) {
                        int cnt = parseMediaAckCount(body);
                        ackSeen.set(true); lastAckMs.set(SystemClock.uptimeMillis());
                        unacked.updateAndGet(v -> Math.max(0, v - cnt));
                    } else if (msgId == MEDIA_VIDEO_FOCUS_REQUEST) {
                        int mode = parseVarintField(body, 2, 1);
                        txEncrypted(ch[0], MEDIA_VIDEO_FOCUS_NOTIFICATION, AaPb.cat(AaPb.u32(1, mode), AaPb.bool(2, false)), false, "VideoFocusReply", false);
                        videoFlags[1] = mode == 1 || mode == 3;
                        if (videoFlags[1]) {
                            startProjectionIfNeeded();
                            byte[] cfg = codecConfigBytes.get();
                            if (cfg != null) txEncrypted(ch[0], MEDIA_CODEC_CONFIG, cfg, false, "CodecConfig-focus", false);
                            if (engine[0] != null) engine[0].requestKeyFrame();
                        }
                    } else if (msgId == MEDIA_VIDEO_FOCUS_NOTIFICATION) {
                        int focus = parseVarintField(body, 1, 1);
                        videoFlags[1] = focus == 1 || focus == 3;
                        if (videoFlags[1]) {
                            startProjectionIfNeeded();
                            byte[] cfg = codecConfigBytes.get();
                            if (cfg != null) txEncrypted(ch[0], MEDIA_CODEC_CONFIG, cfg, false, "CodecConfig-focusN", false);
                            if (engine[0] != null) engine[0].requestKeyFrame();
                        }
                    } else if (msgId == MEDIA_UI_CONFIG_REQUEST) txEncrypted(ch[0], MEDIA_UI_CONFIG_REPLY, body, false, "UiConfigReply", false);
                } else if (channel == ch[4]) {
                    if (msgId == MEDIA_CONFIG) {
                        int[] mc = HeliumCore.aapxParseMediaCfg(body);
                        int maxU = mc != null && mc.length >= 3 ? mc[1] : 4;
                        int cfgIdx = mc != null && mc.length >= 4 && mc[2] > 0 ? mc[3] : 0;
                        audioMaxUnacked.set(Math.max(1, maxU));
                        notes.append("acfg-ok;");
                        if (audioCodec[0] == CODEC_PCM || audioCodec[0] == CODEC_AAC_LC) wireAudioSink(ch[4], audioSpecs[0], cfgIdx, audioCodec[0]);
                    } else if (msgId == MEDIA_ACK) {
                        int cnt = parseMediaAckCount(body);
                        audioAckSeen.set(true); lastAudioAckMs.set(SystemClock.uptimeMillis());
                        audioUnacked.updateAndGet(v -> Math.max(0, v - cnt));
                    }
                } else if (channel == ch[5]) {
                    if (msgId == MEDIA_CONFIG) notes.append("scfg-ok;");
                } else if (channel == ch[6]) {
                    if (msgId == MEDIA_CONFIG) {
                        notes.append("mcfg-ok;");
                        CarMic.attach(audioSpecs[1].sampleRate, audioSpecs[1].channels, open ->
                            txEncrypted(ch[6], MIC_REQUEST, AaPb.cat(AaPb.bool(1, open), AaPb.bool(2, false), AaPb.bool(3, false), AaPb.u32(4, 1)), false, "MicReq-" + open, false));
                    } else if (msgId == MIC_RESPONSE) {
                        int sid = parseVarintField(body, 2, -1);
                        if (sid >= 0) micSessionId[0] = sid;
                    } else {
                        byte[] pcm = CarMic.payload(msgId, body);
                        if (pcm != null) {
                            txEncrypted(ch[6], MEDIA_ACK, AaPb.cat(AaPb.u32(1, micSessionId[0]), AaPb.u32(2, 1)), false, "MicAck", true);
                            CarMic.onPcm(pcm);
                        }
                    }
                } else if (channel == ch[2]) {
                    if (msgId == SENSOR_START_RESPONSE) notes.append("sens-ok;");
                    else if (msgId == SENSOR_EVENT_INDICATION) carSensors.set(parseSensorEvent(body, carSensors.get()));
                } else if (channel == ch[3]) {
                    if (msgId == BT_PAIRING_REQUEST) { notes.append("bt-pair;"); txEncrypted(ch[3], BT_PAIRING_RESPONSE, btPairingResponseBody(STATUS_OK, true), false, "BtPairingResponse", false); }
                    else if (msgId == BT_AUTH_DATA) txEncrypted(ch[3], BT_AUTH_RESULT, AaPb.u32(1, STATUS_OK), false, "BtAuthResult", false);
                } else if (channel == ch[1] && msgId == INPUT_REPORT) {
                    if (engine[0] != null) {
                        for (KeyEvt k : parseKeyEvents(body)) engine[0].dispatchKey(k.keycode, k.down);
                        for (RelEvt r : parseRelativeEvents(body)) if (r.delta != 0) engine[0].moveFocus(r.delta > 0 ? KeyEvent.KEYCODE_NAVIGATE_NEXT : KeyEvent.KEYCODE_NAVIGATE_PREVIOUS, Math.abs(r.delta));
                    }
                    int[] tr = HeliumCore.aapxParseTouch(body);
                    if (tr != null && tr.length >= 6 && tr[2] > 0) {
                        touchCounter.incrementAndGet();
                        Integer meAction = mapTouchAction(tr[0]);
                        if (meAction != null) {
                            int idx = (tr[1] >= 0 && tr[1] < tr[2]) ? tr[1] : 0;
                            float px = tr[3 + idx * 3], py = tr[4 + idx * 3];
                            TouchSpec ts = touchSpec[0];
                            float sx, sy;
                            if (ts != null && ts.width > 0 && ts.height > 0 && px <= ts.width * 1.05f && py <= ts.height * 1.05f) {
                                int visW = Math.max(1, videoSpec[0].width - videoSpec[0].widthMargin);
                                int visH = Math.max(1, videoSpec[0].height - videoSpec[0].heightMargin);
                                sx = (videoSpec[0].widthMargin / 2f) + (px / (float) ts.width) * visW;
                                sy = (videoSpec[0].heightMargin / 2f) + (py / (float) ts.height) * visH;
                            } else { sx = px; sy = py; }
                            long nowUp = SystemClock.uptimeMillis();
                            if (meAction == MotionEvent.ACTION_DOWN) timers[1] = nowUp;
                            long downT = timers[1] > 0L ? timers[1] : nowUp;
                            if (engine[0] != null) engine[0].injectTouch(sx, sy, meAction, downT, nowUp);
                            if (meAction == MotionEvent.ACTION_UP || meAction == MotionEvent.ACTION_CANCEL) timers[1] = 0L;
                        }
                    }
                }
            }
        }
        Helper h = new Helper();
        AapRxReassembler reassembler = new AapRxReassembler(c -> { try { return ssl.decryptApp(c); } catch (Exception e) { throw new RuntimeException(e); } }, log);
        long t0 = System.currentTimeMillis();
        ByteArrayOutputStream aapHold = new ByteArrayOutputStream();
        try {
            while (System.currentTimeMillis() - t0 < maxDurationMs && io.isAlive()) {
                if (discovery[0] && !audioOpened[0] && shouldOpenAapAudioSink(AaAudioStreamer.armed.get())) h.maybeOpenUsbAudioSinks();
                byte[] chunk = io.waitDrain(100);
                long now = System.currentTimeMillis();
                if (chunk.length == 0) {
                    if (counters[1] == 0 && now - t0 > 1_500L) h.sendDiscovery("timeout-proactive");
                    if (!videoFlags[0] && pendingStartIdx[0] >= 0 && now >= timers[0]) h.beginVideoStream(pendingStartIdx[0]);
                    if (discovery[0] && now - timers[2] > 15_000L && now - timers[3] > 15_000L) {
                        timers[3] = now;
                        h.txEncrypted(CH_CONTROL, MSG_PING_REQUEST, AaPb.u32(1, (int) (now & 0x7FFFFFFFL)), false, "PingKeepalive", true);
                    }
                    continue;
                }
                aapHold.write(chunk, 0, chunk.length);
                byte[] all = aapHold.toByteArray();
                int c = reassembler.process(all, "aap", msg -> h.handleMsg(msg.channel, msg.msgId, msg.body, "aap"));
                if (c > 0) { aapHold.reset(); if (c < all.length) aapHold.write(all, c, all.length - c); }
                else if (all.length > 256_000) aapHold.reset();
            }
        } finally {
            CarMic.detach();
            CarSession.speakers = false;
            CarSession.live.set(false);
            if (audioSinkHandle[0] != null) AaAudioStreamer.detachSink(audioSinkHandle[0]);
            PhoneAudioMute.sync();
            reassembler.clear();
            if (engine[0] != null) { try { engine[0].stop(); } catch (Throwable ignored) {} }
        }
        return new Result(discovery[0], ch[0] > 0 ? ch[0] : CH_VIDEO, counters[0], notes.toString());
    }
}
