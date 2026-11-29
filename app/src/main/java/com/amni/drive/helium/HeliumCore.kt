package com.amni.drive.helium
import android.content.Context
import android.graphics.Bitmap
import java.nio.ByteBuffer
object HeliumCore {
    val available: Boolean = runCatching {
        System.loadLibrary("amni_drive_he")
        true
    }.getOrDefault(false)
    private val renderLock = Any()
    @Volatile private var fontLoaded = false
    fun ensureFontLoaded(ctx: Context): Boolean = synchronized(renderLock) {
        if (!available) return false
        if (fontLoaded) return true
        return runCatching {
            val bytes = ctx.assets.open("fonts/AtkinsonHyperlegible-Bold.ttf").use { it.readBytes() }
            val ok = nativeLoadFont(bytes) != 0
            if (ok) fontLoaded = true
            ok
        }.getOrDefault(false)
    }
    fun resolveGate(driveState: Int, gateEnabled: Boolean, passengerConfirmed: Boolean, category: Int): Int? =
        if (!available) null else runCatching {
            nativeGate(driveState, if (gateEnabled) 1 else 0, if (passengerConfirmed) 1 else 0, category)
        }.getOrNull()
    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double? =
        if (!available) null else runCatching { nativeHaversine(lat1, lon1, lat2, lon2) }.getOrNull()
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float? =
        if (!available) null else runCatching { nativeBearing(lat1, lon1, lat2, lon2) }.getOrNull()
    fun paletteColor(presetIdx: Int, slot: Int, customAccent: Int = 0, highContrast: Boolean = false): Int? =
        if (!available) null else runCatching { nativePaletteColor(presetIdx, slot, customAccent, if (highContrast) 1 else 0) }.getOrNull()
    fun palette(presetIdx: Int, customAccent: Int, highContrast: Boolean): IntArray? = if (!available) null else runCatching { IntArray(14) { nativePaletteColor(presetIdx, it, customAccent, if (highContrast) 1 else 0) } }.getOrNull()
    private val textCache = java.util.concurrent.ConcurrentHashMap<Long, Float>()
    fun textDp(sp: Float, userScale: Float): Float? = if (!available) null else textCache.getOrPut((sp.toRawBits().toLong() shl 32) or (userScale.toRawBits().toLong() and 0xFFFFFFFFL)) { runCatching { nativeTextDp(sp, userScale) }.getOrDefault(sp) }
    fun typeMetric(screenW: Float, screenH: Float, userScale: Float, slot: Int): Float? =
        if (!available) null else runCatching { nativeTypeMetric(screenW, screenH, userScale, slot) }.getOrNull()
    fun validateCockpit(screenW: Float, screenH: Float, userScale: Float, layoutId: Int, dockMode: Int, swap: Boolean): Int? =
        if (!available) null else runCatching { nativeCockpitValid(screenW, screenH, userScale, layoutId, dockMode, if (swap) 1 else 0) }.getOrNull()
    fun scrubText(raw: String): String? =
        if (!available) null else runCatching {
            val out = nativeScrub(raw.toByteArray(Charsets.UTF_8)) ?: return null
            String(out, Charsets.UTF_8)
        }.getOrNull()
    fun renderCockpitRgba(outDirect: ByteBuffer, w: Int, h: Int, presetIdx: Int, layoutId: Int, dockMode: Int, speedMph: Int, tempF: Int, activeBtn: Int, rollDeg: Float = 0f): Int = synchronized(renderLock) {
        if (!available || !outDirect.isDirect) 0 else runCatching {
            nativeRenderRgba(outDirect, w, h, presetIdx, layoutId, dockMode, speedMph, tempF, activeBtn, rollDeg)
        }.getOrDefault(0)
    }
    fun renderCockpitBitmap(ctx: Context, w: Int, h: Int, presetIdx: Int, layoutId: Int, dockMode: Int, speedMph: Int = 64, tempF: Int = 72, activeBtn: Int = 0, rollDeg: Float = 0f): Bitmap? {
        if (!available || w <= 0 || h <= 0) return null
        ensureFontLoaded(ctx)
        val buf = ByteBuffer.allocateDirect(w * h * 4)
        val n = renderCockpitRgba(buf, w, h, presetIdx, layoutId, dockMode, speedMph, tempF, activeBtn, rollDeg)
        if (n < w * h * 4) return null
        buf.rewind()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(buf) }
    }
    data class DrumStepResult(val angleDeg: Float, val velDeg: Float, val activeIdx: Int)
    fun drumStep(angleDeg: Float, velDeg: Float, dt: Float, dragging: Boolean): DrumStepResult {
        if (available) {
            val out = FloatArray(2)
            val idx = runCatching { nativeDrumStep(angleDeg, velDeg, dt, if (dragging) 1 else 0, out) }.getOrNull()
            if (idx != null) return DrumStepResult(out[0], out[1], idx)
        }
        if (dragging) return DrumStepResult(angleDeg, velDeg, (((Math.round(angleDeg / 46f)) % 4) + 4) % 4)
        val clampedDt = dt.coerceIn(0.001f, 0.05f)
        val target = Math.round(angleDeg / 46f) * 46f
        val acc = (target - angleDeg) * 140f - velDeg * 21f
        var v = velDeg + acc * clampedDt
        var a = angleDeg + v * clampedDt
        if (kotlin.math.abs(target - a) < 0.08f && kotlin.math.abs(v) < 0.4f) { a = target; v = 0f }
        val idx = (((Math.round(a / 46f)) % 4) + 4) % 4
        return DrumStepResult(a, v, idx)
    }
    fun uiInit(ctx: Context, presetIdx: Int, layoutId: Int, dockMode: Int, onboarded: Boolean): Int = synchronized(renderLock) {
        if (!available) return 0
        ensureFontLoaded(ctx)
        return runCatching { nativeUiInit(presetIdx, layoutId, dockMode, if (onboarded) 1 else 0) }.getOrDefault(0)
    }
    fun uiSetInsets(top: Int, bottom: Int): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching { nativeUiSetInsets(top, bottom) }.getOrDefault(0)
    }
    fun uiSetTelemetry(speedMph: Int, tempF: Int, btOn: Boolean, playing: Boolean, mapOk: Boolean, wirelessOn: Boolean, otaAvail: Boolean): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching {
            nativeUiSetTelemetry(speedMph, tempF, if (btOn) 1 else 0, if (playing) 1 else 0, if (mapOk) 1 else 0, if (wirelessOn) 1 else 0, if (otaAvail) 1 else 0)
        }.getOrDefault(0)
    }
    fun uiSetText(slot: Int, text: String): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching { nativeUiSetText(slot, text.toByteArray(Charsets.UTF_8)) }.getOrDefault(0)
    }
    fun uiTouch(action: Int, x: Float, y: Float, w: Float, h: Float): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching { nativeUiTouch(action, x, y, w, h) }.getOrDefault(0)
    }
    fun uiTick(dt: Float): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching { nativeUiTick(dt) }.getOrDefault(0)
    }
    fun uiRender(outDirect: ByteBuffer, w: Int, h: Int): Int = synchronized(renderLock) {
        if (!available || !outDirect.isDirect) 0 else runCatching { nativeUiRender(outDirect, w, h) }.getOrDefault(0)
    }
    fun uiPollAction(): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching { nativeUiPollAction() }.getOrDefault(0)
    }
    fun uiSetPrefs(presetIdx: Int, layoutId: Int, dockMode: Int) { synchronized(renderLock) { if (available) runCatching { nativeUiSetPrefs(presetIdx, layoutId, dockMode) } } }
    fun uiGetPref(slot: Int): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching { nativeUiGetPref(slot) }.getOrDefault(0)
    }
    @JvmStatic private external fun nativeGate(ds: Int, on: Int, pass: Int, cat: Int): Int
    @JvmStatic private external fun nativeHaversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double
    @JvmStatic private external fun nativeBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float
    @JvmStatic private external fun nativePaletteColor(idx: Int, slot: Int, customAcc: Int, hc: Int): Int
    @JvmStatic private external fun nativeTextDp(sp: Float, userScale: Float): Float
    @JvmStatic private external fun nativeTypeMetric(w: Float, h: Float, s: Float, slot: Int): Float
    @JvmStatic private external fun nativeCockpitValid(w: Float, h: Float, s: Float, lid: Int, dock: Int, swap: Int): Int
    @JvmStatic private external fun nativeLoadFont(fontBytes: ByteArray): Int
    @JvmStatic private external fun nativeScrub(input: ByteArray): ByteArray?
    @JvmStatic private external fun nativeRenderRgba(outDirect: ByteBuffer, w: Int, h: Int, presetIdx: Int, layoutId: Int, dockMode: Int, speedMph: Int, tempF: Int, activeBtn: Int, rollDeg: Float): Int
    @JvmStatic private external fun nativeDrumStep(angleDeg: Float, velDeg: Float, dt: Float, dragging: Int, outState: FloatArray): Int
    @JvmStatic private external fun nativeUiInit(presetIdx: Int, layoutId: Int, dockMode: Int, onboarded: Int): Int
    @JvmStatic private external fun nativeUiSetInsets(top: Int, bottom: Int): Int
    @JvmStatic private external fun nativeUiSetTelemetry(speedMph: Int, tempF: Int, btOn: Int, playing: Int, mapOk: Int, wirelessOn: Int, otaAvail: Int): Int
    @JvmStatic private external fun nativeUiSetText(slot: Int, bytes: ByteArray): Int
    @JvmStatic private external fun nativeUiTouch(action: Int, x: Float, y: Float, w: Float, h: Float): Int
    @JvmStatic private external fun nativeUiTick(dt: Float): Int
    @JvmStatic private external fun nativeUiRender(outDirect: ByteBuffer, w: Int, h: Int): Int
    @JvmStatic private external fun nativeUiPollAction(): Int
    @JvmStatic private external fun nativeUiGetPref(slot: Int): Int
    @JvmStatic private external fun nativeUiSetPrefs(presetIdx: Int, layoutId: Int, dockMode: Int): Int
}
