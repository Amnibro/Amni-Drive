package com.amni.drive;
import com.amni.drive.ui.WebAppEntry;
import com.amni.drive.wire.AmniProjectionEngine;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
public final class ScalingAndSearchTest {
    @Test public void carDpiKiaUltrawide1920x1080With360MarginGivesBalancedViewport() {
        int dpi = AmniProjectionEngine.computeCarDpi(1920, 1080, 0, 360);
        float effHDp = 720f * 160f / dpi, effWDp = 1920f * 160f / dpi;
        assertTrue("Expected ~414dp height, got " + effHDp + " (dpi=" + dpi + ")", effHDp >= 405f && effHDp <= 425f);
        assertTrue("Expected >1050dp width, got " + effWDp, effWDp > 1050f);
    }
    @Test public void carDpiHonda1280x720GivesBalancedViewport() {
        int dpi = AmniProjectionEngine.computeCarDpi(1280, 720, 0, 0);
        float effHDp = 720f * 160f / dpi, effWDp = 1280f * 160f / dpi;
        assertTrue("Expected ~414dp height, got " + effHDp, effHDp >= 405f && effHDp <= 425f);
        assertTrue("Expected >=720dp width, got " + effWDp, effWDp >= 720f);
    }
    @Test public void carDpiWvga800x480NeverCrushesToMicro() {
        int dpi = AmniProjectionEngine.computeCarDpi(800, 480, 0, 0);
        float effHDp = 480f * 160f / dpi, effWDp = 800f * 160f / dpi;
        assertTrue("Expected >=405dp height, got " + effHDp, effHDp >= 405f);
        assertTrue("Expected >=680dp width, got " + effWDp, effWDp >= 680f);
    }
    @Test public void catalogKeepsProtectedVideoNativeAndEncodesWebSearch() {
        Set<String> banned = new HashSet<>(Arrays.asList("spotify", "ytmusic", "soundcloud", "radio"));
        WebAppEntry yt = null, gg = null;
        for (WebAppEntry e : WebAppEntry.CATALOG) {
            assertFalse(banned.contains(e.id));
            if (e.drmStrict) {
                assertFalse(e.nativePkgs.isEmpty());
                assertTrue(e.url.isEmpty());
                assertTrue(e.buildSearchUrl("sci fi").isEmpty());
            }
            if ("youtube".equals(e.id)) yt = e;
            else if ("google".equals(e.id)) gg = e;
        }
        assertNotNull(yt); assertNotNull(gg);
        assertEquals("https://m.youtube.com/results?search_query=lofi+beats", yt.buildSearchUrl("lofi beats"));
        assertEquals("https://www.google.com/search?q=coffee+near+me", gg.buildSearchUrl("coffee near me"));
    }
}
