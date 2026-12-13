package com.amni.drive.wire;
import com.amni.drive.helium.HeliumCore;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;
public final class WirelessAaProto {
    public static final UUID AA_WIRELESS_UUID = UUID.fromString("4de17a00-52cb-11e6-bdf4-0800200c9a66");
    public static final int DEFAULT_TCP_PORT = 5277;
    public static final int MSG_WIFI_START_REQUEST = 1, MSG_WIFI_INFO_REQUEST = 2, MSG_WIFI_INFO_RESPONSE = 3, MSG_WIFI_VERSION_REQUEST = 4, MSG_WIFI_VERSION_RESPONSE = 5, MSG_WIFI_CONNECT_STATUS = 6, MSG_WIFI_START_RESPONSE = 7;
    public static final int SEC_OPEN = 1, SEC_WPA_PERSONAL = 4, SEC_WPA2_PERSONAL = 5, SEC_WPA_WPA2_PERSONAL = 6, SEC_WPA3_PERSONAL = 10;
    public static final class Frame {
        public final int msgId;
        public final byte[] payload;
        public Frame(int msgId, byte[] payload) { this.msgId = msgId; this.payload = payload; }
    }
    public static final class WifiStartRequest {
        public final String ipAddress;
        public final int port;
        public WifiStartRequest(String ipAddress, int port) { this.ipAddress = ipAddress; this.port = port; }
    }
    public static final class WifiInfoResponse {
        public final String ssid, key, bssid;
        public final int securityMode, apType;
        public WifiInfoResponse(String ssid, String key, String bssid, int securityMode, int apType) {
            this.ssid = ssid; this.key = key; this.bssid = bssid; this.securityMode = securityMode; this.apType = apType;
        }
    }
    public static final class WifiVersion {
        public final int major, minor;
        public WifiVersion(int major, int minor) { this.major = major; this.minor = minor; }
    }
    public static byte[] encodeFrame(int msgId) { return encodeFrame(msgId, new byte[0]); }
    public static byte[] encodeFrame(int msgId, byte[] payload) {
        byte[] p = payload == null ? new byte[0] : payload;
        byte[] h = HeliumCore.waaEncodeFrame(msgId, p);
        if (h != null) return h;
        int len = p.length;
        byte[] out = new byte[4 + len];
        out[0] = (byte) ((len >>> 8) & 0xFF); out[1] = (byte) (len & 0xFF);
        out[2] = (byte) ((msgId >>> 8) & 0xFF); out[3] = (byte) (msgId & 0xFF);
        if (len > 0) System.arraycopy(p, 0, out, 4, len);
        return out;
    }
    public static Frame readFrame(InputStream inp) throws IOException {
        byte[] hdr = readExact(inp, 4);
        if (hdr == null) return null;
        Long packed = HeliumCore.waaDecodeHdr(hdr);
        int len = packed != null && packed >= 0L ? (int) (packed & 0xFFFFL) : (((hdr[0] & 0xFF) << 8) | (hdr[1] & 0xFF));
        int msgId = packed != null && packed >= 0L ? (int) ((packed >>> 32) & 0xFFFFL) : (((hdr[2] & 0xFF) << 8) | (hdr[3] & 0xFF));
        if (len < 0 || len > 65_535) return null;
        byte[] body = len > 0 ? readExact(inp, len) : new byte[0];
        return body == null ? null : new Frame(msgId, body);
    }
    public static void writeFrame(OutputStream out, int msgId) throws IOException { writeFrame(out, msgId, new byte[0]); }
    public static void writeFrame(OutputStream out, int msgId, byte[] payload) throws IOException {
        byte[] bytes = encodeFrame(msgId, payload);
        synchronized (out) { out.write(bytes); out.flush(); }
    }
    public static byte[] encodeWifiStartRequest(String ip, int port) {
        byte[] h = HeliumCore.aapxWaaEncodeStart(ip, port, 0, false);
        return h != null ? h : AaPb.cat(AaPb.str(1, ip), AaPb.u32(2, port));
    }
    public static byte[] encodeWifiStartResponse(String ip, int port, int status) {
        byte[] h = HeliumCore.aapxWaaEncodeStart(ip, port, status, true);
        return h != null ? h : AaPb.cat(AaPb.str(1, ip), AaPb.u32(2, port), AaPb.u32(3, status));
    }
    public static byte[] encodeWifiVersionResponse(int major, int minor, int status) {
        byte[] h = HeliumCore.aapxWaaEncodeVer(major, minor, status);
        return h != null ? h : AaPb.cat(AaPb.u32(1, major), AaPb.u32(2, minor), AaPb.u32(3, status));
    }
    public static byte[] encodeWifiConnectStatus(int status) { return AaPb.u32(1, status); }
    public static WifiStartRequest parseWifiStartRequest(byte[] body) {
        String raw = HeliumCore.aapxWaaParseStart(body);
        if (raw == null) return new WifiStartRequest("", DEFAULT_TCP_PORT);
        String[] p = raw.split("\t", -1);
        int port = DEFAULT_TCP_PORT;
        try { if (p.length >= 2) port = Integer.parseInt(p[1]); } catch (Throwable ignored) {}
        return new WifiStartRequest(p.length >= 1 ? p[0] : "", port);
    }
    public static WifiInfoResponse parseWifiInfoResponse(byte[] body) {
        String raw = HeliumCore.aapxWaaParseInfo(body);
        if (raw == null) return new WifiInfoResponse("", "", "", SEC_WPA2_PERSONAL, 0);
        String[] p = raw.split("\t", -1);
        int sec = SEC_WPA2_PERSONAL, ap = 0;
        try { if (p.length >= 4) sec = Integer.parseInt(p[3]); } catch (Throwable ignored) {}
        try { if (p.length >= 5) ap = Integer.parseInt(p[4]); } catch (Throwable ignored) {}
        return new WifiInfoResponse(p.length >= 1 ? p[0] : "", p.length >= 2 ? p[1] : "", p.length >= 3 ? p[2] : "", sec, ap);
    }
    public static WifiVersion parseWifiVersion(byte[] body) {
        int packed = HeliumCore.aapxWaaParseVer(body);
        return new WifiVersion((packed >>> 16) & 0xFFFF, packed & 0xFFFF);
    }
    private static byte[] readExact(InputStream inp, int count) throws IOException {
        byte[] out = new byte[count];
        int off = 0;
        while (off < count) {
            int n = inp.read(out, off, count - off);
            if (n <= 0) return null;
            off += n;
        }
        return out;
    }
}
