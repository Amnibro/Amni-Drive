package com.amni.drive.helium
/**
 * Finds the front face of the native 3D drum inside a rendered frame so the Compose content window can sit exactly on it.
 * The face is a rounded rectangle with a 2px accent border; its straight edges are long runs of accent-coloured pixels,
 * which no other element of the frame has. Pure (IntArray ARGB in, fractions out) so it is unit-testable off-device.
 */
object DrumFace {
    /** Face rectangle as fractions (0..1) of the frame. */
    data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }
    private fun near(px: Int, r: Int, g: Int, b: Int, tol: Int): Boolean =
        Math.abs(((px shr 16) and 0xFF) - r) + Math.abs(((px shr 8) and 0xFF) - g) + Math.abs((px and 0xFF) - b) < tol
    fun find(px: IntArray, w: Int, h: Int, accentArgb: Int, tol: Int = 110): Rect? {
        if (w < 64 || h < 64 || px.size < w * h) return null
        val r = (accentArgb shr 16) and 0xFF; val g = (accentArgb shr 8) and 0xFF; val b = accentArgb and 0xFF
        var top = -1; var bottom = -1
        val rowMin = (w * 0.3f).toInt()
        var x0 = Int.MAX_VALUE; var x1 = -1
        for (y in 0 until h) {
            var run = 0; var best = 0; var bestEnd = 0
            for (x in 0 until w) { if (near(px[y * w + x], r, g, b, tol)) { run++; if (run > best) { best = run; bestEnd = x } } else run = 0 }
            if (best > rowMin) { if (top < 0) top = y; bottom = y; x0 = minOf(x0, bestEnd - best + 1); x1 = maxOf(x1, bestEnd) }
        }
        if (top < 0 || bottom - top < h * 0.2f) return null
        // the straight runs stop where the corners start; the vertical edges give the true left/right
        var left = -1; var right = -1
        val colMin = (h * 0.2f).toInt()
        for (x in 0 until w) {
            var run = 0; var best = 0
            for (y in 0 until h) { if (near(px[y * w + x], r, g, b, tol)) { run++; if (run > best) best = run } else run = 0 }
            if (best > colMin) { if (left < 0) left = x; right = x }
        }
        if (left < 0 || right - left < w * 0.2f) { left = x0; right = x1 }
        return Rect(left.toFloat() / w, top.toFloat() / h, (right + 1).toFloat() / w, (bottom + 1).toFloat() / h)
    }
}
