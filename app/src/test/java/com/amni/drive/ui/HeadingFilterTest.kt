package com.amni.drive.ui
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random
class HeadingFilterTest {
    private fun flips(out: List<Float>) = out.zipWithNext().count { (a, b) -> abs(HeadingFilter.delta(a, b)) > 47f }
    @Test fun noisyCruiseAcrossNorthNeverFlips() {
        val f = HeadingFilter(); val r = Random(7)
        val out = (0 until 700).mapNotNull { f.update(HeadingFilter.norm(357f + r.nextFloat() * 27f - 13.5f), 13f + r.nextFloat(), 180f) }
        assertTrue(flips(out) == 0)
        assertTrue(out.drop(17).all { abs(HeadingFilter.delta(it, 357f)) < 17f })
    }
    @Test fun stopAndCrawlHoldsLastHeading() {
        val f = HeadingFilter(); val r = Random(77)
        repeat(37) { f.update(90f + r.nextFloat() * 7f, 15f, null) }
        val out = (0 until 300).mapNotNull { f.update(r.nextFloat() * 360f, r.nextFloat() * 2.4f, r.nextFloat() * 360f) }
        assertTrue(flips(out) == 0)
        assertTrue(out.all { abs(HeadingFilter.delta(it, 93f)) < 7f })
    }
    @Test fun thresholdChatterDoesNotSwapSources() {
        val f = HeadingFilter(); val r = Random(17)
        repeat(37) { f.update(270f, 10f, null) }
        val out = (0 until 400).mapNotNull { f.update(HeadingFilter.norm(270f + r.nextFloat() * 20f - 10f), 1.4f + r.nextFloat() * 1.7f, 90f) }
        assertTrue(flips(out) == 0)
        assertTrue(out.all { abs(HeadingFilter.delta(it, 270f)) < 17f })
    }
    @Test fun realTurnIsFollowed() {
        val f = HeadingFilter()
        repeat(17) { f.update(0f, 13f, null) }
        repeat(17) { f.update(90f, 13f, null) }
        assertTrue(abs(HeadingFilter.delta(f.held!!, 90f)) < 7f)
    }
}
