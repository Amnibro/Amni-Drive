package com.amni.drive.helium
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
import com.amni.drive.launcher.MirrorTouch
import com.amni.drive.link.LinkProto
import com.amni.drive.map.LocationTracker
import com.amni.drive.shell.ShellAngel
import com.amni.drive.ui.AmniMapPrefs
import com.amni.drive.ui.AmniMapStudio
import com.amni.drive.ui.AmniPreset
import com.amni.drive.ui.AppFont
import com.amni.drive.ui.CrashReportActivity
import com.amni.drive.ui.DashChoices
import com.amni.drive.ui.DockButtons
import com.amni.drive.ui.NightModeSource
import com.amni.drive.ui.PermissionGuide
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
import com.amni.drive.wire.CarBluetooth
import com.amni.drive.wire.CarMic
import com.amni.drive.wire.CarSession
import com.amni.drive.wire.MeshDevBridgeService
import com.amni.drive.wire.PhoneAudioMute
import com.amni.drive.wire.ProjectionHostService
import com.amni.drive.wire.WirelessAaService
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
object HeliumSettings {
    val TABS = listOf("LOOK", "SETUP", "APPS", "MAP", "WIRE", "ABOUT")
    const val LOOKS_TAB = 0
    @Volatile var onOpenWebApp: ((WebAppEntry) -> Unit)? = null
    private val ACCENTS = listOf(0xFF00FF9DL to "Mint", 0xFF7C5CFCL to "Violet", 0xFF5BA8FFL to "Sky", 0xFF00E5FFL to "Cyan", 0xFFFF8A3DL to "Orange", 0xFFFFD700L to "Gold", 0xFFFF5A5AL to "Red", 0xFFFF2D6FL to "Rose", 0xFF14FE17L to "Lime", 0xFFFFFFFFL to "White")
    private val UI_SCALES = listOf("COMPACT 85%" to 0.85f, "STANDARD 100%" to 1.0f, "LARGE 115%" to 1.15f, "XL 130%" to 1.30f)
    private val FONT_SCALES = listOf("COMPACT 88%" to 0.88f, "NORMAL 100%" to 1.0f, "LARGE 115%" to 1.15f, "XL 130%" to 1.30f)
    private val MAP_THEMES = listOf("follow" to "FOLLOW AMNI-DRIVE", "light" to "ALWAYS LIGHT", "dark" to "ALWAYS DARK", "sunset" to "SUNSET AUTO")
    private val VOICE_MODES = listOf("all" to "ALL TURNS & ALERTS", "alerts" to "ALERTS ONLY", "mute" to "MUTED")
    private val PATHS = listOf("AUTO" to DriveConfig.PATH_AUTO, "RIDE (A)" to DriveConfig.PATH_RIDE, "OWN (B)" to DriveConfig.PATH_OWN)
    private val ASCII = mapOf('→' to "->", '←' to "<-", '↔' to "<->", '✓' to "OK", '·' to "-", '—' to "-", '–' to "-", '“' to "\"", '”' to "\"", '’' to "'", '‘' to "'", '…' to "...", '°' to " deg", '±' to "+/-")
    private val bg = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile var msg: String? = null
    private val tapsBySlot = ConcurrentHashMap<Int, List<suspend (Int) -> Unit>>()
    private val webOpeners = ConcurrentHashMap<Int, (WebAppEntry) -> Unit>()
    private val tutorialOpeners = ConcurrentHashMap<Int, () -> Unit>()
    @Volatile private var lastProbe = 0L
    @Volatile private var trackerKicked = false
    fun registerSlot(slot: Int, onWeb: (WebAppEntry) -> Unit, onTutorial: () -> Unit) {
        webOpeners[slot] = onWeb
        tutorialOpeners[slot] = onTutorial
    }
    fun unregisterSlot(slot: Int) {
        tapsBySlot.remove(slot)
        webOpeners.remove(slot)
        tutorialOpeners.remove(slot)
    }
    fun clean(s: String) = buildString { s.forEach { ch -> append(ASCII[ch] ?: if (ch.code in 32..126) ch.toString() else if (ch == '\t' || ch == '\n') " " else "") } }.replace(Regex(" {2,}"), " ").trim()
    fun queryMatches(query: String, hay: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        HeliumCore.settingsQueryMatch(q, hay)?.let { return it }
        val low = hay.lowercase()
        return q.lowercase().split(Regex("\\s+")).all { tok -> tok.isEmpty() || low.contains(tok) }
    }
    private data class Entry(val kind: String, val fields: List<String>, val tap: suspend (Int) -> Unit, val tabTag: String)
    private class Rows(private val tabTag: String = "") {
        val entries = mutableListOf<Entry>()
        fun add(kind: String, fields: List<String>, tap: suspend (Int) -> Unit = {}) { entries += Entry(kind, fields.map(::clean), tap, tabTag) }
        fun d(t: String, sub: String) = add("D", listOf(t, sub))
        fun h(t: String) = add("H", listOf(t.uppercase()))
        fun n(t: String) = add("N", listOf(t))
        fun i(t: String, d: String, ok: Boolean?) = add("I", listOf(t, d, ok?.let { if (it) "1" else "0" } ?: "-"))
        fun b(t: String, d: String, label: String, f: suspend () -> Unit) = add("B", listOf(t, d, label)) { f() }
        fun t(t: String, d: String, on: Boolean, f: suspend (Boolean) -> Unit) = add("T", listOf(t, d, if (on) "1" else "0")) { f(!on) }
        fun c(t: String, opts: List<String>, sel: Int, f: suspend (Int) -> Unit) = add("C", listOf(t, opts.take(63).joinToString("|") { clean(it).replace('|', '/') }, "$sel")) { if (it in opts.indices) f(it) }
    }
    fun tabsText() = TABS.joinToString("\n")
    fun themeNamesText() = AmniPreset.entries.joinToString("\n") { it.label }
    fun tabIndexFor(name: String?): Int = when (name?.uppercase()) {
        "LOOK", "LOOKS", "THEME", "THEMES" -> 0
        "SETUP", "GENERAL", "TUTORIAL" -> 1
        "APPS", "UPDATES", "MEDIA", "DRM" -> 2
        "MAP", "AMNI-MAP", "NAV" -> 3
        "WIRE", "AMNI WIRE", "CAR / USB", "LINK" -> 4
        "ABOUT" -> 5
        else -> 0
    }
    fun onShow(ctx: Context, tab: Int) {
        msg = null
        if (tab == 2 || tab == 5) bg.launch { OtaUpdater.refreshInstalled(ctx); if (OtaUpdater.state.value.lastCheckedMs == 0L) OtaUpdater.checkForUpdates(ctx, quiet = true) }
        if (tab == 3) AmniMapStudio.ensureLoaded(ctx)
    }
    private fun emitEntries(entries: List<Entry>, slot: Int): String {
        val sb = StringBuilder()
        val handlers = ArrayList<suspend (Int) -> Unit>(entries.size)
        entries.forEach { e ->
            sb.append(e.kind)
            e.fields.forEach { sb.append('\t').append(it) }
            sb.append('\n')
            handlers += e.tap
        }
        tapsBySlot[slot] = handlers
        return sb.toString()
    }
    suspend fun build(ctx: Context, tab: Int, query: String = "", slot: Int = 0): String {
        val a = ctx.applicationContext as AmniDriveApp
        val q = query.trim()
        if (q.isNotEmpty()) return buildSearch(ctx, a, q, slot)
        val r = Rows(TABS.getOrElse(tab) { "LOOK" })
        msg?.let { r.i("Status", it, null) }
        when (tab) {
            0 -> look(r, a)
            1 -> setup(r, ctx, a, slot)
            2 -> apps(r, ctx, slot)
            3 -> map(r, a)
            4 -> wire(r, ctx, a)
            else -> about(r, ctx, slot)
        }
        return emitEntries(r.entries, slot)
    }
    private suspend fun buildSearch(ctx: Context, a: AmniDriveApp, query: String, slot: Int): String {
        val all = Rows()
        val themeMatch = queryMatches(query, "theme color dark light appearance preset") || AmniPreset.entries.any { queryMatches(query, it.label) }
        if (themeMatch) {
            all.h("Themes (39 live previews)")
            all.d("Theme Studio", "Matching themes shown below")
        }
        val sections = listOf(
            "LOOK" to Rows("LOOK").also { look(it, a) },
            "SETUP" to Rows("SETUP").also { setup(it, ctx, a, slot) },
            "APPS" to Rows("APPS").also { apps(it, ctx, slot) },
            "MAP" to Rows("MAP").also { map(it, a) },
            "WIRE" to Rows("WIRE").also { wire(it, ctx, a) },
            "ABOUT" to Rows("ABOUT").also { about(it, ctx, slot) }
        )
        var matchedCount = if (themeMatch) 1 else 0
        sections.forEach { (secName, rows) ->
            val hits = rows.entries.filter { e ->
                e.kind != "H" && e.kind != "D" && queryMatches(query, "$secName ${e.fields.joinToString(" ")}")
            }
            if (hits.isNotEmpty()) {
                all.h("$secName (${hits.size})")
                all.entries.addAll(hits)
                matchedCount += hits.size
            }
        }
        if (matchedCount == 0) {
            all.n("No settings matched \"$query\". Try tutorial, theme, font, night, focus, dock, swap, map, drm, audio, or usb.")
        }
        return emitEntries(all.entries, slot)
    }
    suspend fun tap(packed: Int, slot: Int = 0) { tapsBySlot[slot]?.getOrNull(packed / 64)?.invoke(packed % 64) }
    private fun open(ctx: Context, i: Intent) = CarBluetooth.startOnDefaultDisplay(ctx, i)
    private fun triggerTutorial(ctx: Context, slot: Int) {
        tutorialOpeners[slot]?.invoke() ?: open(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_TUTORIAL, true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
    private fun appInfo(ctx: Context, pkg: String) = open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    private fun perm(ctx: Context, perms: Array<String>) {
        val act = VoiceSearch.findActivity(ctx)?.takeIf { runCatching { it.display?.displayId == 0 }.getOrDefault(true) }
        if (act != null) ActivityCompat.requestPermissions(act, perms, 7) else appInfo(ctx, ctx.packageName)
    }
    @SuppressLint("MissingPermission")
    private suspend fun setup(r: Rows, ctx: Context, a: AmniDriveApp, slot: Int) {
        val now = System.currentTimeMillis()
        if (now - lastProbe > 2300L) { lastProbe = now; CarApps.probe(); CarEngine.refresh(ctx) }
        val cfg = a.configStore.config.first()
        val cs = a.configStore
        r.h("Setup tutorial")
        r.b("Interactive tutorial & setup guide", "Walk through layout, theme, audio, and car connection steps.", "TUTORIAL") { triggerTutorial(ctx, slot) }
        r.h("Car audio & focus")
        r.t("Auto-mute phone on USB car audio", "Sets phone media volume to 0 when USB car audio connects and restores your previous volume on disconnect.", cfg.autoMutePhoneOnCarAudio) { v -> cs.setAutoMutePhoneOnCarAudio(v); PhoneAudioMute.sync(ctx) }
        r.t("Voice guidance", "Spoken turn-by-turn directions. Music ducks while it speaks.", cfg.voiceNav) { v -> cs.setVoiceNav(v); AmniMapStudio.update(ctx, false) { p -> p.copy(voiceMode = if (v) "all" else "mute") } }
        r.t("Message banner", "Shows incoming message sender and app on the dash.", cfg.msgBanner) { cs.setMsgBanner(it) }
        r.t("Read messages aloud", "Speaks new messages automatically.", cfg.msgAutoRead) { cs.setMsgAutoRead(it) }
        r.t("Full screen", "Hides Android status and navigation bars while driving.", cfg.huFullscreen) { cs.setHuFullscreen(it) }
        val items = PermissionGuide.items()
        val left = items.count { !PermissionGuide.isGranted(ctx, it.id) }
        r.h(if (left == 0) "Permissions - all set" else "Allow once ($left left)")
        items.forEach { item ->
            if (PermissionGuide.isGranted(ctx, item.id)) r.i(item.title, item.why, true)
            else r.b(item.title, item.why, "ALLOW") { PermissionGuide.grant(ctx, item.id) { p -> perm(ctx, p) } }
        }
        r.h("Car status")
        if (CarSession.live.value) {
            val btAud = CarBluetooth.isAudioConnected(ctx)
            val labels = mapOf("display" to "Car screen", "apps-in-windows" to "Apps in car windows", "audio" to "Car speakers", "mic" to "Microphone", "keyboard" to "Car keyboard")
            CarSession.paths(true, CarSession.speakers, CarMic.available.value, if (CarApps.ready.value) ShellAngel.VERSION else -1, ShellAngel.VERSION, MirrorTouch.me != null, VoiceSearch.hasMicPermission(ctx), btAud).forEach { p ->
                r.i(labels[p.name] ?: p.name, p.detail.replaceFirstChar { it.uppercase() }, p.ok)
            }
            r.i("Car sound", if (btAud) "Playing natively over car Bluetooth." else if (AaAudioStreamer.armed.value) "USB audio bridge active." else "Connect car Bluetooth for native audio.", btAud || AaAudioStreamer.armed.value)
        } else r.n("Plug into the car and these fill in automatically.")
        r.h("Auto-start")
        r.t("Start on power", "Open dash when plugged into car power.", cfg.autoStartOnPower) { cs.setAutoPower(it) }
        r.t("Start on Bluetooth", "Open dash when phone connects to your car stereo.", cfg.autoStartOnBluetooth) { cs.setAutoBt(it) }
        r.t("Car mode", "Switch Android into car mode on connect.", cfg.autoEnterCarMode) { cs.setAutoCarMode(it) }
        val bonded = runCatching { (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter?.bondedDevices?.toList() ?: emptyList() }.getOrDefault(emptyList())
        if (bonded.isNotEmpty()) {
            r.h("My car's Bluetooth" + if (cfg.carBtMac.isNotBlank()) " - set" else "")
            bonded.forEach { d ->
                val mac = runCatching { d.address }.getOrDefault("")
                val sel = mac.equals(cfg.carBtMac, true)
                r.b(runCatching { d.name }.getOrNull() ?: mac, mac, if (sel) "MY CAR" else "PICK") { cs.setCarMac(if (sel) "" else mac); cs.setAutoBt(!sel) }
            }
        }
    }
    private suspend fun look(r: Rows, a: AmniDriveApp) {
        val th = a.themeStore.theme.first()
        val ts = a.themeStore
        r.h("Theme studio (39 themes)")
        r.d("Theme Studio", "Expand for live visual theme previews")
        r.c("Night mode from", NightModeSource.LABELS, th.nightModeSource) { ts.setNightModeSource(it) }
        r.n("The car follows your head unit's night signal. Phone light sensor uses ambient lux with hysteresis.")
        r.h("Focus & layout")
        r.t("Focus mode", "Hides the controls dock and trims card clutter for maximum map and media room. Tap DOCK anytime to restore.", th.focusMode) { ts.setFocusMode(it) }
        r.t("Swap Map <-> Media", "Flips map and media sides in Map Hero, Split, Solar Orbit, Hex, Capsule, and every dual-pane layout.", th.swapMapMedia) { ts.setSwapMapMedia(it) }
        val curLayout = th.tileLayout.canonical()
        r.c("Layout", TileLayout.CHOICES.map { it.label.uppercase() }, TileLayout.CHOICES.indexOf(curLayout)) { ts.setTileLayout(TileLayout.CHOICES[it]) }
        r.c("Dock position", listOf("LEFT RAIL", "BOTTOM DOCK", "RIGHT RAIL"), th.dockPosition) { ts.setDockPosition(it) }
        r.h("Font & text")
        r.c("Font style", AppFont.entries.map { it.label }, th.appFont.ordinal) { ts.setAppFont(AppFont.entries[it]) }
        r.c("Text size", FONT_SCALES.map { it.first }, FONT_SCALES.indexOfFirst { abs(th.fontScale - it.second) < 0.04f }) { ts.setFontScale(FONT_SCALES[it].second) }
        r.h("Customize controls dock")
        DockButtons.ALL.forEach { (bit, label) ->
            if (bit != DockButtons.SETTINGS) {
                val on = (th.dockMask and bit) != 0
                r.t(label, if (bit == DockButtons.SWAP) "1-tap Swap Map <-> Media button right on the dock." else "Show $label on the controls dock.", on) { v ->
                    val next = if (v) (th.dockMask or bit) else (th.dockMask and bit.inv())
                    ts.setDockMask(next)
                }
            }
        }
        r.h("Colors & display")
        r.c("Custom accent", ACCENTS.map { it.second }, ACCENTS.indexOfFirst { it.first == th.accent }) { ACCENTS[it].first.let { c -> ts.setAccent(if (th.accent == c) null else c) } }
        r.t("High contrast", "Pure black/white surfaces and crisp borders for sun glare.", th.highContrast) { ts.setHighContrast(it) }
        r.t("Large touch targets", "Extra padding for bumpy roads or gloves.", th.largeTargets) { ts.setLargeTargets(it) }
        r.c("Car screen size", UI_SCALES.map { it.first }, UI_SCALES.indexOfFirst { abs(th.carUiScale - it.second) < 0.04f }) { ts.setCarUiScale(UI_SCALES[it].second) }
        r.c("Fallback map style", listOf("AUTO - MATCH THEME", "DARK", "LIGHT", "SATELLITE"), th.basemap + 1) { ts.setBasemap(it - 1) }
    }
    private fun apps(r: Rows, ctx: Context, slot: Int) {
        r.h("Native streaming & web apps")
        r.c("Open streaming or web app", WebAppEntry.CATALOG.map { it.label }, -1) { i -> (webOpeners[slot] ?: onOpenWebApp)?.invoke(WebAppEntry.CATALOG[i]) }
        r.n("Music and streaming video apps run natively with zero screen-sharing so DRM and audio capture blocks never trigger. Pure web tools (Amni-Weather, Amni-Chat Web, Web Search) open in the built-in browser.")
        val st = CarEngine.refresh(ctx)
        val on = st == CarEngine.Step.RUNNING
        val wifiOn = com.amni.drive.shell.SelfAdb.wirelessSettingOn(ctx)
        val diag = CarApps.lastDiag.value.takeIf { it.isNotBlank() }
        val adbMsg = com.amni.drive.shell.SelfAdb.detail.value.takeIf { it.isNotBlank() && !on }
        val prefix = if (on) "ON. " else if (wifiOn) "WIRELESS DEBUGGING ON. " else "OFF. "
        val desc = if (on && diag != null) "$prefix$diag" else if (adbMsg != null) "$prefix$adbMsg" else (prefix + st.hint)
        r.h("Apps on the car screen")
        r.b("Open apps inside car windows", desc, st.button) { CarEngine.turnOn(ctx) }
        if (!on) r.n("From a computer you can also run: ${ShellAngel.COMMAND}")
        r.h("Default media app")
        val curMedia = DashChoices.mediaPkg(ctx)
        val audioPkgs = listOf("com.spotify.music" to "Spotify", "com.google.android.apps.youtube.music" to "YT Music", "com.apple.android.music" to "Apple Music", "com.audible.application" to "Audible", "au.com.shiftyjelly.pocketcasts" to "Pocket Casts", "org.videolan.vlc" to "VLC").filter { runCatching { ctx.packageManager.getPackageInfo(it.first, 0); true }.getOrDefault(false) }
        if (audioPkgs.isNotEmpty()) {
            r.c("Preferred music app", audioPkgs.map { it.second }, audioPkgs.indexOfFirst { it.first == curMedia }) { i -> DashChoices.setMediaPkg(ctx, audioPkgs[i].first) }
        } else r.n("Install Spotify, YouTube Music, or any music app and it will show here.")
        r.t("Auto-play on car connect", "Starts your preferred music app when the car connects, or resumes the last one you played.", DashChoices.autoPlay(ctx)) { DashChoices.setAutoPlay(ctx, it) }
        r.h("Amni companion apps")
        val o = OtaUpdater.state.value
        o.apps.ifEmpty { OtaUpdater.FALLBACK_CATALOG.map { OtaUpdater.CompanionAppStatus(it, false, 0L, null) } }.forEach { appSt ->
            val ap = appSt.app
            val inst = "v${appSt.installedVersionName ?: appSt.installedVersionCode}"
            val ver = if (appSt.updateAvailable) "Installed $inst, v${ap.versionName} available." else if (appSt.installed) "Installed $inst." else if (ap.versionName.isNotBlank()) "Available v${ap.versionName}." else "From amni-scient.com."
            val label = if (o.downloadingId == ap.id) "${(o.downloadProgress * 100f).toInt()}%" else if (appSt.updateAvailable) "UPDATE" else if (appSt.installed) "OPEN" else "INSTALL"
            r.b(ap.name, "${ap.blurb} $ver", label) {
                if (OtaUpdater.state.value.downloadingId == null) {
                    if (appSt.installed && !appSt.updateAvailable) ctx.packageManager.getLaunchIntentForPackage(ap.packageName)?.let { open(ctx, it) }
                    else bg.launch { OtaUpdater.downloadAndInstall(ctx, ap.id, "${ap.name} ${ap.versionName}", ap.downloadUrl, ap.sha256) }
                }
            }
        }
    }
    private suspend fun map(r: Rows, a: AmniDriveApp) {
        r.h("Navigation app & Google Maps fallback")
        val navApps = DashChoices.NAV_CANDIDATES.filter { it.first == DashChoices.AMNI_MAP_PKG || runCatching { a.packageManager.getLaunchIntentForPackage(it.first) != null }.getOrDefault(false) }
        val curMap = DashChoices.resolveMapPkg(a)
        if (navApps.isNotEmpty()) {
            r.c("Car dash map app", navApps.map { it.second }, navApps.indexOfFirst { it.first == curMap }.coerceAtLeast(0)) { i -> DashChoices.setMapPkg(a, navApps[i].first) }
        }
        r.n("Amni-Map automatically falls back to your phone's Google/Android Geocoder for addresses and businesses missing from OpenStreetMap and adds a 1-tap 'Search in Google Maps' row. Or pick Google Maps / Waze above (or in Apps & Media) to run it live inside your car dash Map pane.")
        val th = a.themeStore.theme.first()
        val light = paletteFor(th.preset, th.accent).isLight
        val m = AmniMapStudio.ensureLoaded(a)
        val u = { f: (AmniMapPrefs) -> AmniMapPrefs -> AmniMapStudio.update(a, light, f) }
        r.h("Amni-Map 3D Studio")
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
    private suspend fun wire(r: Rows, ctx: Context, a: AmniDriveApp) {
        val cfg = a.configStore.config.first()
        val locOk = LocationTracker.hasLocationPermission(ctx)
        val loc = a.tracker.location.value
        if (locOk && loc == null && !trackerKicked) { trackerKicked = true; runCatching { a.tracker.start(); AoaProbeService.refreshForeground(ctx) } }
        r.h("USB & wireless connection")
        val gh = runCatching { ctx.packageManager.getApplicationInfo("com.google.android.projection.gearhead", 0).enabled }.getOrNull()
        r.i("Google Android Auto", if (gh == true) "Turned on. Disable or clear defaults if it steals USB." else "Off or not installed. Amni-Drive claims USB directly.", gh != true)
        if (gh != null) r.b("Android Auto app info", "Disable or clear defaults so Amni-Drive owns USB.", "APP INFO") { appInfo(ctx, "com.google.android.projection.gearhead") }
        val cert = AaCertStore.status(ctx)
        val refusal = AaCertStore.lastAuthStatus ?: 0
        val good = cert.googleRootVerified && !cert.expired && refusal == 0
        r.i("Head unit certificate", (if (cert.source == "DOWNLOADED" || cert.source == "IMPORTED") "${cert.source}, valid until ${cert.expiryLabel()}" else "Built-in fallback.") + if (refusal != 0) " Last refusal: $refusal." else "", good)
        r.b("Download certificate", "Downloads and verifies against Google root.", "DOWNLOAD") { msg = "Downloading certificate..."; bg.launch(Dispatchers.IO) { msg = AaCertStore.downloadFromIscle(ctx).fold({ "Certificate installed, valid until ${it.expiryLabel()}" }, { "Download failed: ${it.message}" }) } }
        if (cert.source != "FALLBACK") r.b("Clear certificate", "Revert to built-in fallback.", "CLEAR") { AaCertStore.clearDownloaded(ctx); AaCertStore.clearImported(ctx); msg = "Certificate cleared" }
        val waa = WirelessAaService.state.value
        r.i("Wireless AA: ${waa.phase}", (if (waa.ssid.isNotBlank()) "Wi-Fi: ${waa.ssid}. " else "") + waa.lastLog, waa.running)
        r.b(if (waa.running) "Stop wireless AA" else "Start wireless AA", "Bluetooth + Wi-Fi port 5277.", if (waa.running) "STOP" else "START") { if (WirelessAaService.state.value.running) WirelessAaService.stop(ctx) else WirelessAaService.start(ctx) }
        r.b("Connect Wi-Fi 192.168.43.1", "Direct TCP to car adapter.", "CONNECT") { WirelessAaService.connectTcp(ctx, "192.168.43.1", 5277) }
        val armed = AaAudioStreamer.armed.value
        r.h("Car speaker audio (USB / Wi-Fi)")
        r.i("USB audio bridge", if (AaAudioStreamer.streaming.value) "Playing through car speakers now." else if (armed) "Armed. Streams audio over USB without Bluetooth." else "Optional. Stream phone audio over USB without Bluetooth.", armed)
        r.b(if (armed) "Turn off audio bridge" else "Turn on audio bridge", "", if (armed) "TURN OFF" else "TURN ON") { if (AaAudioStreamer.armed.value) AaAudioStreamer.stopAll(ctx) else AudioCaptureGrantActivity.launch(ctx) }
        r.h("Connection controls")
        r.c("Path mode", PATHS.map { it.first }, PATHS.indexOfFirst { it.second == cfg.aaPathMode }) { a.configStore.setAaPathMode(PATHS[it].second) }
        r.b("Take USB link now", "Sets mode to OWN and claims USB.", "CLAIM") { a.configStore.setAaPathMode(DriveConfig.PATH_OWN); AoaProbeService.claim(ctx) }
        r.b("Start full car screen", "Starts virtual display projection.", "START") { ProjectionHostService.start(ctx) }
        r.b("Check connection", "Runs session watcher tick.", "CHECK") { AaSessionWatchService.tick(ctx) }
        r.h("Amni Link & Dev Bridge")
        r.b("Amni Link (Wi-Fi head unit)", "Port ${LinkProto.PORT} / video ${LinkProto.VIDEO_PORT}.", "OPEN") { open(ctx, Intent(ctx, LinkActivity::class.java)) }
        r.i("Mesh dev token", MeshDevBridgeService.token(ctx), null)
        r.b("Start dev bridge", "HTTP port ${MeshDevBridgeService.PORT}.", "START") { MeshDevBridgeService.start(ctx) }
        r.b("Stop dev bridge", "", "STOP") { MeshDevBridgeService.stop(ctx) }
    }
    private fun about(r: Rows, ctx: Context, slot: Int) {
        val o = OtaUpdater.state.value
        val rel = o.selfRelease
        r.h("About & updates")
        r.i("Amni-Drive v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})", if (o.selfUpdateAvailable && rel != null) "Update v${rel.versionName} is ready." else "Pure Helium + Gold native car dash. Zero Compose, zero MapLibre.", !o.selfUpdateAvailable)
        if (o.downloadingId != null) r.i("Downloading", "${(o.downloadProgress * 100f).toInt().coerceIn(0, 100)}%", null)
        o.errorMsg?.let { r.i("Update problem", it, false) }
        if (o.selfUpdateAvailable && rel != null) r.b("Install update", "Amni-Drive v${rel.versionName}", "INSTALL") { if (OtaUpdater.state.value.downloadingId == null) bg.launch { OtaUpdater.downloadAndInstall(ctx, "amni-drive", "Amni-Drive v${rel.versionName}", rel.url, rel.sha256) } }
        r.b("Check for updates", "", if (o.checking) "CHECKING..." else "CHECK NOW") { if (!OtaUpdater.state.value.checking) bg.launch { OtaUpdater.checkForUpdates(ctx, quiet = false) } }
        if (o.pendingInstallApkPath != null) r.b("Finish install", "Tap to finish APK install.", "FINISH") { OtaUpdater.resumePendingInstall(ctx) }
        r.t("Auto-check updates", "Checks amni-scient.com every 6 hours with SHA-256 verification.", o.autoCheckEnabled) { OtaUpdater.setAutoCheckEnabled(ctx, it) }
        r.b("Setup guide & tutorial", "Walk through the setup tutorial again.", "TUTORIAL") { triggerTutorial(ctx, slot) }
        r.b("Report a bug", "Sends a scrubbed log with personal data removed.", "REPORT") { CrashReportActivity.openBugReporter(ctx) }
        r.b("Set as default launcher", "For dedicated Android head units or tablets.", "SET") { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (ctx.getSystemService(Context.ROLE_SERVICE) as RoleManager).isRoleAvailable(RoleManager.ROLE_HOME)) open(ctx, (ctx.getSystemService(Context.ROLE_SERVICE) as RoleManager).createRequestRoleIntent(RoleManager.ROLE_HOME)) else open(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
        r.b("Website", OtaUpdater.SITE_URL, "OPEN") { open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(OtaUpdater.SITE_URL))) }
        r.n("Map data (c) OpenStreetMap contributors. Routing OSRM. Weather Open-Meteo. amni-scient.com")
    }
}
