package com.amni.drive.launcher
import android.content.Context
import android.content.Intent
import com.amni.drive.gate.AppCategory
import com.amni.drive.media.MediaBrowserHub
import com.amni.drive.ui.SettingsActivity
/**
 * Decides how a real, installed app is put on the car display. Order of preference:
 *  EMBED   – the app implements Amni's DASH_INPUT service (Amni-Map): it draws straight into Drive's surface.
 *  ENGINE  – the car app engine is up: the app runs on a private VirtualDisplay that Drive shows and feeds touch/keys to.
 *  NEEDS_ENGINE – the app is installed but the engine is off. Screen share / web / controls are only offered as an explicit choice.
 *  MISSING – the app is not installed.
 */
object RealApps {
    enum class Mode { EMBED, ENGINE, NEEDS_ENGINE, MISSING }
    fun decide(installed: Boolean, embedCapable: Boolean, engineReady: Boolean): Mode = when {
        !installed -> Mode.MISSING
        embedCapable -> Mode.EMBED
        engineReady -> Mode.ENGINE
        else -> Mode.NEEDS_ENGINE
    }
    fun isInstalled(ctx: Context, pkg: String): Boolean = runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
    fun mode(ctx: Context, pkg: String): Mode = decide(isInstalled(ctx, pkg), CarEmbed.supports(ctx, pkg), CarApps.ready.value)
    private val hints = listOf("spotify", "youtube", "netflix", "disney", "hulu", "plex", "twitch", "prime", "pandora", "soundcloud", "audible", "podcast", "tunein", "iheart", "deezer", "tidal", "amazon.mp3", "music")
    /** Everything launchable that is a media app: MediaBrowserService / media-button discovery, media categories, or a well-known package name. */
    /** System plumbing that registers media-button receivers but is not a media app anyone would open. */
    private val notMedia = setOf("com.google.android.bluetooth", "com.android.bluetooth", "com.google.android.googlequicksearchbox", "com.google.android.apps.googleassistant", "com.android.systemui", "com.android.musicfx", "com.android.providers.media", "com.android.server.telecom", "com.google.android.tts")
    fun isMediaApp(e: AppEntry, discovered: Set<String>): Boolean =
        e.packageName !in notMedia && (e.category == AppCategory.MEDIA || e.category == AppCategory.VIDEO || e.packageName in discovered || hints.any { e.packageName.contains(it, true) })
    fun mediaApps(ctx: Context, apps: List<AppEntry>): List<AppEntry> {
        val found = runCatching { MediaBrowserHub.discoverInstalledAudioPackages(ctx) }.getOrDefault(emptySet())
        return apps.filter { isMediaApp(it, found) }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
    /** One tap to move toward a running engine: re-probe the helper, then open the page that explains how to turn it on. */
    fun startEngine(ctx: Context) {
        CarApps.probe()
        runCatching { ctx.startActivity(Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_TAB, "WIRE").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
