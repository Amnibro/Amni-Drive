package com.amni.drive.ui
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.amni.drive.AmniDriveApp
import com.amni.drive.DriveController
import com.amni.drive.helium.HeliumDashFrame
import com.amni.drive.helium.HeliumSettings
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.launcher.MirrorTouch
import com.amni.drive.launcher.RealApps
import com.amni.drive.media.AmniNotifListener
import com.amni.drive.media.MediaSessionBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
data class AmniMapPrefs(
    val themeMode: String = "follow",
    val look: String = "auto",
    val vehicle: String = "puck",
    val paintHex: Long = 0xFFC89B4EL,
    val perspective3d: Boolean = true,
    val headingUp: Boolean = true,
    val buildings3d: Boolean = true,
    val trees3d: Boolean = true,
    val bridges3d: Boolean = true,
    val terrain: Boolean = true,
    val traffic: Boolean = true,
    val avoidHighways: Boolean = false,
    val avoidTolls: Boolean = false,
    val voiceMode: String = "all"
) {
    fun effectiveTheme(hostIsLight: Boolean): String = when (themeMode) {
        "light" -> "light"
        "dark" -> "dark"
        "sunset" -> "sunset"
        else -> if (hostIsLight) "light" else "dark"
    }
    fun toBundle(hostIsLight: Boolean, shape: String = "rect"): Bundle = Bundle().apply {
        putString("shape", shape)
        putString("theme", effectiveTheme(hostIsLight))
        putString("look", look)
        putString("vehicle", vehicle)
        putLong("paint", paintHex)
        putBoolean("tilt", perspective3d)
        putBoolean("north", !headingUp)
        putBoolean("buildings3d", buildings3d)
        putBoolean("trees3d", trees3d)
        putBoolean("bridges3d", bridges3d)
        putBoolean("relief", terrain)
        putBoolean("traffic", traffic)
        putBoolean("noHw", avoidHighways)
        putBoolean("noToll", avoidTolls)
        putBoolean("mute", voiceMode == "mute")
        if (voiceMode != "mute") putString("voiceMode", voiceMode)
    }
}
object AmniMapStudio {
    private const val PREF = "amni_map_studio"
    val LOOKS = listOf("auto" to "Precision Auto", "night" to "Precision Night", "obsidian" to "Obsidian HUD", "alpine" to "Alpine", "alpenglow" to "Alpenglow", "citrus" to "Street", "cotton" to "Ink", "forest" to "Topo", "sat" to "Satellite", "gold" to "Amni Gold", "neon" to "Neon", "blueprint" to "Blueprint", "paper" to "Paper", "contrast" to "Contrast")
    val VEHICLES = listOf("puck" to "Precision Puck", "aero" to "Amni Aero", "sedan" to "Sedan", "race" to "Racer", "family" to "SUV", "pickup" to "Pickup", "ev" to "EV Hatch", "minivan" to "Van", "classic" to "Classic", "suv" to "Luxury SUV", "hatch" to "Hot Hatch", "formula" to "Formula", "future" to "Future", "moto" to "Moto", "taxi" to "Taxi", "police" to "Police", "monster" to "Monster", "speeder" to "Speeder", "rover" to "Rover")
    val PAINTS = listOf(0xFFD7261EL to "Red", 0xFFC89B4EL to "Gold", 0xFF1B2A4AL to "Midnight", 0xFFEDEFF2L to "White", 0xFF3A3F47L to "Graphite", 0xFF1F4D3AL to "Green", 0xFF1AA3A8L to "Teal", 0xFFF28C28L to "Sunset", 0xFF2456C9L to "Blue", 0xFF6B2D6BL to "Plum", 0xFF9BD13AL to "Lime", 0xFFE75A9AL to "Pink")
    private val _prefs = MutableStateFlow(AmniMapPrefs())
    val prefs: StateFlow<AmniMapPrefs> = _prefs.asStateFlow()
    @Volatile private var loaded = false
    @Volatile private var lastShape: String = "rect"
    fun ensureLoaded(ctx: Context): AmniMapPrefs {
        if (!loaded) {
            val sp = ctx.applicationContext.getSharedPreferences(PREF, 0)
            var veh = sp.getString("vehicle", "puck") ?: "puck"
            if (!sp.getBoolean("v3_puck_migrated", false)) {
                if (veh == "sedan" || veh.isBlank()) veh = "puck"
                sp.edit().putString("vehicle", veh).putBoolean("v3_puck_migrated", true).apply()
            }
            _prefs.value = AmniMapPrefs(
                themeMode = sp.getString("themeMode", "follow") ?: "follow",
                look = sp.getString("look", "auto") ?: "auto",
                vehicle = veh,
                paintHex = sp.getLong("paintHex", 0xFFC89B4EL),
                perspective3d = sp.getBoolean("perspective3d", true),
                headingUp = sp.getBoolean("headingUp", true),
                buildings3d = sp.getBoolean("buildings3d", true),
                trees3d = sp.getBoolean("trees3d", true),
                bridges3d = sp.getBoolean("bridges3d", true),
                terrain = sp.getBoolean("terrain", true),
                traffic = sp.getBoolean("traffic", true),
                avoidHighways = sp.getBoolean("avoidHighways", false),
                avoidTolls = sp.getBoolean("avoidTolls", false),
                voiceMode = sp.getString("voiceMode", "all") ?: "all"
            )
            loaded = true
        }
        return _prefs.value
    }
    fun update(ctx: Context, hostIsLight: Boolean, transform: (AmniMapPrefs) -> AmniMapPrefs) {
        val next = transform(ensureLoaded(ctx))
        _prefs.value = next
        ctx.applicationContext.getSharedPreferences(PREF, 0).edit()
            .putString("themeMode", next.themeMode)
            .putString("look", next.look)
            .putString("vehicle", next.vehicle)
            .putLong("paintHex", next.paintHex)
            .putBoolean("perspective3d", next.perspective3d)
            .putBoolean("headingUp", next.headingUp)
            .putBoolean("buildings3d", next.buildings3d)
            .putBoolean("trees3d", next.trees3d)
            .putBoolean("bridges3d", next.bridges3d)
            .putBoolean("terrain", next.terrain)
            .putBoolean("traffic", next.traffic)
            .putBoolean("avoidHighways", next.avoidHighways)
            .putBoolean("avoidTolls", next.avoidTolls)
            .putString("voiceMode", next.voiceMode)
            .apply()
        CarEmbed.sendConfig(next.toBundle(hostIsLight, lastShape))
    }
    fun syncHostTheme(ctx: Context, hostIsLight: Boolean, shape: String = lastShape, look: String? = null) {
        lastShape = shape
        val cur = ensureLoaded(ctx)
        CarEmbed.sendConfig(cur.toBundle(hostIsLight, shape).apply { look?.let { putString("look", it) } })
    }
}
