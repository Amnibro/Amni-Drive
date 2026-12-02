package com.amni.drive.ui
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import com.amni.drive.AmniDriveApp
import com.amni.drive.DriveController
import com.amni.drive.helium.HeliumDashFrame
import com.amni.drive.helium.HeliumSettings
class SettingsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TAB = "tab"
    }
    private var frame: HeliumDashFrame? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val app = application as AmniDriveApp
        val tab = HeliumSettings.tabIndexFor(intent.getStringExtra(EXTRA_TAB))
        val f = HeliumDashFrame(this, DriveController(this, app.configStore), forceTutorial = false, startSettingsTab = tab)
        frame = f
        setContentView(f)
        f.startHost()
    }
    override fun onDestroy() {
        frame?.destroyHost()
        frame = null
        super.onDestroy()
    }
}
