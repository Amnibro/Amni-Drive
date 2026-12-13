package com.amni.drive.link;
import com.amni.drive.helium.HeliumCore;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
public final class LinkProto {
    public static final int MAGIC = 0x414D4E49, VERSION = 2, PORT = 17321, VIDEO_PORT = 17322;
    public static final String SERVICE_TYPE = "_amni-link._tcp.", SERVICE_NAME = "AmniDrive";
    public static final byte HELLO = 1, HELLO_ACK = 2, VIDEO_CFG = 3, FRAME = 4, TOUCH = 5, PING = 6, PONG = 7, BYE = 8;
    public static final int TOUCH_DOWN = 0, TOUCH_MOVE = 1, TOUCH_UP = 2, TOUCH_CANCEL = 3;
    public static final class Msg {
        public final byte type;
        public final byte[] payload;
        public Msg(byte type, byte[] payload) { this.type = type; this.payload = payload; }
    }
    public static void write(OutputStream out, byte type) throws IOException { write(out, type, new byte[0]); }
    public static void write(OutputStream out, byte type, byte[] payload) throws IOException {
        byte[] p = payload == null ? new byte[0] : payload;
        byte[] h = HeliumCore.linkEncodeFrame(type & 0xFF, p);
        if (h != null) { out.write(h); out.flush(); return; }
        DataOutputStream dos = new DataOutputStream(out);
        dos.writeInt(MAGIC); dos.writeByte(VERSION); dos.writeByte(type); dos.writeByte(0); dos.writeInt(p.length);
        if (p.length > 0) dos.write(p);
        dos.flush();
    }
    public static Msg read(InputStream inp) throws IOException {
        DataInputStream dis = new DataInputStream(inp);
        byte[] hdr = new byte[11];
        try { dis.readFully(hdr); } catch (Exception ignored) { return null; }
        Long packed = HeliumCore.linkDecodeHdr(hdr);
        byte type;
        int len;
        if (packed != null) {
            if (packed < 0L) return null;
            type = (byte) ((packed >>> 32) & 0xFFL);
            len = (int) (packed & 0xFFFFFFFFL);
        } else {
            DataInputStream h = new DataInputStream(new ByteArrayInputStream(hdr));
            if (h.readInt() != MAGIC || h.readUnsignedByte() != VERSION) return null;
            type = h.readByte();
            h.readByte();
            len = h.readInt();
            if (len < 0 || len > 8_000_000) return null;
        }
        byte[] payload = new byte[len];
        if (len > 0) dis.readFully(payload);
        return new Msg(type, payload);
    }
    public static byte[] helloPayload(String role, String name) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(bos);
            dos.writeUTF(role); dos.writeUTF(name);
            return bos.toByteArray();
        } catch (IOException e) { return new byte[0]; }
    }
    public static String[] parseHello(byte[] p) {
        try {
            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(p));
            return new String[] { dis.readUTF(), dis.readUTF() };
        } catch (IOException e) { return new String[] { "", "" }; }
    }
    public static byte[] videoCfg(int w, int h, int fps, int quality) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(bos);
            dos.writeInt(w); dos.writeInt(h); dos.writeInt(fps); dos.writeInt(quality);
            return bos.toByteArray();
        } catch (IOException e) { return new byte[0]; }
    }
    public static int[] parseVideoCfg(byte[] p) {
        try {
            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(p));
            return new int[] { dis.readInt(), dis.readInt(), dis.readInt(), dis.readInt() };
        } catch (IOException e) { return new int[] { 0, 0, 0, 0 }; }
    }
    public static byte[] touchPayload(int action, float x, float y) { return touchPayload(action, x, y, 0); }
    public static byte[] touchPayload(int action, float x, float y, int pointerId) {
        byte[] h = HeliumCore.aaTouchEncode(action, x, y, pointerId);
        if (h != null) return h;
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(bos);
            dos.writeInt(action); dos.writeFloat(x); dos.writeFloat(y); dos.writeInt(pointerId);
            return bos.toByteArray();
        } catch (IOException e) { return new byte[0]; }
    }
    public static float[] parseTouch(byte[] p) {
        try {
            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(p));
            return new float[] { (float) dis.readInt(), dis.readFloat(), dis.readFloat(), (float) dis.readInt() };
        } catch (IOException e) { return new float[] { 0f, 0f, 0f, 0f }; }
    }
}
