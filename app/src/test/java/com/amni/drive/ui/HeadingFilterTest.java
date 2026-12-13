package com.amni.drive.ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
public final class HeadingFilterTest {
    private static int flips(List<Float> out) {
        int c = 0;
        for (int i = 1; i < out.size(); i++) if (Math.abs(HeadingFilter.delta(out.get(i - 1), out.get(i))) > 47f) c++;
        return c;
    }
    @Test public void noisyCruiseAcrossNorthNeverFlips() {
        HeadingFilter f = new HeadingFilter();
        Random r = new Random(7L);
        List<Float> out = new ArrayList<>();
        for (int i = 0; i < 700; i++) { Float v = f.update(HeadingFilter.norm(357f + r.nextFloat() * 27f - 13.5f), 13f + r.nextFloat(), 180f); if (v != null) out.add(v); }
        assertEquals(0, flips(out));
        for (int i = 17; i < out.size(); i++) assertTrue(Math.abs(HeadingFilter.delta(out.get(i), 357f)) < 17f);
    }
    @Test public void stopAndCrawlHoldsLastHeading() {
        HeadingFilter f = new HeadingFilter();
        Random r = new Random(77L);
        for (int i = 0; i < 37; i++) f.update(90f + r.nextFloat() * 7f, 15f, null);
        f.update(93f, 0f, null);
        List<Float> out = new ArrayList<>();
        for (int i = 0; i < 300; i++) { Float v = f.update(r.nextFloat() * 360f, r.nextFloat() * 2.4f, r.nextFloat() * 360f); if (v != null) out.add(v); }
        assertEquals(0, flips(out));
        for (float v : out) assertTrue(Math.abs(HeadingFilter.delta(v, 93f)) < 7f);
    }
    @Test public void thresholdChatterDoesNotSwapSources() {
        HeadingFilter f = new HeadingFilter();
        Random r = new Random(17L);
        for (int i = 0; i < 37; i++) f.update(270f, 10f, null);
        List<Float> out = new ArrayList<>();
        for (int i = 0; i < 400; i++) { Float v = f.update(HeadingFilter.norm(270f + r.nextFloat() * 20f - 10f), 1.4f + r.nextFloat() * 1.7f, 90f); if (v != null) out.add(v); }
        assertEquals(0, flips(out));
        for (float v : out) assertTrue(Math.abs(HeadingFilter.delta(v, 270f)) < 17f);
    }
    @Test public void realTurnIsFollowed() {
        HeadingFilter f = new HeadingFilter();
        for (int i = 0; i < 17; i++) f.update(0f, 13f, null);
        for (int i = 0; i < 17; i++) f.update(90f, 13f, null);
        assertTrue(Math.abs(HeadingFilter.delta(f.held, 90f)) < 7f);
    }
}
