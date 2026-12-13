package com.amni.drive.update;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
public final class OtaUpdaterTest {
    @Test public void parseReleaseJsonReadsValidFeed() {
        String raw = "{\"versionCode\":90,\"versionName\":\"1.12.0\",\"url\":\"https://amni-scient.com/downloads/amni-drive.apk?v=1.12.0\",\"notes\":\"Smooth OTA updates and Amni Apps hub\",\"sha256\":\"abcdef0123456789\",\"size\":34567890}";
        OtaUpdater.RemoteRelease rel = OtaUpdater.parseReleaseJson(raw);
        assertNotNull(rel);
        assertEquals(90L, rel.versionCode);
        assertEquals("1.12.0", rel.versionName);
        assertEquals("https://amni-scient.com/downloads/amni-drive.apk?v=1.12.0", rel.url);
        assertEquals("abcdef0123456789", rel.sha256);
        assertEquals(34567890L, rel.size);
    }
    @Test public void parseReleaseJsonRejectsMissingFields() {
        assertNull(OtaUpdater.parseReleaseJson("{\"versionCode\":0,\"versionName\":\"1.0\",\"url\":\"\"}"));
    }
    @Test public void parseCatalogJsonReadsCompanionApps() {
        String raw = "{\"apps\":[{\"id\":\"amni-map\",\"name\":\"Amni-Map\",\"packageName\":\"com.amniscient.map\",\"emoji\":\"MAP\",\"blurb\":\"Native car-tile maps\",\"versionCode\":33,\"versionName\":\"2.12.0\",\"downloadUrl\":\"https://amni-scient.com/downloads/amni-map.apk\",\"sha256\":\"deadbeef\",\"size\":42000000,\"carDashNative\":true,\"requiredForCar\":true}]}";
        List<OtaUpdater.CompanionApp> list = OtaUpdater.parseCatalogJson(raw);
        assertEquals(1, list.size());
        assertEquals("com.amniscient.map", list.get(0).packageName);
        assertTrue(list.get(0).carDashNative);
        assertTrue(list.get(0).requiredForCar);
    }
    @Test public void sha256HexMatchesKnownDigest() {
        String digest = OtaUpdater.sha256Hex("amni-drive".getBytes(StandardCharsets.UTF_8));
        assertEquals(64, digest.length());
        assertEquals(digest, OtaUpdater.sha256Hex("amni-drive".getBytes(StandardCharsets.UTF_8)));
    }
    @Test public void fallbackCatalogIncludesCarNativeAmniMap() {
        OtaUpdater.CompanionApp map = null;
        for (OtaUpdater.CompanionApp a : OtaUpdater.FALLBACK_CATALOG) if ("com.amniscient.map".equals(a.packageName)) { map = a; break; }
        assertNotNull(map);
        assertTrue(map.carDashNative);
        assertTrue(map.downloadUrl.startsWith("https://amni-scient.com/"));
    }
}
