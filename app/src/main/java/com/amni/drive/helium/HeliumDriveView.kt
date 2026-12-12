package com.amni.drive.helium
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.amni.drive.AmniDriveApp
import com.amni.drive.DriveController
import com.amni.drive.gate.AppCategory
import com.amni.drive.launcher.AppEntry
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.launcher.CarEngine
import com.amni.drive.launcher.CarMirror
import com.amni.drive.launcher.RealApps
import com.amni.drive.media.MediaBrowserHub
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.ui.AmniMapStudio
import com.amni.drive.ui.AmniPalette
import com.amni.drive.ui.AmniPreset
import com.amni.drive.ui.AppFont
import com.amni.drive.ui.DashChoices
import com.amni.drive.ui.DockButtons
import com.amni.drive.ui.HeadingFilter
import com.amni.drive.ui.NightModeSource
import com.amni.drive.ui.TileLayout
import com.amni.drive.ui.UiTheme
import com.amni.drive.ui.WebAppEntry
import com.amni.drive.ui.openOrInstallAmniMap
import com.amni.drive.ui.paletteFor
import com.amni.drive.ui.voicePlay
import com.amni.drive.update.OtaUpdater
import com.amni.drive.voice.VoiceSearch
import com.amni.drive.weather.WeatherService
import com.amni.drive.wire.AaAudioStreamer
import com.amni.drive.wire.AaPostTls
import com.amni.drive.wire.AoaProbeService
import com.amni.drive.wire.CarSession
import com.amni.drive.wire.WirelessAaService
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
class HeliumDriveView(
    context: Context,
    private val controller: DriveController,
    private val forceTutorial: Boolean = false,
    private val carMode: Boolean = false,
    private val surfaceDisplayId: Int = Display.DEFAULT_DISPLAY,
    private val startSettingsTab: Int = -1
) : SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback, SensorEventListener {
    data class LayoutSnapshot(
        val screen: Int,
        val mapRect: Rect,
        val mediaRect: Rect,
        val tileRect: Rect,
        val isLight: Boolean,
        val basemap: Int,
        val accentArgb: Int,
        val mapShape: String,
        val mediaShape: String = "rect",
        val appFont: AppFont = AppFont.ATKINSON_BOLD,
        val palette: AmniPalette = paletteFor(AmniPreset.AMNI_DARK, null),
        val focusMode: Boolean = false
    )
    private data class HitBox(val x: Float, val y: Float, val w: Float, val h: Float, val kind: Int, val arg: Int)
    companion object {
        private val slotLock = Any()
        private val usedSlots = BooleanArray(8)
        private fun allocSlot(car: Boolean): Int = synchronized(slotLock) {
            if (car && !usedSlots[1]) { usedSlots[1] = true; return@synchronized 1 }
            if (!car && !usedSlots[0]) { usedSlots[0] = true; return@synchronized 0 }
            val idx = (2..7).firstOrNull { !usedSlots[it] } ?: (0..7).firstOrNull { !usedSlots[it] } ?: if (car) 1 else 0
            usedSlots[idx] = true
            idx
        }
        private fun freeSlot(slot: Int) = synchronized(slotLock) {
            if (slot in 0..7) usedSlots[slot] = false
        }
    }
    val uiSlot: Int = allocSlot(carMode)
    private val _activeMediaPkg = MutableStateFlow<String?>(null)
    val activeMediaPkg: StateFlow<String?> = _activeMediaPkg
    var onLayoutSnapshot: ((LayoutSnapshot) -> Unit)? = null
    var onTileOpen: ((AppEntry) -> Unit)? = null
    var onWebOpen: ((WebAppEntry, String?) -> Unit)? = null
    var onNavFocus: (() -> Unit)? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())
    private val timeFmt = SimpleDateFormat("h:mm a", Locale.US)
    private val iconPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val headingFilter = HeadingFilter()
    private var surfaceReady = false
    @Volatile private var dockSeed = 0
    @Volatile private var curTheme = UiTheme()
    @Volatile private var embedFlags = 0
    @Volatile private var activePreset = AmniPreset.AMNI_DARK
    @Volatile private var lastLux: Float? = null
    @Volatile private var lastCarNight: Boolean? = null
    @Volatile private var lightSensorRegistered = false
    @Volatile private var hitBoxes: List<HitBox> = emptyList()
    @Volatile private var lastSnap: LayoutSnapshot? = null
    private var initialized = false
    private var dirty = true
    private var lastFrameNs = 0L
    private var renderW = 0
    private var renderH = 0
    private var insetTop = 0
    private var lastArtSrc: Bitmap? = null
    private val artPx = 128
    private var insetBottom = 0
    private var pixelBuf: ByteBuffer? = null
    private var frameBmp: Bitmap? = null
    private var tempF: Int? = null
    private var sortedApps: List<AppEntry> = emptyList()
    private val iconCache = HashMap<String, Bitmap>()
    private var pollJob: Job? = null
    private var weatherJob: Job? = null
    private var themeJob: Job? = null
    private var sensorJob: Job? = null
    private var liveStateJob: Job? = null
    private var tileApp: AppEntry? = null
    private var tileNativeMedia = false
    private val mediaPkgs = listOf(
        "com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music",
        "com.audible.application", "au.com.shiftyjelly.pocketcasts",
        "com.aspiro.tidal", "com.pandora.android", "com.amazon.mp3", "com.soundcloud.android",
        "deezer.android.app", "com.maxmpz.audioplayer", "org.videolan.vlc"
    )
    init {
        holder.addCallback(this)
        isFocusable = true
        isFocusableInTouchMode = true
        if (!carMode) {
            ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
                val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                if (sys.top != insetTop || sys.bottom != insetBottom) {
                    insetTop = sys.top
                    insetBottom = sys.bottom
                    HeliumCore.uiSetInsets(insetTop, insetBottom, uiSlot)
                    dirty = true
                }
                insets
            }
        }
    }
    fun setEmbedFlags(flags: Int) {
        if (embedFlags != flags) {
            embedFlags = flags
            if (initialized) pushThemeFlags()
            dirty = true
        }
    }
    fun hasUiButtonAt(px: Float, py: Float): Boolean {
        if (width <= 0 || height <= 0 || renderW <= 0 || renderH <= 0) return false
        val hx = px * renderW.toFloat() / width.toFloat()
        val hy = py * renderH.toFloat() / height.toFloat()
        return hitBoxes.any { b -> b.kind != 21 && b.kind != 40 && hx >= b.x && hx <= b.x + b.w && hy >= b.y && hy <= b.y + b.h }
    }
    private fun layoutToId(t: TileLayout?): Int = when (t?.canonical()) {
        TileLayout.TWIN_CHRONO -> 0
        TileLayout.SOLAR_ORBIT -> 1
        TileLayout.HORIZON_DIALS -> 3
        TileLayout.STACKED -> 7
        TileLayout.SPLIT_50 -> 8
        TileLayout.MAP_ONLY -> 9
        TileLayout.DRUM_3D -> 10
        TileLayout.MEDIA_FOCUS -> 12
        else -> 11
    }
    private fun idToLayout(id: Int): TileLayout = when (id) {
        0 -> TileLayout.TWIN_CHRONO
        1, 2 -> TileLayout.SOLAR_ORBIT
        3 -> TileLayout.HORIZON_DIALS
        7 -> TileLayout.STACKED
        4, 5, 8 -> TileLayout.SPLIT_50
        9 -> TileLayout.MAP_ONLY
        10 -> TileLayout.DRUM_3D
        12 -> TileLayout.MEDIA_FOCUS
        else -> TileLayout.MAP_FOCUS
    }
    private fun resolveActivePreset(th: UiTheme): AmniPreset {
        val curDark = !activePreset.light
        val decision = HeliumCore.autoNightMode(th.nightModeSource, lastCarNight, lastLux, curDark) ?: when (th.nightModeSource) {
            NightModeSource.CAR -> lastCarNight?.let { if (it) 1 else 0 } ?: -1
            NightModeSource.PHONE_SENSOR -> lastLux?.let { l -> if (curDark) (if (l >= 80f) 0 else 1) else (if (l <= 25f) 1 else 0) } ?: -1
            else -> -1
        }
        return when (decision) {
            0 -> th.dayPreset
            1 -> th.nightPreset
            else -> th.preset
        }
    }
    private fun syncLightSensor(want: Boolean) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        if (want && !lightSensorRegistered) {
            sm.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { s ->
                sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL)
                lightSensorRegistered = true
            }
        } else if (!want && lightSensorRegistered) {
            runCatching { sm.unregisterListener(this) }
            lightSensorRegistered = false
        }
    }
    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_LIGHT && event.values.isNotEmpty()) {
            lastLux = event.values[0]
            if (initialized && curTheme.nightModeSource == NightModeSource.PHONE_SENSOR) applyTheme(curTheme)
        }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    private fun applyTheme(th: UiTheme) {
        curTheme = th
        syncLightSensor(th.nightModeSource == NightModeSource.PHONE_SENSOR)
        val effPreset = resolveActivePreset(th)
        activePreset = effPreset
        val lId = layoutToId(th.tileLayout)
        val dMode = th.dockPosition.coerceIn(0, 2).also { dockSeed = it }
        HeliumCore.ensureFontLoaded(context, th.appFont)
        HeliumCore.uiSetFontScale(th.fontScale, uiSlot)
        HeliumCore.uiSetPrefs(effPreset.ordinal, lId, dMode, uiSlot)
        pushThemeFlags()
        val pal = paletteFor(effPreset, th.accent, th.highContrast)
        AmniMapStudio.syncHostTheme(context, pal.isLight, th.tileLayout.mapShape, if (th.basemap == 2) "sat" else null)
        dirty = true
    }
    private fun pushThemeFlags() {
        val th = curTheme
        HeliumCore.uiSetFlags(th.swapMapMedia, th.focusMode, th.dockMask.takeIf { it != 0 } ?: DockButtons.DEFAULT_MASK, th.highContrast, th.accent?.toInt() ?: 0, embedFlags, uiSlot)
    }
    private fun isLaunchableMediaPkg(pkg: String?): Boolean = !pkg.isNullOrBlank() && !DashChoices.isNavApp(pkg) && runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
    private fun isLaunchablePkg(pkg: String?): Boolean = !pkg.isNullOrBlank() && runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
    fun resolveDashMediaPkg(): String? {
        _activeMediaPkg.value?.takeIf { isLaunchableMediaPkg(it) }?.let { return it }
        DashChoices.mediaPkg(context)?.takeIf { isLaunchableMediaPkg(it) }?.let { return it }
        MediaSessionBridge.nowPlaying.value?.pkg?.takeIf { HeliumCore.isDrmStreamingPkg(it) != true && isLaunchableMediaPkg(it) }?.let { return it }
        val (pref, inst) = MediaBrowserHub.resolveTargetAudioPkg(context)
        return (pref ?: inst)?.takeIf { isLaunchableMediaPkg(it) }
    }
    private fun triggerLiveAppConnect() {
        val step = CarEngine.refresh(context)
        val msg = when (step) {
            CarEngine.Step.PAIR, CarEngine.Step.NO_HELPER -> "CHECK PHONE: Open Wireless debugging -> Pair device with pairing code"
            CarEngine.Step.NEEDS_OK, CarEngine.Step.HELPER_OFF -> "CHECK PHONE: Tap Allow in Shizuku"
            else -> "Connecting live native app window..."
        }
        VoiceSearch.postStatus(msg, 8500L)
        CarEngine.turnOn(context)
        refreshTileStatus()
        syncTelemetry()
        dirty = true
    }
    fun startHost() {
        val app = context.applicationContext as AmniDriveApp
        MediaSessionBridge.start(context)
        _activeMediaPkg.value = resolveDashMediaPkg()
        CarEngine.ensure(context)
        HeliumSettings.registerSlot(uiSlot, onWeb = { entry -> openCatalogEntry(entry) }, onTutorial = { openTutorial() })
        MediaBrowserHub.browseActionHook = { slot, kind, _ ->
            if (slot == uiSlot) {
                if (kind == 1) triggerVoiceSearch()
                else if (kind == 2) triggerLiveAppConnect()
            }
        }
        if (carMode) {
            CarEmbed.interceptHit = { x, y ->
                val winLoc = IntArray(2)
                getLocationInWindow(winLoc)
                hasUiButtonAt(x - winLoc[0], y - winLoc[1])
            }
        }
        liveStateJob?.cancel()
        liveStateJob = scope.launch {
            launch { OtaUpdater.state.collectLatest { if (initialized) { syncTelemetry(); dirty = true } } }
            launch { VoiceSearch.status.collectLatest { if (initialized) { syncTelemetry(); dirty = true } } }
            launch { DashChoices.changed.collectLatest { if (initialized) { syncTelemetry(); dirty = true } } }
            launch {
                CarApps.ready.collectLatest { rdy ->
                    if (initialized) {
                        if (_activeMediaPkg.value == null) _activeMediaPkg.value = resolveDashMediaPkg()
                        val curTile = tileApp
                        if (rdy && curTile != null && HeliumCore.uiGetPref(4, uiSlot) == 5 && HeliumCore.isDrmStreamingPkg(curTile.packageName) != true && isLaunchablePkg(curTile.packageName)) {
                            val isAud = curTile.category == AppCategory.MEDIA || mediaPkgs.contains(curTile.packageName) || MediaBrowserHub.isAudioApp(context, curTile.packageName)
                            val hasSplitMedia = curTheme.tileLayout.canonical() != TileLayout.MAP_ONLY && curTheme.tileLayout.canonical() != TileLayout.DRUM_3D
                            if (carMode && isAud && hasSplitMedia) {
                                _activeMediaPkg.value = curTile.packageName
                                goHome()
                            } else {
                                val idx = sortedApps.indexOfFirst { it.packageName == curTile.packageName }
                                tileNativeMedia = false
                                MediaBrowserHub.closeBrowseSession(uiSlot)
                                HeliumCore.uiSetText(10, "", uiSlot)
                                HeliumCore.uiOpenTile(idx, uiSlot)
                                onTileOpen?.invoke(curTile)
                            }
                        }
                        refreshTileStatus()
                        dirty = true
                    }
                }
            }
            launch {
                MediaSessionBridge.nowPlaying.collectLatest { np ->
                    if (initialized) {
                        if (_activeMediaPkg.value == null && np?.pkg != null && HeliumCore.isDrmStreamingPkg(np.pkg) != true && isLaunchablePkg(np.pkg)) _activeMediaPkg.value = np.pkg
                        syncTelemetry()
                        if (tileNativeMedia && HeliumCore.uiGetPref(4, uiSlot) == 5) MediaBrowserHub.refreshBrowseSlot(context, uiSlot)
                        dirty = true
                    }
                }
            }
        }
        scope.launch {
            val theme = runCatching { app.themeStore.theme.first() }.getOrNull() ?: UiTheme()
            val cfg = runCatching { app.configStore.config.first() }.getOrNull()
            curTheme = theme
            activePreset = resolveActivePreset(theme)
            val lId = layoutToId(theme.tileLayout)
            val dMode = theme.dockPosition.coerceIn(0, 2).also { dockSeed = it }
            val onb = carMode || startSettingsTab >= 0 || ((cfg?.onboardingCompleted ?: false) && !forceTutorial)
            HeliumCore.ensureFontLoaded(context, theme.appFont)
            HeliumCore.uiInit(context, activePreset.ordinal, lId, dMode, onb, uiSlot)
            HeliumCore.uiSetFontScale(theme.fontScale, uiSlot)
            HeliumCore.uiSetInsets(insetTop, insetBottom, uiSlot)
            HeliumCore.uiSetText(7, HeliumSettings.tabsText(), uiSlot)
            HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), uiSlot)
            pushThemeFlags()
            initialized = true
            syncLightSensor(theme.nightModeSource == NightModeSource.PHONE_SENSOR)
            if (startSettingsTab >= 0) openAllSettingsTab(startSettingsTab)
            refreshApps()
            syncTelemetry()
            dirty = true
        }
        themeJob?.cancel()
        themeJob = scope.launch {
            app.themeStore.theme.collectLatest { th -> if (initialized) applyTheme(th) else curTheme = th }
        }
        sensorJob?.cancel()
        sensorJob = scope.launch {
            AaPostTls.carSensors.collectLatest { s ->
                if (s.nightMode != lastCarNight) {
                    lastCarNight = s.nightMode
                    if (initialized && curTheme.nightModeSource == NightModeSource.CAR) applyTheme(curTheme)
                }
            }
        }
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                if (initialized) {
                    syncTelemetry()
                    val scr = HeliumCore.uiGetPref(4, uiSlot)
                    if (scr == 3 || scr == 4) refreshSettings()
                    if (scr == 5) refreshTileStatus()
                    if (HeliumCore.uiTick(0f, uiSlot) != 0) dirty = true
                }
                delay(500L)
            }
        }
        weatherJob?.cancel()
        weatherJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val loc = app.tracker.location.value
                if (loc != null) {
                    WeatherService.fetch(loc.latitude, loc.longitude)?.let { tempF = it.tempF; dirty = true }
                    delay(900000L)
                } else delay(5000L)
            }
        }
    }
    fun openTutorial() {
        tileNativeMedia = false
        HeliumCore.uiOpenTutorial(uiSlot)
        dirty = true
    }
    fun openAllSettingsTab(tab: Int) {
        tileNativeMedia = false
        MediaBrowserHub.closeBrowseSession(uiSlot)
        HeliumCore.uiSetText(7, HeliumSettings.tabsText(), uiSlot)
        HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), uiSlot)
        HeliumCore.uiOpenSettings(tab, uiSlot)
        HeliumSettings.onShow(context, tab)
        scope.launch {
            refreshSettings()
            dirty = true
        }
    }
    private fun stopScreenShareForStreaming() {
        if (AaAudioStreamer.armed.value) AaAudioStreamer.stopAll(context)
        if (CarMirror.live.value) CarMirror.stop(context)
    }
    private fun openStoreForPkg(pkg: String): Boolean {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return RealApps.openOnPhone(context, market) || RealApps.openOnPhone(context, web)
    }
    fun openCatalogEntry(entry: WebAppEntry) {
        if (!entry.isStreamingApp()) { openWebEntry(entry, null); return }
        stopScreenShareForStreaming()
        val sIdx = WebAppEntry.CATALOG.indexOfFirst { it.id == entry.id }.coerceAtLeast(0)
        val matchedIdx = sortedApps.indexOfFirst { a ->
            a.packageName in entry.nativePkgs || (entry.pkgHint.isNotBlank() && a.packageName.contains(entry.pkgHint, true) && !MediaBrowserHub.isAudioApp(context, a.packageName))
        }
        if (matchedIdx >= 0) { openApp(matchedIdx); return }
        val instPkg = entry.findInstalledPackage(context)
        if (instPkg != null) { launchEntryDecision(AppEntry(instPkg, "", entry.label, AppCategory.VIDEO), -100 - sIdx); return }
        val targetPkg = entry.nativePkgs.first()
        if (!carMode) { openStoreForPkg(targetPkg); return }
        tileApp = AppEntry(targetPkg, "", entry.label, AppCategory.VIDEO)
        tileNativeMedia = false
        MediaBrowserHub.closeBrowseSession(uiSlot)
        HeliumCore.uiOpenTile(-100 - sIdx, uiSlot)
        HeliumCore.uiSetText(10, "${entry.label} requires the native Android app (screen-sharing and web playback are blocked by streaming DRM).\t\tINSTALL NATIVE APP", uiSlot)
        onNavFocus?.invoke()
        dirty = true
    }
    fun openWebEntry(entry: WebAppEntry, sourcePkg: String?) {
        tileApp = null
        tileNativeMedia = false
        MediaBrowserHub.closeBrowseSession(uiSlot)
        HeliumCore.uiSetText(10, "", uiSlot)
        val sIdx = WebAppEntry.CATALOG.indexOfFirst { it.id == entry.id }
        HeliumCore.uiOpenTile(if (sIdx >= 0) -100 - sIdx else -2, uiSlot)
        onWebOpen?.invoke(entry, sourcePkg)
        dirty = true
    }
    fun openNativeMediaTile(entry: AppEntry, appIdx: Int) {
        tileApp = entry
        tileNativeMedia = true
        val cleanName = HeliumSettings.clean(entry.label).ifBlank { "Media" }
        HeliumCore.uiSetText(10, "NATIVE_MEDIA\t$cleanName", uiSlot)
        HeliumCore.uiSetText(6, "N\tOpening native $cleanName...\n", uiSlot)
        HeliumCore.uiOpenTile(appIdx, uiSlot)
        onNavFocus?.invoke()
        MediaBrowserHub.openBrowseSession(context, entry.packageName, uiSlot) { appLbl, rows ->
            if (tileNativeMedia) {
                HeliumCore.uiSetText(10, "NATIVE_MEDIA\t$appLbl", uiSlot)
                HeliumCore.uiSetText(6, rows, uiSlot)
                dirty = true
            }
        }
        dirty = true
    }
    fun stopHost() {
        Choreographer.getInstance().removeFrameCallback(this)
        syncLightSensor(false)
        if (carMode) CarEmbed.interceptHit = null
        liveStateJob?.cancel()
        pollJob?.cancel()
        weatherJob?.cancel()
        themeJob?.cancel()
        sensorJob?.cancel()
    }
    fun destroyHost() {
        stopHost()
        MediaBrowserHub.closeBrowseSession(uiSlot)
        HeliumSettings.unregisterSlot(uiSlot)
        freeSlot(uiSlot)
        scope.cancel()
        frameBmp?.recycle()
        frameBmp = null
        iconCache.values.forEach { runCatching { it.recycle() } }
        iconCache.clear()
    }
    fun refreshApps() {
        scope.launch(Dispatchers.IO) {
            val raw = runCatching { controller.apps() }.getOrDefault(emptyList())
            val ranked = raw.sortedWith(compareBy<AppEntry>(
                { entry ->
                    val navIdx = DashChoices.NAV_CANDIDATES.indexOfFirst { it.first == entry.packageName }
                    val audIdx = mediaPkgs.indexOf(entry.packageName)
                    when {
                        audIdx >= 0 -> audIdx
                        navIdx >= 0 -> 20 + navIdx
                        DashChoices.isNavApp(entry.packageName) -> 35
                        else -> 1000
                    }
                },
                { it.label.lowercase(Locale.US) }
            ))
            val shown = ranked.take(48)
            sortedApps = shown
            val listText = shown.joinToString("\n") { appEntry ->
                val isNav = DashChoices.isNavApp(appEntry.packageName)
                val isAudio = !isNav && (appEntry.category == com.amni.drive.gate.AppCategory.MEDIA || mediaPkgs.contains(appEntry.packageName) || MediaBrowserHub.isAudioApp(context, appEntry.packageName))
                val isDrm = !isAudio && HeliumCore.isDrmStreamingPkg(appEntry.packageName) == true
                val sub = if (isNav) "Navigation" else if (isAudio) "Music & Audio" else if (isDrm) "Streaming Video" else "Installed App"
                val mediaTag = if (isNav || isAudio) "1" else "0"
                "${HeliumSettings.clean(appEntry.label).take(24)}\t$sub\t$mediaTag"
            }
            HeliumCore.uiSetText(5, listText, uiSlot)
            shown.forEach { entry ->
                if (!iconCache.containsKey(entry.packageName)) {
                    runCatching {
                        val d = context.packageManager.getApplicationIcon(entry.packageName)
                        val b = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
                        val cv = Canvas(b)
                        d.setBounds(0, 0, 72, 72)
                        d.draw(cv)
                        synchronized(iconCache) { iconCache[entry.packageName] = b }
                    }
                }
            }
            if (HeliumCore.uiTick(0f, uiSlot) != 0) dirty = true
        }
    }
    private suspend fun refreshSettings() {
        val q = if (HeliumCore.uiGetPref(25, uiSlot) != 0) HeliumCore.uiGetSearch(uiSlot) else ""
        val rows = runCatching { HeliumSettings.build(context, HeliumCore.uiGetPref(5, uiSlot), q, uiSlot) }.getOrElse { "N\tSettings could not load: ${HeliumSettings.clean(it.message ?: "error")}\n" }
        HeliumCore.uiSetText(6, rows, uiSlot)
        if (HeliumCore.uiTick(0f, uiSlot) != 0) dirty = true
        dirty = true
    }
    private fun refreshTileStatus() {
        if (tileNativeMedia) return
        val app = tileApp
        if (app == null || CarApps.ready.value) { HeliumCore.uiSetText(10, "", uiSlot); return }
        val installed = runCatching { context.packageManager.getLaunchIntentForPackage(app.packageName) != null }.getOrDefault(false)
        if (!installed) {
            HeliumCore.uiSetText(10, "${app.label} requires the native Android app (screen-sharing and web playback are blocked by streaming DRM).\t\tINSTALL NATIVE APP", uiSlot)
            return
        }
        val st = CarEngine.refresh(context)
        val isAudio = mediaPkgs.contains(app.packageName) || MediaBrowserHub.isAudioApp(context, app.packageName)
        val extraBtn = if (isAudio) "\tPLAY AUDIO NOW" else "\tOPEN NATIVE APP"
        val hint = com.amni.drive.shell.SelfAdb.detail.value.takeIf { it.isNotBlank() && com.amni.drive.shell.SelfAdb.state.value == com.amni.drive.shell.SelfAdb.State.FAILED } ?: st.hint
        HeliumCore.uiSetText(10, "${app.label}: $hint\t${st.button}$extraBtn", uiSlot)
    }
    private fun pushArt(src: Bitmap?) {
        if (src === lastArtSrc) return
        lastArtSrc = src
        val b = src?.takeIf { !it.isRecycled }?.let { s0 -> runCatching { val sw = if (s0.config == Bitmap.Config.ARGB_8888) s0 else s0.copy(Bitmap.Config.ARGB_8888, false); Bitmap.createScaledBitmap(sw, artPx, artPx, true).also { if (sw !== s0 && sw !== it) sw.recycle() } }.getOrNull() }
        if (b == null) { HeliumCore.uiSetArt(null, 0, 0, uiSlot); dirty = true; return }
        val buf = ByteBuffer.allocateDirect(artPx * artPx * 4)
        b.copyPixelsToBuffer(buf)
        if (b !== src) b.recycle()
        buf.rewind()
        HeliumCore.uiSetArt(buf, artPx, artPx, uiSlot)
        dirty = true
    }
    private fun syncTelemetry() {
        val app = context.applicationContext as AmniDriveApp
        val loc = app.tracker.location.value
        val speedKnown = loc != null && loc.hasSpeed()
        val mph = if (speedKnown && loc != null) (loc.speed * 2.23694f).roundToInt().coerceAtLeast(0) else 0
        val heading = if (loc != null) headingFilter.update(if (loc.hasBearing()) loc.bearing else null, if (loc.hasSpeed()) loc.speed else null, null) else null
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        @Suppress("DEPRECATION")
        val btOn = runCatching { am != null && (am.isBluetoothA2dpOn || am.isBluetoothScoOn) }.getOrDefault(false)
        val np = MediaSessionBridge.nowPlaying.value
        val musicActive = np?.playing ?: (am?.isMusicActive == true)
        val (prefPkg, instPkg) = MediaBrowserHub.resolveTargetAudioPkg(context)
        val fallbackPkg = prefPkg ?: instPkg
        val fallbackLabel = fallbackPkg?.let { p -> runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull() }
        val chosenMap = DashChoices.resolveMapPkg(context)
        val mapOk = runCatching { context.packageManager.getPackageInfo(chosenMap, 0); true }.getOrDefault(false)
        val chosenMapLabel = DashChoices.mapLabel(context, chosenMap)
        val wirelessOn = WirelessAaService.state.value.running
        val ota = OtaUpdater.state.value
        val voiceMsg = VoiceSearch.status.value
        val otaNotice = ota.statusMsg?.takeIf { it.isNotBlank() && (ota.pendingInstallApkPath != null || ota.checking || it.startsWith("UNLOCK") || it.startsWith("ALLOW")) } ?: ota.errorMsg?.takeIf { it.isNotBlank() }
        val tf = tempF
        val otaState = HeliumCore.otaBannerState(ota.downloadingId != null || ota.checking, ota.pendingInstallApkPath != null, voiceMsg != null || otaNotice != null, com.amni.drive.update.OtaBannerHook.actionable(ota.hasActionableBanner))
        HeliumCore.uiSetTelemetryState(mph, tf ?: 0, btOn, musicActive, mapOk, wirelessOn, otaState, uiSlot)
        HeliumCore.uiSetLive(MediaSessionBridge.progressPermille(), heading?.roundToInt() ?: -1, tf != null, speedKnown, uiSlot)
        HeliumCore.uiSetText(0, timeFmt.format(Date()), uiSlot)
        HeliumCore.uiSetText(1, np?.title?.takeIf { it.isNotBlank() } ?: (if (musicActive) "${fallbackLabel ?: "Audio"} playing" else if (fallbackLabel != null) "Tap PLAY or pick $fallbackLabel" else ""), uiSlot)
        HeliumCore.uiSetText(2, np?.artist?.takeIf { it.isNotBlank() } ?: (if (np == null && fallbackLabel != null) "Tap card to switch music app" else ""), uiSlot)
        HeliumCore.uiSetText(3, np?.appLabel?.takeIf { it.isNotBlank() } ?: fallbackLabel ?: "", uiSlot)
        HeliumCore.uiSetText(13, np?.album?.takeIf { it.isNotBlank() } ?: "", uiSlot)
        pushArt(np?.art)
        HeliumCore.uiSetText(8, HeliumLive.navLine(loc != null, heading, if (speedKnown) mph else null), uiSlot)
        val mapSub = when {
            chosenMap != CarEmbed.MAP_PKG && !CarApps.ready.value -> "$chosenMapLabel · Tap here to show live on car dash"
            chosenMap != CarEmbed.MAP_PKG -> "Tap to open $chosenMapLabel"
            !mapOk -> "Tap to install Amni-Map"
            !carMode && CarEmbed.carMap.value -> "Map is on the car screen"
            else -> "Tap to open Amni-Map"
        }
        HeliumCore.uiSetText(9, mapSub, uiSlot)
        val otaTxt = when {
            voiceMsg != null -> "VOICE: $voiceMsg"
            ota.downloadingId != null -> "DOWNLOADING UPDATE ${(ota.downloadProgress * 100f).toInt().coerceIn(0, 100)}%"
            ota.checking -> "CHECKING FOR UPDATES..."
            ota.errorMsg != null -> "UPDATE ERROR - TAP FOR DETAILS"
            otaNotice != null -> otaNotice
            ota.pendingInstallApkPath != null -> "FINISH INSTALL - TAP HERE"
            ota.selfUpdateAvailable -> "Drive v${ota.selfRelease?.versionName ?: ""} Ready"
            ota.apps.firstOrNull { it.app.id == "amni-map" }?.installed == false -> "Install Amni-Map"
            else -> "Up To Date"
        }
        HeliumCore.uiSetText(4, otaTxt, uiSlot)
    }
    fun triggerVoiceSearch() {
        voicePlay(context, onMapSearch = { if (HeliumCore.uiGetPref(4, uiSlot) != 0) goHome() }) {
            syncTelemetry()
            dirty = true
        }
        syncTelemetry()
        dirty = true
    }
    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        lastFrameNs = System.nanoTime()
        dirty = true
        if (!carMode) ViewCompat.requestApplyInsets(this)
        Choreographer.getInstance().postFrameCallback(this)
    }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (width != renderW || height != renderH) {
            renderW = width
            renderH = height
            pixelBuf = ByteBuffer.allocateDirect(width * height * 4)
            frameBmp?.recycle()
            frameBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }
        if (!carMode) ViewCompat.requestApplyInsets(this)
        dirty = true
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        Choreographer.getInstance().removeFrameCallback(this)
    }
    private fun collectHitsAndRects(): Int {
        val count = HeliumCore.uiGetPref(11, uiSlot).coerceIn(0, 512)
        val boxes = ArrayList<HitBox>(count)
        for (i in 0 until count) {
            val base = 100 + i * 6
            boxes.add(HitBox(HeliumCore.uiGetPref(base, uiSlot).toFloat(), HeliumCore.uiGetPref(base + 1, uiSlot).toFloat(), HeliumCore.uiGetPref(base + 2, uiSlot).toFloat(), HeliumCore.uiGetPref(base + 3, uiSlot).toFloat(), HeliumCore.uiGetPref(base + 4, uiSlot), HeliumCore.uiGetPref(base + 5, uiSlot)))
        }
        hitBoxes = boxes
        val scr = HeliumCore.uiGetPref(4, uiSlot)
        val mapR = Rect(HeliumCore.uiGetPref(12, uiSlot), HeliumCore.uiGetPref(13, uiSlot), HeliumCore.uiGetPref(12, uiSlot) + HeliumCore.uiGetPref(14, uiSlot), HeliumCore.uiGetPref(13, uiSlot) + HeliumCore.uiGetPref(15, uiSlot))
        val medR = Rect(HeliumCore.uiGetPref(16, uiSlot), HeliumCore.uiGetPref(17, uiSlot), HeliumCore.uiGetPref(16, uiSlot) + HeliumCore.uiGetPref(18, uiSlot), HeliumCore.uiGetPref(17, uiSlot) + HeliumCore.uiGetPref(19, uiSlot))
        val tileR = Rect(HeliumCore.uiGetPref(6, uiSlot), HeliumCore.uiGetPref(7, uiSlot), HeliumCore.uiGetPref(6, uiSlot) + HeliumCore.uiGetPref(8, uiSlot), HeliumCore.uiGetPref(7, uiSlot) + HeliumCore.uiGetPref(9, uiSlot))
        val pal = paletteFor(activePreset, curTheme.accent, curTheme.highContrast)
        val snap = LayoutSnapshot(scr, mapR, medR, tileR, pal.isLight, curTheme.basemap, pal.acc, curTheme.tileLayout.mapShape, curTheme.tileLayout.mediaShape, curTheme.appFont, pal, curTheme.focusMode)
        if (snap != lastSnap) {
            lastSnap = snap
            main.post { onLayoutSnapshot?.invoke(snap) }
        }
        return scr
    }
    fun exitFocusMode() {
        scope.launch { (context.applicationContext as AmniDriveApp).themeStore.setFocusMode(false) }
    }
    override fun doFrame(frameTimeNanos: Long) {
        if (!surfaceReady) return
        val dt = ((frameTimeNanos - lastFrameNs).coerceIn(1_000_000L, 50_000_000L)) / 1_000_000_000f
        lastFrameNs = frameTimeNanos
        if (initialized) {
            if (HeliumCore.uiTick(dt, uiSlot) != 0) dirty = true
            drainActions()
            if (dirty && renderW > 0 && renderH > 0) {
                val buf = pixelBuf
                val bmp = frameBmp
                var renderedScreen = -1
                val ok = buf != null && bmp != null && HeliumCore.withUiSlot(uiSlot) {
                    val got = HeliumCore.uiRenderInset(buf, renderW, renderH, if (carMode) 0 else insetTop, if (carMode) 0 else insetBottom, uiSlot) >= renderW * renderH * 4
                    if (got) renderedScreen = collectHitsAndRects()
                    got
                }
                if (ok && buf != null && bmp != null) {
                    buf.rewind()
                    bmp.copyPixelsFromBuffer(buf)
                    val c = holder.lockCanvas()
                    if (c != null) {
                        try {
                            c.drawBitmap(bmp, 0f, 0f, null)
                            if (renderedScreen == 1) drawAppIcons(c)
                        } finally { holder.unlockCanvasAndPost(c) }
                    }
                    dirty = false
                }
            }
        }
        Choreographer.getInstance().postFrameCallback(this)
    }
    private fun drawAppIcons(c: Canvas) {
        val apps = sortedApps
        val s = (minOf(renderW, renderH).toFloat() / 450f).coerceIn(1f, 2.5f)
        val topClip = ((if (carMode) 0 else insetTop).toFloat() + 107f * s).toInt()
        val botClip = renderH - (if (carMode) 0 else insetBottom)
        if (botClip <= topClip) return
        c.save()
        try {
            c.clipRect(0, topClip, renderW, botClip)
            hitBoxes.forEach { b ->
                if (b.kind == 40) {
                    val entry = apps.getOrNull(b.arg) ?: return@forEach
                    val ic = synchronized(iconCache) { iconCache[entry.packageName] } ?: return@forEach
                    if (!ic.isRecycled) c.drawBitmap(ic, null, Rect(b.x.toInt(), b.y.toInt(), (b.x + b.w).toInt(), (b.y + b.h).toInt()), iconPaint)
                }
            }
        } finally { c.restore() }
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!initialized || width <= 0 || height <= 0 || renderW <= 0 || renderH <= 0) return true
        val act = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> 0
            MotionEvent.ACTION_MOVE -> 1
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 2
            else -> return true
        }
        val hx = event.x * renderW.toFloat() / width.toFloat()
        val hy = event.y * renderH.toFloat() / height.toFloat()
        HeliumCore.uiTouch(act, hx, hy, renderW.toFloat(), renderH.toFloat(), uiSlot)
        drainActions()
        dirty = true
        return true
    }
    private fun drainActions() {
        var guard = 0
        while (guard < 8) {
            val packed = HeliumCore.uiPollAction(uiSlot)
            if (packed == 0) break
            guard++
            dispatchAction(packed ushr 16, packed and 0xFFFF)
        }
    }
    private fun dispatchAction(actId: Int, arg: Int) {
        val app = context.applicationContext as AmniDriveApp
        when (actId) {
            1 -> { MediaBrowserHub.triggerPlayPause(context); syncTelemetry(); dirty = true }
            2 -> { MediaBrowserHub.triggerPrev(context); syncTelemetry(); dirty = true }
            3 -> { MediaBrowserHub.triggerNext(context); syncTelemetry(); dirty = true }
            4 -> openApp(arg)
            5 -> {
                val chosenMap = DashChoices.resolveMapPkg(context)
                if (chosenMap == CarEmbed.MAP_PKG) {
                    openOrInstallAmniMap(context, scope)
                } else {
                    context.packageManager.getLaunchIntentForPackage(chosenMap)?.let { RealApps.openOnPhone(context, it) }
                    if (!CarApps.ready.value) triggerLiveAppConnect()
                }
            }
            6 -> openSystemAudioPanel()
            7 -> runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            8 -> runCatching { AoaProbeService.claim(context) }
            9 -> if (WirelessAaService.state.value.running) WirelessAaService.stop(context) else WirelessAaService.start(context)
            10 -> triggerVoiceSearch()
            11 -> {
                if (VoiceSearch.status.value != null) {
                    VoiceSearch.stop()
                    VoiceSearch.postStatus(null, 0L)
                    syncTelemetry()
                    dirty = true
                } else {
                    val hadError = OtaUpdater.state.value.errorMsg != null
                    if (hadError) openAllSettingsTab(HeliumSettings.tabIndexFor("ABOUT"))
                    scope.launch {
                        val ok = OtaUpdater.installPrimaryAction(context)
                        if (!ok && OtaUpdater.state.value.errorMsg != null && !hadError) openAllSettingsTab(HeliumSettings.tabIndexFor("ABOUT"))
                        syncTelemetry()
                        dirty = true
                    }
                }
            }
            14 -> { tileNativeMedia = false; MediaBrowserHub.closeBrowseSession(uiSlot); HeliumCore.uiSetText(7, HeliumSettings.tabsText(), uiSlot); HeliumCore.uiSetText(11, HeliumSettings.themeNamesText(), uiSlot); HeliumSettings.onShow(context, arg); scope.launch { refreshSettings() } }
            15 -> {
                if (tileNativeMedia && HeliumCore.uiGetPref(4, uiSlot) == 5) {
                    MediaBrowserHub.tapBrowseRow(arg, uiSlot)
                    syncTelemetry()
                    dirty = true
                } else {
                    scope.launch { HeliumSettings.tap(arg, uiSlot); refreshSettings(); applyTheme(app.themeStore.theme.first()); delay(700L); refreshSettings() }
                }
            }
            16 -> triggerLiveAppConnect()
            17 -> scope.launch { app.themeStore.setSwapMapMedia(arg != 0) }
            18 -> scope.launch { app.themeStore.setFocusMode(arg != 0) }
            19 -> scope.launch { refreshSettings() }
            20 -> openCatalogEntry(WebAppEntry.CATALOG.getOrElse(arg) { WebAppEntry.CATALOG.first() })
            21 -> {
                val entry = tileApp
                if (entry == null) { goHome(); return }
                val installed = runCatching { context.packageManager.getLaunchIntentForPackage(entry.packageName) != null }.getOrDefault(false)
                if (!installed) {
                    openStoreForPkg(entry.packageName)
                    goHome()
                } else if (tileNativeMedia) {
                    if (HeliumCore.isDrmStreamingPkg(entry.packageName) == true || entry.category == AppCategory.VIDEO) stopScreenShareForStreaming()
                    MediaBrowserHub.openNativeApp(context, entry.packageName)
                    syncTelemetry()
                    dirty = true
                } else {
                    val isAud = mediaPkgs.contains(entry.packageName) || MediaBrowserHub.isAudioApp(context, entry.packageName)
                    if (isAud) {
                        DashChoices.setMediaPkg(context, entry.packageName)
                        _activeMediaPkg.value = entry.packageName
                        runCatching { MediaBrowserHub.wakeAndPlay(context, entry.packageName) }
                        goHome()
                    } else {
                        stopScreenShareForStreaming()
                        MediaBrowserHub.openNativeApp(context, entry.packageName)
                        openNativeMediaTile(entry, -1)
                    }
                }
            }
            22 -> {
                tileApp = null
                tileNativeMedia = false
                MediaBrowserHub.closeBrowseSession(uiSlot)
                HeliumCore.uiSetText(10, "", uiSlot)
                curTheme = curTheme.copy(tileLayout = idToLayout(arg))
                val pal = paletteFor(activePreset, curTheme.accent, curTheme.highContrast)
                AmniMapStudio.syncHostTheme(context, pal.isLight, curTheme.tileLayout.mapShape, if (curTheme.basemap == 2) "sat" else null)
                onNavFocus?.invoke()
                if (!carMode && CarEmbed.carMap.value) openOrInstallAmniMap(context, scope)
                syncTelemetry()
                dirty = true
            }
            12 -> {
                val pIdx = HeliumCore.uiGetPref(0, uiSlot)
                val lId = HeliumCore.uiGetPref(1, uiSlot)
                val dMode = HeliumCore.uiGetPref(2, uiSlot).coerceIn(0, 2)
                val onb = HeliumCore.uiGetPref(3, uiSlot) != 0
                scope.launch {
                    app.themeStore.setPreset(AmniPreset.entries.getOrElse(pIdx) { AmniPreset.AMNI_DARK })
                    app.themeStore.setTileLayout(idToLayout(lId))
                    if (dMode != dockSeed) app.themeStore.setDockPosition(dMode)
                    if (onb) app.configStore.setOnboardingCompleted(true)
                }
            }
        }
    }
    private fun goHome() {
        tileApp = null
        tileNativeMedia = false
        MediaBrowserHub.closeBrowseSession(uiSlot)
        HeliumCore.uiSetText(10, "", uiSlot)
        HeliumCore.uiInitHeadless(activePreset.ordinal, layoutToId(curTheme.tileLayout), curTheme.dockPosition.coerceIn(0, 2), true, uiSlot)
        HeliumCore.uiSetFontScale(curTheme.fontScale, uiSlot)
        HeliumCore.uiSetInsets(insetTop, insetBottom, uiSlot)
        pushThemeFlags()
        onNavFocus?.invoke()
        syncTelemetry()
        dirty = true
    }
    private fun openApp(index: Int) {
        val entry = sortedApps.getOrNull(index) ?: return
        launchEntryDecision(entry, index)
    }
    private fun launchEntryDecision(entry: AppEntry, tileIdx: Int) {
        tileApp = entry
        val isMap = entry.packageName == CarEmbed.MAP_PKG
        val isThirdPartyNav = !isMap && DashChoices.isNavApp(entry.packageName)
        if (isMap) {
            DashChoices.setMapPkg(context, CarEmbed.MAP_PKG)
            if (carMode) CarEmbed.open(context, entry, surfaceDisplayId) else openOrInstallAmniMap(context, scope)
            goHome()
            dirty = true
            return
        }
        if (isThirdPartyNav) {
            DashChoices.setMapPkg(context, entry.packageName)
            if (!CarApps.ready.value) {
                if (carMode) triggerLiveAppConnect() else CarEngine.ensure(context)
                context.packageManager.getLaunchIntentForPackage(entry.packageName)?.let { RealApps.openOnPhone(context, it) }
            } else if (!carMode && CarSession.live.value) {
                context.packageManager.getLaunchIntentForPackage(entry.packageName)?.let { RealApps.openOnPhone(context, it) }
            }
            goHome()
            dirty = true
            return
        }
        val isAudio = !isMap && (entry.category == AppCategory.MEDIA || mediaPkgs.contains(entry.packageName) || MediaBrowserHub.isAudioApp(context, entry.packageName))
        val isDrm = !isAudio && HeliumCore.isDrmStreamingPkg(entry.packageName) == true
        val webEntry = if (isAudio || isDrm) null else WebAppEntry.matchPackage(entry.packageName)
        if (isDrm || entry.category == AppCategory.VIDEO) stopScreenShareForStreaming()
        if (!isMap && !isDrm && (isAudio || entry.category == AppCategory.VIDEO)) _activeMediaPkg.value = entry.packageName
        if (isAudio) {
            DashChoices.setMediaPkg(context, entry.packageName)
            MediaBrowserHub.probeRecentMedia(context, force = true)
            if (MediaSessionBridge.nowPlaying.value?.playing != true) runCatching { MediaBrowserHub.wakeAndPlay(context, entry.packageName) }
        }
        if (!CarApps.ready.value && carMode && !isDrm) CarEngine.ensure(context)
        when (HeliumCore.tileOpenDecide(isMap, isDrm, webEntry != null, isAudio, CarApps.ready.value, carMode)) {
            0 -> {
                if (carMode) CarEmbed.open(context, entry, surfaceDisplayId) else openOrInstallAmniMap(context, scope)
                goHome()
            }
            1 -> {
                val hasSplitMedia = curTheme.tileLayout.canonical() != TileLayout.MAP_ONLY && curTheme.tileLayout.canonical() != TileLayout.DRUM_3D
                if (carMode && isAudio && hasSplitMedia) {
                    goHome()
                } else {
                    tileNativeMedia = false
                    MediaBrowserHub.closeBrowseSession(uiSlot)
                    HeliumCore.uiSetText(10, "", uiSlot)
                    HeliumCore.uiOpenTile(tileIdx, uiSlot)
                    onTileOpen?.invoke(entry)
                }
            }
            2 -> if (webEntry != null) openWebEntry(webEntry, entry.packageName)
            3 -> {
                if (isDrm) MediaBrowserHub.openNativeApp(context, entry.packageName)
                openNativeMediaTile(entry, tileIdx)
            }
            4 -> {
                val launched = MediaBrowserHub.openNativeApp(context, entry.packageName) || (context.packageManager.getLaunchIntentForPackage(entry.packageName)?.let { RealApps.openOnPhone(context, it) } == true)
                if (launched) { goHome(); return }
                openNativeMediaTile(entry, tileIdx)
            }
            else -> {
                tileNativeMedia = false
                MediaBrowserHub.closeBrowseSession(uiSlot)
                HeliumCore.uiOpenTile(tileIdx, uiSlot)
                onNavFocus?.invoke()
                refreshTileStatus()
            }
        }
        dirty = true
    }
    private fun openSystemAudioPanel() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI) }
    }
}
