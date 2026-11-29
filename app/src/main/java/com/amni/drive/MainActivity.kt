package com.amni.drive
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.amni.drive.helium.HeliumDriveView
import com.amni.drive.ui.Dash
import com.amni.drive.ui.DriveDash
import com.amni.drive.ui.PermissionWalkthrough
import com.amni.drive.ui.ProvideDashLook
import com.amni.drive.ui.SettingsActivity
import com.amni.drive.update.OtaUpdater
import com.amni.drive.wire.AoaProbeService
import com.amni.drive.wire.ProjectionHostService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
class MainActivity : ComponentActivity() {
    private lateinit var controller: DriveController
    private var driveView: HeliumDriveView? = null
    private var walk by mutableStateOf(false)
    private var appsOpen by mutableStateOf(false)
    private var forceTut = false
    @Volatile private var huMode = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val app = application as AmniDriveApp
        controller = DriveController(this, app.configStore)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) app.tracker.start()
        walk = savedInstanceState?.getBoolean(EXTRA_WALKTHROUGH) ?: !Dash.walked(this)
        appsOpen = savedInstanceState?.getBoolean(EXTRA_PAGE) ?: false
        setContent {
            val loc by app.tracker.location.collectAsStateWithLifecycle()
            BackHandler(appsOpen) { appsOpen = false }
            ProvideDashLook {
                if (walk) PermissionWalkthrough { walk = false; app.tracker.start(); AoaProbeService.refreshForeground(this); lifecycleScope.launch { app.configStore.setOnboardingCompleted(true) } }
                else if (appsOpen) AndroidView({ HeliumDriveView(it, controller, forceTut).also { v -> driveView = v; v.startHost() } }, onRelease = { it.destroyHost(); driveView = null })
                else DriveDash(loc, { appsOpen = true }, { startActivity(Intent(this, SettingsActivity::class.java)) }, { walk = true })
            }
        }
        applyDriveIntent(intent)
    }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean(EXTRA_WALKTHROUGH, walk)
        out.putBoolean(EXTRA_PAGE, appsOpen)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyDriveIntent(intent)
    }
    override fun onStart() {
        super.onStart()
        (application as AmniDriveApp).tracker.start()
        lifecycleScope.launch { OtaUpdater.checkOnForeground(this@MainActivity) }
    }
    override fun onResume() {
        super.onResume()
        OtaUpdater.refreshInstalled(this)
        driveView?.refreshApps()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
            OtaUpdater.resumePendingInstall(this)
        }
    }
    override fun onDestroy() {
        driveView?.destroyHost()
        driveView = null
        super.onDestroy()
    }
    private fun applyDriveIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_WALKTHROUGH, false) == true) { intent.removeExtra(EXTRA_WALKTHROUGH); walk = true }
        if (intent?.getBooleanExtra(EXTRA_TUTORIAL, false) == true) { intent.removeExtra(EXTRA_TUTORIAL); forceTut = true; appsOpen = true }
        if (intent?.getBooleanExtra(EXTRA_OPEN_OTA, false) == true) {
            intent.removeExtra(EXTRA_OPEN_OTA)
            startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_TAB, "UPDATES"))
        }
        val drive = intent?.getBooleanExtra(EXTRA_DRIVE_MODE, false) == true ||
            intent?.action == ACTION_OPEN_NAV || intent?.action == ACTION_OWN_STACK
        if (drive) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            WindowCompat.setDecorFitsSystemWindows(window, false)
            lifecycleScope.launch {
                huMode = runCatching { (application as AmniDriveApp).configStore.config.first().huFullscreen }.getOrDefault(true)
                if (huMode) applyImmersive()
            }
        }
        if (intent?.getBooleanExtra(EXTRA_START_PROJECTION, false) == true || intent?.action == ACTION_OWN_STACK) {
            runCatching { ProjectionHostService.start(this) }
        }
        if (intent?.getBooleanExtra(EXTRA_START_AOA, false) == true || intent?.action == ACTION_OWN_STACK) {
            runCatching { AoaProbeService.claim(this) }
        }
    }
    private fun applyImmersive() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && huMode) applyImmersive()
    }
    companion object {
        const val EXTRA_PAGE = "amni_page"
        const val EXTRA_DRIVE_MODE = "amni_drive_mode"
        const val EXTRA_START_PROJECTION = "amni_start_projection"
        const val EXTRA_START_AOA = "amni_start_aoa"
        const val EXTRA_TUTORIAL = "amni_open_tutorial"
        const val EXTRA_WALKTHROUGH = "amni_open_walkthrough"
        const val EXTRA_OPEN_OTA = "amni_open_ota"
        const val ACTION_OPEN_NAV = "com.amni.drive.action.OPEN_NAV"
        const val ACTION_OWN_STACK = "com.amni.drive.action.OWN_STACK"
        fun openNavIntent(from: android.content.Context): Intent =
            Intent(from, MainActivity::class.java)
                .setAction(ACTION_OPEN_NAV)
                .putExtra(EXTRA_PAGE, "nav")
                .putExtra(EXTRA_DRIVE_MODE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        fun ownStackIntent(from: android.content.Context): Intent =
            Intent(from, MainActivity::class.java)
                .setAction(ACTION_OWN_STACK)
                .putExtra(EXTRA_PAGE, "nav")
                .putExtra(EXTRA_DRIVE_MODE, true)
                .putExtra(EXTRA_START_PROJECTION, true)
                .putExtra(EXTRA_START_AOA, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
