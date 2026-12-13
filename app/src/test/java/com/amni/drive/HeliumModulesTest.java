package com.amni.drive;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.shell.HeliumAdbClient;
import com.amni.drive.wire.AaPb;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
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
    @Test public void heliumAdbPacketsX509CertPubkeyAndPairingGcmRoundTrip() throws Exception {
        assertTrue(HeliumCore.available);
        byte[] payload = "host::\0".getBytes(StandardCharsets.UTF_8);
        byte[] pkt = HeliumCore.adbEncodePacket(0x4E584E43, 0x01000001, 1024 * 1024, payload);
        assertNotNull(pkt);
        assertEquals(24 + payload.length, pkt.length);
        assertTrue(HeliumCore.adbValidateHeader(pkt));
        byte[][] kc = HeliumAdbClient.generateSelfSignedKeyAndCert("Amni-Drive");
        assertNotNull(kc);
        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(kc[1]));
        cert.verify(cert.getPublicKey());
        RSAPublicKey pub = (RSAPublicKey) cert.getPublicKey();
        byte[] mod = pub.getModulus().toByteArray();
        if (mod.length == 257 && mod[0] == 0) mod = Arrays.copyOfRange(mod, 1, 257);
        byte[] adbKey = HeliumCore.adbEncodePubkey(mod, pub.getPublicExponent().intValue(), "amni@test");
        assertNotNull(adbKey);
        assertTrue(new String(adbKey, StandardCharsets.UTF_8).contains(" amni@test"));
        byte[] tok = new byte[20];
        for (int i = 0; i < 20; i++) tok[i] = (byte) (i + 1);
        byte[] padded = HeliumCore.adbPadToken(tok);
        assertNotNull(padded);
        assertEquals(256, padded.length);
        assertEquals(0x00, padded[0] & 0xFF);
        assertEquals(0x01, padded[1] & 0xFF);
        byte[] spake = new byte[32];
        for (int i = 0; i < 32; i++) spake[i] = (byte) (0xA0 + i);
        byte[] gcmKey = HeliumCore.adbPairDeriveKey(spake);
        assertNotNull(gcmKey);
        assertEquals(16, gcmKey.length);
        byte[] peerInfo = HeliumCore.adbPairPeerInfo(0, adbKey);
        assertNotNull(peerInfo);
        assertEquals(8192, peerInfo.length);
        byte[] ct = HeliumCore.adbPairGcm(true, gcmKey, 0L, peerInfo);
        assertNotNull(ct);
        assertEquals(peerInfo.length + 16, ct.length);
        byte[] pt = HeliumCore.adbPairGcm(false, gcmKey, 0L, ct);
        assertNotNull(pt);
        assertArrayEquals(peerInfo, pt);
        byte[] hdr = HeliumCore.adbPairEncodeHdr(1, ct.length);
        assertNotNull(hdr);
        assertEquals(6, hdr.length);
        long dec = HeliumCore.adbPairDecodeHdr(hdr);
        assertEquals(1, (int) (dec >>> 32));
        assertEquals(ct.length, (int) (dec & 0xFFFFFFFFL));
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
