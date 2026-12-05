package com.amni.drive
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.amni.drive.helium.HeliumDashFrame
import com.amni.drive.helium.HeliumSettings
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEngine
import com.amni.drive.ui.CrashReportActivity
import com.amni.drive.update.OtaUpdater
import com.amni.drive.wire.AoaProbeService
import com.amni.drive.wire.ProjectionHostService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
class MainActivity : ComponentActivity() {
    private var frame: HeliumDashFrame? = null
    @Volatile private var immersive = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val app = application as AmniDriveApp
        val tutorial = intent.getBooleanExtra(EXTRA_TUTORIAL, false)
        val startTab = when {
            intent.getBooleanExtra(EXTRA_OPEN_OTA, false) -> HeliumSettings.tabIndexFor("ABOUT")
            intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) -> HeliumSettings.tabIndexFor(intent.getStringExtra(EXTRA_TAB))
            else -> -1
        }
        val f = HeliumDashFrame(this, DriveController(this, app.configStore), forceTutorial = tutorial, carMode = false, startSettingsTab = startTab)
        frame = f
        setContentView(f)
        f.startHost()
        if (intent.action == ACTION_OWN_STACK) {
            AoaProbeService.claim(this)
            ProjectionHostService.start(this)
        }
        lifecycleScope.launch {
            immersive = runCatching { app.configStore.config.first().huFullscreen }.getOrDefault(false)
            OtaUpdater.checkOnForeground(applicationContext)
        }
        val crash = com.amni.drive.diag.CrashReporter.latestUnsent(this)
        if (crash != null) {
            startActivity(Intent(this, CrashReportActivity::class.java).putExtra(CrashReportActivity.EXTRA_PATH, crash.absolutePath).putExtra(CrashReportActivity.EXTRA_CRASH, true))
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        when {
            intent.getBooleanExtra(EXTRA_TUTORIAL, false) -> frame?.dash?.openTutorial()
            intent.getBooleanExtra(EXTRA_OPEN_OTA, false) -> frame?.dash?.openAllSettingsTab(HeliumSettings.tabIndexFor("ABOUT"))
            intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) -> frame?.dash?.openAllSettingsTab(HeliumSettings.tabIndexFor(intent.getStringExtra(EXTRA_TAB)))
        }
        if (intent.action == ACTION_OWN_STACK) {
            AoaProbeService.claim(this)
            ProjectionHostService.start(this)
        }
    }
    override fun onStart() {
        super.onStart()
        (application as AmniDriveApp).tracker.acquire(this)
        CarApps.probe()
        CarEngine.refresh(this)
    }
    override fun onStop() {
        (application as AmniDriveApp).tracker.release(this)
        super.onStop()
    }
    override fun onDestroy() {
        frame?.destroyHost()
        frame = null
        super.onDestroy()
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && immersive) {
            val c = WindowInsetsControllerCompat(window, window.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }
    companion object {
        const val ACTION_OPEN_NAV = "com.amni.drive.action.OPEN_NAV"
        const val ACTION_OWN_STACK = "com.amni.drive.action.OWN_STACK"
        const val EXTRA_TUTORIAL = "open_tutorial"
        const val EXTRA_OPEN_SETTINGS = "open_settings"
        const val EXTRA_OPEN_OTA = "open_ota"
        const val EXTRA_TAB = "tab"
        fun openNavIntent(ctx: Context): Intent = Intent(ctx, MainActivity::class.java).setAction(ACTION_OPEN_NAV).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
