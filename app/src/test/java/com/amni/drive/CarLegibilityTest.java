package com.amni.drive;
import com.amni.drive.helium.HeliumCore;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
public final class CarLegibilityTest {
    private static final float[][] DISPLAYS = { { 800f, 480f }, { 1280f, 720f }, { 1920f, 720f }, { 1920f, 1080f } };
    private static byte[] snapshot(ByteBuffer buf, int w, int h) {
        byte[] bytes = new byte[w * h * 4];
        buf.rewind(); buf.get(bytes); buf.rewind();
        return bytes;
    }
    @Test public void mediaTextGrowsWithTextSizeOnEveryDisplay() {
        assertTrue(HeliumCore.available);
        int[] slots = { 1, 4 };
        for (float[] d : DISPLAYS) {
            float w = d[0], h = d[1];
            for (int slot : slots) {
                float base = HeliumCore.typeMetric(w, h, 1.0f, slot);
                float big = HeliumCore.typeMetric(w, h, 1.35f, slot);
                assertTrue("slot " + slot + " " + w + "x" + h + ": " + base + " -> " + big, big > base * 1.2f);
            }
            assertTrue(HeliumCore.typeMetric(w, h, 1.0f, 4) >= 16f);
            assertTrue(HeliumCore.typeMetric(w, h, 1.0f, 1) >= 22f);
        }
    }
    @Test public void nowPlayingTextStaysInsideTheMediaPodForEveryLayout() throws Exception {
        assertTrue(HeliumCore.available);
        File fontFile = new File("src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf");
        if (!fontFile.exists()) fontFile = new File("app/src/main/assets/fonts/AtkinsonHyperlegible-Bold.ttf");
        Method fontMethod = HeliumCore.class.getDeclaredMethod("nativeLoadFont", byte[].class);
        fontMethod.setAccessible(true);
        assertEquals(1, fontMethod.invoke(null, (Object) Files.readAllBytes(fontFile.toPath())));
        File out = new File(System.getProperty("legibility.out", "build/legibility"));
        out.mkdirs();
        int w = 1920, h = 1080;
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4);
        HeliumCore.uiSetTelemetry(34, 55, true, true, true, false, false);
        HeliumCore.uiSetLive(300, 90, true, true);
        float[] scales = { 1.0f, 1.35f };
        String[] titles = { "", "Midnight City" };
        for (float scale : scales) {
            HeliumCore.uiSetFontScale(scale);
            for (int layout = 0; layout <= 12; layout++) {
                HeliumCore.uiSetPrefs(0, layout, 1);
                for (String title : titles) {
                    HeliumCore.uiSetText(1, title);
                    HeliumCore.uiSetText(2, title.isEmpty() ? "" : "M83");
                    HeliumCore.uiSetText(3, title.isEmpty() ? "" : "Fake Tunes");
                    HeliumCore.uiSetText(13, title.isEmpty() ? "" : "Hurry Up, We're Dreaming");
                    assertEquals(w * h * 4, HeliumCore.uiRender(buf, w, h));
                }
                byte[] withText = snapshot(buf, w, h);
                int mx = HeliumCore.uiGetPref(16), my = HeliumCore.uiGetPref(17), mw = HeliumCore.uiGetPref(18), mh = HeliumCore.uiGetPref(19);
                HeliumCore.uiSetText(1, ""); HeliumCore.uiSetText(2, ""); HeliumCore.uiSetText(3, ""); HeliumCore.uiSetText(13, "");
                HeliumCore.uiRender(buf, w, h);
                byte[] bare = snapshot(buf, w, h);
                int minX = w, minY = h, maxX = -1, maxY = -1;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int p = (y * w + x) * 4;
                        if (withText[p] != bare[p] || withText[p + 1] != bare[p + 1] || withText[p + 2] != bare[p + 2] || withText[p + 3] != bare[p + 3]) {
                            if (x < minX) minX = x;
                            if (y < minY) minY = y;
                            if (x > maxX) maxX = x;
                            if (y > maxY) maxY = y;
                        }
                    }
                }
                try (FileOutputStream fos = new FileOutputStream(new File(out, "layout" + layout + "_x" + (int) (scale * 100) + ".rgba"))) { fos.write(withText); }
                if (mw > 0 && maxX >= 0) {
                    assertTrue("layout " + layout + " x" + scale + " left: " + minX + " < " + mx, minX >= mx - 8);
                    assertTrue("layout " + layout + " x" + scale + " top: " + minY + " < " + my, minY >= my - 8);
                    assertTrue("layout " + layout + " x" + scale + " right: " + maxX + " > " + (mx + mw), maxX <= mx + mw + 8);
                    assertTrue("layout " + layout + " x" + scale + " bottom: " + maxY + " > " + (my + mh), maxY <= my + mh + 8);
                }
            }
        }
    }
}
