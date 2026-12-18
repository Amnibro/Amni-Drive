package com.amni.drive;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.wire.AaPb;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
public final class HeliumModulesTest {
    @Test public void heliumStorePersistsAtomicallyAndMigratesDataStorePb() throws Exception {
        assertTrue(HeliumCore.available);
        File tmp = File.createTempFile("amni_store_test_", ".kv");
        tmp.delete();
        try {
            assertEquals(0, HeliumCore.storeOpen(10, tmp.getAbsolutePath(), ""));
            assertTrue(HeliumCore.storeSet(10, "preset", "AMNI_DARK", true));
            assertTrue(HeliumCore.storeSet(10, "font_scale", "1.25", true));
            assertEquals("AMNI_DARK", HeliumCore.storeGet(10, "preset"));
            assertEquals(2, HeliumCore.storeOpen(11, tmp.getAbsolutePath(), ""));
            assertEquals("1.25", HeliumCore.storeGet(11, "font_scale"));
            assertTrue(HeliumCore.storeRemove(11, "preset", true));
            assertNull(HeliumCore.storeGet(11, "preset"));
            byte[] pbEntry = AaPb.cat(AaPb.str(1, "onboarded"), AaPb.emb(2, AaPb.u32(1, 1)));
            byte[] pbEntry2 = AaPb.cat(AaPb.str(1, "theme_preset"), AaPb.emb(2, AaPb.str(5, "CARBON")));
            byte[] pb = AaPb.cat(AaPb.emb(1, pbEntry), AaPb.emb(1, pbEntry2));
            assertTrue(HeliumCore.storeImportPb(11, pb) >= 2);
            assertEquals("1", HeliumCore.storeGet(11, "onboarded"));
            assertEquals("CARBON", HeliumCore.storeGet(11, "theme_preset"));
        } finally { tmp.delete(); }
    }
    @Test public void heliumNetSha256WeatherHttpTilesAndPemWork() {
        assertTrue(HeliumCore.available);
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", HeliumCore.sha256Hex("abc".getBytes(StandardCharsets.UTF_8)));
        int[] wx = HeliumCore.parseWeather("{\"current\":{\"temperature_2m\":73.4,\"weather_code\":2,\"wind_speed_10m\":8.7,\"relative_humidity_2m\":45}}");
        assertNotNull(wx);
        assertEquals(4, wx.length);
        assertEquals(73, wx[0]); assertEquals(2, wx[1]); assertEquals(9, wx[2]); assertEquals(45, wx[3]);
        byte[] resp = HeliumCore.httpBuildResp(200, "application/json", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
        String rs = new String(resp, StandardCharsets.UTF_8);
        assertTrue(rs.startsWith("HTTP/1.1 200 OK\r\n"));
        assertTrue(rs.contains("Access-Control-Allow-Origin: *"));
        assertTrue(rs.endsWith("{\"ok\":true}"));
        assertTrue(HeliumCore.tileUrl(0, 14, 4825, 6158).contains("/14/4825/6158"));
        assertEquals("osm2_osm_14_4825_6158.png", HeliumCore.tileCacheName(0, 14, 4825, 6158));
        String b1 = Base64.getEncoder().encodeToString("block-one".getBytes(StandardCharsets.UTF_8));
        String b2 = Base64.getEncoder().encodeToString("block-two".getBytes(StandardCharsets.UTF_8));
        String pem = "-----BEGIN CERTIFICATE-----\n" + b1 + "\n-----END CERTIFICATE-----\n-----BEGIN CERTIFICATE-----\n" + b2 + "\n-----END CERTIFICATE-----\n";
        assertEquals(2, HeliumCore.pemCount(pem));
        assertArrayEquals("block-one".getBytes(StandardCharsets.UTF_8), HeliumCore.pemDecodeAt(pem, 0));
        assertArrayEquals("block-two".getBytes(StandardCharsets.UTF_8), HeliumCore.pemDecodeAt(pem, 1));
    }
    @Test public void heliumAapTouchMediaCfgAndAudibleWork() {
        assertTrue(HeliumCore.available);
        byte[] touchBody = AaPb.emb(3, AaPb.cat(AaPb.emb(1, AaPb.cat(AaPb.u32(1, 320), AaPb.u32(2, 180), AaPb.u32(3, 0))), AaPb.u32(2, 0), AaPb.u32(3, 0)));
        int[] tc = HeliumCore.aapxParseTouch(touchBody);
        assertNotNull(tc);
        assertEquals(0, tc[0]); assertEquals(1, tc[2]); assertEquals(320, tc[3]); assertEquals(180, tc[4]);
        byte[] mediaCfg = AaPb.cat(AaPb.u32(1, 0), AaPb.u32(2, 1), AaPb.u32(3, 0), AaPb.u32(3, 2));
        int[] mc = HeliumCore.aapxParseMediaCfg(mediaCfg);
        assertNotNull(mc);
        assertEquals(0, mc[0]); assertEquals(1, mc[1]); assertEquals(2, mc[2]); assertEquals(0, mc[3]); assertEquals(2, mc[4]);
        byte[] silence = new byte[64];
        assertFalse(HeliumCore.aapxHasAudible(silence, silence.length));
        byte[] tone = new byte[64]; tone[16] = 0x00; tone[17] = 0x05;
        assertTrue(HeliumCore.aapxHasAudible(tone, tone.length));
    }
}
