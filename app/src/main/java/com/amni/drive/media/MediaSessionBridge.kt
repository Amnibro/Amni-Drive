package com.amni.drive.media
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.session.MediaControllerCompat
import android.util.Log
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat
import com.amni.drive.helium.HeliumCore
import com.amni.drive.ui.DashChoices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private var lastAutoPlay = 0L
    fun autoPlayOnConnect(ctx: Context) {
        val app = ctx.applicationContext
        MediaSessionBridge.ensureStarted(app)
        Handler(Looper.getMainLooper()).postDelayed({
            val pkg = DashChoices.mediaPkg(app)?.takeIf { p -> runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) }
            val since = if (lastAutoPlay == 0L) -1 else ((SystemClock.elapsedRealtime() - lastAutoPlay) / 1000L).toInt()
            val act = HeliumCore.autoPlayDecide(DashChoices.autoPlay(app), pkg != null, MediaSessionBridge.nowPlaying.value?.playing == true, since)
            if (act != 0) lastAutoPlay = SystemClock.elapsedRealtime()
            if (act == 1 && pkg != null) wakeAndPlay(app, pkg) else if (act == 2) dispatchGlobalPlay(app)
        }, 2700L)
    }
    private fun dispatchGlobalPlay(ctx: Context) = dispatchGlobalKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
    fun dispatchGlobalKey(ctx: Context, keyCode: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0))
    }
    fun resolveTargetAudioPkg(ctx: Context): Pair<String?, String?> {
        val app = ctx.applicationContext
        val pref = DashChoices.mediaPkg(app)?.takeIf { p -> runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) }
        val inst = discoverInstalledAudioPackages(app).firstOrNull()
        return pref to inst
    }
    fun triggerPlayPause(ctx: Context): Boolean {
        val app = ctx.applicationContext
        MediaSessionBridge.ensureStarted(app)
        val bridged = MediaSessionBridge.playPause()
        val (pref, inst) = resolveTargetAudioPkg(app)
        val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        return when (HeliumCore.mediaPlayFallback(bridged, pref != null, inst != null)) {
            0 -> true
            1 -> { if (am?.isMusicActive == true) dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) else wakeAndPlay(app, pref!!); true }
            2 -> { if (am?.isMusicActive == true) dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) else wakeAndPlay(app, inst!!); true }
            else -> { dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); true }
        }
    }
    fun triggerNext(ctx: Context) {
        val app = ctx.applicationContext
        MediaSessionBridge.ensureStarted(app)
        if (MediaSessionBridge.next()) return
        val (pref, inst) = resolveTargetAudioPkg(app)
        val pkg = pref ?: inst
        if (pkg != null) sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_NEXT)
        dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_NEXT)
    }
    fun triggerPrev(ctx: Context) {
        val app = ctx.applicationContext
        MediaSessionBridge.ensureStarted(app)
        if (MediaSessionBridge.prev()) return
        val (pref, inst) = resolveTargetAudioPkg(app)
        val pkg = pref ?: inst
        if (pkg != null) sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }
}
data class IncomingMsg(val pkg: String, val appLabel: String, val sender: String, val text: String, val at: Long)
object MessageFeed {
    private val _latest = MutableStateFlow<IncomingMsg?>(null)
    val latest: StateFlow<IncomingMsg?> = _latest.asStateFlow()
    private var lastKey = ""
    fun post(m: IncomingMsg, key: String) { if (key == lastKey) return; lastKey = key; _latest.value = m }
    fun dismiss() { _latest.value = null }
}
class AmniNotifListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching {
            if (sbn.packageName == packageName) return
            val n = sbn.notification ?: return
            val known = MSG_PKGS.any { sbn.packageName.contains(it, true) }
            if (n.category != Notification.CATEGORY_MESSAGE && !known) return
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
            val sender = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() } ?: return
            val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName.substringAfterLast('.'))
            MessageFeed.post(IncomingMsg(sbn.packageName, label, sender, text, sbn.postTime), "${sbn.key}|${sbn.postTime}")
        }
    }
    companion object { private val MSG_PKGS = listOf("messaging", ".mms", "whatsapp", "telegram", "signal", "messenger", "amni.chat") }
}
data class NowPlaying(val pkg: String, val appLabel: String, val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val album: String = "")
object MediaSessionBridge {
    private const val TAG = "Amni.MediaBridge"
    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()
    private var controller: MediaController? = null
    private var activeControllers: List<MediaController> = emptyList()
    private var started = false
    private var appRef: Context? = null
    private val controllerCb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { publish(appRef) }
        override fun onPlaybackStateChanged(state: PlaybackState?) { publish(appRef) }
        override fun onSessionDestroyed() { controller = null; _nowPlaying.value = null; appRef?.let { refreshSessions(it) } }
    }
    fun hasAccess(ctx: Context): Boolean = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    fun requestAccess(ctx: Context) { runCatching { ctx.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    fun ensureStarted(ctx: Context) { if (!started) start(ctx) else refreshSessions(ctx.applicationContext) }
    fun start(ctx: Context) {
        if (!hasAccess(ctx)) return
        val app = ctx.applicationContext
        appRef = app
        if (started) { refreshSessions(app); return }
        val msm = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val comp = ComponentName(app, AmniNotifListener::class.java)
        runCatching { msm.addOnActiveSessionsChangedListener({ list -> attach(app, list) }, comp); attach(app, msm.getActiveSessions(comp)); started = true; Log.i(TAG, "bridge started") }.onFailure { Log.w(TAG, "start failed ${it.message}") }
    }
    private fun refreshSessions(app: Context) {
        if (!hasAccess(app)) return
        val msm = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val comp = ComponentName(app, AmniNotifListener::class.java)
        runCatching { attach(app, msm.getActiveSessions(comp)) }
    }
    private fun attach(ctx: Context, list: List<MediaController>?) {
        activeControllers = list.orEmpty()
        val best = activeControllers.sortedByDescending { c -> val st = c.playbackState?.state; if (st == PlaybackState.STATE_PLAYING) 2 else if (st == PlaybackState.STATE_PAUSED) 1 else 0 }.firstOrNull()
        controller?.unregisterCallback(controllerCb)
        controller = best
        best?.registerCallback(controllerCb)
        publish(ctx)
    }
    private fun findController(pkg: String?): MediaController? =
        if (pkg.isNullOrBlank()) controller else activeControllers.firstOrNull { it.packageName.equals(pkg, true) } ?: controller?.takeIf { it.packageName.equals(pkg, true) }
    private fun publish(ctx: Context? = null) {
        val c = controller ?: run { _nowPlaying.value = null; return }
        val md = c.metadata
        val label = ctx?.let { runCatching { it.packageManager.getApplicationLabel(it.packageManager.getApplicationInfo(c.packageName, 0)).toString() }.getOrNull() } ?: _nowPlaying.value?.appLabel ?: c.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        _nowPlaying.value = NowPlaying(
            c.packageName,
            label,
            md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "",
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
            md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            c.playbackState?.state == PlaybackState.STATE_PLAYING,
            md?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        )
    }
    fun progressPermille(): Int {
        val c = controller ?: return -1
        val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val ps = c.playbackState ?: return -1
        if (dur <= 0L || ps.position < 0L) return -1
        val playing = ps.state == PlaybackState.STATE_PLAYING
        val elapsed = if (playing && ps.lastPositionUpdateTime > 0L) (SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime).coerceAtLeast(0L) else 0L
        HeliumCore.mediaProgressPermille(ps.position, dur, elapsed, ps.playbackSpeed, playing)?.let { return it }
        val pos = (ps.position + if (playing) (elapsed * ps.playbackSpeed).toLong() else 0L).coerceIn(0L, dur)
        return ((pos * 1000L) / dur).toInt()
    }
    fun playPause(): Boolean {
        val app = appRef
        val c = (if (app != null) CarMediaControl.target(app) else null) ?: controller ?: return false
        val playing = CarMediaControl.isPlaying(c)
        if (playing) c.transportControls.pause() else c.transportControls.play()
        return true
    }
    fun playPausePackage(pkg: String): Boolean = findController(pkg)?.let { val playing = CarMediaControl.isPlaying(it); if (playing) it.transportControls.pause() else it.transportControls.play(); true } ?: false
    fun playPackage(pkg: String): Boolean = findController(pkg)?.let { it.transportControls.play(); true } ?: false
    fun playSearch(pkg: String, query: String): Boolean = findController(pkg)?.let { it.transportControls.playFromSearch(query, Bundle()); true } ?: false
    fun next(pkg: String? = null): Boolean {
        val c = if (!pkg.isNullOrBlank()) findController(pkg) else (appRef?.let { CarMediaControl.target(it) } ?: controller)
        if (c != null) { c.transportControls.skipToNext(); return true }
        return false
    }
    fun prev(pkg: String? = null): Boolean {
        val c = if (!pkg.isNullOrBlank()) findController(pkg) else (appRef?.let { CarMediaControl.target(it) } ?: controller)
        if (c != null) { c.transportControls.skipToPrevious(); return true }
        return false
    }
    fun play(): Boolean = controller?.let { it.transportControls.play(); true } ?: false
    fun controllers(): List<MediaController> = activeControllers
    fun mediaKey(ctx: Context, keyCode: Int, down: Boolean): Boolean = CarMediaControl.onKey(ctx, keyCode, down)
}
