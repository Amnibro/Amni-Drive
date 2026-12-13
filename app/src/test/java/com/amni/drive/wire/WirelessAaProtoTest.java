package com.amni.drive.wire;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
public final class WirelessAaProtoTest {
    @Test public void rfcommFrameRoundTripHandlesStartInfoAndVersion() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] infoPayload = AaPb.cat(AaPb.str(1, "Kia_Niro_5G"), AaPb.str(2, "supersecret99"), AaPb.str(3, "11:22:33:44:55:66"), AaPb.u32(4, WirelessAaProto.SEC_WPA2_PERSONAL), AaPb.u32(5, 1));
        WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_START_REQUEST, WirelessAaProto.encodeWifiStartRequest("192.168.43.1", 5277));
        WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_INFO_RESPONSE, infoPayload);
        WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_VERSION_REQUEST, AaPb.cat(AaPb.u32(1, 1), AaPb.u32(2, 7)));
        ByteArrayInputStream inp = new ByteArrayInputStream(out.toByteArray());
        WirelessAaProto.Frame f1 = WirelessAaProto.readFrame(inp);
        assertNotNull(f1);
        assertEquals(WirelessAaProto.MSG_WIFI_START_REQUEST, f1.msgId);
        WirelessAaProto.WifiStartRequest start = WirelessAaProto.parseWifiStartRequest(f1.payload);
        assertEquals("192.168.43.1", start.ipAddress);
        assertEquals(5277, start.port);
        WirelessAaProto.Frame f2 = WirelessAaProto.readFrame(inp);
        assertNotNull(f2);
        assertEquals(WirelessAaProto.MSG_WIFI_INFO_RESPONSE, f2.msgId);
        WirelessAaProto.WifiInfoResponse info = WirelessAaProto.parseWifiInfoResponse(f2.payload);
        assertEquals("Kia_Niro_5G", info.ssid);
        assertEquals("supersecret99", info.key);
        assertEquals("11:22:33:44:55:66", info.bssid);
        assertEquals(WirelessAaProto.SEC_WPA2_PERSONAL, info.securityMode);
        WirelessAaProto.Frame f3 = WirelessAaProto.readFrame(inp);
        assertNotNull(f3);
        assertEquals(WirelessAaProto.MSG_WIFI_VERSION_REQUEST, f3.msgId);
        WirelessAaProto.WifiVersion ver = WirelessAaProto.parseWifiVersion(f3.payload);
        assertEquals(1, ver.major);
        assertEquals(7, ver.minor);
    }
}
