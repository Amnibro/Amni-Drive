package com.amni.drive.launcher
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.amni.drive.gate.AppCategory
import com.amni.drive.helium.HeliumCore
import com.amni.drive.media.MediaBrowserHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
data class AppEntry(val packageName: String, val activityName: String, val label: String, val category: AppCategory)
object AppClassifier {
    fun classify(packageName: String, systemCategory: Int): AppCategory {
        val ord = HeliumCore.classifyApp(packageName, systemCategory) ?: return AppCategory.SAFE
        return AppCategory.entries.getOrElse(ord) { AppCategory.SAFE }
    }
}
class AppInventory(private val context: Context) {
    suspend fun load(): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val audioPkgs = MediaBrowserHub.discoverInstalledAudioPackages(context)
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launched = pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val ai = ri.activityInfo ?: return@mapNotNull null
            val pkg = ai.packageName
            if (pkg == context.packageName) return@mapNotNull null
            val system = runCatching { pm.getApplicationInfo(pkg, 0).category }.getOrDefault(-1)
            val cat = if (pkg in audioPkgs) AppCategory.MEDIA else AppClassifier.classify(pkg, system)
            AppEntry(pkg, ai.name, ri.loadLabel(pm).toString(), cat)
        }
        val knownPkgs = launched.map { it.packageName }.toSet()
        val extraAudio = audioPkgs.filter { it !in knownPkgs && it != context.packageName }.mapNotNull { pkg ->
            val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pkg.substringAfterLast('.'))
            val actName = pm.getLaunchIntentForPackage(pkg)?.component?.className.orEmpty()
            AppEntry(pkg, actName, label, AppCategory.MEDIA)
        }
        (launched + extraAudio).distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
}
class AppLauncher(private val context: Context) {
    fun launch(entry: AppEntry, displayId: Int? = null): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(entry.packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val targetDisplayId = displayId?.takeIf { id ->
            if (id < 0) return@takeIf false
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
            val d = dm?.getDisplay(id)
            d != null && (d.flags and android.view.Display.FLAG_PRIVATE) == 0
        }
        val options = if (targetDisplayId != null) {
            ActivityOptions.makeBasic().apply {
                if (Build.VERSION.SDK_INT >= 26) setLaunchDisplayId(targetDisplayId)
            }.toBundle()
        } else null
        return runCatching {
            context.startActivity(intent, options)
            Log.i(TAG, "launch ${entry.packageName} display=$targetDisplayId (req=$displayId)")
            true
        }.getOrElse {
            Log.w(TAG, "launch fail ${entry.packageName} display=$targetDisplayId ${it.message}")
            false
        }
    }
    companion object { private const val TAG = "Amni.Launch" }
}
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
        e.packageName !in notMedia && !HeliumCore.isSystemNonMediaPkg(e.packageName) && (e.category == AppCategory.MEDIA || e.category == AppCategory.VIDEO || e.packageName in discovered || hints.any { e.packageName.contains(it, true) })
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
