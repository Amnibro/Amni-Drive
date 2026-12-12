package com.amni.drive.helium
import android.content.Context
import android.graphics.Bitmap
import com.amni.drive.diag.PerfCounters
import com.amni.drive.ui.AppFont
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
object HeliumCore {
    val available: Boolean = runCatching { System.loadLibrary("amni_drive_he"); true }.getOrElse {
        val src = listOf("build/helium-host/libamni_drive_he.so", "app/build/helium-host/libamni_drive_he.so").map(::File).firstOrNull { it.exists() }
        if (src == null) false
        else runCatching { System.load(src.absolutePath); true }.getOrElse {
            runCatching {
                val tmp = File.createTempFile("amni_drive_he_", ".so").apply { deleteOnExit() }
                src.copyTo(tmp, overwrite = true)
                System.load(tmp.absolutePath)
                true
            }.getOrDefault(false)
        }
    }
    @Volatile private var loadedFontId = -1
    private val renderLock = Any()
    private val textCache = ConcurrentHashMap<Long, Float>()
    @JvmStatic private external fun nativeGate(ds: Int, on: Int, pass: Int, cat: Int): Int
    @JvmStatic private external fun nativeHaversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double
    @JvmStatic private external fun nativeBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float
    @JvmStatic private external fun nativePaletteColor(idx: Int, slot: Int, customAcc: Int, hc: Int): Int
    @JvmStatic private external fun nativeTypeMetric(w: Float, h: Float, s: Float, slot: Int): Float
    @JvmStatic private external fun nativeTextDp(sp: Float, userScale: Float): Float
    @JvmStatic private external fun nativeCockpitValid(w: Float, h: Float, s: Float, lid: Int, dock: Int, swap: Int): Int
    @JvmStatic private external fun nativeLoadFont(fontBytes: ByteArray): Int
    @JvmStatic private external fun nativeScrub(input: ByteArray): ByteArray?
    @JvmStatic private external fun nativeRenderRgba(outDirect: ByteBuffer, w: Int, h: Int, presetIdx: Int, layoutId: Int, dockMode: Int, speedMph: Int, tempF: Int, activeBtn: Int, rollDeg: Float): Int
    @JvmStatic private external fun nativeDrumStep(angleDeg: Float, velDeg: Float, dt: Float, dragging: Int, outState: FloatArray): Int
    @JvmStatic private external fun nativeUiInit(presetIdx: Int, layoutId: Int, dockMode: Int, onboarded: Int): Int
    @JvmStatic private external fun nativeUiSetInsets(top: Int, bottom: Int): Int
    @JvmStatic private external fun nativeUiSetTelemetry(speedMph: Int, tempF: Int, btOn: Int, playing: Int, mapOk: Int, wirelessOn: Int, otaAvail: Int): Int
    @JvmStatic private external fun nativeUiSetLive(progress: Int, bearing: Int, flags: Int): Int
    @JvmStatic private external fun nativeUiSetText(slot: Int, bytes: ByteArray): Int
    @JvmStatic private external fun nativeUiTouch(action: Int, x: Float, y: Float, w: Float, h: Float): Int
    @JvmStatic private external fun nativeUiTick(dt: Float): Int
    @JvmStatic private external fun nativeUiRender(outDirect: ByteBuffer, w: Int, h: Int): Int
    @JvmStatic private external fun nativeUiPollAction(): Int
    @JvmStatic private external fun nativeUiGetPref(slot: Int): Int
    @JvmStatic private external fun nativeUiSetPrefs(presetIdx: Int, layoutId: Int, dockMode: Int): Int
    @JvmStatic private external fun nativeUiOpenSettings(tab: Int): Int
    @JvmStatic private external fun nativeUiOpenTile(appIdx: Int): Int
    @JvmStatic private external fun nativeUiGetSearch(): ByteArray?
    @JvmStatic private external fun nativeNormDeg(deg: Float): Float
    @JvmStatic private external fun nativeAngleDelta(fromDeg: Float, toDeg: Float): Float
    @JvmStatic private external fun nativeCardinalIdx(deg: Float): Int
    @JvmStatic private external fun nativeHeadingStep(flagsIn: Int, held: Float, bearing: Float, speed: Float, compass: Float, enter: Float, exit: Float, gain: Float, jump: Float, outHeld: FloatArray): Int
    @JvmStatic private external fun nativeMapEmbedOverlaps(wPx: Int, hPx: Int, dpi: Int): Int
    @JvmStatic private external fun nativeMapEmbedDpi(wPx: Int, hPx: Int, deviceDpi: Int): Int
    @JvmStatic private external fun nativePhoneTileDpi(w: Int, h: Int): Int
    @JvmStatic private external fun nativeMapPaneState(hasMap: Int, drawn: Int, onCar: Int, stuck: Int): Int
    @JvmStatic private external fun nativeRealAppMode(installed: Int, embedCapable: Int, engineReady: Int): Int
    @JvmStatic private external fun nativeNarrationRoute(carAudio: Int, outputTypes: IntArray): Int
    @JvmStatic private external fun nativeNarrationVerdict(enabled: Int, phoneUi: Int, carSession: Int, route: Int, ringerMode: Int): Int
    @JvmStatic private external fun nativeNarrationFocusGranted(result: Int): Int
    @JvmStatic private external fun nativeNarrationStopOnFocus(change: Int): Int
    @JvmStatic private external fun nativeAutoLaunchAllows(trigger: Int, onCar: Int, onAnyCharger: Int, onChosenBt: Int, hasCarMac: Int, macMatches: Int, btClass: Int): Int
    @JvmStatic private external fun nativeIsCarAccessory(mfr: ByteArray, model: ByteArray): Int
    @JvmStatic private external fun nativeMotionStep(curState: Int, movingCnt: Int, stoppedCnt: Int, flags: Int, movingSamples: Int, stoppedSamples: Int, speedMps: Float, accMps: Float, movingThresh: Float, maxAcc: Float): Int
    @JvmStatic private external fun nativeClassifyApp(pkg: ByteArray, sysCat: Int): Int
    @JvmStatic private external fun nativeLonToTileX(lon: Double, z: Int): Double
    @JvmStatic private external fun nativeLatToTileY(lat: Double, z: Int): Double
    @JvmStatic private external fun nativeTileXToLon(x: Double, z: Int): Double
    @JvmStatic private external fun nativeTileYToLat(y: Double, z: Int): Double
    @JvmStatic private external fun nativeTurnStage(distM: Double): Int
    @JvmStatic private external fun nativeTurnArrowId(stepType: ByteArray, modifier: ByteArray): Int
    @JvmStatic private external fun nativePointToSegDistM(ax: Double, ay: Double, bx: Double, by: Double): Double
    @JvmStatic private external fun nativeSanitizeName(input: ByteArray, maxLen: Int): ByteArray?
    @JvmStatic private external fun nativeDialWrap(d: Float, n: Int): Float
    @JvmStatic private external fun nativeMediaProgressPermille(posMs: Long, durMs: Long, elapsedMs: Long, speed: Float, playing: Int): Int
    @JvmStatic private external fun nativeUiSetFlags(swap: Int, focus: Int, dockMask: Int, hc: Int, customAcc: Int, embedFlags: Int): Int
    @JvmStatic private external fun nativeCockpitValidEx(w: Float, h: Float, s: Float, lid: Int, dock: Int, swap: Int, focus: Int, dockMask: Int): Int
    @JvmStatic private external fun nativeAutoNightMode(source: Int, carNight: Int, hasCarNight: Int, hasLux: Int, curDark: Int, lux: Float): Int
    @JvmStatic private external fun nativeCarDpi(w: Int, h: Int, wm: Int, hm: Int): Int
    @JvmStatic private external fun nativeUiRenderInset(outDirect: ByteBuffer, w: Int, h: Int, top: Int, bottom: Int): Int
    @JvmStatic private external fun nativeUiSetArt(buf: ByteBuffer?, w: Int, h: Int): Int
    @JvmStatic private external fun nativeMediaKeyAction(keycode: Int): Int
    @JvmStatic private external fun nativeAutoPlayDecide(enabled: Int, hasPkg: Int, playing: Int, sinceS: Int): Int
    @JvmStatic private external fun nativeMediaPick(chosen: Int, count: Int, playingMask: Int): Int
    @JvmStatic private external fun nativeMediaResolve(action: Int, playing: Int): Int
    @JvmStatic private external fun nativeDisconnectPause(kind: Int, majorClass: Int): Int
    @JvmStatic private external fun nativeAutoMuteAction(connected: Int, speakers: Int, btA2dp: Int, enabled: Int, curVol: Int, savedVol: Int): Int
    @JvmStatic private external fun nativeUiSetFontScale(scale: Float): Int
    @JvmStatic private external fun nativeAaFrameEncode(channel: Int, flags: Int, payload: ByteArray): ByteArray?
    @JvmStatic private external fun nativeAaFrameDecodeHdr(data: ByteArray): Long
    @JvmStatic private external fun nativeAaTouchEncode(action: Int, x: Float, y: Float, ptrId: Int): ByteArray?
    @JvmStatic private external fun nativeAapFrameFlags(bulk: Int, encrypted: Int, control: Int): Int
    @JvmStatic private external fun nativeAapCappedVersion(major: Int, minor: Int): Int
    @JvmStatic private external fun nativeAapEncodeMsg(channel: Int, flags: Int, msgId: Int, body: ByteArray): ByteArray?
    @JvmStatic private external fun nativeAapParseHdr(data: ByteArray, offset: Int): Long
    @JvmStatic private external fun nativeAapMapTouchAction(act: Int): Int
    @JvmStatic private external fun nativeAapParseMediaAck(body: ByteArray): Int
    @JvmStatic private external fun nativeAapParseFirstVarint1(body: ByteArray): Int
    @JvmStatic private external fun nativeAapSelectVideoCfg(widths: IntArray, heights: IntArray, fps: IntArray): Int
    @JvmStatic private external fun nativeAapBuildChannelOpen(channelId: Int, priority: Int): ByteArray?
    @JvmStatic private external fun nativeAapBuildSensorStart(sensorType: Int, periodMs: Int): ByteArray?
    @JvmStatic private external fun nativeAapBuildBtPairing(status: Int, alreadyPaired: Int): ByteArray?
    @JvmStatic private external fun nativeWaaEncodeFrame(msgId: Int, payload: ByteArray): ByteArray?
    @JvmStatic private external fun nativeWaaDecodeHdr(data: ByteArray): Long
    @JvmStatic private external fun nativeLinkEncodeFrame(msgType: Int, payload: ByteArray): ByteArray?
    @JvmStatic private external fun nativeLinkDecodeHdr(data: ByteArray): Long
    @JvmStatic private external fun nativeAaSessionNextState(cur: Int, ev: Int): Int
    @JvmStatic private external fun nativeTurnPhrase(stepType: ByteArray, modifier: ByteArray, road: ByteArray): ByteArray?
    @JvmStatic private external fun nativeDistText(meters: Double): ByteArray?
    @JvmStatic private external fun nativeDistSpoken(meters: Double): ByteArray?
    @JvmStatic private external fun nativePolylineDistM(coordsE6: IntArray, pointCount: Int, lat: Double, lon: Double): Double
    @JvmStatic private external fun nativeIsDrmStreamingPkg(pkg: ByteArray): Int
    @JvmStatic private external fun nativeWebAppIdForPkg(pkg: ByteArray): Int
    @JvmStatic private external fun nativeCleanChromeUa(raw: ByteArray): ByteArray?
    @JvmStatic private external fun nativeSettingsQueryMatch(query: ByteArray, hay: ByteArray): Int
    @JvmStatic private external fun nativeUiSelect(slot: Int): Int
    @JvmStatic private external fun nativeUiOpenTutorial(): Int
    @JvmStatic private external fun nativeAdbIsLocalIp(cand: ByteArray, csv: ByteArray): Int
    @JvmStatic private external fun nativeAdbPickPort(tlsPort: Int, tcpPort: Int, savedPort: Int): Int
    @JvmStatic private external fun nativeMediaPlayFallback(bridged: Int, hasPreferred: Int, hasInstalled: Int): Int
    @JvmStatic private external fun nativeTileOpenDecide(isMap: Int, isDrm: Int, hasWeb: Int, isAudio: Int, engineReady: Int, carMode: Int): Int
    @JvmStatic private external fun nativeVoiceIntentKind(raw: ByteArray): Int
    @JvmStatic private external fun nativeVoiceIntentQuery(raw: ByteArray): ByteArray?
    @JvmStatic private external fun nativeOtaBannerState(downloading: Int, hasPending: Int, hasNotice: Int, actionable: Int): Int
    @JvmStatic private external fun nativeAapShouldOpenAudioSink(usbAudioArmed: Int): Int
    @JvmStatic private external fun nativeAapAudioFocusReply(usbAudioArmed: Int, requestedFocus: Int): Int
    @JvmStatic private external fun nativeIsSystemNonMediaPkg(pkg: ByteArray): Int
    @JvmStatic private external fun nativeBtAudioConnected(outputTypes: IntArray, profileMask: Int, legacyFlags: Int): Int
    @JvmStatic private external fun nativeDisconnectPauseBt(kind: Int, majorClass: Int, btAudioActive: Int, usbAudioStreaming: Int): Int
    @JvmStatic private external fun nativeVirtualDisplayFlagTier(sdk: Int, tier: Int): Int
    @JvmStatic private external fun nativeAngelVersionUsable(version: Int, minCompat: Int): Int
    @JvmStatic private external fun nativeEmbedMaskForSlots(mapReady: Int, mediaReady: Int): Int
    @JvmStatic private external fun nativeClampTouchCoord(pos: Float, origin: Float, span: Float, targetPx: Int): Float
    @JvmStatic private external fun nativeAdbWifiAvailable(hasWifiAnyNet: Int, activeWifi: Int, wifiMgrOn: Int): Int
    @JvmStatic private external fun nativeAdbShouldUpgradeAngel(curVer: Int, targetVer: Int, minCompat: Int, hasWifi: Int, wirelessOn: Int, tcp5555: Int): Int
    @JvmStatic private external fun nativeAdbExtractPort(raw: ByteArray): Int
    fun <T> withUiSlot(uiSlot: Int, block: () -> T): T = synchronized(renderLock) {
        if (available) runCatching { nativeUiSelect(uiSlot) }
        block()
    }
    private fun readFontBytes(ctx: Context, font: AppFont): ByteArray? = runCatching {
        when {
            font.assetPath != null -> ctx.assets.open(font.assetPath).use { it.readBytes() }
            font.fontRes != 0 -> ctx.resources.openRawResource(font.fontRes).use { it.readBytes() }
            else -> listOf("/system/fonts/Roboto-Medium.ttf", "/system/fonts/Roboto-Bold.ttf", "/system/fonts/Roboto-Regular.ttf", "/system/fonts/DroidSans-Bold.ttf", "/system/fonts/NotoSans-Regular.ttf").firstNotNullOfOrNull { p -> File(p).takeIf { it.isFile && it.canRead() && it.length() > 1024L }?.readBytes() } ?: ctx.assets.open("fonts/AtkinsonHyperlegible-Regular.ttf").use { it.readBytes() }
        }
    }.getOrNull()
    fun ensureFontLoaded(ctx: Context, font: AppFont = AppFont.ATKINSON_BOLD): Boolean = synchronized(renderLock) {
        if (!available) return@synchronized false
        if (loadedFontId == font.ordinal) return@synchronized true
        val bytes = readFontBytes(ctx, font) ?: readFontBytes(ctx, AppFont.ATKINSON_BOLD) ?: return@synchronized false
        val ok = runCatching { nativeLoadFont(bytes) != 0 }.getOrDefault(false)
        if (ok) loadedFontId = font.ordinal
        ok
    }
    fun resolveGate(driveState: Int, gateEnabled: Boolean, passengerConfirmed: Boolean, category: Int): Int? =
        if (!available) null else runCatching { nativeGate(driveState, if (gateEnabled) 1 else 0, if (passengerConfirmed) 1 else 0, category) }.getOrNull()
    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double? =
        if (!available) null else runCatching { nativeHaversine(lat1, lon1, lat2, lon2) }.getOrNull()
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float? =
        if (!available) null else runCatching { nativeBearing(lat1, lon1, lat2, lon2) }.getOrNull()
    fun paletteColor(presetIdx: Int, slot: Int, customAccent: Int = 0, highContrast: Boolean = false): Int? =
        if (!available) null else runCatching { nativePaletteColor(presetIdx, slot, customAccent, if (highContrast) 1 else 0) }.getOrNull()
    fun palette(presetIdx: Int, customAccent: Int, highContrast: Boolean): IntArray? =
        if (!available) null else runCatching { IntArray(14) { i -> nativePaletteColor(presetIdx, i, customAccent, if (highContrast) 1 else 0) } }.getOrNull()
    fun textDp(sp: Float, userScale: Float): Float? {
        if (!available) return null
        val key = (java.lang.Float.floatToRawIntBits(sp).toLong() shl 32) or (java.lang.Float.floatToRawIntBits(userScale).toLong() and 0xFFFFFFFFL)
        return textCache.computeIfAbsent(key) { runCatching { nativeTextDp(sp, userScale) }.getOrDefault(sp) }
    }
    fun typeMetric(screenW: Float, screenH: Float, userScale: Float, slot: Int): Float? =
        if (!available) null else runCatching { nativeTypeMetric(screenW, screenH, userScale, slot) }.getOrNull()
    fun validateCockpit(screenW: Float, screenH: Float, userScale: Float, layoutId: Int, dockMode: Int, swap: Boolean): Int? =
        if (!available) null else runCatching { nativeCockpitValid(screenW, screenH, userScale, layoutId, dockMode, if (swap) 1 else 0) }.getOrNull()
    fun scrubText(raw: String): String? {
        PerfCounters.scrub.incrementAndGet()
        PerfCounters.maybeFlush()
        return if (!available) null else runCatching { nativeScrub(raw.toByteArray(Charsets.UTF_8))?.let { String(it, Charsets.UTF_8) } }.getOrNull()
    }
    fun renderCockpitRgba(outDirect: ByteBuffer, w: Int, h: Int, presetIdx: Int, layoutId: Int, dockMode: Int, speedMph: Int, tempF: Int, activeBtn: Int, rollDeg: Float = 0f): Int = synchronized(renderLock) {
        PerfCounters.layoutRender.incrementAndGet()
        if (!available || !outDirect.isDirect) 0 else runCatching { nativeRenderRgba(outDirect, w, h, presetIdx, layoutId, dockMode, speedMph, tempF, activeBtn, rollDeg) }.getOrDefault(0)
    }
    fun renderCockpitBitmap(ctx: Context, w: Int, h: Int, presetIdx: Int, layoutId: Int, dockMode: Int, speedMph: Int = 64, tempF: Int = 72, activeBtn: Int = 0, rollDeg: Float = 0f): Bitmap? {
        if (!available || w <= 0 || h <= 0) return null
        ensureFontLoaded(ctx)
        val n = w * h * 4
        val buf = ByteBuffer.allocateDirect(n)
        if (renderCockpitRgba(buf, w, h, presetIdx, layoutId, dockMode, speedMph, tempF, activeBtn, rollDeg) < n) return null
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
        if (dragging) return DrumStepResult(angleDeg, velDeg, ((Math.round(angleDeg / 46f) % 4) + 4) % 4)
        val step = dt.coerceIn(0.001f, 0.05f)
        val target = Math.round(angleDeg / 46f) * 46f
        var vel = velDeg + ((target - angleDeg) * 140f - 21f * velDeg) * step
        var ang = angleDeg + step * vel
        if (kotlin.math.abs(target - ang) < 0.08f && kotlin.math.abs(vel) < 0.4f) { ang = target; vel = 0f }
        return DrumStepResult(ang, vel, ((Math.round(ang / 46f) % 4) + 4) % 4)
    }
    fun uiSelect(uiSlot: Int): Int = synchronized(renderLock) {
        if (!available) 0 else runCatching { nativeUiSelect(uiSlot) }.getOrDefault(0)
    }
    fun uiInitHeadless(presetIdx: Int, layoutId: Int, dockMode: Int, onboarded: Boolean, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiInit(presetIdx, layoutId, dockMode, if (onboarded) 1 else 0) }.getOrDefault(0)
    }
    fun uiInit(ctx: Context, presetIdx: Int, layoutId: Int, dockMode: Int, onboarded: Boolean, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) return@withUiSlot 0
        if (loadedFontId < 0) ensureFontLoaded(ctx)
        runCatching { nativeUiInit(presetIdx, layoutId, dockMode, if (onboarded) 1 else 0) }.getOrDefault(0)
    }
    fun uiSetInsets(top: Int, bottom: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiSetInsets(top, bottom) }.getOrDefault(0)
    }
    fun uiSetTelemetry(speedMph: Int, tempF: Int, btOn: Boolean, playing: Boolean, mapOk: Boolean, wirelessOn: Boolean, otaAvail: Boolean, uiSlot: Int = 0): Int =
        uiSetTelemetryState(speedMph, tempF, btOn, playing, mapOk, wirelessOn, if (otaAvail) 1 else 0, uiSlot)
    fun uiSetTelemetryState(speedMph: Int, tempF: Int, btOn: Boolean, playing: Boolean, mapOk: Boolean, wirelessOn: Boolean, otaState: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiSetTelemetry(speedMph, tempF, if (btOn) 1 else 0, if (playing) 1 else 0, if (mapOk) 1 else 0, if (wirelessOn) 1 else 0, otaState) }.getOrDefault(0)
    }
    fun uiSetLive(progressPermille: Int, bearingDeg: Int, tempKnown: Boolean, speedKnown: Boolean, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiSetLive(progressPermille, bearingDeg, (if (tempKnown) 1 else 0) or (if (speedKnown) 2 else 0)) }.getOrDefault(0)
    }
    fun latin1(text: String): ByteArray {
        val clean = text.replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201C', '"').replace('\u201D', '"').replace('\u2013', '-').replace('\u2014', '-').replace("\u2026", "...").replace('\u2022', '\u00B7')
        return ByteArray(clean.length) { i -> val c = clean[i]; if (c.code in 1..255) c.code.toByte() else '?'.code.toByte() }
    }
    fun uiSetText(slot: Int, text: String, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiSetText(slot, latin1(text)) }.getOrDefault(0)
    }
    fun uiTouch(action: Int, x: Float, y: Float, w: Float, h: Float, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiTouch(action, x, y, w, h) }.getOrDefault(0)
    }
    fun uiTick(dt: Float, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        PerfCounters.layoutRender.incrementAndGet()
        PerfCounters.maybeFlush()
        if (!available) 0 else runCatching { nativeUiTick(dt) }.getOrDefault(0)
    }
    fun uiRender(outDirect: ByteBuffer, w: Int, h: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        PerfCounters.layoutRender.incrementAndGet()
        if (!available || !outDirect.isDirect) 0 else runCatching { nativeUiRender(outDirect, w, h) }.getOrDefault(0)
    }
    fun uiPollAction(uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiPollAction() }.getOrDefault(0)
    }
    fun uiSetPrefs(presetIdx: Int, layoutId: Int, dockMode: Int, uiSlot: Int = 0) {
        withUiSlot(uiSlot) { if (available) runCatching { nativeUiSetPrefs(presetIdx, layoutId, dockMode) } }
    }
    fun uiGetPref(slot: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiGetPref(slot) }.getOrDefault(0)
    }
    fun normDeg(deg: Float): Float? = if (!available) null else runCatching { nativeNormDeg(deg) }.getOrNull()
    fun angleDelta(fromDeg: Float, toDeg: Float): Float? = if (!available) null else runCatching { nativeAngleDelta(fromDeg, toDeg) }.getOrNull()
    fun cardinalIdx(deg: Float): Int? = if (!available) null else runCatching { nativeCardinalIdx(deg) }.getOrNull()
    data class HeadingStepOut(val held: Float?, val fromGps: Boolean, val trusted: Boolean)
    fun headingStep(held: Float?, fromGps: Boolean, trusted: Boolean, bearing: Float?, speed: Float?, compass: Float?, enter: Float, exit: Float, gain: Float, jump: Float): HeadingStepOut? {
        if (!available) return null
        val flags = (if (held != null) 1 else 0) or (if (fromGps) 2 else 0) or (if (trusted) 4 else 0) or (if (bearing != null) 8 else 0) or (if (speed != null) 16 else 0) or (if (compass != null) 32 else 0)
        val out = FloatArray(1)
        val r = runCatching { nativeHeadingStep(flags, held ?: 0f, bearing ?: 0f, speed ?: 0f, compass ?: 0f, enter, exit, gain, jump, out) }.getOrNull() ?: return null
        return HeadingStepOut(if ((r and 1) != 0) out[0] else null, (r and 2) != 0, (r and 4) != 0)
    }
    fun mapEmbedOverlaps(wPx: Int, hPx: Int, dpi: Int): Boolean? = if (!available) null else runCatching { nativeMapEmbedOverlaps(wPx, hPx, dpi) != 0 }.getOrNull()
    fun mapEmbedDpi(wPx: Int, hPx: Int, deviceDpi: Int): Int? = if (!available) null else runCatching { nativeMapEmbedDpi(wPx, hPx, deviceDpi) }.getOrNull()
    fun phoneTileDpi(w: Int, h: Int): Int? = if (!available) null else runCatching { nativePhoneTileDpi(w, h) }.getOrNull()
    fun mapPaneState(hasMap: Boolean, drawn: Boolean, onCar: Boolean, stuck: Boolean): Int? =
        if (!available) null else runCatching { nativeMapPaneState(if (hasMap) 1 else 0, if (drawn) 1 else 0, if (onCar) 1 else 0, if (stuck) 1 else 0) }.getOrNull()
    fun realAppMode(installed: Boolean, embedCapable: Boolean, engineReady: Boolean): Int? =
        if (!available) null else runCatching { nativeRealAppMode(if (installed) 1 else 0, if (embedCapable) 1 else 0, if (engineReady) 1 else 0) }.getOrNull()
    fun narrationRoute(carAudio: Boolean, outputTypes: IntArray): Int? =
        if (!available) null else runCatching { nativeNarrationRoute(if (carAudio) 1 else 0, outputTypes) }.getOrNull()
    fun narrationVerdict(enabled: Boolean, phoneUi: Boolean, carSession: Boolean, route: Int, ringerMode: Int): Int? =
        if (!available) null else runCatching { nativeNarrationVerdict(if (enabled) 1 else 0, if (phoneUi) 1 else 0, if (carSession) 1 else 0, route, ringerMode) }.getOrNull()
    fun narrationFocusGranted(result: Int): Boolean? = if (!available) null else runCatching { nativeNarrationFocusGranted(result) != 0 }.getOrNull()
    fun narrationStopOnFocus(change: Int): Boolean? = if (!available) null else runCatching { nativeNarrationStopOnFocus(change) != 0 }.getOrNull()
    fun autoLaunchAllows(trigger: Int, onCar: Boolean, onAnyCharger: Boolean, onChosenBt: Boolean, hasCarMac: Boolean, macMatches: Boolean, btClass: Int): Boolean? =
        if (!available) null else runCatching { nativeAutoLaunchAllows(trigger, if (onCar) 1 else 0, if (onAnyCharger) 1 else 0, if (onChosenBt) 1 else 0, if (hasCarMac) 1 else 0, if (macMatches) 1 else 0, btClass) != 0 }.getOrNull()
    fun isCarAccessory(manufacturer: String?, model: String?): Boolean? =
        if (!available) null else if (manufacturer == null || model == null) false else runCatching { nativeIsCarAccessory(manufacturer.toByteArray(Charsets.UTF_8), model.toByteArray(Charsets.UTF_8)) != 0 }.getOrNull()
    fun motionStep(curState: Int, movingCnt: Int, stoppedCnt: Int, gearParked: Boolean, speedMps: Float?, accMps: Float?, movingSamples: Int, stoppedSamples: Int, movingThresh: Float, maxAcc: Float): Int? {
        if (!available) return null
        val flags = (if (gearParked) 1 else 0) or (if (speedMps != null) 2 else 0) or (if (accMps != null) 4 else 0)
        return runCatching { nativeMotionStep(curState, movingCnt, stoppedCnt, flags, movingSamples, stoppedSamples, speedMps ?: 0f, accMps ?: 0f, movingThresh, maxAcc) }.getOrNull()
    }
    fun classifyApp(packageName: String, sysCat: Int): Int? =
        if (!available) null else runCatching { nativeClassifyApp(packageName.toByteArray(Charsets.UTF_8), sysCat) }.getOrNull()
    fun lonToTileX(lon: Double, z: Int): Double? = if (!available) null else runCatching { nativeLonToTileX(lon, z) }.getOrNull()
    fun latToTileY(lat: Double, z: Int): Double? = if (!available) null else runCatching { nativeLatToTileY(lat, z) }.getOrNull()
    fun tileXToLon(x: Double, z: Int): Double? = if (!available) null else runCatching { nativeTileXToLon(x, z) }.getOrNull()
    fun tileYToLat(y: Double, z: Int): Double? = if (!available) null else runCatching { nativeTileYToLat(y, z) }.getOrNull()
    fun turnStage(distM: Double): Int? = if (!available) null else runCatching { nativeTurnStage(distM) }.getOrNull()
    fun turnArrowId(stepType: String, modifier: String): Int? =
        if (!available) null else runCatching { nativeTurnArrowId(stepType.toByteArray(Charsets.UTF_8), modifier.toByteArray(Charsets.UTF_8)) }.getOrNull()
    fun pointToSegDistM(ax: Double, ay: Double, bx: Double, by: Double): Double? =
        if (!available) null else runCatching { nativePointToSegDistM(ax, ay, bx, by) }.getOrNull()
    fun sanitizeName(raw: String, maxLen: Int): String? =
        if (!available) null else runCatching { nativeSanitizeName(raw.toByteArray(Charsets.UTF_8), maxLen)?.let { String(it, Charsets.UTF_8) } }.getOrNull()
    fun dialWrap(d: Float, n: Int): Float? = if (!available) null else runCatching { nativeDialWrap(d, n) }.getOrNull()
    fun mediaProgressPermille(posMs: Long, durMs: Long, elapsedMs: Long, speed: Float, playing: Boolean): Int? =
        if (!available) null else runCatching { nativeMediaProgressPermille(posMs, durMs, elapsedMs, speed, if (playing) 1 else 0) }.getOrNull()
    fun uiSetFlags(swap: Boolean, focus: Boolean, dockMask: Int, highContrast: Boolean, customAcc: Int, embedFlags: Int, uiSlot: Int = 0) {
        if (!available) return
        withUiSlot(uiSlot) { runCatching { nativeUiSetFlags(if (swap) 1 else 0, if (focus) 1 else 0, dockMask, if (highContrast) 1 else 0, customAcc, embedFlags) } }
    }
    fun cockpitValidEx(w: Float, h: Float, scale: Float, layoutId: Int, dockMode: Int, swap: Boolean, focus: Boolean, dockMask: Int): Int? =
        if (!available) null else runCatching { nativeCockpitValidEx(w, h, scale, layoutId, dockMode, if (swap) 1 else 0, if (focus) 1 else 0, dockMask) }.getOrNull()
    fun autoNightMode(source: Int, carNight: Boolean?, lux: Float?, curDark: Boolean): Int? =
        if (!available) null else runCatching { nativeAutoNightMode(source, if (carNight == true) 1 else 0, if (carNight != null) 1 else 0, if (lux != null) 1 else 0, if (curDark) 1 else 0, lux ?: 0f) }.getOrNull()
    fun uiRenderInset(outDirect: ByteBuffer, w: Int, h: Int, top: Int, bottom: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        PerfCounters.layoutRender.incrementAndGet()
        if (!available || !outDirect.isDirect) 0 else runCatching { nativeUiRenderInset(outDirect, w, h, top, bottom) }.getOrDefault(0)
    }
    fun uiSetArt(buf: ByteBuffer?, w: Int, h: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available || (buf != null && !buf.isDirect)) 0 else runCatching { nativeUiSetArt(buf, w, h) }.getOrDefault(0)
    }
    fun mediaKeyAction(keycode: Int): Int = if (!available) 0 else runCatching { nativeMediaKeyAction(keycode) }.getOrDefault(0)
    fun mediaPick(chosen: Int, count: Int, playingMask: Int): Int = if (!available) -1 else runCatching { nativeMediaPick(chosen, count, playingMask) }.getOrDefault(-1)
    fun mediaResolve(action: Int, playing: Boolean): Int = if (!available) 0 else runCatching { nativeMediaResolve(action, if (playing) 1 else 0) }.getOrDefault(0)
    fun disconnectPause(kind: Int, majorClass: Int): Boolean = if (!available) false else runCatching { nativeDisconnectPause(kind, majorClass) != 0 }.getOrDefault(false)
    fun autoPlayDecide(enabled: Boolean, hasPkg: Boolean, playing: Boolean, sinceS: Int): Int =
        if (!available) 0 else runCatching { nativeAutoPlayDecide(if (enabled) 1 else 0, if (hasPkg) 1 else 0, if (playing) 1 else 0, sinceS) }.getOrDefault(0)
    fun carDpi(w: Int, h: Int, wMargin: Int = 0, hMargin: Int = 0): Int? =
        if (!available) null else runCatching { nativeCarDpi(w, h, wMargin, hMargin) }.getOrNull()
    fun autoMuteAction(connected: Boolean, speakers: Boolean, btA2dp: Boolean, enabled: Boolean, curVol: Int, savedVol: Int): Int? =
        if (!available) null else runCatching { nativeAutoMuteAction(if (connected) 1 else 0, if (speakers) 1 else 0, if (btA2dp) 1 else 0, if (enabled) 1 else 0, curVol, savedVol) }.getOrNull()
    fun uiSetFontScale(scale: Float, uiSlot: Int = 0) {
        if (!available) return
        withUiSlot(uiSlot) { runCatching { nativeUiSetFontScale(scale.coerceIn(0.85f, 1.35f)) } }
    }
    fun uiOpenSettings(tab: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiOpenSettings(tab) }.getOrDefault(0)
    }
    fun uiOpenTile(appIdx: Int, uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiOpenTile(appIdx) }.getOrDefault(0)
    }
    fun uiOpenTutorial(uiSlot: Int = 0): Int = withUiSlot(uiSlot) {
        if (!available) 0 else runCatching { nativeUiOpenTutorial() }.getOrDefault(0)
    }
    fun uiGetSearch(uiSlot: Int = 0): String = withUiSlot(uiSlot) {
        if (!available) "" else runCatching { nativeUiGetSearch()?.let { String(it, Charsets.UTF_8) } ?: "" }.getOrDefault("")
    }
    fun aaFrameEncode(channel: Int, flags: Int, payload: ByteArray): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAaFrameEncode(channel, flags, payload) }.getOrNull()
    }
    fun aaFrameDecodeHdr(data: ByteArray): Long? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAaFrameDecodeHdr(data) }.getOrNull()
    }
    fun aaTouchEncode(action: Int, x: Float, y: Float, ptrId: Int): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAaTouchEncode(action, x, y, ptrId) }.getOrNull()
    }
    fun aapFrameFlags(bulk: Boolean, encrypted: Boolean, control: Boolean): Int? =
        if (!available) null else runCatching { nativeAapFrameFlags(if (bulk) 1 else 0, if (encrypted) 1 else 0, if (control) 1 else 0) }.getOrNull()
    fun aapCappedVersion(major: Int, minor: Int): Int? =
        if (!available) null else runCatching { nativeAapCappedVersion(major, minor) }.getOrNull()
    fun aapEncodeMsg(channel: Int, flags: Int, msgId: Int, body: ByteArray): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapEncodeMsg(channel, flags, msgId, body) }.getOrNull()
    }
    fun aapParseHdr(data: ByteArray, offset: Int): Long? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapParseHdr(data, offset) }.getOrNull()
    }
    fun aapMapTouchAction(act: Int): Int? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapMapTouchAction(act) }.getOrNull()
    }
    fun aapParseMediaAck(body: ByteArray): Int? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapParseMediaAck(body) }.getOrNull()
    }
    fun aapParseFirstVarint1(body: ByteArray): Int? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapParseFirstVarint1(body) }.getOrNull()
    }
    fun aapSelectVideoCfg(widths: IntArray, heights: IntArray, fps: IntArray): Int? =
        if (!available) null else runCatching { nativeAapSelectVideoCfg(widths, heights, fps) }.getOrNull()
    fun aapBuildChannelOpen(channelId: Int, priority: Int): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapBuildChannelOpen(channelId, priority) }.getOrNull()
    }
    fun aapBuildSensorStart(sensorType: Int, periodMs: Int): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapBuildSensorStart(sensorType, periodMs) }.getOrNull()
    }
    fun aapBuildBtPairing(status: Int, alreadyPaired: Boolean): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeAapBuildBtPairing(status, if (alreadyPaired) 1 else 0) }.getOrNull()
    }
    fun waaEncodeFrame(msgId: Int, payload: ByteArray): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeWaaEncodeFrame(msgId, payload) }.getOrNull()
    }
    fun waaDecodeHdr(data: ByteArray): Long? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeWaaDecodeHdr(data) }.getOrNull()
    }
    fun linkEncodeFrame(msgType: Int, payload: ByteArray): ByteArray? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeLinkEncodeFrame(msgType, payload) }.getOrNull()
    }
    fun linkDecodeHdr(data: ByteArray): Long? {
        PerfCounters.aapCodec.incrementAndGet()
        return if (!available) null else runCatching { nativeLinkDecodeHdr(data) }.getOrNull()
    }
    fun aaSessionNextState(cur: Int, ev: Int): Int? =
        if (!available) null else runCatching { nativeAaSessionNextState(cur, ev) }.getOrNull()
    fun turnPhrase(stepType: String, modifier: String, road: String): String? =
        if (!available) null else runCatching { nativeTurnPhrase(stepType.toByteArray(Charsets.UTF_8), modifier.toByteArray(Charsets.UTF_8), road.toByteArray(Charsets.UTF_8))?.let { String(it, Charsets.UTF_8) } }.getOrNull()
    fun distText(meters: Double): String? =
        if (!available) null else runCatching { nativeDistText(meters)?.let { String(it, Charsets.UTF_8) } }.getOrNull()
    fun distSpoken(meters: Double): String? =
        if (!available) null else runCatching { nativeDistSpoken(meters)?.let { String(it, Charsets.UTF_8) } }.getOrNull()
    fun polylineDistM(coords: DoubleArray, pointCount: Int, lat: Double, lon: Double): Double? {
        if (!available || pointCount <= 0 || coords.size < pointCount * 2) return null
        val e6 = IntArray(pointCount * 2) { i -> kotlin.math.round(coords[i] * 1_000_000.0).toInt() }
        return runCatching { nativePolylineDistM(e6, pointCount, lat, lon) }.getOrNull()
    }
    fun isDrmStreamingPkg(pkg: String): Boolean? =
        if (!available) null else runCatching { nativeIsDrmStreamingPkg(pkg.toByteArray(Charsets.UTF_8)) != 0 }.getOrNull()
    fun webAppIdForPkg(pkg: String): Int? =
        if (!available) null else runCatching { nativeWebAppIdForPkg(pkg.toByteArray(Charsets.UTF_8)) }.getOrNull()
    fun cleanChromeUa(raw: String): String? =
        if (!available) null else runCatching { nativeCleanChromeUa(raw.toByteArray(Charsets.UTF_8))?.let { String(it, Charsets.UTF_8) } }.getOrNull()
    fun settingsQueryMatch(query: String, hay: String): Boolean? =
        if (!available) null else runCatching { nativeSettingsQueryMatch(query.toByteArray(Charsets.UTF_8), hay.toByteArray(Charsets.UTF_8)) != 0 }.getOrNull()
    fun adbIsLocalIp(cand: String, localsCsv: String): Boolean =
        if (!available) false else runCatching { nativeAdbIsLocalIp(cand.toByteArray(Charsets.UTF_8), localsCsv.toByteArray(Charsets.UTF_8)) != 0 }.getOrDefault(false)
    fun adbPickPort(tlsPort: Int, tcpPort: Int, savedPort: Int): Int =
        if (!available) -1 else runCatching { nativeAdbPickPort(tlsPort, tcpPort, savedPort) }.getOrDefault(-1)
    fun mediaPlayFallback(bridged: Boolean, hasPreferred: Boolean, hasInstalled: Boolean): Int =
        if (!available) (if (bridged) 0 else if (hasPreferred) 1 else if (hasInstalled) 2 else 3) else runCatching { nativeMediaPlayFallback(if (bridged) 1 else 0, if (hasPreferred) 1 else 0, if (hasInstalled) 1 else 0) }.getOrDefault(3)
    fun tileOpenDecide(isMap: Boolean, isDrm: Boolean, hasWeb: Boolean, isAudio: Boolean, engineReady: Boolean, carMode: Boolean): Int =
        if (!available) (if (isMap) 0 else if (isAudio) (if (carMode && engineReady) 1 else if (!carMode) 4 else 3) else if (isDrm && hasWeb) 2 else if (engineReady) 1 else if (hasWeb) 2 else if (!carMode) 4 else 5) else runCatching { nativeTileOpenDecide(if (isMap) 1 else 0, if (isDrm) 1 else 0, if (hasWeb) 1 else 0, if (isAudio) 1 else 0, if (engineReady) 1 else 0, if (carMode) 1 else 0) }.getOrDefault(5)
    fun voiceIntentKind(raw: String): Int =
        if (!available) 1 else runCatching { nativeVoiceIntentKind(raw.toByteArray(Charsets.UTF_8)) }.getOrDefault(1)
    fun voiceIntentQuery(raw: String): String =
        if (!available) raw.trim() else runCatching { nativeVoiceIntentQuery(raw.toByteArray(Charsets.UTF_8))?.let { String(it, Charsets.UTF_8) } }.getOrNull() ?: raw.trim()
    fun otaBannerState(downloading: Boolean, hasPending: Boolean, hasNotice: Boolean, actionable: Boolean): Int =
        if (!available) (if (downloading || hasPending || hasNotice) 2 else if (actionable) 1 else 0) else runCatching { nativeOtaBannerState(if (downloading) 1 else 0, if (hasPending) 1 else 0, if (hasNotice) 1 else 0, if (actionable) 1 else 0) }.getOrDefault(0)
    fun aapShouldOpenAudioSink(usbAudioArmed: Boolean): Boolean =
        if (!available) usbAudioArmed else runCatching { nativeAapShouldOpenAudioSink(if (usbAudioArmed) 1 else 0) != 0 }.getOrDefault(usbAudioArmed)
    fun aapAudioFocusReply(usbAudioArmed: Boolean, requestedFocus: Int): Int =
        if (!available) (if (!usbAudioArmed || requestedFocus <= 0 || requestedFocus == 4) 3 else if (requestedFocus == 2) 2 else if (requestedFocus == 3) 7 else 1) else runCatching { nativeAapAudioFocusReply(if (usbAudioArmed) 1 else 0, requestedFocus) }.getOrDefault(3)
    fun isSystemNonMediaPkg(pkg: String?): Boolean {
        val p = pkg?.trim().orEmpty()
        if (p.isEmpty()) return true
        return if (!available) (p.contains("bluetooth", true) || p.contains("telecom", true) || p.contains("systemui", true) || p == "com.amni.drive" || p == "com.amniscient.map") else runCatching { nativeIsSystemNonMediaPkg(p.toByteArray(Charsets.UTF_8)) != 0 }.getOrDefault(false)
    }
    fun btAudioConnected(outputTypes: IntArray, profileMask: Int, legacyFlags: Boolean): Boolean =
        if (!available) (profileMask != 0 || legacyFlags || outputTypes.any { it == 7 || it == 8 || it == 26 || it == 27 || it == 30 }) else runCatching { nativeBtAudioConnected(outputTypes, profileMask, if (legacyFlags) 1 else 0) != 0 }.getOrDefault(profileMask != 0 || legacyFlags)
    fun disconnectPauseBt(kind: Int, majorClass: Int, btAudioActive: Boolean, usbAudioStreaming: Boolean): Boolean =
        if (!available) (if (kind == 1) true else if (kind == 3) majorClass == 1024 else if (kind == 2 || kind == 4) (!btAudioActive || usbAudioStreaming) else false) else runCatching { nativeDisconnectPauseBt(kind, majorClass, if (btAudioActive) 1 else 0, if (usbAudioStreaming) 1 else 0) != 0 }.getOrDefault(false)
    fun virtualDisplayFlagTier(sdk: Int, tier: Int): Int =
        if (!available) (when (tier) { 0 -> if (sdk >= 37) 196035 else if (sdk >= 34) 64971 else if (sdk >= 33) 15819 else 459; 1 -> if (sdk >= 34) 64971 else if (sdk >= 33) 11723 else 459; 2 -> if (sdk >= 33) 11723 else 8651; 3 -> 8651; 4 -> 331; 5 -> 11; else -> -1 }) else runCatching { nativeVirtualDisplayFlagTier(sdk, tier) }.getOrDefault(-1)
    fun adbWifiAvailable(hasWifiAnyNet: Boolean, activeWifi: Boolean, wifiMgrOn: Boolean): Boolean =
        if (!available) (hasWifiAnyNet || activeWifi || wifiMgrOn) else runCatching { nativeAdbWifiAvailable(if (hasWifiAnyNet) 1 else 0, if (activeWifi) 1 else 0, if (wifiMgrOn) 1 else 0) != 0 }.getOrDefault(hasWifiAnyNet || activeWifi || wifiMgrOn)
    fun adbShouldUpgradeAngel(curVer: Int, targetVer: Int, minCompat: Int, hasWifi: Boolean, wirelessOn: Boolean, tcp5555: Boolean): Boolean =
        if (!available) (curVer < minCompat || minCompat <= 0 || (curVer < targetVer && (hasWifi || wirelessOn || tcp5555))) else runCatching { nativeAdbShouldUpgradeAngel(curVer, targetVer, minCompat, if (hasWifi) 1 else 0, if (wirelessOn) 1 else 0, if (tcp5555) 1 else 0) != 0 }.getOrDefault(curVer < minCompat)
    fun adbExtractPort(raw: String): Int =
        if (!available) -1 else runCatching { nativeAdbExtractPort(raw.toByteArray(Charsets.UTF_8)) }.getOrDefault(-1)
    fun angelVersionUsable(version: Int, minCompat: Int): Boolean =
        if (!available) (version >= minCompat && minCompat > 0) else runCatching { nativeAngelVersionUsable(version, minCompat) != 0 }.getOrDefault(version >= minCompat && minCompat > 0)
    fun embedMaskForSlots(mapReady: Boolean, mediaReady: Boolean): Int =
        if (!available) ((if (mapReady) 1 else 0) or (if (mediaReady) 2 else 0)) else runCatching { nativeEmbedMaskForSlots(if (mapReady) 1 else 0, if (mediaReady) 1 else 0) }.getOrDefault((if (mapReady) 1 else 0) or (if (mediaReady) 2 else 0))
    fun clampTouchCoord(pos: Float, origin: Float, span: Float, targetPx: Int): Float =
        if (!available) (if (targetPx <= 1) 0f else (if (span > 1f) (pos - origin) * targetPx.toFloat() / span else pos - origin).coerceIn(0f, (targetPx - 1).toFloat())) else runCatching { nativeClampTouchCoord(pos, origin, span, targetPx) }.getOrDefault(0f)
}
