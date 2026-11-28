package com.amni.drive.helium
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
class DrumPhysicsTest {
    private fun run(d: DrumPhysics, maxSec: Float = 3f): Float {
        var t = 0f
        while (d.step(1f / 60f) && t < maxSec) t += 1f / 60f
        return t
    }
    @Test fun slowReleaseSnapsToNearestSlot() {
        val d = DrumPhysics()
        d.dragStart(); d.dragBy(30f); d.release(0f)
        run(d)
        assertEquals(46f, d.angle, 0.01f)
        assertEquals(1, d.active)
        assertTrue(d.settled)
    }
    @Test fun smallDragReturnsToStart() {
        val d = DrumPhysics()
        d.dragStart(); d.dragBy(9f); d.release(0f)
        run(d)
        assertEquals(0f, d.angle, 0.01f)
    }
    @Test fun flingCarriesToTheNextSlotInDragDirection() {
        val d = DrumPhysics()
        d.dragStart(); d.dragBy(8f); d.release(260f)
        run(d)
        assertEquals(1, d.active)
        val e = DrumPhysics()
        e.dragStart(); e.dragBy(-8f); e.release(-260f)
        run(e)
        assertEquals(3, e.active)
        assertTrue(e.angle < 0f)
    }
    @Test fun hardFlingIsCappedAtTwoSlots() {
        val d = DrumPhysics()
        d.dragStart(); d.dragBy(5f); d.release(5000f)
        run(d)
        assertEquals(2 * DrumPhysics.STEP, d.angle, 0.01f)
    }
    @Test fun neverOvershootsTheTarget() {
        val d = DrumPhysics()
        d.dragStart(); d.dragBy(20f); d.release(0f)
        var max = d.angle
        var guard = 0
        while (d.step(1f / 60f) && guard++ < 400) max = maxOf(max, d.angle)
        assertTrue("overshot to $max", max <= DrumPhysics.STEP + 0.6f)
    }
    @Test fun settlesWithinAHalfSecondAndStopsAnimating() {
        val d = DrumPhysics()
        d.dragStart(); d.dragBy(25f); d.release(100f)
        val t = run(d)
        assertTrue("took $t s", t < 0.9f)
        assertFalse(d.step(1f / 60f))
    }
    @Test fun stableWithLongFrames() {
        val d = DrumPhysics()
        d.dragStart(); d.dragBy(33f); d.release(700f)
        var n = 0
        while (d.step(0.2f) && n++ < 100) { assertTrue(abs(d.angle) < 400f) }
        assertEquals(0f, ((d.angle / DrumPhysics.STEP) - Math.round(d.angle / DrumPhysics.STEP)), 0.01f)
    }
    @Test fun snapToTakesTheShortWayRound() {
        val d = DrumPhysics()
        d.snapTo(3)
        run(d)
        assertEquals(-DrumPhysics.STEP, d.angle, 0.01f)
        assertEquals(3, d.active)
    }
    @Test fun slotMappingWrapsBothWays() {
        assertEquals(0, DrumPhysics.slotOf(0f))
        assertEquals(3, DrumPhysics.slotOf(-46f))
        assertEquals(0, DrumPhysics.slotOf(184f))
        assertEquals(1, DrumPhysics.slotOf(-138f))
    }
    @Test fun angleStaysBoundedAfterManyLaps() {
        val d = DrumPhysics()
        repeat(40) { d.dragStart(); d.dragBy(PERIOD_STEP); d.release(0f); run(d) }
        assertTrue(abs(d.angle) < DrumPhysics.PERIOD * 3)
    }
    private val PERIOD_STEP = 150f
}
