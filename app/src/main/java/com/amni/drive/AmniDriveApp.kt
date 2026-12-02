package com.amni.drive
import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import com.amni.drive.auto.CarConnectionService
import com.amni.drive.config.ConfigStore
import com.amni.drive.diag.CrashReporter
import com.amni.drive.diag.PerfCounters
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEngine
import com.amni.drive.launcher.CarMirror
import com.amni.drive.map.CustomPlaces
import com.amni.drive.map.LocationTracker
import com.amni.drive.map.NarrationSession
import com.amni.drive.map.ReportStore
import com.amni.drive.map.TileStore
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.ui.AmniMapStudio
import com.amni.drive.ui.ThemeStore
import com.amni.drive.update.OtaUpdater
import com.amni.drive.wire.AaAudioStreamer
import com.amni.drive.wire.AaCertStore
import com.amni.drive.wire.AaPostTls
import com.amni.drive.wire.AaSessionWatchService
import com.amni.drive.wire.CarLink
import com.amni.drive.wire.CarSession
import com.amni.drive.wire.MeshDevBridgeService
import com.amni.drive.wire.ProjectionHostService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
class AmniDriveApp : Application() {
    lateinit var configStore: ConfigStore
        private set
    lateinit var themeStore: ThemeStore
        private set
    lateinit var tileStore: TileStore
        private set
    lateinit var reportStore: ReportStore
        private set
    lateinit var tracker: LocationTracker
        private set
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private fun isCrashProcess(): Boolean {
        val pn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) getProcessName() else ""
        return pn.endsWith(":crash")
    }
    override fun onCreate() {
        super.onCreate()
        if (isCrashProcess()) return
        PerfCounters.init(this)
        CrashReporter.install(this)
        CrashReporter.breadcrumb("App", "onCreate v${BuildConfig.VERSION_NAME}")
        NarrationSession.ownStackLive = { ProjectionHostService.active?.isRunning() == true }
        NarrationSession.carAudioRouted = { AaAudioStreamer.carAudio }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityDestroyed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityStarted(a: Activity) { NarrationSession.activityStarted() }
            override fun onActivityStopped(a: Activity) { NarrationSession.activityStopped() }
        })
        configStore = ConfigStore(this)
        themeStore = ThemeStore(this)
        tileStore = TileStore(this)
        reportStore = ReportStore(this)
        CarEngine.init(this)
        CarSession.app = this
        com.amni.drive.wire.PhoneAudioMute.init(this)
        CarMirror.setup(this)
        CarEngine.ensure(this)
        tracker = LocationTracker(this)
        AmniMapStudio.ensureLoaded(this)
        tracker.start()
        appScope.launch {
            var lastLocTs = 0L
            AaPostTls.carSensors.collect { sens ->
                val cl = sens.location ?: return@collect
                if (cl.receivedAtMs != lastLocTs) {
                    lastLocTs = cl.receivedAtMs
                    tracker.injectCarLocation(cl.lat, cl.lon, cl.accuracyM, cl.speedMps ?: sens.speedMps, cl.bearingDeg, cl.altitudeM)
                }
            }
        }
        CarApps.probe()
        CustomPlaces.init(this)
        appScope.launch(Dispatchers.IO) { runCatching { AaCertStore.ensureReady(this@AmniDriveApp) } }
        appScope.launch(Dispatchers.IO) { runCatching { OtaUpdater.checkIfDue(this@AmniDriveApp) } }
        appScope.launch { runCatching { configStore.applyGateOffDefaultOnce() } }
        runCatching { CarLink.start(this) }
        runCatching { CarConnectionService.start(this) }
        runCatching { AaSessionWatchService.start(this) }
        runCatching { MeshDevBridgeService.start(this) }
        runCatching { MediaSessionBridge.start(this) }
    }
}
