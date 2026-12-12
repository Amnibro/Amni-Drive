package com.amni.drive.media
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat
import com.amni.drive.helium.HeliumCore
import com.amni.drive.ui.DashChoices
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
data class BrowseNode(val id: String, val title: String, val subtitle: String, val browsable: Boolean, val playable: Boolean, val art: Bitmap? = null)
object MediaBrowserHub {
    private val KNOWN_AUDIO_PKGS = listOf("com.spotify.music", "com.spotify.lite", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.amazon.mp3", "com.audible.application", "com.pandora.android", "au.com.shiftyjelly.pocketcasts", "com.soundcloud.android", "com.aspiro.tidal", "deezer.android.app", "org.videolan.vlc", "com.maxmpz.audioplayer")
    private val main = Handler(Looper.getMainLooper())
    private var lastProbeAt = 0L
    fun isAudioApp(ctx: Context, pkg: String): Boolean {
        val low = pkg.lowercase()
        if (KNOWN_AUDIO_PKGS.any { it.equals(low, true) }) return true
        if (low.contains("spotify") || low.contains("pandora") || low.contains("audible") || low.contains("pocketcasts") || low.contains("soundcloud") || low.contains("music")) return true
        return findBrowserComponent(ctx, pkg) != null
    }
    fun discoverInstalledAudioPackages(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val out = LinkedHashSet<String>()
        KNOWN_AUDIO_PKGS.forEach { pkg -> if (runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess) out.add(pkg) }
        runCatching { pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).forEach { ri -> ri.serviceInfo?.packageName?.takeIf { it != ctx.packageName && it != "com.amniscient.map" }?.let { out.add(it) } } }
        runCatching { pm.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON), 0).forEach { ri -> ri.activityInfo?.packageName?.takeIf { it != ctx.packageName && it != "com.amniscient.map" }?.let { out.add(it) } } }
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
    fun appLabelFor(ctx: Context, pkg: String): String =
        runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    fun probeRecentMedia(ctx: Context, force: Boolean = false) {
        val app = ctx.applicationContext
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastProbeAt < 8000L) return
        lastProbeAt = now
        main.post {
            val candidates = (listOfNotNull(DashChoices.mediaPkg(app), MediaSessionBridge.nowPlaying.value?.pkg) + discoverInstalledAudioPackages(app)).distinct().filter { pkg -> runCatching { app.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false) }.mapNotNull { pkg -> findBrowserComponent(app, pkg)?.let { pkg to it } }.take(4)
            probeNextCandidate(app, candidates, 0)
        }
    }
    private fun probeNextCandidate(app: Context, list: List<Pair<String, ComponentName>>, idx: Int) {
        if (idx >= list.size) return
        if (MediaSessionBridge.hasLiveSessionTrack()) return
        val (pkg, cn) = list[idx]
        var browserRef: MediaBrowserCompat? = null
        var finished = false
        val finishAndNext: (Boolean) -> Unit = { matched ->
            if (!finished) {
                finished = true
                val b = browserRef
                main.postDelayed({ runCatching { b?.disconnect() } }, if (matched) 2500L else 100L)
                if (!matched) probeNextCandidate(app, list, idx + 1)
            }
        }
        val cb = object : MediaBrowserCompat.ConnectionCallback() {
            override fun onConnected() {
                val b = browserRef ?: run { finishAndNext(false); return }
                val label = appLabelFor(app, pkg)
                val matchedController = runCatching {
                    val mc = MediaControllerCompat(app, b.sessionToken)
                    MediaSessionBridge.bindCompatController(app, pkg, label, mc)
                }.getOrDefault(false)
                if (matchedController) {
                    finishAndNext(true)
                    return
                }
                val root = runCatching { b.root }.getOrNull()
                if (root.isNullOrBlank()) {
                    finishAndNext(false)
                    return
                }
                runCatching {
                    b.subscribe(root, object : MediaBrowserCompat.SubscriptionCallback() {
                        override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowserCompat.MediaItem>) {
                            runCatching { b.unsubscribe(parentId) }
                            val item = children.firstOrNull { it.isPlayable && !it.description.title.isNullOrBlank() } ?: children.firstOrNull { !it.description.title.isNullOrBlank() }
                            if (item != null) {
                                val d = item.description
                                MediaSessionBridge.ingestRecent(app, NowPlaying(pkg, label, d.title?.toString().orEmpty(), d.subtitle?.toString().orEmpty(), d.iconBitmap, false, d.description?.toString().orEmpty()), overwriteExisting = true)
                                finishAndNext(true)
                            } else finishAndNext(false)
                        }
                        override fun onError(parentId: String) = finishAndNext(false)
                    })
                }.onFailure { finishAndNext(false) }
            }
            override fun onConnectionSuspended() = finishAndNext(false)
            override fun onConnectionFailed() = finishAndNext(false)
        }
        val hints = Bundle().apply { putBoolean("android.service.media.extra.RECENT", true) }
        browserRef = MediaBrowserCompat(app, cn, cb, hints)
        main.postDelayed({ if (!finished) finishAndNext(false) }, 3200L)
        runCatching { browserRef?.connect() }.onFailure { finishAndNext(false) }
    }
    fun wakeAndPlay(ctx: Context, pkg: String, searchQuery: String? = null) {
        val app = ctx.applicationContext
        DashChoices.setMediaPkg(app, pkg)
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
                        MediaSessionBridge.bindCompatController(app, pkg, appLabelFor(app, pkg), mc)
                        if (!searchQuery.isNullOrBlank()) mc.transportControls.playFromSearch(searchQuery, Bundle())
                        else mc.transportControls.play()
                    }.onFailure { dispatchGlobalPlay(app) }
                    main.postDelayed({ runCatching { b.disconnect() } }, 9500L)
                }
                override fun onConnectionFailed() { sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY); dispatchGlobalPlay(app) }
            }
            val hints = Bundle().apply { putBoolean("android.service.media.extra.RECENT", true) }
            browserRef = MediaBrowserCompat(app, cn, cb, hints)
            runCatching { browserRef.connect() }.onFailure { dispatchGlobalPlay(app) }
        } else main.postDelayed({ if (!MediaSessionBridge.playPackage(pkg)) dispatchGlobalPlay(app) }, 450L)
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
        main.postDelayed({
            val (pref, inst) = resolveTargetAudioPkg(app)
            val pkg = pref ?: inst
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
        val recentPkg = MediaSessionBridge.nowPlaying.value?.pkg?.takeIf { p -> runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) }
        val pref = (DashChoices.mediaPkg(app)?.takeIf { p -> runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) }) ?: recentPkg
        val inst = recentPkg ?: discoverInstalledAudioPackages(app).firstOrNull()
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
        main.postDelayed({ probeRecentMedia(app, force = true) }, 750L)
    }
    fun triggerPrev(ctx: Context) {
        val app = ctx.applicationContext
        MediaSessionBridge.ensureStarted(app)
        if (MediaSessionBridge.prev()) return
        val (pref, inst) = resolveTargetAudioPkg(app)
        val pkg = pref ?: inst
        if (pkg != null) sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        dispatchGlobalKey(app, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        main.postDelayed({ probeRecentMedia(app, force = true) }, 750L)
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
    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching { MediaSessionBridge.start(applicationContext) }
    }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching {
            if (sbn.packageName == packageName) return
            val n = sbn.notification ?: return
            val token = n.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
            if (token != null || n.category == Notification.CATEGORY_TRANSPORT) {
                MediaSessionBridge.fromMediaNotification(applicationContext, sbn, token)
                return
            }
            val known = MSG_PKGS.any { sbn.packageName.contains(it, true) }
            if (n.category != Notification.CATEGORY_MESSAGE && !known) return
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
            val sender = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() } ?: return
            val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            val label = MediaBrowserHub.appLabelFor(this, sbn.packageName)
            MessageFeed.post(IncomingMsg(sbn.packageName, label, sender, text, sbn.postTime), "${sbn.key}|${sbn.postTime}")
        }
    }
    companion object { private val MSG_PKGS = listOf("messaging", ".mms", "whatsapp", "telegram", "signal", "messenger", "amni.chat") }
}
data class NowPlaying(val pkg: String, val appLabel: String, val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val album: String = "")
object MediaSessionBridge {
    private const val TAG = "Amni.MediaBridge"
    private const val PREFS_RECENT = "amni_recent_media"
    private const val ART_FILE = "recent_media_art.png"
    private val ioExec = Executors.newSingleThreadExecutor()
    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()
    private var controller: MediaController? = null
    private var compatController: MediaControllerCompat? = null
    private var compatPkg: String? = null
    private var activeControllers: List<MediaController> = emptyList()
    private var listenerBound = false
    private var appRef: Context? = null
    @Volatile private var lastSavedKey = ""
    private val controllerCb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { publish(appRef) }
        override fun onPlaybackStateChanged(state: PlaybackState?) { publish(appRef) }
        override fun onSessionDestroyed() {
            controller = null
            _nowPlaying.value = _nowPlaying.value?.copy(playing = false)
            appRef?.let { refreshSessions(it) }
        }
    }
    private val compatCb = object : MediaControllerCompat.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadataCompat?) { publishCompat() }
        override fun onPlaybackStateChanged(state: PlaybackStateCompat?) { publishCompat() }
    }
    fun hasAccess(ctx: Context): Boolean = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    fun requestAccess(ctx: Context) { runCatching { ctx.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    fun hasLiveSessionTrack(): Boolean = controller?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.isNotBlank() == true && CarMediaControl.isPlaying(controller!!)
    fun ensureStarted(ctx: Context) { start(ctx) }
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        appRef = app
        if (_nowPlaying.value == null) hydratePersisted(app)
        if (hasAccess(app)) {
            val msm = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val comp = ComponentName(app, AmniNotifListener::class.java)
            if (!listenerBound) {
                runCatching {
                    msm.addOnActiveSessionsChangedListener({ list -> attach(app, list) }, comp)
                    listenerBound = true
                    Log.i(TAG, "bridge started")
                }.onFailure { Log.w(TAG, "start failed ${it.message}") }
            }
            runCatching { attach(app, msm.getActiveSessions(comp)) }
        }
        if (!hasLiveSessionTrack()) MediaBrowserHub.probeRecentMedia(app)
    }
    private fun refreshSessions(app: Context) {
        if (hasAccess(app)) {
            val msm = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val comp = ComponentName(app, AmniNotifListener::class.java)
            runCatching { attach(app, msm.getActiveSessions(comp)) }
        }
        if (!hasLiveSessionTrack()) MediaBrowserHub.probeRecentMedia(app)
    }
    private fun attach(ctx: Context, list: List<MediaController>?) {
        activeControllers = list.orEmpty().filter { it.packageName != ctx.packageName }
        val pref = DashChoices.mediaPkg(ctx)
        val best = activeControllers.sortedWith(compareByDescending<MediaController> { c ->
            val st = c.playbackState?.state
            val hasTitle = !c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
            when {
                st == PlaybackState.STATE_PLAYING && hasTitle -> 5
                st == PlaybackState.STATE_PLAYING -> 4
                st == PlaybackState.STATE_PAUSED && hasTitle -> 3
                hasTitle -> 2
                st == PlaybackState.STATE_PAUSED -> 1
                else -> 0
            }
        }.thenByDescending { it.packageName == pref }).firstOrNull()
        controller?.unregisterCallback(controllerCb)
        controller = best
        best?.registerCallback(controllerCb)
        publish(ctx)
    }
    fun bindCompatController(app: Context, pkg: String, label: String, mc: MediaControllerCompat): Boolean {
        val md = mc.metadata
        val title = md?.getString(MediaMetadataCompat.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: md?.description?.title?.toString()?.takeIf { it.isNotBlank() }
        val st = mc.playbackState?.state
        val playing = st == PlaybackStateCompat.STATE_PLAYING || st == PlaybackStateCompat.STATE_BUFFERING
        compatController?.unregisterCallback(compatCb)
        compatController = mc
        compatPkg = pkg
        runCatching { mc.registerCallback(compatCb, Handler(Looper.getMainLooper())) }
        if (title == null) return false
        val artist = md.getString(MediaMetadataCompat.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadataCompat.METADATA_KEY_ALBUM_ARTIST) ?: md.description?.subtitle?.toString().orEmpty()
        val album = md.getString(MediaMetadataCompat.METADATA_KEY_ALBUM).orEmpty()
        val art = md.getBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadataCompat.METADATA_KEY_ART) ?: md.getBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON) ?: md.description?.iconBitmap
        ingestRecent(app, NowPlaying(pkg, label, title, artist, art ?: _nowPlaying.value?.takeIf { it.pkg == pkg }?.art, playing, album), overwriteExisting = true)
        return true
    }
    private fun publishCompat() {
        val app = appRef ?: return
        val pkg = compatPkg ?: return
        val mc = compatController ?: return
        if (hasLiveSessionTrack()) return
        bindCompatController(app, pkg, MediaBrowserHub.appLabelFor(app, pkg), mc)
    }
    fun fromMediaNotification(app: Context, sbn: StatusBarNotification, token: MediaSession.Token?) {
        if (token != null) {
            val c = runCatching { MediaController(app, token) }.getOrNull()
            if (c != null) {
                val md = c.metadata
                val t = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                if (t != null) {
                    val label = MediaBrowserHub.appLabelFor(app, sbn.packageName)
                    val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                    ingestRecent(app, NowPlaying(sbn.packageName, label, t, md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(), art, CarMediaControl.isPlaying(c), md.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()), overwriteExisting = true)
                    return
                }
            }
        }
        val ex = sbn.notification?.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() } ?: return
        val artist = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val album = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        ingestRecent(app, NowPlaying(sbn.packageName, MediaBrowserHub.appLabelFor(app, sbn.packageName), title, artist, _nowPlaying.value?.takeIf { it.pkg == sbn.packageName }?.art, false, album), overwriteExisting = !hasLiveSessionTrack())
    }
    fun ingestRecent(app: Context, np: NowPlaying, overwriteExisting: Boolean) {
        if (np.title.isBlank()) return
        val cur = _nowPlaying.value
        if (!overwriteExisting && cur != null && cur.title.isNotBlank()) return
        val mergedArt = np.art ?: cur?.takeIf { it.pkg == np.pkg && it.title == np.title }?.art
        val next = np.copy(art = mergedArt)
        _nowPlaying.value = next
        persistRecent(app, next)
    }
    private fun hydratePersisted(app: Context) {
        val prefs = app.getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
        val pkg = prefs.getString("pkg", null)?.takeIf { p -> p.isNotBlank() && runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) } ?: return
        val title = prefs.getString("title", null)?.takeIf { it.isNotBlank() } ?: return
        val artist = prefs.getString("artist", "").orEmpty()
        val album = prefs.getString("album", "").orEmpty()
        val label = prefs.getString("label", null)?.takeIf { it.isNotBlank() } ?: MediaBrowserHub.appLabelFor(app, pkg)
        val artFile = File(app.cacheDir, ART_FILE)
        val art = if (artFile.isFile) runCatching { BitmapFactory.decodeFile(artFile.absolutePath) }.getOrNull() else null
        _nowPlaying.value = NowPlaying(pkg, label, title, artist, art, false, album)
    }
    private fun persistRecent(app: Context, np: NowPlaying) {
        if (np.title.isBlank() || np.pkg.isBlank()) return
        val key = "${np.pkg}|${np.title}|${np.artist}|${np.album}|${np.art != null}"
        if (key == lastSavedKey) return
        lastSavedKey = key
        app.getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE).edit()
            .putString("pkg", np.pkg)
            .putString("label", np.appLabel)
            .putString("title", np.title)
            .putString("artist", np.artist)
            .putString("album", np.album)
            .apply()
        if (DashChoices.mediaPkg(app).isNullOrBlank()) DashChoices.setMediaPkg(app, np.pkg)
        val bmp = np.art?.takeIf { !it.isRecycled }?.let { src -> runCatching { Bitmap.createScaledBitmap(src, 128, 128, true) }.getOrNull() }
        if (bmp != null) {
            ioExec.execute {
                runCatching {
                    FileOutputStream(File(app.cacheDir, ART_FILE)).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 90, out) }
                }
            }
        }
    }
    private fun findController(pkg: String?): MediaController? =
        if (pkg.isNullOrBlank()) controller else activeControllers.firstOrNull { it.packageName.equals(pkg, true) } ?: controller?.takeIf { it.packageName.equals(pkg, true) }
    private fun publish(ctx: Context? = null) {
        val app = ctx?.applicationContext ?: appRef
        val c = controller
        if (c == null) {
            _nowPlaying.value = _nowPlaying.value?.copy(playing = false)
            if (app != null && _nowPlaying.value == null) {
                hydratePersisted(app)
                MediaBrowserHub.probeRecentMedia(app)
            }
            return
        }
        val md = c.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val playing = CarMediaControl.isPlaying(c)
        val prev = _nowPlaying.value
        if (title.isBlank() && prev != null && prev.title.isNotBlank()) {
            _nowPlaying.value = prev.copy(playing = if (prev.pkg == c.packageName) playing else false)
            if (!playing && app != null) MediaBrowserHub.probeRecentMedia(app)
            return
        }
        val label = app?.let { MediaBrowserHub.appLabelFor(it, c.packageName) } ?: prev?.appLabel ?: c.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) ?: prev?.takeIf { it.pkg == c.packageName && it.title == title }?.art
        val np = NowPlaying(
            c.packageName,
            label,
            title,
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
            art,
            playing,
            md?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        )
        _nowPlaying.value = if (title.isNotBlank() || prev == null) np else prev.copy(playing = false)
        if (app != null && title.isNotBlank()) persistRecent(app, np)
        else if (app != null && !playing) MediaBrowserHub.probeRecentMedia(app)
    }
    fun progressPermille(): Int {
        val c = controller
        if (c != null) {
            val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            val ps = c.playbackState
            if (dur > 0L && ps != null && ps.position >= 0L) {
                val playing = ps.state == PlaybackState.STATE_PLAYING
                val elapsed = if (playing && ps.lastPositionUpdateTime > 0L) (SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime).coerceAtLeast(0L) else 0L
                HeliumCore.mediaProgressPermille(ps.position, dur, elapsed, ps.playbackSpeed, playing)?.let { return it }
                val pos = (ps.position + if (playing) (elapsed * ps.playbackSpeed).toLong() else 0L).coerceIn(0L, dur)
                return ((pos * 1000L) / dur).toInt()
            }
        }
        val mc = compatController ?: return -1
        val dur = mc.metadata?.getLong(MediaMetadataCompat.METADATA_KEY_DURATION) ?: 0L
        val ps = mc.playbackState ?: return -1
        if (dur <= 0L || ps.position < 0L) return -1
        val playing = ps.state == PlaybackStateCompat.STATE_PLAYING
        val elapsed = if (playing && ps.lastPositionUpdateTime > 0L) (SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime).coerceAtLeast(0L) else 0L
        return HeliumCore.mediaProgressPermille(ps.position, dur, elapsed, ps.playbackSpeed, playing) ?: (((ps.position + if (playing) (elapsed * ps.playbackSpeed).toLong() else 0L).coerceIn(0L, dur) * 1000L) / dur).toInt()
    }
    fun playPause(): Boolean {
        val app = appRef
        val c = (if (app != null) CarMediaControl.target(app) else null) ?: controller
        if (c != null) {
            if (CarMediaControl.isPlaying(c)) c.transportControls.pause() else c.transportControls.play()
            return true
        }
        val mc = compatController ?: return false
        val playing = mc.playbackState?.state == PlaybackStateCompat.STATE_PLAYING
        if (playing) mc.transportControls.pause() else mc.transportControls.play()
        return true
    }
    fun playPausePackage(pkg: String): Boolean = findController(pkg)?.let { val playing = CarMediaControl.isPlaying(it); if (playing) it.transportControls.pause() else it.transportControls.play(); true } ?: compatController?.takeIf { compatPkg.equals(pkg, true) }?.let { val playing = it.playbackState?.state == PlaybackStateCompat.STATE_PLAYING; if (playing) it.transportControls.pause() else it.transportControls.play(); true } ?: false
    fun playPackage(pkg: String): Boolean = findController(pkg)?.let { it.transportControls.play(); true } ?: compatController?.takeIf { compatPkg.equals(pkg, true) }?.let { it.transportControls.play(); true } ?: false
    fun playSearch(pkg: String, query: String): Boolean = findController(pkg)?.let { it.transportControls.playFromSearch(query, Bundle()); true } ?: compatController?.takeIf { compatPkg.equals(pkg, true) }?.let { it.transportControls.playFromSearch(query, Bundle()); true } ?: false
    fun next(pkg: String? = null): Boolean {
        val c = if (!pkg.isNullOrBlank()) findController(pkg) else (appRef?.let { CarMediaControl.target(it) } ?: controller)
        if (c != null) { c.transportControls.skipToNext(); return true }
        val mc = compatController?.takeIf { pkg.isNullOrBlank() || compatPkg.equals(pkg, true) } ?: return false
        mc.transportControls.skipToNext()
        return true
    }
    fun prev(pkg: String? = null): Boolean {
        val c = if (!pkg.isNullOrBlank()) findController(pkg) else (appRef?.let { CarMediaControl.target(it) } ?: controller)
        if (c != null) { c.transportControls.skipToPrevious(); return true }
        val mc = compatController?.takeIf { pkg.isNullOrBlank() || compatPkg.equals(pkg, true) } ?: return false
        mc.transportControls.skipToPrevious()
        return true
    }
    fun play(): Boolean = controller?.let { it.transportControls.play(); true } ?: compatController?.let { it.transportControls.play(); true } ?: false
    fun controllers(): List<MediaController> = activeControllers
    fun mediaKey(ctx: Context, keyCode: Int, down: Boolean): Boolean = CarMediaControl.onKey(ctx, keyCode, down)
}
