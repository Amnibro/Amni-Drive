package com.amni.drive;
import com.amni.drive.ui.DockButtons;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.helium.HeliumSettings;
import com.amni.drive.ui.TileLayout;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
public final class MultiSurfaceAndTutorialTest {
    private static void ensureHostFont() throws Exception {
        File f = new File("src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf");
        if (!f.isFile()) f = new File("app/src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf");
        if (f.isFile()) {
            Method m = HeliumCore.class.getDeclaredMethod("nativeLoadFont", byte[].class);
            m.setAccessible(true);
            m.invoke(null, (Object) Files.readAllBytes(f.toPath()));
        }
    }
    private static List<OtaBannerOverlapTest.Hit> hitsFor(int slot) {
        int n = HeliumCore.uiGetPref(11, slot);
        List<OtaBannerOverlapTest.Hit> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int b = 100 + i * 6;
            out.add(new OtaBannerOverlapTest.Hit(HeliumCore.uiGetPref(b, slot), HeliumCore.uiGetPref(b + 1, slot), HeliumCore.uiGetPref(b + 2, slot), HeliumCore.uiGetPref(b + 3, slot), HeliumCore.uiGetPref(b + 4, slot), HeliumCore.uiGetPref(b + 5, slot)));
        }
        return out;
    }
    private static void tapHit(OtaBannerOverlapTest.Hit h, int w, int hh, int slot) {
        float cx = h.x + h.w * 0.5f, cy = h.y + h.h * 0.5f;
        HeliumCore.uiTouch(0, cx, cy, w, hh, slot);
        HeliumCore.uiTouch(2, cx, cy, w, hh, slot);
    }
    @Test public void multiSurfaceSlotsKeepIndependentScreensHitsAndActions() throws Exception {
        assertTrue(HeliumCore.available);
        ensureHostFont();
        int phoneSlot = 0, carSlot = 1, pw = 1080, ph = 2340, cw = 1920, ch = 720;
        ByteBuffer pBuf = ByteBuffer.allocateDirect(pw * ph * 4), cBuf = ByteBuffer.allocateDirect(cw * ch * 4);
        HeliumCore.uiInitHeadless(0, 11, 1, false, phoneSlot);
        assertEquals(2, HeliumCore.uiGetPref(4, phoneSlot));
        HeliumCore.uiInitHeadless(0, 11, 1, true, carSlot);
        HeliumCore.uiSetFlags(false, false, DockButtons.DEFAULT_MASK | DockButtons.SWAP, false, 0, 0, carSlot);
        assertEquals(0, HeliumCore.uiGetPref(4, carSlot));
        assertEquals(2, HeliumCore.uiGetPref(4, phoneSlot));
        HeliumCore.uiInitHeadless(0, 11, 1, true, phoneSlot);
        assertEquals(pw * ph * 4, HeliumCore.uiRenderInset(pBuf, pw, ph, 80, 50, phoneSlot));
        assertEquals(cw * ch * 4, HeliumCore.uiRenderInset(cBuf, cw, ch, 0, 0, carSlot));
        OtaBannerOverlapTest.Hit phoneSetBtn = null;
        for (OtaBannerOverlapTest.Hit h : hitsFor(phoneSlot)) if (h.kind == 31) { phoneSetBtn = h; break; }
        assertNotNull("Phone SET dock button missing", phoneSetBtn);
        assertTrue("Phone SET button should be below Car height 720", phoneSetBtn.y > 720);
        tapHit(phoneSetBtn, pw, ph, phoneSlot);
        assertEquals(4, HeliumCore.uiGetPref(4, phoneSlot));
        assertEquals(0, HeliumCore.uiGetPref(4, carSlot));
        assertEquals(14, HeliumCore.uiPollAction(phoneSlot) >>> 16);
        assertEquals(0, HeliumCore.uiPollAction(carSlot));
        OtaBannerOverlapTest.Hit carSwapBtn = null;
        for (OtaBannerOverlapTest.Hit h : hitsFor(carSlot)) if (h.kind == 35) { carSwapBtn = h; break; }
        assertNotNull("Car SWAP dock button missing", carSwapBtn);
        tapHit(carSwapBtn, cw, ch, carSlot);
        assertEquals(17, HeliumCore.uiPollAction(carSlot) >>> 16);
        assertEquals(0, HeliumCore.uiPollAction(phoneSlot));
    }
    @Test public void settingsStudioAndTutorialComplyAcrossScreensAndFontScales() throws Exception {
        assertTrue(HeliumCore.available);
        ensureHostFont();
        int slot = 2;
        String[] names = { "small_portrait", "wvga_portrait", "wvga_landscape", "phone_portrait", "car_wide", "car_hd" };
        int[][] dims = { { 400, 800 }, { 480, 800 }, { 800, 480 }, { 1080, 2340 }, { 1920, 720 }, { 1920, 1080 } };
        float[] scales = { 1.0f, 1.35f };
        int[] reqKinds = { 10, 17, 20, 35, 41 };
        for (int si = 0; si < names.length; si++) {
            String name = names[si]; int w = dims[si][0], h = dims[si][1];
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
            for (float fs : scales) {
                HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
                HeliumCore.uiSetFontScale(fs, slot);
                HeliumCore.uiSetText(7, HeliumSettings.tabsText(), slot);
                HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), slot);
                HeliumCore.uiSetText(6, "D\tTheme Studio\t39 live themes\nH\tSETUP TUTORIAL\nB\tInteractive tutorial & setup guide\tWalk through steps.\tTUTORIAL\n", slot);
                HeliumCore.uiOpenSettings(0, slot);
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
                List<OtaBannerOverlapTest.Hit> setHits = hitsFor(slot);
                OtaBannerOverlapTest.Hit tutBtn = null;
                for (OtaBannerOverlapTest.Hit hh : setHits) if (hh.kind == 17) { tutBtn = hh; break; }
                assertNotNull("TUTORIAL button missing on " + name + " fs=" + fs, tutBtn);
                for (int reqKind : reqKinds) {
                    OtaBannerOverlapTest.Hit b = null;
                    for (OtaBannerOverlapTest.Hit hh : setHits) if (hh.kind == reqKind) { b = hh; break; }
                    assertNotNull("Button kind=" + reqKind + " missing on " + name + " fs=" + fs, b);
                    assertTrue("Button out of bounds on " + name, b.x >= 0 && b.y >= 0 && b.x + b.w <= w && b.y + b.h <= h && b.w >= 32 && b.h >= 32);
                }
                List<OtaBannerOverlapTest.Hit> strip = new ArrayList<>();
                for (OtaBannerOverlapTest.Hit hh : setHits) if (hh.kind == 17 || hh.kind == 35 || hh.kind == 36) strip.add(hh);
                for (int i = 0; i < strip.size(); i++) for (int j = i + 1; j < strip.size(); j++) assertTrue(!strip.get(i).intersects(strip.get(j)));
                tapHit(tutBtn, w, h, slot);
                assertEquals(2, HeliumCore.uiGetPref(4, slot));
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
                List<OtaBannerOverlapTest.Hit> stepBtns = new ArrayList<>();
                for (OtaBannerOverlapTest.Hit hh : hitsFor(slot)) if (hh.kind == 11 || hh.kind == 16) stepBtns.add(hh);
                assertTrue(stepBtns.size() >= 4);
                for (OtaBannerOverlapTest.Hit sb : stepBtns) assertTrue(sb.x >= 0 && sb.y >= 0 && sb.x + sb.w <= w && sb.y + sb.h <= h);
            }
        }
    }
    @Test public void settingsSearchMatchesTutorial() {
        assertTrue(HeliumSettings.queryMatches("tutorial", "SETUP Interactive tutorial & setup guide Walk through layout, theme, audio, and car connection steps. TUTORIAL"));
        assertTrue(HeliumSettings.queryMatches("setup guide", "ABOUT Setup guide & tutorial Walk through the setup tutorial again. TUTORIAL"));
        assertEquals(1, HeliumSettings.tabIndexFor("TUTORIAL"));
    }
    @Test public void appsMenuAndSettingsTabsComplyAndRouteStreamingServices() throws Exception {
        assertTrue(HeliumCore.available);
        ensureHostFont();
        int slot = 3;
        StringBuilder sbApps = new StringBuilder();
        for (int idx = 1; idx <= 24; idx++) {
            if (idx > 1) sbApps.append('\n');
            sbApps.append("App ").append(idx).append('\t').append(idx == 1 ? "3D Navigation" : idx <= 5 ? "Music & Audio" : "Installed App").append('\t').append(idx <= 5 ? "1" : "0");
        }
        String sampleApps = sbApps.toString();
        String sampleRows = "D\tTheme Studio\t39 live themes\nH\tFOCUS & LAYOUT\nT\tFocus mode\tHides the controls dock and trims card clutter for maximum map and media room.\t0\nC\tNight mode from\tMANUAL|FOLLOW CAR|LIGHT SENSOR|SUNSET\t1\nC\tLayout\tTWIN CHRONO|SOLAR ORBIT|MAP HERO|THEATER|3D ROLLER|50/50 SPLIT|FULL MAP\t2\nI\tHead unit certificate\tVerified against Google root.\t1\nI\tGoogle Android Auto\tDisable if it steals USB.\t0\nB\tInteractive tutorial\tWalk through layout, theme, audio, and car connection steps.\tTUTORIAL\nN\tThe car follows your head unit night signal automatically.\n";
        int[][] dims = { { 400, 800 }, { 800, 480 }, { 1280, 720 }, { 1080, 2340 } };
        float[] scales = { 1.0f, 1.35f };
        for (int[] d : dims) {
            int w = d[0], h = d[1];
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
            for (float fs : scales) {
                HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
                HeliumCore.uiSetFontScale(fs, slot);
                HeliumCore.uiSetText(0, "10:42 PM", slot); HeliumCore.uiSetText(1, "Midnight City", slot);
                HeliumCore.uiSetText(2, "M83", slot); HeliumCore.uiSetText(3, "Spotify", slot);
                HeliumCore.uiSetText(5, sampleApps, slot); HeliumCore.uiSetText(6, sampleRows, slot);
                HeliumCore.uiSetText(7, HeliumSettings.tabsText(), slot); HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), slot);
                int inTop = (h > w && w >= 1000) ? 80 : 0, inBot = (h > w && w >= 1000) ? 50 : 0;
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot));
                OtaBannerOverlapTest.Hit appsBtn = null;
                for (OtaBannerOverlapTest.Hit hh : hitsFor(slot)) if (hh.kind == 10 && hh.arg == 1) { appsBtn = hh; break; }
                assertNotNull(appsBtn);
                tapHit(appsBtn, w, h, slot);
                assertEquals(1, HeliumCore.uiGetPref(4, slot));
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot));
                List<OtaBannerOverlapTest.Hit> appHits = hitsFor(slot), catTabs = new ArrayList<>();
                for (OtaBannerOverlapTest.Hit hh : appHits) if (hh.kind == 49) catTabs.add(hh);
                assertEquals(3, catTabs.size());
                int headerFloor = 0;
                for (OtaBannerOverlapTest.Hit t : catTabs) {
                    assertTrue(t.x >= 0 && t.y >= inTop && t.x + t.w <= w && t.y + t.h <= h - inBot);
                    if (t.y + t.h > headerFloor) headerFloor = t.y + t.h;
                }
                for (OtaBannerOverlapTest.Hit card : appHits) {
                    if (card.kind == 30 || card.kind == 40 || card.kind == 48) assertTrue(card.y >= headerFloor - 5 && card.y + card.h <= h - inBot + 5);
                }
                tapHit(catTabs.get(2), w, h, slot);
                assertEquals(2, HeliumCore.uiGetPref(27, slot));
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot));
                OtaBannerOverlapTest.Hit netflixHit = null;
                for (OtaBannerOverlapTest.Hit hh : hitsFor(slot)) if (hh.kind == 48 && hh.arg == 1) { netflixHit = hh; break; }
                assertNotNull(netflixHit);
                tapHit(netflixHit, w, h, slot);
                assertEquals(1, HeliumCore.uiGetPref(4, slot));
                assertEquals(2, HeliumCore.uiGetPref(27, slot));
                int act = HeliumCore.uiPollAction(slot);
                assertEquals(20, act >>> 16); assertEquals(1, act & 0xFFFF);
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot));
                HeliumCore.uiOpenSettings(0, slot);
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot));
                HeliumCore.uiOpenSettings(1, slot);
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, inTop, inBot, slot));
                List<OtaBannerOverlapTest.Hit> setTab1 = hitsFor(slot);
                int navFloor = 0;
                for (OtaBannerOverlapTest.Hit hh : setTab1) if (hh.kind == 32 && hh.y + hh.h > navFloor) navFloor = hh.y + hh.h;
                for (OtaBannerOverlapTest.Hit hh : setTab1) if (hh.kind == 33) assertTrue(hh.y >= navFloor);
            }
        }
    }
    @Test public void allNineCanonicalLayoutsHavePairwiseDistinctGeometry() throws Exception {
        assertTrue(HeliumCore.available);
        ensureHostFont();
        int slot = 4, w = 1280, h = 720;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        List<TileLayout> choices = TileLayout.CHOICES;
        assertEquals(9, choices.size());
        Set<String> labels = new HashSet<>();
        for (TileLayout tl : choices) labels.add(tl.label);
        assertEquals(9, labels.size());
        Map<TileLayout, Integer> idFor = new HashMap<>();
        idFor.put(TileLayout.TWIN_CHRONO, 0); idFor.put(TileLayout.SOLAR_ORBIT, 1); idFor.put(TileLayout.HORIZON_DIALS, 3);
        idFor.put(TileLayout.STACKED, 7); idFor.put(TileLayout.SPLIT_50, 8); idFor.put(TileLayout.MAP_ONLY, 9);
        idFor.put(TileLayout.DRUM_3D, 10); idFor.put(TileLayout.MAP_FOCUS, 11); idFor.put(TileLayout.MEDIA_FOCUS, 12);
        List<int[]> rects = new ArrayList<>();
        List<String> shapes = new ArrayList<>();
        for (TileLayout tl : choices) {
            HeliumCore.uiInitHeadless(0, idFor.get(tl), 1, true, slot);
            assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
            shapes.add(tl.mapShape);
            rects.add(new int[] { HeliumCore.uiGetPref(12, slot), HeliumCore.uiGetPref(13, slot), HeliumCore.uiGetPref(14, slot), HeliumCore.uiGetPref(15, slot), HeliumCore.uiGetPref(16, slot), HeliumCore.uiGetPref(17, slot), HeliumCore.uiGetPref(18, slot), HeliumCore.uiGetPref(19, slot) });
        }
        for (int i = 0; i < rects.size(); i++) {
            for (int j = i + 1; j < rects.size(); j++) {
                int maxDelta = 0;
                for (int k = 0; k < 8; k++) maxDelta = Math.max(maxDelta, Math.abs(rects.get(i)[k] - rects.get(j)[k]));
                assertTrue(!shapes.get(i).equals(shapes.get(j)) || maxDelta >= 80);
            }
        }
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
    @Test public void tileStatusTwoActionPillsComplyAtSmallestScreenAndMaxTextScale() throws Exception {
        assertTrue(HeliumCore.available);
        ensureHostFont();
        int slot = 5;
        int[][] dims = { { 400, 800 }, { 800, 480 }, { 1280, 720 } };
        float[] scales = { 1.0f, 1.35f };
        for (int[] d : dims) {
            int w = d[0], h = d[1];
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
            for (float fs : scales) {
                HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
                HeliumCore.uiSetFontScale(fs, slot);
                HeliumCore.uiSetText(5, "Spotify\tMusic & Audio\t1\n", slot);
                HeliumCore.uiSetText(10, "Spotify is not installed on this device.\tINSTALL APP\tAPPS", slot);
                HeliumCore.uiOpenTile(0, slot);
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
                OtaBannerOverlapTest.Hit b1 = null, b2 = null;
                for (OtaBannerOverlapTest.Hit hh : hitsFor(slot)) {
                    if (hh.kind == 37 && b1 == null) b1 = hh;
                    if (hh.kind == 10 && hh.arg == 1 && b1 != null && hh.y > b1.y) b2 = hh;
                }
                assertNotNull(b1); assertNotNull(b2);
                assertTrue(!b1.intersects(b2));
                assertTrue(b1.x >= 0 && b1.y >= 0 && b1.x + b1.w <= w && b1.y + b1.h <= h && b1.h >= 38);
                assertTrue(b2.x >= 0 && b2.y >= 0 && b2.x + b2.w <= w && b2.y + b2.h <= h && b2.h >= 38);
            }
        }
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
}
