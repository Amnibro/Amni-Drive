package com.amni.drive.media
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amni.drive.launcher.AppEntry
import com.amni.drive.ui.BindDashKeyboard
import com.amni.drive.ui.CarIconButton
import com.amni.drive.ui.CarTileHeader
import com.amni.drive.ui.CarTouchKeyboard
import com.amni.drive.ui.DashKeyboardSpec
import com.amni.drive.ui.GlassCard
import com.amni.drive.ui.LocalAmni
import com.amni.drive.voice.VoiceSearch
data class BrowseNode(val id: String, val title: String, val subtitle: String, val browsable: Boolean, val playable: Boolean, val art: Bitmap? = null)
object MediaBrowserHub {
    private const val TAG = "Amni.MediaHub"
    private val KNOWN_AUDIO_PKGS = listOf(
        "com.spotify.music",
        "com.spotify.lite",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.amazon.mp3",
        "com.audible.application",
        "com.pandora.android",
        "au.com.shiftyjelly.pocketcasts",
        "com.soundcloud.android",
        "com.aspiro.tidal",
        "deezer.android.app",
        "org.videolan.vlc",
        "com.maxmpz.audioplayer"
    )
    fun isAudioApp(ctx: Context, pkg: String): Boolean {
        val low = pkg.lowercase()
        if (KNOWN_AUDIO_PKGS.any { it.equals(low, true) }) return true
        if (low.contains("spotify") || low.contains("pandora") || low.contains("audible") || low.contains("pocketcasts") || low.contains("soundcloud") || low.contains("music")) return true
        return findBrowserComponent(ctx, pkg) != null
    }
    fun discoverInstalledAudioPackages(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val out = LinkedHashSet<String>()
        runCatching {
            pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).forEach { ri ->
                ri.serviceInfo?.packageName?.takeIf { it != ctx.packageName }?.let { out.add(it) }
            }
        }
        runCatching {
            pm.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON), 0).forEach { ri ->
                ri.activityInfo?.packageName?.takeIf { it != ctx.packageName }?.let { out.add(it) }
            }
        }
        KNOWN_AUDIO_PKGS.forEach { pkg ->
            if (runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess) out.add(pkg)
        }
        return out
    }
    fun findBrowserComponent(ctx: Context, pkg: String): ComponentName? {
        val svc = runCatching {
            ctx.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0).firstOrNull()?.serviceInfo
        }.getOrNull()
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
        if (!searchQuery.isNullOrBlank()) {
            if (MediaSessionBridge.playSearch(pkg, searchQuery)) return
        } else if (MediaSessionBridge.playPackage(pkg)) {
            return
        }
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
                    }.onFailure {
                        dispatchGlobalPlay(app)
                    }
                    Handler(Looper.getMainLooper()).postDelayed({ runCatching { b.disconnect() } }, 9500L)
                }
                override fun onConnectionFailed() {
                    sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY)
                    dispatchGlobalPlay(app)
                }
            }
            val hints = Bundle().apply { putBoolean("android.service.media.extra.RECENT", true) }
            browserRef = MediaBrowserCompat(app, cn, cb, hints)
            runCatching { browserRef.connect() }.onFailure { dispatchGlobalPlay(app) }
        } else {
            Handler(Looper.getMainLooper()).postDelayed({
                if (!MediaSessionBridge.playPackage(pkg)) dispatchGlobalPlay(app)
            }, 450L)
        }
    }
    fun sendTargetedMediaButton(ctx: Context, pkg: String, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val receivers = runCatching {
            ctx.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg), 0)
        }.getOrDefault(emptyList())
        for (act in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val ev = KeyEvent(now, now, act, keyCode, 0)
            if (receivers.isNotEmpty()) {
                receivers.forEach { ri ->
                    val i = Intent(Intent.ACTION_MEDIA_BUTTON)
                        .setComponent(ComponentName(ri.activityInfo.packageName, ri.activityInfo.name))
                        .putExtra(Intent.EXTRA_KEY_EVENT, ev)
                        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                    runCatching { ctx.sendBroadcast(i) }
                }
            } else {
                val i = Intent(Intent.ACTION_MEDIA_BUTTON)
                    .setPackage(pkg)
                    .putExtra(Intent.EXTRA_KEY_EVENT, ev)
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                runCatching { ctx.sendBroadcast(i) }
            }
        }
        if (pkg.contains("spotify", true) && keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) {
            runCatching {
                ctx.sendBroadcast(Intent("com.spotify.mobile.android.ui.widget.PLAY").setPackage(pkg).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
            }
        }
    }
    private fun dispatchGlobalPlay(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
    }
}
private fun fmtMs(ms: Long) = (ms.coerceAtLeast(0L) / 1000L).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }
@Composable
fun NativeMediaAppTile(
    app: AppEntry,
    modifier: Modifier,
    isExpanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    onOpenWebFallback: (() -> Unit)? = null,
    onChangeApp: () -> Unit,
    onCloseToControls: () -> Unit
) {
    val p = LocalAmni.current
    val ctx = LocalContext.current
    val bridgeNp by MediaSessionBridge.nowPlaying.collectAsState()
    var browser by remember(app.packageName) { mutableStateOf<MediaBrowserCompat?>(null) }
    var ctrl by remember(app.packageName) { mutableStateOf<MediaControllerCompat?>(null) }
    var connected by remember(app.packageName) { mutableStateOf(false) }
    var statusText by remember(app.packageName) { mutableStateOf("Connecting...") }
    var localTitle by remember(app.packageName) { mutableStateOf("") }
    var localArtist by remember(app.packageName) { mutableStateOf("") }
    var localArt by remember(app.packageName) { mutableStateOf<Bitmap?>(null) }
    var localPlaying by remember(app.packageName) { mutableStateOf(false) }
    var durMs by remember(app.packageName) { mutableStateOf(0L) }
    var posMs by remember(app.packageName) { mutableStateOf(0L) }
    var pState by remember(app.packageName) { mutableStateOf<PlaybackStateCompat?>(null) }
    val pathStack = remember(app.packageName) { mutableStateListOf<Pair<String, String>>() }
    val items = remember(app.packageName) { mutableStateListOf<BrowseNode>() }
    var showKb by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf<String?>(null) }
    fun loadFolder(parentId: String, label: String, push: Boolean) {
        val b = browser ?: return
        if (!b.isConnected) return
        if (push) pathStack.add(parentId to label)
        runCatching { b.unsubscribe(parentId) }
        b.subscribe(parentId, object : MediaBrowserCompat.SubscriptionCallback() {
            override fun onChildrenLoaded(pid: String, children: MutableList<MediaBrowserCompat.MediaItem>) {
                items.clear()
                children.take(57).forEach { mi -> mi.description.let { d -> items.add(BrowseNode(mi.mediaId ?: d.mediaId.orEmpty(), d.title?.toString().orEmpty().ifBlank { "Untitled" }, d.subtitle?.toString().orEmpty(), mi.isBrowsable, mi.isPlayable, d.iconBitmap)) } }
            }
        })
    }
    fun syncFromController(mc: MediaControllerCompat?) {
        mc?.metadata?.let { md ->
            localTitle = md.getString(MediaMetadataCompat.METADATA_KEY_TITLE).orEmpty()
            localArtist = (md.getString(MediaMetadataCompat.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadataCompat.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
            localArt = md.getBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadataCompat.METADATA_KEY_ART) ?: md.getBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON)
            durMs = md.getLong(MediaMetadataCompat.METADATA_KEY_DURATION)
        }
        pState = mc?.playbackState
        val st = pState?.state
        localPlaying = st == PlaybackStateCompat.STATE_PLAYING || st == PlaybackStateCompat.STATE_BUFFERING
    }
    DisposableEffect(app.packageName) {
        MediaSessionBridge.ensureStarted(ctx)
        val cn = MediaBrowserHub.findBrowserComponent(ctx, app.packageName)
        var bRef: MediaBrowserCompat? = null
        var cRef: MediaControllerCompat? = null
        val mcCb = object : MediaControllerCompat.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadataCompat?) { syncFromController(cRef) }
            override fun onPlaybackStateChanged(state: PlaybackStateCompat?) { syncFromController(cRef) }
        }
        if (cn != null) {
            val cb = object : MediaBrowserCompat.ConnectionCallback() {
                override fun onConnected() {
                    val b = bRef ?: return
                    connected = true
                    statusText = ""
                    runCatching {
                        val mc = MediaControllerCompat(ctx, b.sessionToken)
                        mc.registerCallback(mcCb)
                        cRef = mc
                        ctrl = mc
                        syncFromController(mc)
                        if (!localPlaying) mc.transportControls.prepare()
                    }.onFailure { Log.w("Amni.MediaHub", "controller attach fail: ${it.message}") }
                    runCatching { b.root }.getOrNull()?.takeIf { it.isNotBlank() }?.let { pathStack.clear(); loadFolder(it, app.label, true) }
                }
                override fun onConnectionSuspended() { connected = false; statusText = "Tap play to start ${app.label}" }
                override fun onConnectionFailed() { connected = false; statusText = "Tap play to start ${app.label}" }
            }
            val b = MediaBrowserCompat(ctx.applicationContext, cn, cb, Bundle())
            bRef = b
            browser = b
            runCatching { b.connect() }.onFailure { statusText = "Tap play to start ${app.label}" }
        } else statusText = "Tap play to start ${app.label}"
        onDispose {
            runCatching { cRef?.unregisterCallback(mcCb) }
            runCatching { bRef?.disconnect() }
            ctrl = null
            browser = null
        }
    }
    fun runSongSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        val mc = ctrl
        if (mc != null) runCatching { mc.transportControls.playFromSearch(clean, Bundle()) } else if (!MediaSessionBridge.playSearch(app.packageName, clean)) MediaBrowserHub.wakeAndPlay(ctx, app.packageName, clean)
    }
    fun startVoiceSongSearch() {
        VoiceSearch.listen(ctx, onState = { voiceStatus = it }, onResult = { spoken -> if (!spoken.isNullOrBlank()) { searchQuery = spoken; runSongSearch(spoken); voiceStatus = "Playing \"$spoken\""; showKb = false } })
    }
    LaunchedEffect(voiceStatus) {
        val cur = voiceStatus ?: return@LaunchedEffect
        if (!cur.startsWith("Listening") && !cur.startsWith("Hearing") && !cur.startsWith("Processing")) { kotlinx.coroutines.delay(3500L); if (voiceStatus == cur) voiceStatus = null }
    }
    val matchedBridge = bridgeNp?.takeIf { it.pkg.equals(app.packageName, true) }
    val effTitle = localTitle.ifBlank { matchedBridge?.title.orEmpty() }.ifBlank { app.label }
    val effArtist = localArtist.ifBlank { matchedBridge?.artist.orEmpty() }.ifBlank { statusText }
    val effArt = localArt ?: matchedBridge?.art
    val effPlaying = localPlaying || (matchedBridge?.playing == true)
    LaunchedEffect(pState, effPlaying) {
        while (true) {
            posMs = pState?.let { s -> s.position + if (s.state == PlaybackStateCompat.STATE_PLAYING && s.lastPositionUpdateTime > 0L) ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else 0L } ?: 0L
            kotlinx.coroutines.delay(1000L)
        }
    }
    val prev = { ctrl?.transportControls?.skipToPrevious() ?: run { if (!MediaSessionBridge.prev(app.packageName)) MediaBrowserHub.sendTargetedMediaButton(ctx, app.packageName, KeyEvent.KEYCODE_MEDIA_PREVIOUS) } }
    val next = { ctrl?.transportControls?.skipToNext() ?: run { if (!MediaSessionBridge.next(app.packageName)) MediaBrowserHub.sendTargetedMediaButton(ctx, app.packageName, KeyEvent.KEYCODE_MEDIA_NEXT) } }
    val playPause = { ctrl?.transportControls?.let { if (effPlaying) it.pause() else it.play() } ?: run { if (!MediaSessionBridge.playPausePackage(app.packageName)) MediaBrowserHub.wakeAndPlay(ctx, app.packageName) } }
    val nowPlaying: @Composable (Modifier, Dp, Boolean) -> Unit = { mod, art, stacked ->
        Column(mod, verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = if (stacked) Alignment.CenterHorizontally else Alignment.Start) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(art).clip(RoundedCornerShape(14.dp)).background(p.accDim), contentAlignment = Alignment.Center) {
                    if (effArt != null) Image(effArt.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Rounded.MusicNote, null, Modifier.size(art * 0.45f), tint = p.acc)
                }
                Column(Modifier.weight(1f)) {
                    Text(effTitle, color = p.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 23.sp)
                    if (effArtist.isNotBlank()) Text(effArtist, color = p.soft, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (durMs > 0L) Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.panel2)) { Box(Modifier.fillMaxWidth((posMs.toFloat() / durMs).coerceIn(0f, 1f)).height(4.dp).background(p.acc)) }
                Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
                    Text(fmtMs(posMs), color = p.soft, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text(fmtMs(durMs), color = p.soft, fontSize = 12.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(21.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                CarIconButton(Icons.Rounded.SkipPrevious, "Previous", 57.dp, 31.dp) { prev() }
                CarIconButton(if (effPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (effPlaying) "Pause" else "Play", 77.dp, 43.dp, primary = true) { playPause() }
                CarIconButton(Icons.Rounded.SkipNext, "Next", 57.dp, 31.dp) { next() }
            }
        }
    }
    val library: @Composable (Modifier) -> Unit = { mod ->
        Column(mod.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { node ->
                val folder = node.browsable && !node.playable
                Row(Modifier.fillMaxWidth().height(57.dp).clip(RoundedCornerShape(12.dp)).background(p.panel2.copy(alpha = 0.7f)).clickable { if (folder) loadFolder(node.id, node.title, true) else ctrl?.transportControls?.playFromMediaId(node.id, null) ?: MediaBrowserHub.wakeAndPlay(ctx, app.packageName, node.title) }.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(41.dp).clip(RoundedCornerShape(8.dp)).background(p.panel), contentAlignment = Alignment.Center) {
                        if (node.art != null) Image(node.art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(if (folder) Icons.Rounded.LibraryMusic else Icons.Rounded.PlayArrow, null, Modifier.size(21.dp), tint = p.acc)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(node.title, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (node.subtitle.isNotBlank()) Text(node.subtitle, color = p.soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (folder) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(23.dp), tint = p.soft)
                }
            }
        }
    }
    GlassCard(modifier) {
        Column(Modifier.fillMaxSize()) {
            CarTileHeader(if (pathStack.size > 1) pathStack.last().second else app.label, onBack = if (pathStack.size > 1) ({ pathStack.removeAt(pathStack.lastIndex); pathStack.last().let { loadFolder(it.first, it.second, false) } }) else null, onTitle = onChangeApp, kbOn = showKb, onKb = { showKb = !showKb }, kbIcon = Icons.Rounded.Search, voiceOn = voiceStatus != null, onVoice = { startVoiceSongSearch() }, isExpanded = isExpanded, onToggleExpand = onToggleExpand, onClose = onCloseToControls)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 11.dp).padding(bottom = 11.dp)) {
                val boxH = maxHeight
                val wide = maxWidth > boxH * 1.25f && maxWidth > 480.dp
                if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    nowPlaying(Modifier.weight(1f).fillMaxHeight(), minOf(boxH * 0.45f, 147.dp), false)
                    if (items.isNotEmpty()) library(Modifier.weight(1f).fillMaxHeight())
                } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    nowPlaying(Modifier.fillMaxWidth(), if (boxH < 300.dp) 67.dp else 97.dp, true)
                    if (items.isNotEmpty()) library(Modifier.weight(1f).fillMaxWidth())
                }
                val spec = DashKeyboardSpec(id = "native_media_${app.packageName}", preview = searchQuery, voiceStatus = voiceStatus, placeholder = "Search ${app.label}", enterLabel = "PLAY", onText = { searchQuery = (searchQuery + it).take(80) }, onBackspace = { searchQuery = searchQuery.dropLast(1) }, onClear = { searchQuery = "" }, onEnter = { runSongSearch(searchQuery); showKb = false }, onVoice = { startVoiceSongSearch() }, onClose = { showKb = false })
                val hostedKb = BindDashKeyboard(enabled = showKb, spec = spec)
                if (showKb && !hostedKb) Box(Modifier.fillMaxSize().clickable { showKb = false }, contentAlignment = Alignment.BottomCenter) {
                    CarTouchKeyboard(preview = spec.preview, voiceStatus = spec.voiceStatus, placeholder = spec.placeholder, enterLabel = spec.enterLabel, onText = spec.onText, onBackspace = spec.onBackspace, onClear = spec.onClear, onEnter = spec.onEnter, onVoice = spec.onVoice, onClose = spec.onClose)
                }
            }
        }
    }
}
