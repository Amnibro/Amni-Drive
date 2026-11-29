package com.amni.drive.helium
import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import com.amni.drive.AmniDriveApp
import com.amni.drive.BuildConfig
import com.amni.drive.LinkActivity
import com.amni.drive.MainActivity
import com.amni.drive.config.DriveConfig
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEngine
import com.amni.drive.link.LinkProto
import com.amni.drive.map.LocationTracker
import com.amni.drive.shell.ShellAngel
import com.amni.drive.ui.AmniMapPrefs
import com.amni.drive.ui.AmniMapStudio
import com.amni.drive.ui.AmniPreset
import com.amni.drive.ui.AppLauncherShape
import com.amni.drive.ui.CrashReportActivity
import com.amni.drive.ui.SettingsActivity
import com.amni.drive.ui.TileLayout
import com.amni.drive.ui.WebAppEntry
import com.amni.drive.ui.WebLoginActivity
import com.amni.drive.ui.paletteFor
import com.amni.drive.update.OtaUpdater
import com.amni.drive.voice.VoiceSearch
import com.amni.drive.wire.AaAudioStreamer
import com.amni.drive.wire.AaCertStore
import com.amni.drive.wire.AaSessionWatchService
import com.amni.drive.wire.AoaProbeService
import com.amni.drive.wire.AudioCaptureGrantActivity
import com.amni.drive.wire.MeshDevBridgeService
import com.amni.drive.wire.ProjectionHostService
import com.amni.drive.wire.WirelessAaService
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
object HeliumSettings {
    val TABS = listOf("LOOKS", "AMNI-MAP", "UPDATES", "NAV", "AUTO-START", "AMNI WIRE", "CAR / USB", "LINK", "ABOUT")
    const val LOOKS_TAB = 0
    private val ACCENTS = listOf(0xFF00FF9DL to "Mint", 0xFF7C5CFCL to "Violet", 0xFF5BA8FFL to "Sky", 0xFF00E5FFL to "Cyan", 0xFFFF8A3DL to "Orange", 0xFFFFD700L to "Gold", 0xFFFF5A5AL to "Red", 0xFFFF2D6FL to "Rose", 0xFF14FE17L to "Lime", 0xFFFFFFFFL to "White")
    private val UI_SCALES = listOf("COMPACT 85%" to 0.85f, "STANDARD 100%" to 1.0f, "LARGE 115%" to 1.15f, "XL 130%" to 1.30f)
    private val FONT_SCALES = listOf("NORMAL" to 1.0f, "LARGE" to 1.15f, "XL" to 1.3f)
    private val MAP_THEMES = listOf("follow" to "FOLLOW AMNI-DRIVE", "light" to "ALWAYS LIGHT", "dark" to "ALWAYS DARK", "sunset" to "SUNSET AUTO")
    private val VOICE_MODES = listOf("all" to "ALL TURNS & ALERTS", "alerts" to "ALERTS ONLY", "mute" to "MUTED")
    private val PATHS = listOf("AUTO" to DriveConfig.PATH_AUTO, "RIDE (A)" to DriveConfig.PATH_RIDE, "OWN (B)" to DriveConfig.PATH_OWN)
    private val ASCII = mapOf('→' to "->", '←' to "<-", '✓' to "OK", '·' to "-", '—' to "-", '–' to "-", '“' to "\"", '”' to "\"", '’' to "'", '‘' to "'", '…' to "...", '°' to " deg", '±' to "+/-")
    private val bg = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile var msg: String? = null
    @Volatile private var taps: List<suspend (Int) -> Unit> = emptyList()
    @Volatile private var lastProbe = 0L
    @Volatile private var trackerKicked = false
    fun clean(s: String) = buildString { s.forEach { ch -> append(ASCII[ch] ?: if (ch.code in 32..126) ch.toString() else if (ch == '\t' || ch == '\n') " " else "") } }.replace(Regex(" {2,}"), " ").trim()
    private class Rows {
        val text = StringBuilder()
        val taps = mutableListOf<suspend (Int) -> Unit>()
        fun add(kind: String, fields: List<String>, tap: suspend (Int) -> Unit = {}) { text.append(kind); fields.forEach { text.append('\t').append(clean(it)) }; text.append('\n'); taps += tap }
        fun h(t: String) = add("H", listOf(t.uppercase()))
        fun n(t: String) = add("N", listOf(t))
        fun i(t: String, d: String, ok: Boolean?) = add("I", listOf(t, d, ok?.let { if (it) "1" else "0" } ?: "-"))
        fun b(t: String, d: String, label: String, f: suspend () -> Unit) = add("B", listOf(t, d, label)) { f() }
        fun t(t: String, d: String, on: Boolean, f: suspend (Boolean) -> Unit) = add("T", listOf(t, d, if (on) "1" else "0")) { f(!on) }
        fun c(t: String, opts: List<String>, sel: Int, f: suspend (Int) -> Unit) = add("C", listOf(t, opts.take(63).joinToString("|") { clean(it).replace('|', '/') }, "$sel")) { if (it in opts.indices) f(it) }
    }
    fun tabsText() = TABS.joinToString("\n")
    fun onShow(ctx: Context, tab: Int) {
        msg = null
        if (tab == 2) bg.launch { OtaUpdater.refreshInstalled(ctx); if (OtaUpdater.state.value.lastCheckedMs == 0L) OtaUpdater.checkForUpdates(ctx, quiet = true) }
        if (tab == 1) AmniMapStudio.ensureLoaded(ctx)
    }
    suspend fun build(ctx: Context, tab: Int): String {
        val a = ctx.applicationContext as AmniDriveApp
        val r = Rows()
        msg?.let { r.i("Status", it, null) }
        when (tab) {
            0 -> looks(r, a)
            1 -> map(r, a)
            2 -> updates(r, ctx)
            3 -> nav(r, a)
            4 -> auto(r, ctx, a)
            5 -> wire(r, ctx, a)
            6 -> car(r, ctx)
            7 -> link(r, ctx)
            else -> about(r, ctx)
        }
        taps = r.taps
        return r.text.toString()
    }
    suspend fun tap(packed: Int) { taps.getOrNull(packed / 64)?.invoke(packed % 64) }
    private fun open(ctx: Context, i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    private fun classic(ctx: Context, page: String) = open(ctx, Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_TAB, page))
    private fun appInfo(ctx: Context, pkg: String) = open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    private fun perm(ctx: Context, perms: Array<String>) { (ctx as? Activity)?.let { ActivityCompat.requestPermissions(it, perms, 7) } ?: appInfo(ctx, ctx.packageName) }
    private fun overlayOk(ctx: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(ctx)
    private suspend fun looks(r: Rows, a: AmniDriveApp) {
        val th = a.themeStore.theme.first()
        val ts = a.themeStore
        r.h("Theme & layout")
        r.c("Theme (${AmniPreset.entries.size})", AmniPreset.entries.map { it.label }, if (th.accent == null) th.preset.ordinal else -1) { ts.setPreset(AmniPreset.entries[it]) }
        r.c("Custom accent color", ACCENTS.map { it.second }, ACCENTS.indexOfFirst { it.first == th.accent }) { ACCENTS[it].first.let { c -> ts.setAccent(if (th.accent == c) null else c) } }
        r.c("Dock", listOf("LEFT RAIL", "BOTTOM DOCK"), th.dockPosition.coerceIn(0, 1)) { ts.setDockPosition(it) }
        r.c("Tile layout", TileLayout.entries.map { it.label.uppercase() }, th.tileLayout.ordinal) { ts.setTileLayout(TileLayout.entries[it]) }
        r.c("Tile size", listOf("COMPACT", "COZY", "BIG"), th.tileScale) { ts.setScale(it) }
        r.h("Accessibility & comfort")
        r.c("Car screen size", UI_SCALES.map { it.first }, UI_SCALES.indexOfFirst { abs(th.carUiScale - it.second) < 0.04f }) { ts.setCarUiScale(UI_SCALES[it].second) }
        r.c("Text size", FONT_SCALES.map { it.first }, FONT_SCALES.indexOfFirst { abs(th.fontScale - it.second) < 0.04f }) { ts.setFontScale(FONT_SCALES[it].second) }
        r.t("High contrast mode", "Pure black and white surfaces, crisp borders, and stronger legibility for sun glare or low vision.", th.highContrast) { ts.setHighContrast(it) }
        r.t("Large touch targets", "Extra padding on dash buttons for bumpy roads or gloves.", th.largeTargets) { ts.setLargeTargets(it) }
        r.t("Reduce motion", "Turns off animated weather and extra motion.", th.reduceMotion) { ts.setReduceMotion(it) }
        r.c("Corner style", listOf("SHARP", "ROUNDED", "SOFT"), th.cornerStyle) { ts.setCornerStyle(it) }
        r.t("Weather background", "Live rain and snow behind the dashboard, from your GPS location.", th.weatherBg) { ts.setWeather(it) }
        r.c("App launcher shape", AppLauncherShape.entries.map { it.label.uppercase() }, th.appShape.ordinal) { ts.setAppShape(AppLauncherShape.entries[it]) }
        r.c("Map style", listOf("AUTO - MATCH THEME", "DARK", "LIGHT", "SATELLITE"), th.basemap + 1) { ts.setBasemap(it - 1) }
    }
    private suspend fun map(r: Rows, a: AmniDriveApp) {
        val th = a.themeStore.theme.first()
        val light = paletteFor(th.preset, th.accent).isLight
        val m = AmniMapStudio.ensureLoaded(a)
        val u = { f: (AmniMapPrefs) -> AmniMapPrefs -> AmniMapStudio.update(a, light, f) }
        r.c("Map theme", MAP_THEMES.map { it.second }, MAP_THEMES.indexOfFirst { it.first == m.themeMode }) { i -> u { it.copy(themeMode = MAP_THEMES[i].first) } }
        r.h("3D world & camera")
        r.t("Heading up", "3D view looks ahead in your direction instead of north up.", m.headingUp) { v -> u { it.copy(headingUp = v) } }
        r.t("3D camera tilt", "Tilts the horizon forward while driving and routing.", m.perspective3d) { v -> u { it.copy(perspective3d = v) } }
        r.t("3D buildings", "City skylines and landmarks.", m.buildings3d) { v -> u { it.copy(buildings3d = v) } }
        r.t("3D trees", "Woodlands, parks and street trees.", m.trees3d) { v -> u { it.copy(trees3d = v) } }
        r.t("3D bridges & overpasses", "Raised highway spans and piers.", m.bridges3d) { v -> u { it.copy(bridges3d = v) } }
        r.t("Terrain shading", "Hills and elevation shading.", m.terrain) { v -> u { it.copy(terrain = v) } }
        r.t("Live traffic", "Congestion colors and live arrival delays.", m.traffic) { v -> u { it.copy(traffic = v) } }
        r.c("Map style (${AmniMapStudio.LOOKS.size})", AmniMapStudio.LOOKS.map { it.second }, AmniMapStudio.LOOKS.indexOfFirst { it.first == m.look }) { i -> u { it.copy(look = AmniMapStudio.LOOKS[i].first) } }
        r.c("3D vehicle (${AmniMapStudio.VEHICLES.size})", AmniMapStudio.VEHICLES.map { it.second }, AmniMapStudio.VEHICLES.indexOfFirst { it.first == m.vehicle }) { i -> u { it.copy(vehicle = AmniMapStudio.VEHICLES[i].first) } }
        r.c("Vehicle paint", AmniMapStudio.PAINTS.map { it.second }, AmniMapStudio.PAINTS.indexOfFirst { it.first == m.paintHex }) { i -> u { it.copy(paintHex = AmniMapStudio.PAINTS[i].first) } }
        r.h("Routing & voice")
        r.t("Avoid highways", "Prefer local and scenic roads.", m.avoidHighways) { v -> u { it.copy(avoidHighways = v) } }
        r.t("Avoid tolls", "Route around toll roads and bridges.", m.avoidTolls) { v -> u { it.copy(avoidTolls = v) } }
        r.c("Voice", VOICE_MODES.map { it.second }, VOICE_MODES.indexOfFirst { it.first == m.voiceMode }) { i -> u { it.copy(voiceMode = VOICE_MODES[i].first) } }
    }
    private fun updates(r: Rows, ctx: Context) {
        val o = OtaUpdater.state.value
        val rel = o.selfRelease
        r.h("Amni-Drive updates")
        r.i("Amni-Drive v${o.currentVersionName} (build ${o.currentVersionCode})", if (o.selfUpdateAvailable && rel != null) "New version v${rel.versionName} (build ${rel.versionCode}) is ready." else if (rel != null) "Up to date. Latest on amni-scient.com is v${rel.versionName}." else "Updates come from amni-scient.com.", !o.selfUpdateAvailable)
        rel?.notes?.takeIf { it.isNotBlank() }?.let { r.n(it) }
        o.downloadingId?.let { r.i("Downloading $it", "${(o.downloadProgress * 100f).toInt().coerceIn(0, 100)}%", null) }
        o.statusMsg?.let { r.n(it) }
        o.errorMsg?.let { r.i("Problem", it, false) }
        if (o.selfUpdateAvailable && rel != null) r.b("Install update", "Amni-Drive v${rel.versionName}", "INSTALL") { if (OtaUpdater.state.value.downloadingId == null) bg.launch { OtaUpdater.downloadAndInstall(ctx, "amni-drive", "Amni-Drive v${rel.versionName}", rel.url, rel.sha256) } }
        r.b("Check for updates", "", if (o.checking) "CHECKING..." else "CHECK NOW") { if (!OtaUpdater.state.value.checking) bg.launch { OtaUpdater.checkForUpdates(ctx, quiet = false) } }
        if (o.pendingInstallApkPath != null) r.b("Finish install", "Android needs one more tap to finish.", "FINISH") { OtaUpdater.resumePendingInstall(ctx) }
        r.b("Website", OtaUpdater.SITE_URL, "OPEN") { open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(OtaUpdater.SITE_URL))) }
        r.t("Check for updates automatically", "Checks amni-scient.com every 6 hours. Every download is checked before it installs.", o.autoCheckEnabled) { OtaUpdater.setAutoCheckEnabled(ctx, it) }
        r.h("Amni apps for your car")
        o.apps.ifEmpty { OtaUpdater.FALLBACK_CATALOG.map { OtaUpdater.CompanionAppStatus(it, false, 0L, null) } }.forEach { st ->
            val ap = st.app
            val inst = "v${st.installedVersionName ?: st.installedVersionCode}"
            val ver = if (st.updateAvailable) "Installed $inst, v${ap.versionName} available." else if (st.installed) "Installed $inst." else if (st.prebundled) "Built into Amni-Drive: v${ap.versionName}, installs offline." else if (ap.versionName.isNotBlank()) "Available: v${ap.versionName}" + (if (ap.size > 0L) ", ${ap.size / 1_048_576} MB." else ".") else "From amni-scient.com."
            val label = if (o.downloadingId == ap.id) "${(o.downloadProgress * 100f).toInt()}%" else if (st.updateAvailable) "UPDATE" else if (st.installed) "OPEN" else "INSTALL"
            r.b(ap.name, "${ap.blurb} $ver", label) {
                if (OtaUpdater.state.value.downloadingId == null) {
                    if (st.installed && !st.updateAvailable) ctx.packageManager.getLaunchIntentForPackage(ap.packageName)?.let { open(ctx, it) }
                    else bg.launch { OtaUpdater.downloadAndInstall(ctx, ap.id, "${ap.name} ${ap.versionName}", ap.downloadUrl, ap.sha256) }
                }
            }
        }
    }
    private suspend fun nav(r: Rows, a: AmniDriveApp) {
        val cfg = a.configStore.config.first()
        val cs = a.configStore
        r.h("Navigation")
        r.t("Voice guidance", "Spoken turn-by-turn directions. Music gets quieter while it speaks.", cfg.voiceNav) { cs.setVoiceNav(it) }
        r.t("Message banner", "New texts show the sender and app on the dash with a READ button.", cfg.msgBanner) { cs.setMsgBanner(it) }
        r.t("Read messages aloud", "Speaks new messages without a tap. Off by default.", cfg.msgAutoRead) { cs.setMsgAutoRead(it) }
        r.t("Full screen", "Hides Android's status and navigation bars while driving. Swipe from an edge to see them.", cfg.huFullscreen) { cs.setHuFullscreen(it) }
        r.n("Rerouting is always on: if you drift 60 m (200 ft) off the route for 3 GPS fixes, a fresh route is pulled.")
    }
    @SuppressLint("MissingPermission")
    private suspend fun auto(r: Rows, ctx: Context, a: AmniDriveApp) {
        val cfg = a.configStore.config.first()
        val cs = a.configStore
        r.h("Auto-start")
        r.t("Start on power", "Plug the phone into the car and the dash opens by itself.", cfg.autoStartOnPower) { cs.setAutoPower(it) }
        r.t("Start on Bluetooth", "The dash opens when the phone connects to your car stereo. Pick your car below so headphones don't trigger it.", cfg.autoStartOnBluetooth) { cs.setAutoBt(it) }
        r.t("Car mode", "Also switches Android into car mode when you connect.", cfg.autoEnterCarMode) { cs.setAutoCarMode(it) }
        r.h("My car's Bluetooth" + if (cfg.carBtMac.isNotBlank()) " - set" else "")
        val bonded = runCatching { (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter?.bondedDevices?.toList() ?: emptyList() }.getOrDefault(emptyList())
        if (bonded.isEmpty()) r.n("No paired Bluetooth devices found. Pair your car first, or allow Nearby devices.")
        bonded.forEach { d ->
            val mac = runCatching { d.address }.getOrDefault("")
            val sel = mac.equals(cfg.carBtMac, true)
            r.b(runCatching { d.name }.getOrNull() ?: mac, mac, if (sel) "MY CAR" else "PICK") { cs.setCarMac(if (sel) "" else mac); cs.setAutoBt(!sel) }
        }
        if (!overlayOk(ctx)) r.b("Allow display over other apps", "Needed so the dash can open while the phone is locked.", "ALLOW") { open(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }
        r.n("Connect and the dash opens. A background watch service keeps this working and restarts after the phone reboots.")
    }
    private suspend fun wire(r: Rows, ctx: Context, a: AmniDriveApp) {
        val cfg = a.configStore.config.first()
        val now = System.currentTimeMillis()
        if (now - lastProbe > 2300L) { lastProbe = now; CarApps.probe(); CarEngine.refresh(ctx) }
        val locOk = LocationTracker.hasLocationPermission(ctx)
        val loc = a.tracker.location.value
        if (locOk && loc == null && !trackerKicked) { trackerKicked = true; runCatching { a.tracker.start(); AoaProbeService.refreshForeground(ctx) } }
        r.h("Car readiness")
        r.i("Location", if (locOk && loc != null) "Locked: ${loc.provider}, about ${loc.accuracy.toInt()} m. Maps and routing are ready." else if (locOk) "Granted, waiting for a GPS fix." else "Not granted yet. Maps and turn-by-turn need it.", locOk)
        if (!locOk) r.b("Grant location", "For maps and routing.", "GRANT") { trackerKicked = false; perm(ctx, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
        val gh = runCatching { ctx.packageManager.getApplicationInfo("com.google.android.projection.gearhead", 0).enabled }.getOrNull()
        r.i("Android Auto app", if (gh == true) "Turned on. It may take the USB link first. Turn it off or clear its defaults in App info." else if (gh == false) "Turned off. Amni-Drive takes the USB link." else "Not installed. Amni-Drive takes the USB link.", gh != true)
        if (gh != null) r.b("Android Auto app info", "Turn it off or clear defaults. No computer needed.", "APP INFO") { appInfo(ctx, "com.google.android.projection.gearhead") }
        val ov = overlayOk(ctx)
        r.i("Open apps from the car", if (ov) "Allowed. The dash can wake music and apps." else "Allow 'Display over other apps' so the car screen can open music and apps while the phone is locked.", ov)
        if (!ov) r.b("Allow display over other apps", "", "ALLOW") { open(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }
        val st = CarEngine.step.value
        val on = st == CarEngine.Step.RUNNING
        r.b("Car app engine", (if (on) "ON. " else "OFF. ") + st.hint, st.button) { CarEngine.turnOn(ctx) }
        if (!on) r.n("No Shizuku? From a computer you can also run: ${ShellAngel.COMMAND}")
        val mic = VoiceSearch.hasMicPermission(ctx)
        r.i("Car voice", if (mic && VoiceSearch.available(ctx)) "Ready. Tap the mic on the car screen to speak." else if (mic) "Microphone allowed, but no speech service was found." else "Needs microphone permission once on the phone.", mic)
        if (!mic) r.b("Grant microphone", "", "GRANT") { perm(ctx, arrayOf(Manifest.permission.RECORD_AUDIO)) }
        else r.b("Test car voice", "Say something and it shows what it heard.", "TEST") { VoiceSearch.listen(ctx, { s -> msg = "Voice: $s" }, { spoken -> if (!spoken.isNullOrBlank()) msg = "Heard: \"$spoken\"" }) }
        r.h("Car web sign-ins")
        r.n("Sign in once on the phone with your keyboard and autofill. The car's media box shares the same sign-in.")
        r.c("Sign in to", WebAppEntry.CATALOG.map { it.label }, -1) { i -> WebAppEntry.CATALOG[i].let { WebLoginActivity.open(ctx, it.url, it.label) } }
        r.h("Phone certificate (factory head units)")
        val cert = AaCertStore.status(ctx)
        val refusal = AaCertStore.lastAuthStatus ?: 0
        val good = cert.googleRootVerified && !cert.expired && refusal == 0
        r.i("Certificate", (if (cert.source == "DOWNLOADED" || cert.source == "IMPORTED") "${cert.source}, valid until ${cert.expiryLabel()}, Google root ${if (cert.googleRootVerified) "verified" else "not verified"}" + (if (cert.expired) " (EXPIRED)" else "") else "Built-in fallback. Factory head units usually need the Android Auto certificate.") + if (refusal != 0) ". Last car refusal: status $refusal." else "", good)
        r.b("Download certificate", "Downloads it and checks it against Google's root.", "DOWNLOAD") { msg = "Downloading certificate..."; bg.launch(Dispatchers.IO) { msg = AaCertStore.downloadFromIscle(ctx).fold({ "Certificate installed, valid until ${it.expiryLabel()}" }, { "Download failed: ${it.message}" }) } }
        r.b("Import certificate file", "Opens the classic page to pick a PEM or P12 file.", "IMPORT") { classic(ctx, "WIRE") }
        if (cert.source != "FALLBACK") r.b("Clear certificate", "Go back to the built-in fallback.", "CLEAR") { AaCertStore.clearDownloaded(ctx); AaCertStore.clearImported(ctx); msg = "Certificate cleared" }
        val waa = WirelessAaService.state.value
        r.h("Wireless Android Auto")
        r.i("Status: ${waa.phase}", (if (waa.ssid.isNotBlank()) "Wi-Fi: ${waa.ssid}. " else "") + waa.lastLog, waa.running)
        r.b(if (waa.running) "Stop wireless Android Auto" else "Start wireless Android Auto", "Bluetooth plus Wi-Fi port 5277.", if (waa.running) "STOP" else "START") { if (WirelessAaService.state.value.running) WirelessAaService.stop(ctx) else WirelessAaService.start(ctx) }
        r.b("Connect over Wi-Fi", "To 192.168.43.1:5277. Use the classic page to type another address.", "CONNECT") { WirelessAaService.connectTcp(ctx, "192.168.43.1", 5277) }
        r.b("Other address", "", "CLASSIC") { classic(ctx, "WIRE") }
        val armed = AaAudioStreamer.armed.value
        r.h("Car speaker audio over USB / Wi-Fi")
        r.i("Audio bridge", if (AaAudioStreamer.streaming.value) "Playing through the car speakers now." else if (armed) "On. Music and navigation play through the car's USB or Wi-Fi audio." else "Optional. Needed for cars that mute Bluetooth when Android Auto connects (Honda, VW/Audi, GM, Ford, many aftermarket units).", armed)
        r.b(if (armed) "Turn off audio bridge" else "Turn on audio bridge", "", if (armed) "TURN OFF" else "TURN ON") { if (AaAudioStreamer.armed.value) AaAudioStreamer.stopAll(ctx) else AudioCaptureGrantActivity.launch(ctx) }
        r.h("Connection path")
        r.n("AUTO (default): uses Amni-Drive's own USB link when Android Auto isn't projecting, or rides Android Auto when it is. OWN: always take the USB link directly.")
        r.c("Mode", PATHS.map { it.first }, PATHS.indexOfFirst { it.second == cfg.aaPathMode }) { a.configStore.setAaPathMode(PATHS[it].second) }
        r.b("Start full car screen", "Starts the virtual display for the car.", "START") { ProjectionHostService.start(ctx) }
        r.b("Take USB link now", "Sets mode to OWN and claims USB.", "CLAIM") { a.configStore.setAaPathMode(DriveConfig.PATH_OWN); AoaProbeService.claim(ctx) }
        r.b("Check connection now", "Runs the connection watcher once.", "CHECK") { AaSessionWatchService.tick(ctx) }
        r.h("Mesh dev bridge")
        r.n("HTTP on port ${MeshDevBridgeService.PORT} on every network (Meshnet or LAN) for debugging over the network.")
        r.i("Token", MeshDevBridgeService.token(ctx), null)
        r.b("Start bridge", "", "START") { MeshDevBridgeService.start(ctx) }
        r.b("Stop bridge", "", "STOP") { MeshDevBridgeService.stop(ctx) }
    }
    private fun car(r: Rows, ctx: Context) {
        r.h("Android Auto - car & head unit server")
        r.n("Factory cars often hide sideloaded car apps. The phone's head unit server and Desktop Head Unit on a computer can prove Amni-Drive works.")
        r.b("Android Auto settings", "", "OPEN") { if (!open(ctx, Intent("com.google.android.projection.gearhead.SETTINGS"))) open(ctx, Intent().setClassName("com.google.android.projection.gearhead", "com.google.android.projection.gearhead.companion.settings.DefaultSettingsActivity")) }
        r.h("Path A - head unit server")
        r.n("1. Open Android Auto on the phone, menu, Start head unit server. 2. Developer settings: Unknown sources on, Application mode Developer. 3. On the computer run the Desktop Head Unit. 4. Accept the prompts, then open Apps, Amni Drive.")
        r.h("Path B - real car")
        r.n("1. Unknown sources on, Customize launcher, turn on Amni Drive if listed. 2. Unplug for 10 seconds, plug in, open the Apps grid. 3. If it's still missing, the car is hiding apps that aren't from Play.")
    }
    private fun link(r: Rows, ctx: Context) {
        r.h("Amni Link - Android head units")
        r.n("Streams the full Amni-Drive screen to an Android head unit or tablet on the same Wi-Fi (control port ${LinkProto.PORT}, video port ${LinkProto.VIDEO_PORT}).")
        r.b("Amni Link", "", "OPEN") { open(ctx, Intent(ctx, LinkActivity::class.java)) }
        r.n("1. Put the phone and head unit on the same network (the phone hotspot works). 2. Phone: Amni Link, PHONE HOST. 3. Head unit: install the same app, Amni Link, HEAD-UNIT RECEIVER, tap the phone. 4. The dash fills the screen and touch works.")
        r.n("You can also set Amni-Drive as the head unit's default launcher to run real apps with no streaming.")
    }
    private fun about(r: Rows, ctx: Context) {
        r.h("About")
        r.i("Amni-Drive v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})", "USB and wireless car dash with the Amni-Map 3D map, your phone's music apps, car speaker audio, and private bug reports.", null)
        r.b("Setup guide", "Walk through setup and connecting again.", "OPEN") { open(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_TUTORIAL, true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
        r.b("Report a bug", "Sends a log with personal data removed.", "REPORT") { CrashReportActivity.openBugReporter(ctx) }
        r.b("Set as default launcher", "For a dedicated head unit or tablet.", "SET") { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (ctx.getSystemService(Context.ROLE_SERVICE) as RoleManager).isRoleAvailable(RoleManager.ROLE_HOME)) open(ctx, (ctx.getSystemService(Context.ROLE_SERVICE) as RoleManager).createRequestRoleIntent(RoleManager.ROLE_HOME)) else open(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
        r.b("Classic settings", "The older settings screen, with every page.", "OPEN") { classic(ctx, "LOOKS") }
        r.n("Bug reports remove GPS coordinates, searches, addresses, tokens, device addresses and personal data before sending.")
        r.n("Map data (c) OpenStreetMap contributors. Tiles OpenFreeMap and Esri. Routing OSRM. Weather Open-Meteo. amni-scient.com")
    }
}
