package com.amni.drive;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.helium.HeliumSettings;
import com.amni.drive.ui.DockButtons;
import com.amni.drive.ui.WebAppEntry;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
public final class DriveV31UpgradesTest {
    @BeforeClass public static void loadFont() throws Exception {
        assertTrue(HeliumCore.available);
        File fontFile = new File("src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf");
        if (!fontFile.exists()) fontFile = new File("app/src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf");
        Method m = HeliumCore.class.getDeclaredMethod("nativeLoadFont", byte[].class);
        m.setAccessible(true);
        assertEquals(1, m.invoke(null, (Object) Files.readAllBytes(fontFile.toPath())));
    }
    private static List<int[]> hits(int slot) {
        int n = HeliumCore.uiGetPref(11, slot);
        List<int[]> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int b = 100 + i * 6;
            int[] h = new int[6];
            for (int k = 0; k < 6; k++) h[k] = HeliumCore.uiGetPref(b + k, slot);
            out.add(h);
        }
        return out;
    }
    private static int[] findHit(int slot, int kind, int arg) {
        List<int[]> all = hits(slot);
        for (int i = all.size() - 1; i >= 0; i--) {
            int[] h = all.get(i);
            if (h[4] == kind && (arg == -999 || h[5] == arg)) return h;
        }
        return null;
    }
    private static void tap(int slot, int[] h, int w, int hgt) {
        float cx = h[0] + h[2] * 0.5f, cy = h[1] + h[3] * 0.5f;
        HeliumCore.uiTouch(0, cx, cy, w, hgt, slot);
        HeliumCore.uiTouch(2, cx, cy, w, hgt, slot);
    }
    @Test public void quickThemeDrawerWorksAndFitsEveryDisplayAndFontScale() {
        int slot = 5;
        int[][] dims = { { 400, 800 }, { 800, 480 }, { 1080, 2340 }, { 1080, 1080 }, { 1280, 720 }, { 1920, 720 }, { 1920, 1080 } };
        float[] scales = { 1.0f, 1.35f };
        HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), slot);
        for (int[] d : dims) {
            int w = d[0], h = d[1];
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
            for (float fs : scales) {
                HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
                HeliumCore.uiSetFlags(false, false, DockButtons.DEFAULT_MASK, false, 0, 0, slot);
                HeliumCore.uiSetFontScale(fs, slot);
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
                int[] themeBtn = findHit(slot, 57, -999);
                assertNotNull("THEME button missing on " + w + "x" + h + " scale=" + fs, themeBtn);
                assertTrue(themeBtn[0] >= 0 && themeBtn[1] >= 0 && themeBtn[0] + themeBtn[2] <= w && themeBtn[1] + themeBtn[3] <= h);
                tap(slot, themeBtn, w, h);
                assertEquals(1, HeliumCore.uiGetPref(28, slot));
                assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
                int swatches = 0;
                for (int[] z : hits(slot)) {
                    assertTrue("Quick Theme hit clipped on " + w + "x" + h + ": " + z[4], z[0] >= -2 && z[1] >= -2 && z[0] + z[2] <= w + 2 && z[1] + z[3] <= h + 2);
                    if (z[4] == 12) swatches++;
                }
                assertTrue("Quick Theme must render theme swatches on " + w + "x" + h, swatches >= 4);
                int[] dn = findHit(slot, 58, -999);
                int[] cyc = findHit(slot, 59, 1);
                assertNotNull("DAY/NIGHT toggle missing on " + w + "x" + h, dn);
                tap(slot, dn, w, h);
                assertEquals(25, HeliumCore.uiPollAction(slot) >>> 16);
                if (w > h) {
                    assertNotNull("Next theme cycle missing on " + w + "x" + h, cyc);
                    tap(slot, cyc, w, h);
                    assertEquals(12, HeliumCore.uiPollAction(slot) >>> 16);
                }
                int[] close = findHit(slot, 57, -1);
                assertNotNull(close);
                tap(slot, close, w, h);
                assertEquals(0, HeliumCore.uiGetPref(28, slot));
            }
        }
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
    @Test public void heliumKeyboardHandlesShiftCapsSymbolsDialpadMaskAndChips() {
        int w = 1280, h = 320;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        HeliumCore.kbdSetStyle(0, 0, false, 1.0f);
        HeliumCore.kbdReset(0, "", "Search...");
        assertEquals(w * h * 4, HeliumCore.kbdRender(buf, w, h));
        float numY = h * 0.37f, qwertyY = h * 0.50f, shiftY = h * 0.76f, bottomY = h * 0.90f, symRow1Y = h * 0.40f, symRow3Y = h * 0.74f;
        tapKbd(w * 0.06f, numY);
        assertEquals("1", HeliumCore.kbdGetText());
        tapKbd(w * 0.06f, qwertyY);
        assertEquals("1q", HeliumCore.kbdGetText());
        assertEquals(1, HeliumCore.kbdPollEvent());
        assertEquals("q", HeliumCore.kbdGetChunk());
        tapKbd(w * 0.06f, shiftY);
        assertEquals(w * h * 4, HeliumCore.kbdRender(buf, w, h));
        tapKbd(w * 0.06f, qwertyY);
        assertEquals("1qQ", HeliumCore.kbdGetText());
        assertEquals(w * h * 4, HeliumCore.kbdRender(buf, w, h));
        tapKbd(w * 0.06f, qwertyY);
        assertEquals("1qQq", HeliumCore.kbdGetText());
        tapKbd(w * 0.06f, shiftY);
        tapKbd(w * 0.06f, shiftY);
        assertEquals(w * h * 4, HeliumCore.kbdRender(buf, w, h));
        tapKbd(w * 0.06f, qwertyY);
        tapKbd(w * 0.06f, qwertyY);
        assertEquals("1qQqQQ", HeliumCore.kbdGetText());
        HeliumCore.kbdTouch(0, w * 0.94f, shiftY);
        assertTrue("Holding BKSP must report kbdPressedIsBksp", HeliumCore.kbdPressedIsBksp());
        HeliumCore.kbdTouch(2, w * 0.94f, shiftY);
        assertEquals("1qQqQ", HeliumCore.kbdGetText());
        assertEquals(2, HeliumCore.kbdPollEvent());
        HeliumCore.kbdBackspace();
        assertEquals("1qQq", HeliumCore.kbdGetText());
        tapKbd(w * 0.06f, bottomY);
        assertEquals(w * h * 4, HeliumCore.kbdRender(buf, w, h));
        tapKbd(w * 0.06f, symRow1Y);
        assertEquals("1qQq1", HeliumCore.kbdGetText());
        tapKbd(w * 0.06f, symRow3Y);
        assertEquals(w * h * 4, HeliumCore.kbdRender(buf, w, h));
        tapKbd(w * 0.06f, symRow1Y);
        assertEquals("1qQq1[", HeliumCore.kbdGetText());
        HeliumCore.kbdReset(3, "", "Phone number");
        assertEquals(w * h * 4, HeliumCore.kbdRender(buf, w, h));
        tapKbd(w * 0.20f, h * 0.34f);
        assertEquals("1", HeliumCore.kbdGetText());
    }
    private static void tapKbd(float x, float y) {
        HeliumCore.kbdTouch(0, x, y);
        HeliumCore.kbdTouch(2, x, y);
    }
    @Test public void carPhoneCallBannerVoiceOverlayAndVoiceIntentsWork() {
        assertEquals("5185550199", HeliumCore.phoneDigits("(518) 555-0199"));
        assertEquals("+18005550123", HeliumCore.phoneDigits("+1 800-555-0123"));
        assertEquals("(518) 555-0199", HeliumCore.phoneFormat("5185550199"));
        assertTrue(HeliumCore.contactScore("mom", "Mom Mobile") > 0);
        assertEquals(0, HeliumCore.contactScore("pizza", "Mom Mobile"));
        assertEquals(9, HeliumCore.voiceIntentKind("Call Mom"));
        assertEquals("Mom", HeliumCore.voiceIntentQuery("Call Mom"));
        assertEquals(10, HeliumCore.voiceIntentKind("Redial"));
        assertEquals(13, HeliumCore.voiceIntentKind("Answer call"));
        assertEquals(14, HeliumCore.voiceIntentKind("Hang up"));
        assertEquals(16, HeliumCore.voiceIntentKind("Switch theme to Neon"));
        assertEquals("Neon", HeliumCore.voiceIntentQuery("Switch theme to Neon"));
        assertEquals(15, HeliumCore.voiceIntentKind("Open Spotify"));
        assertEquals("Spotify", HeliumCore.voiceIntentQuery("Open Spotify"));
        assertEquals(17, HeliumCore.voiceIntentKind("Read messages"));
        assertEquals(18, HeliumCore.voiceIntentKind("Go home"));
        assertEquals(19, HeliumCore.voiceIntentKind("Open phone"));
        int slot = 5, w = 1280, h = 720;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
        HeliumCore.uiSetText(14, "H\tRECENTS\nB\tMom\t(518) 555-0199\tCALL\n", slot);
        HeliumCore.uiOpenPhone(0, slot);
        assertEquals(7, HeliumCore.uiGetPref(4, slot));
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] padTab = findHit(slot, 72, 2);
        assertNotNull("Phone Keypad tab missing", padTab);
        tap(slot, padTab, w, h);
        assertEquals(2, HeliumCore.uiGetPref(29, slot));
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] d5 = findHit(slot, 75, '5');
        int[] d1 = findHit(slot, 75, '1');
        int[] callBtn = findHit(slot, 77, -999);
        assertNotNull(d5); assertNotNull(d1); assertNotNull(callBtn);
        tap(slot, d5, w, h);
        tap(slot, d1, w, h);
        assertEquals("51", HeliumCore.uiGetDial(slot));
        tap(slot, callBtn, w, h);
        assertEquals(31, HeliumCore.uiPollAction(slot) >>> 16);
        HeliumCore.uiInitHeadless(0, 11, 1, true, slot);
        HeliumCore.uiSetText(16, "Mom", slot);
        HeliumCore.uiSetText(17, "INCOMING CALL", slot);
        HeliumCore.uiSetCall(1, false, false, 0, slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] ans = findHit(slot, 78, 1), dec = findHit(slot, 78, 2);
        assertNotNull("Incoming ANSWER hit missing", ans);
        assertNotNull("Incoming DECLINE hit missing", dec);
        tap(slot, ans, w, h);
        assertEquals(32, HeliumCore.uiPollAction(slot) >>> 16);
        HeliumCore.uiSetCall(2, true, true, 75, slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        assertNotNull("Active call MUTE hit missing", findHit(slot, 78, 3));
        assertNotNull("Active call SPKR hit missing", findHit(slot, 78, 4));
        assertNotNull("Active call END hit missing", findHit(slot, 78, 2));
        assertNotNull("Active call PAD hit missing", findHit(slot, 70, 2));
        HeliumCore.uiSetCall(0, false, false, 0, slot);
        HeliumCore.uiSetText(18, "Listening...", slot);
        HeliumCore.uiSetVoice(true, slot);
        assertEquals(w * h * 4, HeliumCore.uiRenderInset(buf, w, h, 0, 0, slot));
        int[] cancelVoice = findHit(slot, 79, -999);
        assertNotNull("Voice overlay CANCEL hit missing", cancelVoice);
        tap(slot, cancelVoice, w, h);
        assertEquals(33, HeliumCore.uiPollAction(slot) >>> 16);
        HeliumCore.uiSetVoice(false, slot);
        HeliumCore.uiInitHeadless(0, 11, 1, true, 0);
    }
    @Test public void nonScreenshareDrmRoutingAndStreamingCatalogWork() {
        assertEquals(17, WebAppEntry.CATALOG.size());
        assertEquals("netflix", WebAppEntry.matchDrmPackage("com.netflix.mediaclient").id);
        assertEquals("disney", WebAppEntry.matchDrmPackage("com.disney.disneyplus").id);
        assertEquals("max", WebAppEntry.matchDrmPackage("com.wbd.stream").id);
        assertEquals("hulu", WebAppEntry.matchDrmPackage("com.hulu.plus").id);
        assertEquals("prime", WebAppEntry.matchDrmPackage("com.amazon.avod.thirdpartyclient").id);
        assertEquals("appletv", WebAppEntry.matchDrmPackage("com.apple.atve.androidtv.appletv").id);
        assertEquals("peacock", WebAppEntry.matchDrmPackage("com.peacocktv.peacockandroid").id);
        assertEquals("paramount", WebAppEntry.matchDrmPackage("com.cbs.app").id);
        assertEquals("crunchyroll", WebAppEntry.matchDrmPackage("com.crunchyroll.crunchyroid").id);
        assertNull(WebAppEntry.matchDrmPackage("com.spotify.music"));
        assertNull(WebAppEntry.matchDrmPackage("com.google.android.apps.youtube.music"));
        assertEquals(0, HeliumCore.drmPlayMode(true, true, true, true));
        assertEquals(1, HeliumCore.drmPlayMode(false, true, true, true));
        assertEquals(2, HeliumCore.drmPlayMode(false, true, true, false));
        assertEquals(2, HeliumCore.tileOpenDecide(false, true, true, false, true, true));
        assertEquals(1, HeliumCore.tileOpenDecide(false, false, false, true, true, true));
        assertEquals(1, HeliumCore.tileOpenDecide(false, false, false, true, true, false));
        assertEquals(BuildConfig.APPLICATION_ID.endsWith(".drm"), BuildConfig.NON_SCREENSHARE_DRM);
    }
}
