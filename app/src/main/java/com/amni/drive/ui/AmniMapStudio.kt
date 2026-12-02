package com.amni.drive.ui
import android.content.Context
import android.os.Bundle
import com.amni.drive.launcher.CarEmbed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
            _prefs.value = AmniMapPrefs(
                themeMode = sp.getString("themeMode", "follow") ?: "follow",
                look = sp.getString("look", "auto") ?: "auto",
                vehicle = sp.getString("vehicle", "puck") ?: "puck",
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
