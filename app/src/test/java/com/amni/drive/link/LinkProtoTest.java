package com.amni.drive.link;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
public final class LinkProtoTest {
    @Test public void roundTripFrame() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] payload = { 1, 2, 3, 4, 5 };
        LinkProto.write(bos, LinkProto.FRAME, payload);
        LinkProto.Msg msg = LinkProto.read(new ByteArrayInputStream(bos.toByteArray()));
        assertNotNull(msg);
        assertEquals(LinkProto.FRAME, msg.type);
        assertArrayEquals(payload, msg.payload);
    }
    @Test public void helloAndTouch() {
        byte[] h = LinkProto.helloPayload("HOST", "Test");
        String[] hn = LinkProto.parseHello(h);
        assertEquals("HOST", hn[0]);
        assertEquals("Test", hn[1]);
        byte[] t = LinkProto.touchPayload(LinkProto.TOUCH_DOWN, 0.25f, 0.75f, 3);
        float[] p = LinkProto.parseTouch(t);
        assertEquals((float) LinkProto.TOUCH_DOWN, p[0], 0.01f);
        assertEquals(0.25f, p[1], 0.001f);
        assertEquals(0.75f, p[2], 0.001f);
        assertEquals(3f, p[3], 0.01f);
    }
    @Test public void videoCfg() {
        byte[] raw = LinkProto.videoCfg(1920, 720, 12, 55);
        int[] c = LinkProto.parseVideoCfg(raw);
        assertEquals(1920, c[0]);
        assertEquals(720, c[1]);
        assertEquals(12, c[2]);
        assertEquals(55, c[3]);
    }
    @Test public void rejectsBadMagic() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bos.write(new byte[] { 0, 0, 0, 0, 1, 4, 0, 0, 0, 0, 0 });
        assertNull(LinkProto.read(new ByteArrayInputStream(bos.toByteArray())));
    }
}
