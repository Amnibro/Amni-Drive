package com.amni.drive.ui
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.MirrorTouch
import com.amni.drive.launcher.RealApps
import com.amni.drive.media.AmniNotifListener
import com.amni.drive.media.MediaSessionBridge
object PermissionGuide {
    enum class Id { LOCATION, NOTIFICATIONS, NEARBY, MIC, OVERLAY, MEDIA_ACCESS, ENGINE, ACCESSIBILITY, INSTALL, BATTERY }
    data class Item(val id: Id, val emoji: String, val title: String, val why: String, val optional: Boolean)
    data class Summary(val granted: Int, val skipped: Int, val total: Int) {
        val pending: Int get() = total - granted - skipped
        val done: Boolean get() = pending <= 0
    }
    fun items(sdk: Int = Build.VERSION.SDK_INT): List<Item> = buildList {
        add(Item(Id.LOCATION, "L", "Location", "Live map, heading and turn-by-turn need your GPS.", false))
        if (sdk >= 33) add(Item(Id.NOTIFICATIONS, "N", "Notifications", "Shows the drive-session and Wi-Fi/USB link notices.", false))
        if (sdk >= 31) add(Item(Id.NEARBY, "B", "Nearby devices (Bluetooth)", "Pairs with your car stereo or wireless Android Auto adapter.", false))
        add(Item(Id.MIC, "M", "Microphone", "Voice destination and song search from the car screen.", true))
        add(Item(Id.OVERLAY, "O", "Display over other apps", "Lets Amni-Drive come up on its own when you plug in with the phone locked.", false))
        add(Item(Id.MEDIA_ACCESS, "A", "Media & notification access", "Reads and controls what Spotify, YouTube Music and others are playing.", false))
        add(Item(Id.ENGINE, "E", "Real apps on the car screen", "Needs the car app engine so Spotify and other installed apps run as real apps.", true))
        add(Item(Id.ACCESSIBILITY, "T", "Touch for shared screen", "Only used if you choose screen sharing instead of the engine.", true))
        add(Item(Id.INSTALL, "U", "Install updates", "Lets Amni-Drive install signed updates and Amni companion apps.", true))
        add(Item(Id.BATTERY, "P", "Keep running in background", "Stops battery saver from killing the car link mid-drive.", true))
    }
    fun summarize(states: List<Pair<Boolean, Boolean>>): Summary = Summary(states.count { it.first }, states.count { !it.first && it.second }, states.size)
    fun <T> nextPending(list: List<T>, granted: (T) -> Boolean, skipped: (T) -> Boolean): T? = list.firstOrNull { !granted(it) && !skipped(it) }
    private fun has(ctx: Context, perm: String) = ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED
    fun runtimePerms(id: Id, sdk: Int = Build.VERSION.SDK_INT): Array<String>? = when (id) {
        Id.LOCATION -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        Id.NOTIFICATIONS -> if (sdk >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else null
        Id.NEARBY -> if (sdk >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else null
        Id.MIC -> arrayOf(Manifest.permission.RECORD_AUDIO)
        else -> null
    }
    fun accessibilityOn(ctx: Context): Boolean {
        val me = ComponentName(ctx, MirrorTouch::class.java).flattenToString()
        val short = ComponentName(ctx, MirrorTouch::class.java).flattenToShortString()
        val s = runCatching { Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) }.getOrNull().orEmpty()
        return s.split(':').any { it.equals(me, true) || it.equals(short, true) }
    }
    fun isGranted(ctx: Context, id: Id): Boolean = when (id) {
        Id.LOCATION -> has(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
        Id.NOTIFICATIONS -> Build.VERSION.SDK_INT < 33 || has(ctx, Manifest.permission.POST_NOTIFICATIONS)
        Id.NEARBY -> Build.VERSION.SDK_INT < 31 || has(ctx, Manifest.permission.BLUETOOTH_CONNECT)
        Id.MIC -> has(ctx, Manifest.permission.RECORD_AUDIO)
        Id.OVERLAY -> Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)
        Id.MEDIA_ACCESS -> MediaSessionBridge.hasAccess(ctx)
        Id.ENGINE -> CarApps.ready.value
        Id.ACCESSIBILITY -> accessibilityOn(ctx)
        Id.INSTALL -> Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()
        Id.BATTERY -> Build.VERSION.SDK_INT < 23 || (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }
    fun settingsIntent(ctx: Context, id: Id): Intent? = when (id) {
        Id.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        Id.MEDIA_ACCESS -> if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, AmniNotifListener::class.java).flattenToString()) else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        Id.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        Id.INSTALL -> Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
        Id.BATTERY -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        else -> null
    }
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("amni_perm_skip", Context.MODE_PRIVATE)
    fun isSkipped(ctx: Context, id: Id) = prefs(ctx).getBoolean(id.name, false)
    fun setSkipped(ctx: Context, id: Id, v: Boolean) { prefs(ctx).edit().putBoolean(id.name, v).apply() }
    fun grant(ctx: Context, id: Id, runtime: (Array<String>) -> Unit) {
        if (id == Id.ENGINE) { RealApps.startEngine(ctx); return }
        runtimePerms(id)?.let { runtime(it); return }
        val i = settingsIntent(ctx, id) ?: return
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
