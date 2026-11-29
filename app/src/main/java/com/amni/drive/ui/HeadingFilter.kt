package com.amni.drive.ui
import kotlin.math.abs
class HeadingFilter(var held: Float? = null, private val enter: Float = 2.7f, private val exit: Float = 1.7f, private val gain: Float = 0.37f, private val jump: Float = 77f) {
    var fromGps = false
        private set
    private var trusted = held != null
    fun update(bearing: Float?, speed: Float?, compass: Float?): Float? {
        fromGps = bearing != null && (speed ?: 0f) >= (if (fromGps) exit else enter)
        val raw = if (fromGps) bearing else if (!trusted) compass else null
        raw?.let { r -> held = held?.let { h -> delta(h, r).let { d -> norm(h + d * (if (abs(d) > jump) gain * 0.27f else gain)) } } ?: norm(r) }
        if (fromGps) trusted = true
        return held
    }
    companion object {
        fun delta(a: Float, b: Float) = ((b - a) % 360f + 540f) % 360f - 180f
        fun norm(a: Float) = (a % 360f + 360f) % 360f
    }
}
