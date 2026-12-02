package com.amni.drive.helium
object HeliumLive {
    private val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    fun compass(bearing: Float): String {
        val idx = HeliumCore.cardinalIdx(bearing) ?: (((((bearing % 360f) + 360f) % 360f) / 45f + 0.5f).toInt() % 8)
        return dirs[idx.coerceIn(0, 7)]
    }
    fun navLine(hasFix: Boolean, bearing: Float?, mph: Int?): String = when {
        !hasFix -> "No GPS fix yet"
        bearing != null && mph != null -> "HEADING ${compass(bearing)} · $mph MPH"
        bearing != null -> "HEADING ${compass(bearing)}"
        else -> "GPS fix · not moving"
    }
}
