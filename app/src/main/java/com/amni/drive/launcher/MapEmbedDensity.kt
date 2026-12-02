package com.amni.drive.launcher
import com.amni.drive.helium.HeliumCore
import kotlin.math.floor
object MapEmbedDensity {
    const val WIDE_DP = 600f
    const val CLEAR_DP = 624f
    const val MIN_SCALE = 0.7f
    fun overlaps(wPx: Int, hPx: Int, dpi: Int): Boolean {
        HeliumCore.mapEmbedOverlaps(wPx, hPx, dpi)?.let { return it }
        return wPx > 0 && hPx > 0 && dpi > 0 && wPx * 160f / dpi < WIDE_DP && hPx * 160f / dpi < CLEAR_DP
    }
    fun dpi(wPx: Int, hPx: Int, deviceDpi: Int): Int {
        HeliumCore.mapEmbedDpi(wPx, hPx, deviceDpi)?.let { return it }
        if (wPx <= 0 || hPx <= 0 || deviceDpi <= 0) return deviceDpi
        if (wPx * 160f / deviceDpi >= WIDE_DP || hPx * 160f / deviceDpi >= CLEAR_DP) return deviceDpi
        val floorDpi = deviceDpi * MIN_SCALE
        return listOf(floor(wPx * 160f / WIDE_DP).toInt(), floor(hPx * 160f / CLEAR_DP).toInt()).filter { it >= floorDpi }.maxOrNull() ?: deviceDpi
    }
}
