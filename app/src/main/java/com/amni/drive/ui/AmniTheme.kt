package com.amni.drive.ui
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.amni.drive.R
import com.amni.drive.helium.HeliumCore
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
object DashChoices {
    const val AMNI_MAP_PKG = "com.amniscient.map"
    const val GMAPS_PKG = "com.google.android.apps.maps"
    val NAV_CANDIDATES = listOf(
        AMNI_MAP_PKG to "Amni-Map",
        GMAPS_PKG to "Google Maps",
        "com.waze" to "Waze",
        "app.organicmaps" to "Organic Maps",
        "net.osmand.plus" to "OsmAnd+",
        "net.osmand" to "OsmAnd",
        "com.here.app.maps" to "HERE WeGo"
    )
    val changed = MutableStateFlow(0)
    private fun sp(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences("amni_dash_choices", Context.MODE_PRIVATE)
    private fun installed(ctx: Context, pkg: String?): Boolean = !pkg.isNullOrBlank() && runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
    fun isNavApp(pkg: String?): Boolean = !pkg.isNullOrBlank() && (NAV_CANDIDATES.any { it.first == pkg } || pkg.contains(".maps") || pkg.contains("waze"))
    fun mapLabel(ctx: Context, pkg: String): String = NAV_CANDIDATES.firstOrNull { it.first == pkg }?.second ?: runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("Navigation")
    fun mapPkg(ctx: Context): String? = sp(ctx).getString("map_pkg", null)
    fun setMapPkg(ctx: Context, pkg: String?) {
        sp(ctx).edit().putString("map_pkg", pkg).apply()
        changed.value++
    }
    fun resolveMapPkg(ctx: Context): String {
        mapPkg(ctx)?.takeIf { it == AMNI_MAP_PKG || installed(ctx, it) }?.let { if (it != AMNI_MAP_PKG || installed(ctx, AMNI_MAP_PKG) || !installed(ctx, GMAPS_PKG)) return it }
        if (installed(ctx, AMNI_MAP_PKG)) return AMNI_MAP_PKG
        if (installed(ctx, GMAPS_PKG)) return GMAPS_PKG
        if (installed(ctx, "com.waze")) return "com.waze"
        return AMNI_MAP_PKG
    }
    fun mediaPkg(ctx: Context): String? {
        val raw = sp(ctx).getString("media_pkg", null) ?: return null
        if (HeliumCore.isSystemNonMediaPkg(raw)) {
            sp(ctx).edit().remove("media_pkg").apply()
            return null
        }
        return raw
    }
    fun setMediaPkg(ctx: Context, pkg: String?) {
        val clean = pkg?.takeIf { !HeliumCore.isSystemNonMediaPkg(it) }
        sp(ctx).edit().putString("media_pkg", clean).apply()
        changed.value++
    }
    fun autoPlay(ctx: Context): Boolean = sp(ctx).getBoolean("auto_play", true)
    fun setAutoPlay(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean("auto_play", v).apply()
        changed.value++
    }
    fun mapBuiltIn(ctx: Context): Boolean = sp(ctx).getBoolean("map_builtin", false)
    fun setMapBuiltIn(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean("map_builtin", v).apply()
        changed.value++
    }
}
class HeadingFilter(var held: Float? = null, private val enter: Float = 2.7f, private val exit: Float = 1.7f, private val gain: Float = 0.37f, private val jump: Float = 77f) {
    var fromGps = false
        private set
    private var trusted = held != null
    fun update(bearing: Float?, speed: Float?, compass: Float?): Float? {
        HeliumCore.headingStep(held, fromGps, trusted, bearing, speed, compass, enter, exit, gain, jump)?.let {
            held = it.held; fromGps = it.fromGps; trusted = it.trusted; return held
        }
        return held
    }
    companion object {
        fun delta(a: Float, b: Float) = HeliumCore.angleDelta(a, b) ?: 0f
        fun norm(a: Float) = HeliumCore.normDeg(a) ?: 0f
    }
}
private val Context.themeStore: DataStore<Preferences> by preferencesDataStore("amni_theme")
enum class AmniPreset(val label: String, val bgHex: Long, val accent: Long, val light: Boolean) {
    AMNI_DARK("Amni", 0xFF0A0A0A, 0xFF00FF9D, false),
    AMNI_LIGHT("Amni Light", 0xFFF4F4F4, 0xFF00875A, true),
    HAVEN("Haven", 0xFF191B28, 0xFF7C5CFC, false),
    AMNI_HAVEN("Amni Haven", 0xFF0A0A0A, 0xFF7C5CFC, false),
    AMNI_AI("Amni AI", 0xFF0A0A0A, 0xFFFFB74D, false),
    AMNI_CALC("Amni Calc", 0xFF0A0A0A, 0xFFFF6B35, false),
    CORE("Core", 0xFF0A0A0A, 0xFFEF5350, false),
    CRYPT("Crypt", 0xFF0A0A0A, 0xFF2979FF, false),
    EXPLORE("Explore", 0xFF0A0A0A, 0xFF00B4FF, false),
    HIGH_CONTRAST("High Contrast", 0xFF000000, 0xFFFFFF00, false),
    OLED("OLED Black", 0xFF000000, 0xFF00E5FF, false),
    NIGHT_RED("Night Red", 0xFF0A0000, 0xFFFF3B30, false),
    NIGHT_AMBER("Night Amber", 0xFF0A0700, 0xFFFFA000, false),
    ABYSS("Abyss", 0xFF040810, 0xFF1A5AFF, false),
    BLOODBORNE("Bloodborne", 0xFF0A0000, 0xFFCC0020, false),
    BRAID("Braid", 0xFF0B0D12, 0xFF00FF9D, false),
    BRAID_LIGHT("Braid Light", 0xFFF7F7F8, 0xFF00875A, true),
    CHAPEL("Chapel", 0xFF0E0C18, 0xFF8A5CF0, false),
    CRT("CRT", 0xFF080808, 0xFFFFB000, false),
    CYBERPUNK("Cyberpunk", 0xFF0A0A12, 0xFFFF2D6F, false),
    DARKSOULS("Dark Souls", 0xFF0C0A08, 0xFFC8A84E, false),
    DISCORD("Discord", 0xFF313338, 0xFF5865F2, false),
    DRACULA("Dracula", 0xFF1A1B26, 0xFFBD93F9, false),
    ELDENRING("Elden Ring", 0xFF08080E, 0xFFD4A832, false),
    FALLOUT("Fallout", 0xFF0A0E08, 0xFF14FE17, false),
    FFX("FFX", 0xFF080E1A, 0xFF40A8E0, false),
    GOSPEL("Gospel", 0xFFF5F0E8, 0xFF8B2032, true),
    HALO("Halo", 0xFF0D1A0D, 0xFFD4A020, false),
    HOLO("Holo", 0xFF000000, 0xFF33B5E5, false),
    ICE("Ice", 0xFF0A1520, 0xFF00D4FF, false),
    LOTR("LOTR", 0xFF1A1510, 0xFFD4A844, false),
    MATRIX("Matrix", 0xFF0A0A0A, 0xFF00FF41, false),
    MIDNIGHTPURPLE("Midnight", 0xFF0D0A1A, 0xFF8A5CF6, false),
    MINECRAFT("Minecraft", 0xFF1A1A1A, 0xFF55BB55, false),
    NORD("Nord", 0xFF2E3440, 0xFF88C0D0, false),
    SCRIPTURE("Scripture", 0xFF1A1610, 0xFFC8A84C, false),
    TRON("Tron", 0xFF0C141F, 0xFF6FECFF, false),
    WIN95("Win95", 0xFFBFBFBF, 0xFF000080, true),
    ZELDA("Zelda", 0xFF0A120A, 0xFF44BB44, false)
}
data class AmniPalette(
    val bg: Int,
    val panel: Int,
    val panel2: Int,
    val line: Int,
    val line2: Int,
    val acc: Int,
    val ink: Int,
    val soft: Int,
    val dim: Int,
    val gold: Int,
    val err: Int,
    val isLight: Boolean,
    val highContrast: Boolean = false,
    val cornerRadiusDp: Float = 16f,
    val fontScale: Float = 1.0f,
    val largeTargets: Boolean = false,
    val reduceMotion: Boolean = false,
    val onAcc: Int = if (isLight) Color.WHITE else 0xFF05070A.toInt(),
    val ok: Int = if (isLight) 0xFF0B7A4B.toInt() else 0xFF2CE8A0.toInt()
)
private fun mixArgb(a: Int, b: Int, t: Float): Int {
    val u = t.coerceIn(0f, 1f)
    val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * u).toInt().coerceIn(0, 255)
    val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * u).toInt().coerceIn(0, 255)
    val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * u).toInt().coerceIn(0, 255)
    return Color.argb(255, r, g, bl)
}
fun paletteFor(
    preset: AmniPreset,
    accentOverride: Long?,
    highContrast: Boolean = false,
    cornerStyle: Int = 1,
    fontScale: Float = 1.0f,
    largeTargets: Boolean = false,
    reduceMotion: Boolean = false
): AmniPalette {
    val radius = when (cornerStyle) { 0 -> 6f; 2 -> 24f; else -> 16f }
    val hcOn = highContrast || preset == AmniPreset.HIGH_CONTRAST
    HeliumCore.palette(preset.ordinal, accentOverride?.toInt() ?: 0, hcOn)?.let { h ->
        return AmniPalette(
            bg = h[0], panel = h[1], panel2 = h[2], line = h[3], line2 = h[4],
            acc = h[5], ink = h[6], soft = h[7], dim = h[8], gold = h[9], err = h[10],
            isLight = h[12] == 1, highContrast = hcOn, cornerRadiusDp = radius, fontScale = fontScale,
            largeTargets = largeTargets, reduceMotion = reduceMotion, onAcc = h[13], ok = h[11]
        )
    }
    val bg = preset.bgHex.toInt()
    val acc = (accentOverride ?: preset.accent).toInt()
    return if (preset.light) {
        AmniPalette(
            bg = if (hcOn) Color.WHITE else bg,
            panel = if (hcOn) Color.WHITE else mixArgb(Color.WHITE, acc, 0.04f),
            panel2 = if (hcOn) 0xFFF0F0F0.toInt() else mixArgb(bg, acc, 0.07f),
            line = if (hcOn) 0xFF111111.toInt() else mixArgb(bg, Color.BLACK, 0.22f),
            line2 = if (hcOn) Color.BLACK else mixArgb(bg, Color.BLACK, 0.36f),
            acc = acc, ink = 0xFF0A0D12.toInt(), soft = 0xFF232934.toInt(), dim = 0xFF424B5A.toInt(),
            gold = 0xFFA67600.toInt(), err = 0xFFC62D42.toInt(), isLight = true, highContrast = hcOn,
            cornerRadiusDp = radius, fontScale = fontScale, largeTargets = largeTargets, reduceMotion = reduceMotion
        )
    } else {
        AmniPalette(
            bg = if (hcOn) Color.BLACK else bg,
            panel = if (hcOn) 0xFF0A0A0A.toInt() else mixArgb(bg, acc, 0.06f),
            panel2 = if (hcOn) 0xFF141414.toInt() else mixArgb(bg, acc, 0.11f),
            line = if (hcOn) 0xCCFFFFFF.toInt() else mixArgb(bg, acc, 0.28f),
            line2 = if (hcOn) Color.WHITE else mixArgb(bg, acc, 0.42f),
            acc = acc, ink = Color.WHITE, soft = 0xFFDCE3EE.toInt(), dim = 0xFFAAB6C8.toInt(),
            gold = 0xFFFFD166.toInt(), err = 0xFFFF5C70.toInt(), isLight = false, highContrast = hcOn,
            cornerRadiusDp = radius, fontScale = fontScale, largeTargets = largeTargets, reduceMotion = reduceMotion
        )
    }
}
enum class TileLayout(val label: String, val blurb: String, val group: Int = 2, val mapShape: String = "rect") {
    AUTO("Auto", "Map Hero smart fit for current screen", 2, "rect"),
    TWIN_CHRONO("Twin Chrono", "Dual circular gauges", 0, "circle"),
    SOLAR_ORBIT("Solar Orbit", "Giant circular map and crescent media wing", 0, "circle"),
    DRUM_3D("3D Roller", "Helium 3D cylindrical dash dial", 0, "rect"),
    ORB_CENTER("Orb & Wings", "Circular compass map and media wing", 0, "circle"),
    HORIZON_DIALS("PiP Orb", "Full-bleed map with floating media orb", 0, "rect"),
    HEX_COCKPIT("Aero Hex HUD", "Chamfered octagonal cockpit pods", 1, "hex"),
    CAPSULE_DECK("Capsule Deck", "Stadium pill pods", 1, "capsule"),
    ASYM_TRIPTYCH("Golden Triptych", "62 / 38 split", 1, "rect"),
    BALANCED("Tri-Cockpit", "58 / 42 split", 2, "rect"),
    SPLIT_50("50 / 50 Split", "Half Map and Half Media", 2, "rect"),
    MAP_FOCUS("Map Hero", "Wide 70% map and compact media", 2, "rect"),
    MEDIA_FOCUS("Theater", "Wide 70% media and companion map", 2, "rect"),
    STACKED("Top / Bottom", "Panoramic top map and bottom media", 2, "rect"),
    MAP_ONLY("Full Map", "Edge-to-edge map", 2, "rect");
    fun canonical(): TileLayout = when (this) {
        AUTO, ASYM_TRIPTYCH -> MAP_FOCUS
        ORB_CENTER -> SOLAR_ORBIT
        HEX_COCKPIT, CAPSULE_DECK, BALANCED -> SPLIT_50
        else -> this
    }
    val mediaShape: String get() = when (canonical()) {
        TWIN_CHRONO, HORIZON_DIALS -> "circle"
        else -> "rect"
    }
    companion object {
        val CHOICES = listOf(MAP_FOCUS, SPLIT_50, MEDIA_FOCUS, STACKED, HORIZON_DIALS, MAP_ONLY, TWIN_CHRONO, SOLAR_ORBIT, DRUM_3D)
    }
}
enum class AppLauncherShape(val label: String, val glyph: String) {
    AUTO("Match Layout", "*"),
    ORBITAL("Rotary Wheel", "O"),
    MEDALLION("Circular Orbs", "o"),
    HONEYCOMB("Hex Honeycomb", "H"),
    CAPSULE("Stadium Pills", "P"),
    CLASSIC("Rounded Grid", "#");
    fun resolve(layout: TileLayout): AppLauncherShape = if (this != AUTO) this else when (layout) {
        TileLayout.TWIN_CHRONO, TileLayout.SOLAR_ORBIT -> ORBITAL
        TileLayout.ORB_CENTER, TileLayout.HORIZON_DIALS, TileLayout.ASYM_TRIPTYCH -> MEDALLION
        TileLayout.HEX_COCKPIT -> HONEYCOMB
        TileLayout.CAPSULE_DECK -> CAPSULE
        else -> MEDALLION
    }
}
enum class DashWidget(val label: String, val emoji: String, val blurb: String) {
    WEATHER("Weather", "W", "Live temp and conditions"),
    TRIP("Trip & Speed", "S", "Speed MPH or route ETA"),
    CLOCK("Big Clock", "T", "Large time"),
    MEDIA_MINI("Quick Media", "M", "Compact play/pause/skip"),
    SHORTCUTS("Quick Apps", "A", "1-tap Spotify / YT / Map"),
    VEHICLE("Car & Link", "C", "GPS and car status"),
    COMPASS("Compass", "N", "Heading direction and bearing");
    companion object {
        val DEFAULTS = listOf(WEATHER, TRIP, CLOCK)
        fun parse(raw: String?): List<DashWidget> {
            if (raw.isNullOrBlank()) return DEFAULTS
            val parsed = raw.split(',').mapNotNull { runCatching { valueOf(it.trim()) }.getOrNull() }.distinct()
            return if (parsed.isEmpty()) DEFAULTS else parsed
        }
    }
}
object DockButtons {
    const val NAV = 1
    const val MEDIA = 2
    const val APPS = 4
    const val VOICE = 8
    const val SWAP = 16
    const val FOCUS = 32
    const val ROLLER_3D = 64
    const val SETTINGS = 128
    const val DEFAULT_MASK = NAV or MEDIA or APPS or VOICE or SWAP or FOCUS or SETTINGS
    val ALL = listOf(
        NAV to "Nav button",
        MEDIA to "Media play/pause",
        APPS to "Apps drawer",
        VOICE to "Voice button",
        SWAP to "Swap Map <-> Media",
        FOCUS to "Focus mode toggle",
        ROLLER_3D to "3D spin button",
        SETTINGS to "Settings button"
    )
}
object NightModeSource {
    const val MANUAL = 0
    const val CAR = 1
    const val PHONE_SENSOR = 2
    val LABELS = listOf("MANUAL", "THE CAR", "PHONE LIGHT SENSOR")
}
enum class AppFont(val label: String, val assetPath: String?, val fontRes: Int, val systemFallback: Boolean = false) {
    ATKINSON_BOLD("Atkinson Bold", "fonts/AtkinsonHyperlegible-Bold.ttf", 0),
    ATKINSON("Atkinson Clean", "fonts/AtkinsonHyperlegible-Regular.ttf", 0),
    ARCHIVO_BOLD("Archivo Bold", null, R.font.archivo_bold),
    ARCHIVO("Archivo Clean", null, R.font.archivo_regular),
    SOURCE_SERIF("Source Serif", null, R.font.source_serif_semibold),
    JETBRAINS_MONO("JetBrains Mono", "fonts/JetBrainsMono-Bold.ttf", 0),
    SYSTEM("System Sans", null, 0, systemFallback = true);
    companion object {
        private val tfCache = ConcurrentHashMap<AppFont, Typeface>()
        fun typefaceFor(ctx: Context, font: AppFont): Typeface = tfCache.computeIfAbsent(font) {
            runCatching {
                when {
                    font.assetPath != null -> Typeface.createFromAsset(ctx.assets, font.assetPath)
                    font.fontRes != 0 -> ResourcesCompat.getFont(ctx, font.fontRes) ?: Typeface.DEFAULT_BOLD
                    else -> Typeface.SANS_SERIF
                }
            }.getOrDefault(Typeface.DEFAULT_BOLD)
        }
    }
}
data class UiTheme(
    val preset: AmniPreset = AmniPreset.AMNI_DARK,
    val accent: Long? = null,
    val weatherBg: Boolean = true,
    val tileScale: Int = 1,
    val basemap: Int = -1,
    val tileLayout: TileLayout = TileLayout.MAP_FOCUS,
    val appShape: AppLauncherShape = AppLauncherShape.AUTO,
    val appFont: AppFont = AppFont.ATKINSON_BOLD,
    val fontScale: Float = 1.0f,
    val highContrast: Boolean = false,
    val largeTargets: Boolean = false,
    val reduceMotion: Boolean = false,
    val cornerStyle: Int = 1,
    val widgets: List<DashWidget> = DashWidget.DEFAULTS,
    val widgetWidthMode: Int = 1,
    val widgetCompact: Boolean = true,
    val dockPosition: Int = 0,
    val mapSplitRatio: Float = 0.54f,
    val widgetRatio: Float = 0.24f,
    val swapMapMedia: Boolean = false,
    val carUiScale: Float = 1.0f,
    val nightModeSource: Int = NightModeSource.CAR,
    val focusMode: Boolean = false,
    val dockMask: Int = DockButtons.DEFAULT_MASK,
    val dayPreset: AmniPreset = AmniPreset.AMNI_LIGHT,
    val nightPreset: AmniPreset = AmniPreset.AMNI_DARK
)
class ThemeStore(private val context: Context) {
    val theme: Flow<UiTheme> = context.themeStore.data.map {
        UiTheme(
            preset = runCatching { AmniPreset.valueOf(it[PRESET] ?: "AMNI_DARK") }.getOrDefault(AmniPreset.AMNI_DARK),
            accent = it[ACCENT]?.toLongOrNull(),
            weatherBg = it[WEATHER] ?: true,
            tileScale = it[SCALE] ?: 1,
            basemap = it[BASEMAP] ?: -1,
            tileLayout = runCatching { TileLayout.valueOf(it[LAYOUT] ?: "MAP_FOCUS").canonical() }.getOrDefault(TileLayout.MAP_FOCUS),
            appShape = runCatching { AppLauncherShape.valueOf(it[APP_SHAPE] ?: "AUTO") }.getOrDefault(AppLauncherShape.AUTO),
            appFont = runCatching { AppFont.valueOf(it[APP_FONT] ?: "ATKINSON_BOLD") }.getOrDefault(AppFont.ATKINSON_BOLD),
            fontScale = (it[FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.35f),
            highContrast = it[HIGH_CONTRAST] ?: false,
            largeTargets = it[LARGE_TARGETS] ?: false,
            reduceMotion = it[REDUCE_MOTION] ?: false,
            cornerStyle = (it[CORNER_STYLE] ?: 1).coerceIn(0, 2),
            widgets = DashWidget.parse(it[WIDGETS]),
            widgetWidthMode = (it[WIDGET_WIDTH] ?: 1).coerceIn(0, 2),
            widgetCompact = it[WIDGET_COMPACT] ?: true,
            dockPosition = (it[DOCK_POSITION] ?: 0).coerceIn(0, 2),
            mapSplitRatio = (it[MAP_SPLIT_RATIO] ?: 0.54f).coerceIn(0.24f, 0.78f),
            widgetRatio = (it[WIDGET_RATIO] ?: 0.24f).coerceIn(0.14f, 0.42f),
            swapMapMedia = it[SWAP_MAP_MEDIA] ?: false,
            carUiScale = (it[CAR_UI_SCALE] ?: 1.0f).coerceIn(0.80f, 1.40f),
            nightModeSource = (it[NIGHT_SOURCE] ?: NightModeSource.CAR).coerceIn(0, 2),
            focusMode = it[FOCUS_MODE] ?: false,
            dockMask = (it[DOCK_MASK] ?: DockButtons.DEFAULT_MASK).let { m -> if (m == 0) DockButtons.DEFAULT_MASK else m },
            dayPreset = runCatching { AmniPreset.valueOf(it[DAY_PRESET] ?: "AMNI_LIGHT") }.getOrDefault(AmniPreset.AMNI_LIGHT),
            nightPreset = runCatching { AmniPreset.valueOf(it[NIGHT_PRESET] ?: "AMNI_DARK") }.getOrDefault(AmniPreset.AMNI_DARK)
        )
    }
    suspend fun setPreset(p: AmniPreset) = context.themeStore.edit {
        it[PRESET] = p.name
        it.remove(ACCENT)
        if (p.light) it[DAY_PRESET] = p.name else it[NIGHT_PRESET] = p.name
    }
    suspend fun setAccent(a: Long?) = context.themeStore.edit { if (a == null) it.remove(ACCENT) else it[ACCENT] = a.toString() }
    suspend fun setWeather(v: Boolean) = context.themeStore.edit { it[WEATHER] = v }
    suspend fun setScale(v: Int) = context.themeStore.edit { it[SCALE] = v }
    suspend fun setBasemap(v: Int) = context.themeStore.edit { it[BASEMAP] = v }
    suspend fun setTileLayout(v: TileLayout) = context.themeStore.edit { it[LAYOUT] = v.name }
    suspend fun setAppShape(v: AppLauncherShape) = context.themeStore.edit { it[APP_SHAPE] = v.name }
    suspend fun setAppFont(v: AppFont) = context.themeStore.edit { it[APP_FONT] = v.name }
    suspend fun setFontScale(v: Float) = context.themeStore.edit { it[FONT_SCALE] = v.coerceIn(0.85f, 1.35f) }
    suspend fun setHighContrast(v: Boolean) = context.themeStore.edit { it[HIGH_CONTRAST] = v }
    suspend fun setLargeTargets(v: Boolean) = context.themeStore.edit { it[LARGE_TARGETS] = v }
    suspend fun setReduceMotion(v: Boolean) = context.themeStore.edit { it[REDUCE_MOTION] = v }
    suspend fun setCornerStyle(v: Int) = context.themeStore.edit { it[CORNER_STYLE] = v.coerceIn(0, 2) }
    suspend fun setWidgets(list: List<DashWidget>) = context.themeStore.edit { it[WIDGETS] = list.distinct().ifEmpty { DashWidget.DEFAULTS }.joinToString(",") { w -> w.name } }
    suspend fun setWidgetWidthMode(mode: Int) = context.themeStore.edit { it[WIDGET_WIDTH] = mode.coerceIn(0, 2) }
    suspend fun setWidgetCompact(compact: Boolean) = context.themeStore.edit { it[WIDGET_COMPACT] = compact }
    suspend fun setDockPosition(pos: Int) = context.themeStore.edit { it[DOCK_POSITION] = pos.coerceIn(0, 2) }
    suspend fun setMapSplitRatio(ratio: Float) = context.themeStore.edit { it[MAP_SPLIT_RATIO] = ratio.coerceIn(0.24f, 0.78f) }
    suspend fun setWidgetRatio(ratio: Float) = context.themeStore.edit { it[WIDGET_RATIO] = ratio.coerceIn(0.14f, 0.42f) }
    suspend fun setSwapMapMedia(swap: Boolean) = context.themeStore.edit { it[SWAP_MAP_MEDIA] = swap }
    suspend fun setCarUiScale(scale: Float) = context.themeStore.edit { it[CAR_UI_SCALE] = scale.coerceIn(0.80f, 1.40f) }
    suspend fun setNightModeSource(src: Int) = context.themeStore.edit { it[NIGHT_SOURCE] = src.coerceIn(0, 2) }
    suspend fun setFocusMode(v: Boolean) = context.themeStore.edit { it[FOCUS_MODE] = v }
    suspend fun setDockMask(mask: Int) = context.themeStore.edit { it[DOCK_MASK] = (mask or DockButtons.SETTINGS) }
    companion object {
        private val PRESET = stringPreferencesKey("preset")
        private val ACCENT = stringPreferencesKey("accent")
        private val WEATHER = booleanPreferencesKey("weather_bg")
        private val SCALE = intPreferencesKey("tile_scale")
        private val BASEMAP = intPreferencesKey("basemap")
        private val LAYOUT = stringPreferencesKey("tile_layout")
        private val APP_SHAPE = stringPreferencesKey("app_shape_mode")
        private val APP_FONT = stringPreferencesKey("app_font")
        private val FONT_SCALE = floatPreferencesKey("font_scale")
        private val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        private val LARGE_TARGETS = booleanPreferencesKey("large_targets")
        private val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        private val CORNER_STYLE = intPreferencesKey("corner_style")
        private val WIDGETS = stringPreferencesKey("dash_widgets")
        private val WIDGET_WIDTH = intPreferencesKey("widget_width_mode")
        private val WIDGET_COMPACT = booleanPreferencesKey("widget_compact")
        private val DOCK_POSITION = intPreferencesKey("dock_position")
        private val MAP_SPLIT_RATIO = floatPreferencesKey("map_split_ratio")
        private val WIDGET_RATIO = floatPreferencesKey("widget_ratio")
        private val SWAP_MAP_MEDIA = booleanPreferencesKey("swap_map_media")
        private val CAR_UI_SCALE = floatPreferencesKey("car_ui_scale")
        private val NIGHT_SOURCE = intPreferencesKey("night_mode_source")
        private val FOCUS_MODE = booleanPreferencesKey("focus_mode")
        private val DOCK_MASK = intPreferencesKey("dock_mask")
        private val DAY_PRESET = stringPreferencesKey("day_preset")
        private val NIGHT_PRESET = stringPreferencesKey("night_preset")
    }
}
