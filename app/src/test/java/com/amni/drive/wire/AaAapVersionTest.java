package com.amni.drive.wire;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
public final class AaAapVersionTest {
    @Test public void aasdkFrameHeaderIsTwoBytesPlusSize() {
        byte[] raw = AaAapVersion.versionResponse(1, 6, 0);
        assertEquals(0, raw[0] & 0xFF);
        assertEquals(AaAapVersion.FRAME_BULK, raw[1] & 0xFF);
        int size = ((raw[2] & 0xFF) << 8) | (raw[3] & 0xFF);
        assertEquals(8, size);
        assertEquals(4 + size, raw.length);
    }
    @Test public void versionResponseRoundTrip() {
        byte[] raw = AaAapVersion.versionResponse(1, 1, 0);
        AaAapVersion.Parsed p = AaAapVersion.tryParse(raw);
        assertNotNull(p);
        assertEquals(AaAapVersion.CHANNEL_CONTROL, p.channel);
        assertEquals(AaAapVersion.MSG_VERSION_RESPONSE, p.msgId);
        assertEquals(6, p.payload.length);
        assertEquals(1, ((p.payload[0] & 0xFF) << 8) | (p.payload[1] & 0xFF));
        assertEquals(1, ((p.payload[2] & 0xFF) << 8) | (p.payload[3] & 0xFF));
    }
    @Test public void probeMinorsIncludeAasdkDefault() {
        boolean has1 = false;
        for (int m : AaAapVersion.PROBE_MINORS) if (m == 1) { has1 = true; break; }
        assertTrue(has1);
        assertEquals(1, AaAapVersion.MINOR);
    }
    @Test public void versionRequestParse() {
        byte[] raw = AaAapVersion.versionRequest(1, 5);
        AaAapVersion.Parsed p = AaAapVersion.tryParse(raw);
        assertNotNull(p);
        assertEquals(AaAapVersion.MSG_VERSION_REQUEST, p.msgId);
    }
    @Test public void negotiateRepliesToRequest() throws Exception {
        byte[] req = AaAapVersion.versionRequest();
        ByteArrayInputStream inp = new ByteArrayInputStream(req);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<String> logs = new ArrayList<>();
        boolean ok = AaAapVersion.negotiate(inp, out, logs::add, 900L);
        assertTrue(ok);
        assertTrue(out.size() > 0);
        boolean logged = false;
        for (String s : logs) if (s.contains("VersionResponse")) { logged = true; break; }
        assertTrue(logged);
        byte[] all = out.toByteArray();
        boolean foundRsp = false;
        int off = 0;
        while (off < all.length) {
            AaAapVersion.Parsed p = AaAapVersion.tryParse(all, off);
            if (p == null) break;
            if (p.msgId == AaAapVersion.MSG_VERSION_RESPONSE) foundRsp = true;
            off += 4 + 2 + p.payload.length;
        }
        assertTrue(foundRsp);
    }
    @Test public void phoneFirstVersionRequestEmittedWhenSilent() throws Exception {
        ByteArrayInputStream inp = new ByteArrayInputStream(new byte[0]);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<String> logs = new ArrayList<>();
        AaAapVersion.negotiate(inp, out, logs::add, 600L);
        boolean logged = false;
        for (String s : logs) if (s.contains("VersionRequest (phone-first)")) { logged = true; break; }
        assertTrue(logged);
        assertTrue(out.size() > 0);
    }
    @Test public void sslHandshakeFrameMsgId() {
        byte[] body = { 0x16, 0x03, 0x01, 0x00, 0x01, 0x00 };
        byte[] frame = AaAapVersion.sslHandshakeFrame(body);
        AaAapVersion.Parsed p = AaAapVersion.tryParse(frame);
        assertNotNull(p);
        assertEquals(AaAapVersion.MSG_SSL_HANDSHAKE, p.msgId);
        assertTrue(Arrays.equals(body, p.payload));
    }
}
