package com.amni.drive.diag;
import com.amni.drive.gate.AppCategory;
import com.amni.drive.gate.DriveState;
import com.amni.drive.gate.GateInput;
import com.amni.drive.gate.GateManager;
import com.amni.drive.gate.GatePolicy;
import com.amni.drive.map.GeoMath;
import com.amni.drive.wire.AaPb;
import org.junit.Test;
public final class JavaVsHeliumBenchTest {
    private static double chLum(int c) {
        double s = (c & 0xFF) / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }
    private static double lum(int col) { return 0.2126 * chLum(col >>> 16) + 0.7152 * chLum(col >>> 8) + 0.0722 * chLum(col); }
    private static double contrast(int a, int b) {
        double la = lum(a), lb = lum(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }
    private static int legible(int fg, int bg, double minR) {
        if (contrast(fg, bg) >= minR) return fg;
        int pole = lum(bg) < 0.25 ? 0xFFFFFFFF : 0xFF000000;
        for (int step = 1; step <= 16; step++) {
            double t = step / 16.0;
            int r = (int) (((fg >>> 16) & 0xFF) * (1.0 - t) + ((pole >>> 16) & 0xFF) * t);
            int g = (int) (((fg >>> 8) & 0xFF) * (1.0 - t) + ((pole >>> 8) & 0xFF) * t);
            int b = (int) ((fg & 0xFF) * (1.0 - t) + (pole & 0xFF) * t);
            int cand = (0xFF << 24) | (r << 16) | (g << 8) | b;
            if (contrast(cand, bg) >= minR) return cand;
        }
        return pole;
    }
    private static long decodePbTwoFields(byte[] data) {
        int off = 0;
        long acc = 0L;
        while (off < data.length) {
            long tag = 0L; int sh = 0;
            while (off < data.length) { int b = data[off++] & 0xFF; tag |= (long) (b & 0x7F) << sh; if ((b & 0x80) == 0) break; sh += 7; }
            int wt = (int) (tag & 7L);
            if (wt == 0) {
                long v = 0L; int vs = 0;
                while (off < data.length) { int b = data[off++] & 0xFF; v |= (long) (b & 0x7F) << vs; if ((b & 0x80) == 0) break; vs += 7; }
                acc += v;
            } else if (wt == 2) {
                int len = 0, ls = 0;
                while (off < data.length) { int b = data[off++] & 0xFF; len |= (b & 0x7F) << ls; if ((b & 0x80) == 0) break; ls += 7; }
                acc += len;
                off += len;
            } else break;
        }
        return acc;
    }
    private static int layoutPods(float w, float h, int layoutId) {
        float dockW = Math.max(74f, Math.min(w * 0.12f, 92f)), sw = w - dockW - 36f, sh = h - 28f, d = Math.min(sh * 0.97f, sw * 0.56f);
        return layoutId == 0 ? (d > 0f ? 4 : 2) : layoutId == 1 ? (d > 0f ? 5 : 2) : layoutId == 4 ? 4 : 3;
    }
    @Test public void runHeliumBenchmarks() {
        String sampleLine = "2026-11-27 user anthony@amni-scient.com token=sk_live_987654321 ip 192.168.1.42 loc 40.7128, -74.0060 call 555-867-5309";
        for (int i = 0; i < 200; i++) LogScrubber.scrub(sampleLine);
        long t0 = System.nanoTime(), sum = 0L;
        for (int i = 0; i < 10_000; i++) sum += LogScrubber.scrub(sampleLine).length();
        System.out.printf("HE_BENCH scrub 10000 %.2f %d%n", (System.nanoTime() - t0) / 1_000_000.0, sum);
        AppCategory[] cats = AppCategory.values();
        GatePolicy pol = GatePolicy.GATED;
        for (int i = 0; i < 10_000; i++) { GeoMath.haversineM(40.7128, -74.0060, 40.7580, -73.9855); GateManager.decide(new GateInput(cats[i % cats.length], pol, DriveState.MOVING, true, false)); }
        t0 = System.nanoTime(); sum = 0L;
        for (int i = 0; i < 1_000_000; i++) {
            double d = (i & 1023) * 0.0001;
            double dist = GeoMath.haversineM(40.7128 + d, -74.0060, 40.7580, -73.9855 - d);
            long dec = GateManager.decide(new GateInput(cats[i % cats.length], pol, DriveState.MOVING, true, false)).allow ? 0L : 1L;
            sum += (long) dist + dec;
        }
        System.out.printf("HE_BENCH geo_gate 1000000 %.2f %d%n", (System.nanoTime() - t0) / 1_000_000.0, sum);
        byte[] pbPayload = AaPb.cat(AaPb.u32(1, 300), AaPb.str(2, "amni-drive-audio"));
        byte[] rawHdr = { 3, 1, 0, 16, 0, 0, 0, 32 };
        for (int i = 0; i < 10_000; i++) decodePbTwoFields(pbPayload);
        t0 = System.nanoTime(); sum = 0L;
        for (int i = 0; i < 500_000; i++) sum += ((rawHdr[1] & 3) == 1 ? 8L : 4L) + decodePbTwoFields(pbPayload);
        System.out.printf("HE_BENCH aap_codec 500000 %.2f %d%n", (System.nanoTime() - t0) / 1_000_000.0, sum);
        for (int i = 0; i < 2_000; i++) { legible(0xFF00FF9D, 0xFF181818, 5.2); layoutPods(1280f, 720f, i % 11); }
        t0 = System.nanoTime(); sum = 0L;
        for (int i = 0; i < 100_000; i++) {
            int acc = legible(0xFF00FF9D, 0xFF181818, 5.2), soft = legible(0xFFC5D0DC, 0xFF181818, 7.0), dim = legible(0xFF93A3B5, 0xFF181818, 4.5);
            sum += (acc & 0xFF) + (soft & 0xFF) + (dim & 0xFF) + layoutPods(1280f, 720f, i % 11);
        }
        System.out.printf("HE_BENCH layout_aaa 100000 %.2f %d%n", (System.nanoTime() - t0) / 1_000_000.0, sum);
    }
}
