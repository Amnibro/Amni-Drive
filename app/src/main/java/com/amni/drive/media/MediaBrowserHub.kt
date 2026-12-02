package com.amni.drive.media
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.session.MediaControllerCompat
import android.view.KeyEvent
data class BrowseNode(val id: String, val title: String, val subtitle: String, val browsable: Boolean, val playable: Boolean, val art: Bitmap? = null)
object MediaBrowserHub {
    private val KNOWN_AUDIO_PKGS = listOf("com.spotify.music", "com.spotify.lite", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.amazon.mp3", "com.audible.application", "com.pandora.android", "au.com.shiftyjelly.pocketcasts", "com.soundcloud.android", "com.aspiro.tidal", "deezer.android.app", "org.videolan.vlc", "com.maxmpz.audioplayer")
    fun isAudioApp(ctx: Context, pkg: String): Boolean {
        val low = pkg.lowercase()
        if (KNOWN_AUDIO_PKGS.any { it.equals(low, true) }) return true
        if (low.contains("spotify") || low.contains("pandora") || low.contains("audible") || low.contains("pocketcasts") || low.contains("soundcloud") || low.contains("music")) return true
        return findBrowserComponent(ctx, pkg) != null
    }
    fun discoverInstalledAudioPackages(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val out = LinkedHashSet<String>()
        runCatching { pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).forEach { ri -> ri.serviceInfo?.packageName?.takeIf { it != ctx.packageName }?.let { out.add(it) } } }
        runCatching { pm.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON), 0).forEach { ri -> ri.activityInfo?.packageName?.takeIf { it != ctx.packageName }?.let { out.add(it) } } }
        KNOWN_AUDIO_PKGS.forEach { pkg -> if (runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess) out.add(pkg) }
        return out
    }
    fun findBrowserComponent(ctx: Context, pkg: String): ComponentName? {
        val svc = runCatching { ctx.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0).firstOrNull()?.serviceInfo }.getOrNull()
        if (svc != null) return ComponentName(svc.packageName, svc.name)
        if (pkg.startsWith("com.spotify.music")) {
            for (cls in listOf("com.spotify.music.libs.mediabrowserservice.SpotifyMediaBrowserService", "com.spotify.mobile.android.service.media.MediaService")) {
                val cn = ComponentName(pkg, cls)
                if (runCatching { ctx.packageManager.getServiceInfo(cn, 0) }.isSuccess) return cn
            }
        }
        return null
    }
    fun wakeAndPlay(ctx: Context, pkg: String, searchQuery: String? = null) {
        val app = ctx.applicationContext
        MediaSessionBridge.ensureStarted(app)
        if (!searchQuery.isNullOrBlank()) { if (MediaSessionBridge.playSearch(pkg, searchQuery)) return }
        else if (MediaSessionBridge.playPackage(pkg)) return
        sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY)
        val cn = findBrowserComponent(app, pkg)
        if (cn != null) {
            var browserRef: MediaBrowserCompat? = null
            val cb = object : MediaBrowserCompat.ConnectionCallback() {
                override fun onConnected() {
                    val b = browserRef ?: return
                    runCatching {
                        val mc = MediaControllerCompat(app, b.sessionToken)
                        if (!searchQuery.isNullOrBlank()) mc.transportControls.playFromSearch(searchQuery, Bundle())
                        else mc.transportControls.play()
                    }.onFailure { dispatchGlobalPlay(app) }
                    Handler(Looper.getMainLooper()).postDelayed({ runCatching { b.disconnect() } }, 9500L)
                }
                override fun onConnectionFailed() { sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY); dispatchGlobalPlay(app) }
            }
            val hints = Bundle().apply { putBoolean("android.service.media.extra.RECENT", true) }
            browserRef = MediaBrowserCompat(app, cn, cb, hints)
            runCatching { browserRef.connect() }.onFailure { dispatchGlobalPlay(app) }
        } else Handler(Looper.getMainLooper()).postDelayed({ if (!MediaSessionBridge.playPackage(pkg)) dispatchGlobalPlay(app) }, 450L)
    }
    fun sendTargetedMediaButton(ctx: Context, pkg: String, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val receivers = runCatching { ctx.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg), 0) }.getOrDefault(emptyList())
        for (act in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val ev = KeyEvent(now, now, act, keyCode, 0)
            if (receivers.isNotEmpty()) {
                receivers.forEach { ri ->
                    val i = Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(ri.activityInfo.packageName, ri.activityInfo.name)).putExtra(Intent.EXTRA_KEY_EVENT, ev).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                    runCatching { ctx.sendBroadcast(i) }
                }
            } else {
                val i = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg).putExtra(Intent.EXTRA_KEY_EVENT, ev).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                runCatching { ctx.sendBroadcast(i) }
            }
        }
        if (pkg.contains("spotify", true) && keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) runCatching { ctx.sendBroadcast(Intent("com.spotify.mobile.android.ui.widget.PLAY").setPackage(pkg).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)) }
    }
    private fun dispatchGlobalPlay(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
    }
}
