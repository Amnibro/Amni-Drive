package com.amni.drive.helium
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
/**
 * Pure physics for the 3D Dash Roller. Angle is in drum degrees: one app slot is [STEP] degrees, four slots make a full turn of [PERIOD].
 * Dragging maps finger travel to angle 1:1 (drag up = roll forward). On release the real finger velocity is projected through
 * friction to choose which slot to land on, then a critically-damped spring settles on it with no overshoot.
 */
class DrumPhysics(var angle: Float = 0f) {
    var vel = 0f
        private set
    var dragging = false
        private set
    private var target = 0f
    val active: Int get() = slotOf(angle)
    val settled: Boolean get() = !dragging && abs(vel) < 0.5f && abs(target - angle) < 0.15f
    fun dragStart() { dragging = true; vel = 0f }
    /** [deg] is the angle change for this move event. */
    fun dragBy(deg: Float) { angle += deg }
    /** [velDegPerS] is the angle velocity from a velocity tracker at lift-off. */
    fun release(velDegPerS: Float) {
        dragging = false
        val v = velDegPerS.coerceIn(-MAX_FLING, MAX_FLING)
        val reach = v / FRICTION
        val raw = ((angle + reach) / STEP).roundToInt()
        val here = (angle / STEP).roundToInt()
        val slot = raw.coerceIn(here - MAX_SLOTS_PER_FLING, here + MAX_SLOTS_PER_FLING)
        target = slot * STEP
        vel = v
    }
    fun snapTo(slot: Int, animate: Boolean = true) {
        dragging = false
        val nearest = Math.round(angle / STEP)
        val cur = ((nearest % SLOTS) + SLOTS) % SLOTS
        var d = slot - cur
        if (d > SLOTS / 2) d -= SLOTS
        if (d < -SLOTS / 2) d += SLOTS
        target = (nearest + d) * STEP
        if (!animate) { angle = target; vel = 0f }
    }
    /** Advances by [dt] seconds. Returns true while something is still moving. */
    fun step(dt: Float): Boolean {
        if (dragging) return true
        if (settled) { angle = target; vel = 0f; normalize(); return false }
        var left = dt.coerceIn(0.0005f, 0.064f)
        while (left > 0f) {
            val h = min(left, SUB)
            val acc = (target - angle) * K - vel * C
            vel += acc * h
            angle += vel * h
            left -= h
        }
        if (abs(target - angle) < 0.05f && abs(vel) < 0.5f) { angle = target; vel = 0f }
        normalize()
        return !settled
    }
    private fun normalize() {
        if (abs(angle) > PERIOD * 2) { val k = Math.floor((angle / PERIOD).toDouble()).toFloat() * PERIOD; angle -= k; target -= k }
    }
    companion object {
        const val STEP = 46f
        const val SLOTS = 4
        const val PERIOD = STEP * SLOTS
        const val MAX_SLOTS_PER_FLING = 2
        const val MAX_FLING = 900f
        const val FRICTION = 5.2f
        private const val K = 190f
        private val C = 2f * kotlin.math.sqrt(190f)
        private const val SUB = 1f / 240f
        fun slotOf(angle: Float): Int = ((Math.round(angle / STEP) % SLOTS) + SLOTS) % SLOTS
        /** Degrees of roll for a drag of [dy] px across a drum viewport of [h] px. Finger travel across ~85% of the height spans one full slot ring quarter. */
        fun degPerPx(h: Float): Float = PERIOD / max(h * 1.6f, 320f)
    }
}
