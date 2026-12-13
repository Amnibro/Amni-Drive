package com.amni.drive.wire;
import com.amni.drive.diag.PerfCounters;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
public final class AaPb {
    public static byte[] varint(long v) {
        long n = v;
        ByteArrayOutputStream out = new ByteArrayOutputStream(10);
        while (true) {
            if ((n & ~0x7FL) == 0L) { out.write((int) (n & 0x7FL)); break; }
            out.write((int) ((n & 0x7FL) | 0x80L));
            n >>>= 7;
        }
        return out.toByteArray();
    }
    public static byte[] key(int field, int wire) {
        PerfCounters.aapCodec.incrementAndGet();
        return varint(((long) field << 3) | wire);
    }
    public static byte[] u32(int field, int v) { return cat(key(field, 0), varint(v & 0xFFFFFFFFL)); }
    public static byte[] bool(int field, boolean v) { return u32(field, v ? 1 : 0); }
    public static byte[] bytes(int field, byte[] data) { return cat(key(field, 2), varint(data.length), data); }
    public static byte[] str(int field, String s) { return bytes(field, s.getBytes(StandardCharsets.UTF_8)); }
    public static byte[] emb(int field, byte[] data) { return bytes(field, data); }
    public static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) if (p != null && p.length > 0) out.write(p, 0, p.length);
        return out.toByteArray();
    }
}
