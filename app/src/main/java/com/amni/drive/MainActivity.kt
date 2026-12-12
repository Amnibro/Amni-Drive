package com.amni.drive
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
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
import com.amni.drive.voice.VoiceSearch
import com.amni.drive.wire.AoaProbeService
import com.amni.drive.wire.ProjectionHostService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
class MainActivity : ComponentActivity() {
    private var frame: HeliumDashFrame? = null
    @Volatile private var immersive = false
    @Suppress("DEPRECATION")
    fun launchSpeechPrompt() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a place or 'play song'...")
        startActivityForResult(intent, REQ_SPEECH_PROMPT)
    }
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SPEECH_PROMPT) {
            val spoken = if (resultCode == Activity.RESULT_OK) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
            VoiceSearch.onSystemDialogResult(spoken)
        }
    }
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
        handleExtras(intent)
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
        handleExtras(intent)
    }
    private fun handleExtras(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_REQUEST_MIC, false)) {
            intent.removeExtra(EXTRA_REQUEST_MIC)
            if (!VoiceSearch.hasMicPermission(this)) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), VoiceSearch.REQ_VOICE_MIC)
            else VoiceSearch.onMicPermissionResult(this, true)
        }
        if (intent.getBooleanExtra(EXTRA_INSTALL_PENDING, false)) {
            intent.removeExtra(EXTRA_INSTALL_PENDING)
            OtaUpdater.resumePendingInstall(this)
        }
    }
    override fun onResume() {
        super.onResume()
        VoiceSearch.onMainResumed(this)
        OtaUpdater.onHostResume(this)
    }
    override fun onPause() {
        VoiceSearch.onMainPaused(this)
        super.onPause()
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == VoiceSearch.REQ_VOICE_MIC) {
            val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            VoiceSearch.onMicPermissionResult(this, ok)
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
        private const val REQ_SPEECH_PROMPT = 4109
        const val ACTION_OPEN_NAV = "com.amni.drive.action.OPEN_NAV"
        const val ACTION_OWN_STACK = "com.amni.drive.action.OWN_STACK"
        const val EXTRA_TUTORIAL = "open_tutorial"
        const val EXTRA_OPEN_SETTINGS = "open_settings"
        const val EXTRA_OPEN_OTA = "open_ota"
        const val EXTRA_INSTALL_PENDING = "install_pending_ota"
        const val EXTRA_REQUEST_MIC = "request_voice_mic"
        const val EXTRA_TAB = "tab"
        fun openNavIntent(ctx: Context): Intent = Intent(ctx, MainActivity::class.java).setAction(ACTION_OPEN_NAV).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
