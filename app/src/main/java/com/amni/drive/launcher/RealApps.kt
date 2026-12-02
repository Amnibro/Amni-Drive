package com.amni.drive.launcher
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import com.amni.drive.gate.AppCategory
import com.amni.drive.helium.HeliumCore
import com.amni.drive.media.MediaBrowserHub
object RealApps {
    enum class Mode { EMBED, ENGINE, NEEDS_ENGINE, MISSING }
    fun decide(installed: Boolean, embedCapable: Boolean, engineReady: Boolean): Mode {
        HeliumCore.realAppMode(installed, embedCapable, engineReady)?.let { ord ->
            return Mode.entries.getOrElse(ord) { Mode.MISSING }
        }
        return when {
            !installed -> Mode.MISSING
            embedCapable -> Mode.EMBED
            engineReady -> Mode.ENGINE
            else -> Mode.NEEDS_ENGINE
        }
    }
    fun isInstalled(ctx: Context, pkg: String): Boolean = runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
    fun mode(ctx: Context, pkg: String): Mode = decide(isInstalled(ctx, pkg), CarEmbed.supports(ctx, pkg), CarApps.ready.value)
    private val hints = listOf("spotify", "youtube", "netflix", "disneyplus", "hulu", "plex", "twitch", "prime", "pandora", "soundcloud", "audible", "podcast", "tunein", "iheart", "deezer", "tidal", "amazon.mp3", "music")
    private val notMedia = setOf("com.google.android.bluetooth", "com.android.bluetooth", "com.google.android.googlequicksearchbox", "com.google.android.apps.googleassistant", "com.android.systemui", "com.android.musicfx", "com.android.providers.media", "com.android.server.telecom", "com.google.android.tts")
    fun isMediaApp(e: AppEntry, discovered: Set<String>): Boolean =
        e.packageName !in notMedia && (e.category == AppCategory.MEDIA || e.category == AppCategory.VIDEO || e.packageName in discovered || hints.any { e.packageName.contains(it, true) })
    fun mediaApps(ctx: Context, apps: List<AppEntry>): List<AppEntry> {
        val found = runCatching { MediaBrowserHub.discoverInstalledAudioPackages(ctx) }.getOrDefault(emptySet())
        return apps.filter { isMediaApp(it, found) }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
    fun startEngine(ctx: Context) {
        val app = ctx.applicationContext
        CarApps.probe()
        CarEngine.turnOn(app)
    }
    fun openOnPhone(ctx: Context, i: Intent): Boolean = runCatching {
        ctx.applicationContext.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle())
        true
    }.getOrDefault(false)
}
