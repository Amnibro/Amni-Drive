package com.amni.drive.wire;
import com.amni.drive.helium.HeliumCore;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
public final class AaAapVersion {
    public static final int CHANNEL_CONTROL = 0, MSG_VERSION_REQUEST = 0x0001, MSG_VERSION_RESPONSE = 0x0002, MSG_SSL_HANDSHAKE = 0x0003, MSG_AUTH_COMPLETE = 0x0004;
    public static final int FRAME_MIDDLE = 0, FRAME_FIRST = 1, FRAME_LAST = 2, FRAME_BULK = 3, ENC_PLAIN = 0, ENC_ENCRYPTED = 8, TYPE_SPECIFIC = 0, TYPE_CONTROL = 4;
    public static final int MAJOR = 1, MINOR = 1, STATUS_OK = 0;
    public static final int[] PROBE_MINORS = { 1, 4, 5, 6, 7 };
    public static final class Parsed {
        public final int channel, flags, msgId, frameLen;
        public final byte[] payload;
        public Parsed(int channel, int flags, int msgId, byte[] payload, int frameLen) {
            this.channel = channel; this.flags = flags; this.msgId = msgId; this.payload = payload; this.frameLen = frameLen;
        }
    }
    public static final class NegotiateResult {
        public final boolean ok;
        public final List<byte[]> sslBodies;
        public NegotiateResult(boolean ok, List<byte[]> sslBodies) { this.ok = ok; this.sslBodies = sslBodies; }
    }
    public static int frameFlags(boolean bulk, boolean encrypted, boolean control) {
        Integer h = HeliumCore.aapFrameFlags(bulk, encrypted, control);
        return h != null ? h : ((bulk ? FRAME_BULK : FRAME_FIRST) | (encrypted ? ENC_ENCRYPTED : ENC_PLAIN) | (control ? TYPE_CONTROL : TYPE_SPECIFIC));
    }
    public static byte[] encodeFrame(int channel, int flags, byte[] payload) {
        int size = payload.length;
        byte[] out = new byte[4 + size];
        out[0] = (byte) (channel & 0xFF); out[1] = (byte) (flags & 0xFF);
        out[2] = (byte) ((size >>> 8) & 0xFF); out[3] = (byte) (size & 0xFF);
        System.arraycopy(payload, 0, out, 4, size);
        return out;
    }
    public static byte[] encodeMessage(int channel, int msgId, byte[] body) { return encodeMessage(channel, msgId, body, frameFlags(true, false, false)); }
    public static byte[] encodeMessage(int channel, int msgId, byte[] body, int flags) {
        byte[] b = body == null ? new byte[0] : body;
        byte[] h = HeliumCore.aapEncodeMsg(channel, flags, msgId, b);
        if (h != null) return h;
        byte[] payload = new byte[2 + b.length];
        payload[0] = (byte) ((msgId >>> 8) & 0xFF); payload[1] = (byte) (msgId & 0xFF);
        System.arraycopy(b, 0, payload, 2, b.length);
        return encodeFrame(channel, flags, payload);
    }
    public static int[] cappedVersionReply(int major, int minor) {
        Integer h = HeliumCore.aapCappedVersion(major, minor);
        if (h != null) return new int[] { (h >>> 16) & 0xFFFF, h & 0xFFFF };
        return (major < 1 || (major == 1 && minor <= 7)) ? new int[] { major, minor } : new int[] { 1, 7 };
    }
    public static byte[] versionResponse() { return versionResponse(MAJOR, MINOR, STATUS_OK); }
    public static byte[] versionResponse(int major, int minor, int status) {
        ByteBuffer body = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN).putShort((short) major).putShort((short) minor).putShort((short) status);
        return encodeMessage(CHANNEL_CONTROL, MSG_VERSION_RESPONSE, body.array());
    }
    public static byte[] versionRequest() { return versionRequest(MAJOR, MINOR); }
    public static byte[] versionRequest(int major, int minor) {
        ByteBuffer body = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putShort((short) major).putShort((short) minor);
        return encodeMessage(CHANNEL_CONTROL, MSG_VERSION_REQUEST, body.array());
    }
    public static byte[] sslHandshakeFrame(byte[] tlsRecord) { return encodeMessage(CHANNEL_CONTROL, MSG_SSL_HANDSHAKE, tlsRecord); }
    public static Parsed tryParse(byte[] bytes) { return tryParse(bytes, 0); }
    public static Parsed tryParse(byte[] bytes, int offset) {
        Long packed = HeliumCore.aapParseHdr(bytes, offset);
        int channel, flags, hdrLen, size;
        if (packed != null) {
            if (packed < 0L) return null;
            channel = (int) ((packed >>> 48) & 0xFFL);
            flags = (int) ((packed >>> 40) & 0xFFL);
            hdrLen = (int) ((packed >>> 32) & 0xFFL);
            size = (int) (packed & 0xFFFFFFFFL);
        } else {
            if (bytes.length - offset < 4) return null;
            channel = bytes[offset] & 0xFF;
            flags = bytes[offset + 1] & 0xFF;
            size = ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
            hdrLen = (flags & 3) == FRAME_FIRST ? 8 : 4;
            if (size < 0 || size > 1_000_000 || bytes.length - offset < hdrLen + size) return null;
        }
        int fragType = flags & 3;
        byte[] payload = Arrays.copyOfRange(bytes, offset + hdrLen, offset + hdrLen + size);
        boolean hasMsgId = fragType == FRAME_BULK || fragType == FRAME_FIRST;
        if (hasMsgId && payload.length < 2) return null;
        int msgId = hasMsgId ? (((payload[0] & 0xFF) << 8) | (payload[1] & 0xFF)) : MSG_SSL_HANDSHAKE;
        byte[] body = hasMsgId ? (payload.length > 2 ? Arrays.copyOfRange(payload, 2, payload.length) : new byte[0]) : payload;
        return new Parsed(channel, flags, msgId, body, hdrLen + size);
    }
    public static String hexHead(byte[] b) { return hexHead(b, 24); }
    public static String hexHead(byte[] b, int n) {
        int lim = Math.min(n, b.length);
        StringBuilder sb = new StringBuilder(lim * 3);
        for (int i = 0; i < lim; i++) { if (i > 0) sb.append(' '); sb.append(String.format("%02x", b[i] & 0xFF)); }
        return sb.toString();
    }
    public static int readAvailable(InputStream inp, ByteArrayOutputStream acc, byte[] buf, Consumer<String> log) {
        int avail;
        try { avail = inp.available(); } catch (Throwable ignored) { avail = 0; }
        if (avail <= 0) return 0;
        int n;
        try { n = inp.read(buf, 0, Math.min(buf.length, avail)); } catch (Throwable ignored) { n = -1; }
        if (n > 0) { acc.write(buf, 0, n); log.accept("AAP RX " + n + " head=" + hexHead(buf, Math.min(n, 24))); }
        return n;
    }
    public static List<Parsed> scanFrames(byte[] all, Consumer<String> log, String tag) {
        List<Parsed> list = new ArrayList<>();
        int off = 0;
        while (off < all.length) {
            Parsed p = tryParse(all, off);
            if (p == null) break;
            log.accept(tag + " ch=" + p.channel + " flags=0x" + Integer.toHexString(p.flags) + " msg=0x" + Integer.toHexString(p.msgId) + " body=" + p.payload.length);
            list.add(p);
            off += p.frameLen;
        }
        return list;
    }
    public static boolean interesting(List<Parsed> frames) {
        for (Parsed p : frames) if (p.msgId == MSG_VERSION_REQUEST || p.msgId == MSG_SSL_HANDSHAKE || p.msgId == MSG_VERSION_RESPONSE) return true;
        return false;
    }
    public static boolean isHuSignal(List<Parsed> frames) {
        for (Parsed p : frames) if (p.msgId == 0x00FF || (p.flags & ENC_ENCRYPTED) != 0) return true;
        return false;
    }
    public static byte[] versionResponseFlags(int major, int minor, boolean control) {
        ByteBuffer body = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN).putShort((short) major).putShort((short) minor).putShort((short) STATUS_OK);
        return encodeMessage(CHANNEL_CONTROL, MSG_VERSION_RESPONSE, body.array(), frameFlags(true, false, control));
    }
    public static byte[] versionRequestFlags(int major, int minor, boolean control) {
        ByteBuffer body = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putShort((short) major).putShort((short) minor);
        return encodeMessage(CHANNEL_CONTROL, MSG_VERSION_REQUEST, body.array(), frameFlags(true, false, control));
    }
    public static List<byte[]> sslBodiesOf(List<Parsed> frames) {
        List<byte[]> out = new ArrayList<>();
        for (Parsed p : frames) if (p.msgId == MSG_SSL_HANDSHAKE && p.payload.length > 0) out.add(p.payload);
        return out;
    }
    private static List<Parsed> drainBulk(AaByteIo io, ByteArrayOutputStream hold, int[] loggedLen, boolean[] gotAny, Consumer<String> log, long ms) {
        long t0 = System.currentTimeMillis();
        List<Parsed> last = Collections.emptyList();
        while (System.currentTimeMillis() - t0 < ms) {
            byte[] chunk = io.waitDrain(80);
            if (chunk.length > 0) { gotAny[0] = true; hold.write(chunk, 0, chunk.length); }
            byte[] all = hold.toByteArray();
            if (all.length == 0) continue;
            if (all.length > loggedLen[0]) { last = scanFrames(all, log, "AAP"); loggedLen[0] = all.length; }
            else last = scanFrames(all, s -> {}, "AAP");
            if (interesting(last) || isHuSignal(last)) return last;
        }
        return last;
    }
    public static NegotiateResult negotiateBulk(AaByteIo io, Consumer<String> log, long waitMs, byte[] seed) throws Exception {
        boolean[] gotAny = { seed != null && seed.length > 0 };
        ByteArrayOutputStream hold = new ByteArrayOutputStream();
        int[] loggedLen = { 0 };
        if (seed != null && seed.length > 0) { hold.write(seed); log.accept("AAP seed " + seed.length + "B into negotiate"); }
        long slice = Math.max(900L, waitMs / 6);
        List<Parsed> frames = drainBulk(io, hold, loggedLen, gotAny, log, slice);
        for (Parsed req : frames) {
            if (req.msgId == MSG_VERSION_REQUEST) {
                int maj = req.payload.length >= 2 ? (((req.payload[0] & 0xFF) << 8) | (req.payload[1] & 0xFF)) : MAJOR;
                int min = req.payload.length >= 4 ? (((req.payload[2] & 0xFF) << 8) | (req.payload[3] & 0xFF)) : MINOR;
                int[] cap = cappedVersionReply(maj, min);
                byte[] rsp = versionResponse(cap[0], cap[1], STATUS_OK);
                io.write(rsp);
                log.accept("AAP TX VersionResponse (reply) " + rsp.length + "B hu=" + maj + "." + min + " reply=" + cap[0] + "." + cap[1]);
                hold.reset(); loggedLen[0] = 0;
                List<Parsed> more = drainBulk(io, hold, loggedLen, gotAny, log, Math.max(1200L, waitMs / 5));
                return new NegotiateResult(true, sslBodiesOf(more));
            }
        }
        List<byte[]> earlySsl = sslBodiesOf(frames);
        if (!earlySsl.isEmpty()) return new NegotiateResult(true, earlySsl);
        boolean[] controls = { false, true };
        for (boolean control : controls) {
            for (int minor : PROBE_MINORS) {
                io.write(versionRequestFlags(MAJOR, minor, control));
                hold.reset(); loggedLen[0] = 0;
                frames = drainBulk(io, hold, loggedLen, gotAny, log, slice);
                for (Parsed r : frames) {
                    if (r.msgId == MSG_VERSION_REQUEST) {
                        int maj = r.payload.length >= 2 ? (((r.payload[0] & 0xFF) << 8) | (r.payload[1] & 0xFF)) : MAJOR;
                        int min = r.payload.length >= 4 ? (((r.payload[2] & 0xFF) << 8) | (r.payload[3] & 0xFF)) : minor;
                        int[] cap = cappedVersionReply(maj, min);
                        io.write(versionResponseFlags(cap[0], cap[1], control));
                        hold.reset(); loggedLen[0] = 0;
                        return new NegotiateResult(true, sslBodiesOf(drainBulk(io, hold, loggedLen, gotAny, log, Math.max(1200L, waitMs / 5))));
                    }
                }
                List<byte[]> ssl = sslBodiesOf(frames);
                if (!ssl.isEmpty()) return new NegotiateResult(true, ssl);
                if (isHuSignal(frames)) {
                    io.write(versionResponseFlags(MAJOR, minor, control));
                    hold.reset(); loggedLen[0] = 0;
                    frames = drainBulk(io, hold, loggedLen, gotAny, log, slice);
                    List<byte[]> ssl2 = sslBodiesOf(frames);
                    if (!ssl2.isEmpty() || interesting(frames)) return new NegotiateResult(true, ssl2);
                }
            }
            for (int minor : PROBE_MINORS) {
                io.write(versionResponseFlags(MAJOR, minor, control));
                hold.reset(); loggedLen[0] = 0;
                frames = drainBulk(io, hold, loggedLen, gotAny, log, slice);
                List<byte[]> ssl = sslBodiesOf(frames);
                if (!ssl.isEmpty() || interesting(frames)) return new NegotiateResult(true, ssl);
            }
        }
        log.accept("AAP negotiate exhausted gotAny=" + gotAny[0] + " bulkAlive=" + io.isAlive());
        return new NegotiateResult(false, Collections.emptyList());
    }
    private static List<Parsed> drainStream(InputStream inp, ByteArrayOutputStream acc, byte[] buf, Consumer<String> log, long ms) {
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < ms) {
            readAvailable(inp, acc, buf, log);
            List<Parsed> frames = scanFrames(acc.toByteArray(), log, "AAP");
            if (interesting(frames)) return frames;
            try { Thread.sleep(40); } catch (InterruptedException ignored) { break; }
        }
        return scanFrames(acc.toByteArray(), log, "AAP");
    }
    public static boolean negotiate(InputStream inp, OutputStream out, Consumer<String> log, long waitMs) throws Exception {
        byte[] buf = new byte[8192];
        ByteArrayOutputStream acc = new ByteArrayOutputStream();
        long slice = Math.max(800L, waitMs / 5);
        List<Parsed> frames = drainStream(inp, acc, buf, log, slice);
        for (Parsed p : frames) {
            if (p.msgId == MSG_VERSION_REQUEST) {
                byte[] rsp = versionResponse();
                out.write(rsp); out.flush();
                log.accept("AAP TX VersionResponse (reply) " + rsp.length + "B");
                return true;
            }
        }
        for (int minor : PROBE_MINORS) {
            byte[] rsp = versionResponse(MAJOR, minor, STATUS_OK);
            out.write(rsp); out.flush();
            log.accept("AAP TX VersionResponse (probe) " + rsp.length + "B v=" + MAJOR + "." + minor);
            acc.reset();
            frames = drainStream(inp, acc, buf, log, slice);
            if (interesting(frames)) return true;
        }
        byte[] req = versionRequest(MAJOR, MINOR);
        out.write(req); out.flush();
        log.accept("AAP TX VersionRequest (phone-first) " + req.length + "B");
        acc.reset();
        return interesting(drainStream(inp, acc, buf, log, slice));
    }
    public static List<byte[]> drainSslHandshakeBodies(AaByteIo io, Consumer<String> log, long waitMs) {
        List<byte[]> out = new ArrayList<>();
        ByteArrayOutputStream hold = new ByteArrayOutputStream();
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < waitMs) {
            byte[] chunk = io.waitDrain(100);
            if (chunk.length > 0) hold.write(chunk, 0, chunk.length);
            byte[] all = hold.toByteArray();
            int off = 0, consumed = 0;
            while (off < all.length) {
                Parsed p = tryParse(all, off);
                if (p == null) break;
                off += p.frameLen; consumed = off;
                if (p.msgId == MSG_SSL_HANDSHAKE && p.payload.length > 0) { out.add(p.payload); log.accept("AAP SSL_HANDSHAKE body " + p.payload.length + "B"); }
            }
            if (consumed > 0) {
                hold.reset();
                if (consumed < all.length) hold.write(all, consumed, all.length - consumed);
            }
            if (!out.isEmpty()) return out;
        }
        return out;
    }
    public static List<byte[]> drainSslHandshakeBodies(InputStream inp, ByteArrayOutputStream acc, Consumer<String> log, long waitMs) {
        List<byte[]> out = new ArrayList<>();
        byte[] buf = new byte[8192];
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < waitMs) {
            readAvailable(inp, acc, buf, log);
            byte[] all = acc.toByteArray();
            int off = 0, consumed = 0;
            while (off < all.length) {
                Parsed p = tryParse(all, off);
                if (p == null) break;
                off += p.frameLen; consumed = off;
                if (p.msgId == MSG_SSL_HANDSHAKE && p.payload.length > 0) { out.add(p.payload); log.accept("AAP SSL_HANDSHAKE body " + p.payload.length + "B"); }
            }
            if (consumed > 0 && consumed < all.length) { acc.reset(); acc.write(all, consumed, all.length - consumed); }
            else if (consumed == all.length) acc.reset();
            if (!out.isEmpty()) return out;
            try { Thread.sleep(30); } catch (InterruptedException ignored) { break; }
        }
        return out;
    }
    public static void writeSslHandshake(OutputStream out, byte[] tlsBytes, Consumer<String> log) throws Exception {
        if (tlsBytes == null || tlsBytes.length == 0) return;
        for (int i = 0; i < tlsBytes.length; i += 16_000) {
            int n = Math.min(16_000, tlsBytes.length - i);
            byte[] frame = sslHandshakeFrame(Arrays.copyOfRange(tlsBytes, i, i + n));
            out.write(frame); out.flush();
            log.accept("AAP TX SSL_HANDSHAKE " + frame.length + "B tls=" + n);
        }
    }
    public static void writeSslHandshake(AaByteIo io, byte[] tlsBytes, Consumer<String> log) throws Exception {
        if (tlsBytes == null || tlsBytes.length == 0) return;
        for (int i = 0; i < tlsBytes.length; i += 16_000) {
            int n = Math.min(16_000, tlsBytes.length - i);
            byte[] frame = sslHandshakeFrame(Arrays.copyOfRange(tlsBytes, i, i + n));
            io.write(frame);
            log.accept("AAP TX SSL_HANDSHAKE " + frame.length + "B tls=" + n);
        }
    }
}
