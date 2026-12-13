package com.amni.drive;
import com.amni.drive.helium.HeliumCore;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertTrue;
public final class OtaBannerOverlapTest {
    public static final class Hit {
        public final int x, y, w, h, kind, arg;
        public Hit(int x, int y, int w, int h, int kind, int arg) { this.x = x; this.y = y; this.w = w; this.h = h; this.kind = kind; this.arg = arg; }
        public boolean intersects(Hit o) { return w > 0 && h > 0 && o.w > 0 && o.h > 0 && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h; }
        public boolean contains(Hit o) { return o.x >= x && o.y >= y && o.x + o.w <= x + w && o.y + o.h <= y + h; }
        @Override public String toString() { return "Hit(" + x + "," + y + "," + w + "," + h + ",k=" + kind + ",a=" + arg + ")"; }
    }
    private static List<Hit> hits() {
        int n = HeliumCore.uiGetPref(11);
        List<Hit> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int b = 100 + i * 6;
            out.add(new Hit(HeliumCore.uiGetPref(b), HeliumCore.uiGetPref(b + 1), HeliumCore.uiGetPref(b + 2), HeliumCore.uiGetPref(b + 3), HeliumCore.uiGetPref(b + 4), HeliumCore.uiGetPref(b + 5)));
        }
        return out;
    }
    private static Hit card(int x, int y, int w, int h) { return (w > 0 && h > 0) ? new Hit(x, y, w, h, -1, 0) : null; }
    @Test public void updateReadyDoesNotIntersectCardsOnEveryLayoutAndDisplay() throws Exception {
        assertTrue(HeliumCore.available);
        String[] names = { "car", "phone", "square", "wide" };
        int[][] dims = { { 1920, 1080 }, { 1080, 2340 }, { 1080, 1080 }, { 1920, 720 } };
        Map<String, ByteBuffer> bufCache = new HashMap<>();
        List<String> overlaps = new ArrayList<>(), missing = new ArrayList<>();
        File dir = new File("build/ota-check"); dir.mkdirs();
        for (int di = 0; di < names.length; di++) {
            String name = names[di]; int w = dims[di][0], h = dims[di][1];
            ByteBuffer buf = bufCache.computeIfAbsent(w + "x" + h, k -> ByteBuffer.allocateDirect(w * h * 4));
            for (int dock = 0; dock <= 2; dock++) {
                for (int layout = 0; layout <= 12; layout++) {
                    HeliumCore.uiInitHeadless(0, layout, dock, true, 0);
                    HeliumCore.uiSetPrefs(0, layout, dock);
                    HeliumCore.uiSetTelemetry(34, 55, true, true, true, false, true);
                    HeliumCore.uiSetLive(300, 90, true, true);
                    HeliumCore.uiSetFlags(false, false, 191, false, 0, 3);
                    HeliumCore.uiSetText(1, "Midnight City");
                    assertTrue(HeliumCore.uiRender(buf, w, h) == w * h * 4);
                    if (dock == 1 && ("car".equals(name) || "phone".equals(name) || "square".equals(name))) {
                        byte[] shot = new byte[w * h * 4];
                        buf.rewind(); buf.get(shot); buf.rewind();
                        try (FileOutputStream fos = new FileOutputStream(new File(dir, name + "_l" + layout + "_d" + dock + ".rgba"))) { fos.write(shot); }
                    }
                    List<Hit> all = hits();
                    Hit pill = null;
                    for (Hit hh : all) if (hh.kind == 28) pill = hh;
                    String tag = name + " " + w + "x" + h + " layout=" + layout + " dock=" + dock;
                    if (pill == null) missing.add(tag);
                    else {
                        if (pill.x < 0 || pill.y < 0 || pill.x + pill.w > w || pill.y + pill.h > h) overlaps.add(tag + " pill clipped " + pill);
                        List<Hit> cards = new ArrayList<>();
                        Hit c1 = card(HeliumCore.uiGetPref(12), HeliumCore.uiGetPref(13), HeliumCore.uiGetPref(14), HeliumCore.uiGetPref(15));
                        Hit c2 = card(HeliumCore.uiGetPref(16), HeliumCore.uiGetPref(17), HeliumCore.uiGetPref(18), HeliumCore.uiGetPref(19));
                        if (c1 != null) cards.add(c1);
                        if (c2 != null) cards.add(c2);
                        for (Hit hh : all) if (hh.kind != 28) cards.add(hh);
                        for (Hit c : cards) if (pill.intersects(c)) overlaps.add(tag + " pill=" + pill + " hits " + c);
                    }
                }
            }
        }
        assertTrue("missing OTA pill: " + missing, missing.isEmpty());
        assertTrue("OTA pill overlapped cards: " + overlaps, overlaps.isEmpty());
    }
}
