package com.amni.drive.helium
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.amni.drive.AmniDriveApp
import com.amni.drive.DriveController
import com.amni.drive.launcher.AppEntry
import com.amni.drive.media.MediaBrowserHub
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.ui.AmniPreset
import com.amni.drive.ui.TileLayout
import com.amni.drive.update.OtaUpdater
import com.amni.drive.voice.VoiceSearch
import com.amni.drive.weather.WeatherService
import com.amni.drive.wire.AoaProbeService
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
class HeliumDriveView(
    context: Context,
    private val controller: DriveController,
    private val forceTutorial: Boolean = false
) : SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val timeFmt = SimpleDateFormat("h:mm a", Locale.US)
    private var surfaceReady = false
    private var initialized = false
    private var dirty = true
    private var lastFrameNs = 0L
    private var renderW = 0
    private var renderH = 0
    private var insetTop = 0
    private var insetBottom = 0
    private var pixelBuf: ByteBuffer? = null
    private var frameBmp: Bitmap? = null
    private var tempF = 72
    private var sortedApps: List<AppEntry> = emptyList()
    private var pollJob: Job? = null
    private var weatherJob: Job? = null
    private val mediaPkgs = listOf(
        "com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music",
        "com.audible.application", "au.com.shiftyjelly.pocketcasts", "com.google.android.youtube",
        "com.aspiro.tidal", "com.pandora.android", "com.amazon.mp3", "com.soundcloud.android",
        "org.videolan.vlc", "com.amniscient.map"
    )
    init {
        holder.addCallback(this)
        isFocusable = true
        isFocusableInTouchMode = true
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            if (sys.top != insetTop || sys.bottom != insetBottom) {
                insetTop = sys.top
                insetBottom = sys.bottom
                HeliumCore.uiSetInsets(insetTop, insetBottom)
                dirty = true
            }
            insets
        }
    }
    private fun layoutToId(t: TileLayout?): Int = when (t) {
        TileLayout.TWIN_CHRONO -> 0
        TileLayout.SOLAR_ORBIT -> 1
        TileLayout.ORB_CENTER -> 2
        TileLayout.HORIZON_DIALS -> 3
        TileLayout.HEX_COCKPIT -> 4
        TileLayout.CAPSULE_DECK -> 5
        TileLayout.ASYM_TRIPTYCH -> 7
        TileLayout.BALANCED -> 7
        TileLayout.SPLIT_50 -> 8
        TileLayout.MAP_ONLY -> 9
        else -> 10
    }
    private fun idToLayout(id: Int): TileLayout = when (id) {
        0 -> TileLayout.TWIN_CHRONO
        1 -> TileLayout.SOLAR_ORBIT
        2 -> TileLayout.ORB_CENTER
        3 -> TileLayout.HORIZON_DIALS
        4 -> TileLayout.HEX_COCKPIT
        5 -> TileLayout.CAPSULE_DECK
        7 -> TileLayout.BALANCED
        8 -> TileLayout.SPLIT_50
        9 -> TileLayout.MAP_ONLY
        else -> TileLayout.DRUM_3D
    }
    fun startHost() {
        val app = context.applicationContext as AmniDriveApp
        MediaSessionBridge.start(context)
        scope.launch {
            val theme = runCatching { app.themeStore.theme.first() }.getOrNull()
            val cfg = runCatching { app.configStore.config.first() }.getOrNull()
            val pIdx = theme?.preset?.ordinal ?: 0
            val lId = layoutToId(theme?.tileLayout)
            val dMode = theme?.dockPosition?.coerceIn(0, 1) ?: 1
            val onb = (cfg?.onboardingCompleted ?: false) && !forceTutorial
            HeliumCore.uiInit(context, pIdx, lId, dMode, onb)
            HeliumCore.uiSetInsets(insetTop, insetBottom)
            HeliumCore.uiSetText(7, HeliumSettings.tabsText())
            initialized = true
            refreshApps()
            syncTelemetry()
            dirty = true
        }
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                if (initialized) {
                    syncTelemetry()
                    if (HeliumCore.uiGetPref(4) == 4) refreshSettings()
                    if (HeliumCore.uiTick(0f) != 0) dirty = true
                }
                delay(500L)
            }
        }
        weatherJob?.cancel()
        weatherJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val loc = app.tracker.location.value
                if (loc != null) {
                    WeatherService.fetch(loc.latitude, loc.longitude)?.let {
                        tempF = it.tempF
                        dirty = true
                    }
                    delay(900000L)
                } else delay(5000L)
            }
        }
    }
    fun stopHost() {
        Choreographer.getInstance().removeFrameCallback(this)
        pollJob?.cancel()
        weatherJob?.cancel()
    }
    fun destroyHost() {
        stopHost()
        scope.cancel()
        frameBmp?.recycle()
        frameBmp = null
    }
    fun refreshApps() {
        scope.launch(Dispatchers.IO) {
            val raw = runCatching { controller.apps() }.getOrDefault(emptyList())
            val ranked = raw.sortedWith(compareBy<AppEntry>(
                { val idx = mediaPkgs.indexOf(it.packageName); if (idx >= 0) idx else 1000 },
                { it.label.lowercase(Locale.US) }
            ))
            sortedApps = ranked
            val listText = ranked.take(18).joinToString("\n") { it.label.take(18) }
            HeliumCore.uiSetText(5, listText)
            if (HeliumCore.uiTick(0f) != 0) dirty = true
        }
    }
    private suspend fun refreshSettings() {
        val rows = runCatching { HeliumSettings.build(context, HeliumCore.uiGetPref(5)) }.getOrElse { "N\tSettings could not load: ${HeliumSettings.clean(it.message ?: "error")}\n" }
        HeliumCore.uiSetText(6, rows)
        if (HeliumCore.uiTick(0f) != 0) dirty = true
        dirty = true
    }
    private fun syncTelemetry() {
        val app = context.applicationContext as AmniDriveApp
        val loc = app.tracker.location.value
        val mph = if (loc != null && loc.hasSpeed()) (loc.speed * 2.23694f).roundToInt().coerceAtLeast(0) else 0
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        @Suppress("DEPRECATION")
        val btOn = runCatching { am != null && (am.isBluetoothA2dpOn || am.isBluetoothScoOn) }.getOrDefault(false)
        val np = MediaSessionBridge.nowPlaying.value
        val mapOk = runCatching { context.packageManager.getPackageInfo("com.amniscient.map", 0); true }.getOrDefault(false)
        val wirelessOn = WirelessAaService.state.value.running
        val ota = OtaUpdater.state.value
        HeliumCore.uiSetTelemetry(mph, tempF, btOn, np?.playing == true, mapOk, wirelessOn, ota.hasActionableBanner)
        HeliumCore.uiSetText(0, timeFmt.format(Date()))
        HeliumCore.uiSetText(1, np?.title?.takeIf { it.isNotBlank() } ?: "No Media Active")
        HeliumCore.uiSetText(2, np?.artist?.takeIf { it.isNotBlank() } ?: "Tap Media App To Play")
        HeliumCore.uiSetText(3, np?.appLabel?.takeIf { it.isNotBlank() } ?: "BT Audio")
        val otaTxt = when {
            ota.selfUpdateAvailable -> "Drive v${ota.selfRelease?.versionName ?: ""} Ready"
            ota.bundledMapMissing -> "Install Amni-Map"
            ota.bundledMapUpdateReady -> "Update Amni-Map"
            else -> "Up To Date"
        }
        HeliumCore.uiSetText(4, otaTxt)
    }
    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        lastFrameNs = System.nanoTime()
        dirty = true
        ViewCompat.requestApplyInsets(this)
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
        ViewCompat.requestApplyInsets(this)
        dirty = true
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        Choreographer.getInstance().removeFrameCallback(this)
    }
    override fun doFrame(frameTimeNanos: Long) {
        if (!surfaceReady) return
        val dt = ((frameTimeNanos - lastFrameNs).coerceIn(1_000_000L, 50_000_000L)) / 1_000_000_000f
        lastFrameNs = frameTimeNanos
        if (initialized) {
            if (HeliumCore.uiTick(dt) != 0) dirty = true
            drainActions()
            if (dirty && renderW > 0 && renderH > 0) {
                val buf = pixelBuf
                val bmp = frameBmp
                if (buf != null && bmp != null && HeliumCore.uiRender(buf, renderW, renderH) >= renderW * renderH * 4) {
                    buf.rewind()
                    bmp.copyPixelsFromBuffer(buf)
                    val c = holder.lockCanvas()
                    if (c != null) {
                        try { c.drawBitmap(bmp, 0f, 0f, null) } finally { holder.unlockCanvasAndPost(c) }
                    }
                    dirty = false
                }
            }
        }
        Choreographer.getInstance().postFrameCallback(this)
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
        HeliumCore.uiTouch(act, hx, hy, renderW.toFloat(), renderH.toFloat())
        drainActions()
        dirty = true
        return true
    }
    private fun drainActions() {
        var guard = 0
        while (guard < 8) {
            val packed = HeliumCore.uiPollAction()
            if (packed == 0) break
            guard++
            dispatchAction(packed ushr 16, packed and 0xFFFF)
        }
    }
    private fun dispatchAction(actId: Int, arg: Int) {
        val app = context.applicationContext as AmniDriveApp
        when (actId) {
            1 -> if (!MediaSessionBridge.playPause()) openSystemAudioPanel()
            2 -> MediaSessionBridge.prev()
            3 -> MediaSessionBridge.next()
            4 -> launchNativeApp(arg)
            5 -> openOrInstallMap()
            6 -> openSystemAudioPanel()
            7 -> runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            8 -> runCatching { AoaProbeService.claim(context) }
            9 -> if (WirelessAaService.state.value.running) WirelessAaService.stop(context) else WirelessAaService.start(context)
            10 -> VoiceSearch.listen(context, { }, { q ->
                if (!q.isNullOrBlank()) MediaBrowserHub.wakeAndPlay(context, MediaSessionBridge.nowPlaying.value?.pkg ?: "com.spotify.music", q)
            })
            11 -> scope.launch { OtaUpdater.installPrimaryAction(context) }
            13 -> runCatching { context.startActivity(Intent(context, com.amni.drive.ui.SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            14 -> { HeliumCore.uiSetText(7, HeliumSettings.tabsText()); HeliumSettings.onShow(context, arg); scope.launch { refreshSettings() } }
            15 -> scope.launch { HeliumSettings.tap(arg); refreshSettings(); if (HeliumCore.uiGetPref(5) == HeliumSettings.LOOKS_TAB) app.themeStore.theme.first().let { HeliumCore.uiSetPrefs(it.preset.ordinal, layoutToId(it.tileLayout), it.dockPosition.coerceIn(0, 1)) }; delay(700L); refreshSettings() }
            12 -> {
                val pIdx = HeliumCore.uiGetPref(0)
                val lId = HeliumCore.uiGetPref(1)
                val dMode = HeliumCore.uiGetPref(2).coerceIn(0, 1)
                val onb = HeliumCore.uiGetPref(3) != 0
                scope.launch {
                    app.themeStore.setPreset(AmniPreset.entries.getOrElse(pIdx) { AmniPreset.AMNI_DARK })
                    app.themeStore.setTileLayout(idToLayout(lId))
                    app.themeStore.setDockPosition(dMode)
                    if (onb) app.configStore.setOnboardingCompleted(true)
                }
            }
        }
    }
    private fun launchNativeApp(index: Int) {
        val entry = sortedApps.getOrNull(index) ?: return
        if (mediaPkgs.contains(entry.packageName) && entry.packageName != "com.amniscient.map") {
            runCatching { MediaBrowserHub.wakeAndPlay(context, entry.packageName) }
        }
        val launch = context.packageManager.getLaunchIntentForPackage(entry.packageName)
        if (launch != null) runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        else Toast.makeText(context, "${entry.label} not launchable", Toast.LENGTH_SHORT).show()
    }
    private fun openOrInstallMap() {
        val launch = context.packageManager.getLaunchIntentForPackage("com.amniscient.map")
        if (launch != null) runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        else scope.launch { OtaUpdater.installBundledAmniMap(context) }
    }
    private fun openSystemAudioPanel() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI) }
    }
}
