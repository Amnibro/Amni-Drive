package com.amni.drive.media
import android.app.Activity
import android.app.ActivityOptions
import android.app.Notification
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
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
import android.provider.MediaStore
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat
import com.amni.drive.AmniDriveApp
import com.amni.drive.helium.HeliumCore
import com.amni.drive.helium.HeliumSettings
import com.amni.drive.launcher.CarApps
import com.amni.drive.ui.DashChoices
import com.amni.drive.ui.WebAppEntry
import com.amni.drive.voice.CarVoiceSpeaker
import com.amni.drive.wire.CarSession
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
data class BrowseNode(val id: String, val title: String, val subtitle: String, val browsable: Boolean, val playable: Boolean, val art: Bitmap? = null)
object MediaBrowserHub {
    private val KNOWN_AUDIO_PKGS = listOf("com.spotify.music", "com.spotify.lite", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.amazon.mp3", "com.audible.application", "com.pandora.android", "au.com.shiftyjelly.pocketcasts", "com.soundcloud.android", "com.aspiro.tidal", "deezer.android.app", "org.videolan.vlc", "com.maxmpz.audioplayer")
    private val main = Handler(Looper.getMainLooper())
    private var lastProbeAt = 0L
    fun isExcludedPkg(pkg: String?): Boolean = HeliumCore.isSystemNonMediaPkg(pkg)
    fun isAudioApp(ctx: Context, pkg: String): Boolean {
        if (isExcludedPkg(pkg)) return false
        val low = pkg.lowercase()
        if (KNOWN_AUDIO_PKGS.any { it.equals(low, true) }) return true
        if (low.contains("spotify") || low.contains("pandora") || low.contains("audible") || low.contains("pocketcasts") || low.contains("soundcloud") || low.contains("music")) return true
        return findBrowserComponent(ctx, pkg) != null
    }
    fun discoverInstalledAudioPackages(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val out = LinkedHashSet<String>()
        KNOWN_AUDIO_PKGS.forEach { pkg -> if (runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess) out.add(pkg) }
        runCatching { pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).forEach { ri -> ri.serviceInfo?.packageName?.takeIf { it != ctx.packageName && !isExcludedPkg(it) }?.let { out.add(it) } } }
        runCatching { pm.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON), 0).forEach { ri -> ri.activityInfo?.packageName?.takeIf { it != ctx.packageName && !isExcludedPkg(it) }?.let { out.add(it) } } }
        return out
    }
    fun findBrowserComponent(ctx: Context, pkg: String): ComponentName? {
        if (isExcludedPkg(pkg)) return null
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
            val candidates = (listOfNotNull(DashChoices.mediaPkg(app), MediaSessionBridge.nowPlaying.value?.pkg) + discoverInstalledAudioPackages(app)).distinct().filter { pkg -> !isExcludedPkg(pkg) && runCatching { app.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false) }.mapNotNull { pkg -> findBrowserComponent(app, pkg)?.let { pkg to it } }.take(4)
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
    private data class BrowseSlotState(
        var pkg: String = "",
        var browser: MediaBrowserCompat? = null,
        var controller: MediaControllerCompat? = null,
        val folderStack: ArrayList<Pair<String, String>> = ArrayList(),
        var items: List<BrowseNode> = emptyList(),
        var loading: Boolean = false,
        var triedRecentHint: Boolean = false,
        var onRows: ((String, String) -> Unit)? = null,
        var rowActions: List<(Int) -> Unit> = emptyList()
    )
    private val browseSlots = ConcurrentHashMap<Int, BrowseSlotState>()
    private fun unwrapActivity(ctx: Context): Activity? {
        var cur: Context? = ctx
        while (cur is ContextWrapper) {
            if (cur is Activity) return cur
            cur = cur.baseContext
        }
        return null
    }
    fun openNativeApp(ctx: Context, pkg: String): Boolean {
        DashChoices.setMediaPkg(ctx.applicationContext, pkg)
        if (MediaSessionBridge.openSessionActivity(pkg)) return true
        val launch = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        val act = unwrapActivity(ctx)
        return runCatching {
            if (act != null) act.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            else ctx.applicationContext.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle())
            true
        }.getOrDefault(false)
    }
    private fun launchNativeSearchIntent(ctx: Context, pkg: String, query: String): Boolean {
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, query)
        val act = unwrapActivity(ctx)
        return runCatching {
            if (act != null) act.startActivity(i)
            else ctx.applicationContext.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle())
            true
        }.getOrDefault(false)
    }
    fun closeBrowseSession(slot: Int) {
        browseSlots.remove(slot)?.let { st ->
            runCatching { st.browser?.disconnect() }
            st.browser = null
            st.onRows = null
        }
    }
    fun openBrowseSession(ctx: Context, pkg: String, slot: Int, onRows: (appLabel: String, rows: String) -> Unit) {
        val app = ctx.applicationContext
        DashChoices.setMediaPkg(app, pkg)
        MediaSessionBridge.ensureStarted(app)
        val prev = browseSlots[slot]
        if (prev != null && prev.pkg == pkg && prev.browser?.isConnected == true) {
            prev.onRows = onRows
            emitBrowseRows(app, slot, prev)
            return
        }
        closeBrowseSession(slot)
        val st = BrowseSlotState(pkg = pkg, loading = true, onRows = onRows)
        browseSlots[slot] = st
        connectBrowseSlot(app, slot, st, recentHint = false)
        emitBrowseRows(app, slot, st)
    }
    private fun connectBrowseSlot(app: Context, slot: Int, st: BrowseSlotState, recentHint: Boolean) {
        val cn = findBrowserComponent(app, st.pkg)
        if (cn == null) {
            st.loading = false
            emitBrowseRows(app, slot, st)
            return
        }
        var bRef: MediaBrowserCompat? = null
        val cb = object : MediaBrowserCompat.ConnectionCallback() {
            override fun onConnected() {
                val b = bRef ?: return
                if (browseSlots[slot] !== st) { runCatching { b.disconnect() }; return }
                runCatching {
                    val mc = MediaControllerCompat(app, b.sessionToken)
                    st.controller = mc
                    MediaSessionBridge.bindCompatController(app, st.pkg, appLabelFor(app, st.pkg), mc)
                }
                val root = runCatching { b.root }.getOrNull()
                if (root.isNullOrBlank()) {
                    runCatching { b.disconnect() }
                    if (!recentHint && !st.triedRecentHint) {
                        st.triedRecentHint = true
                        connectBrowseSlot(app, slot, st, recentHint = true)
                    } else {
                        st.loading = false
                        emitBrowseRows(app, slot, st)
                    }
                    return
                }
                st.folderStack.clear()
                st.folderStack.add(root to "Library")
                subscribeBrowseFolder(app, slot, st, root)
            }
            override fun onConnectionFailed() {
                if (browseSlots[slot] !== st) return
                if (!recentHint && !st.triedRecentHint) {
                    st.triedRecentHint = true
                    connectBrowseSlot(app, slot, st, recentHint = true)
                } else {
                    st.loading = false
                    emitBrowseRows(app, slot, st)
                }
            }
            override fun onConnectionSuspended() {
                if (browseSlots[slot] === st) { st.loading = false; emitBrowseRows(app, slot, st) }
            }
        }
        val hints = if (recentHint) Bundle().apply { putBoolean("android.service.media.extra.RECENT", true) } else Bundle()
        bRef = MediaBrowserCompat(app, cn, cb, hints)
        st.browser = bRef
        main.postDelayed({ if (browseSlots[slot] === st && st.loading) { st.loading = false; emitBrowseRows(app, slot, st) } }, 3400L)
        runCatching { bRef.connect() }.onFailure { st.loading = false; emitBrowseRows(app, slot, st) }
    }
    private fun subscribeBrowseFolder(app: Context, slot: Int, st: BrowseSlotState, parentId: String) {
        val b = st.browser ?: run { st.loading = false; emitBrowseRows(app, slot, st); return }
        st.loading = true
        emitBrowseRows(app, slot, st)
        runCatching {
            b.unsubscribe(parentId)
            b.subscribe(parentId, object : MediaBrowserCompat.SubscriptionCallback() {
                override fun onChildrenLoaded(pId: String, children: MutableList<MediaBrowserCompat.MediaItem>) {
                    if (browseSlots[slot] !== st) return
                    st.loading = false
                    st.items = children.mapNotNull { item ->
                        val id = item.mediaId ?: return@mapNotNull null
                        val title = item.description.title?.toString()?.trim().orEmpty()
                        if (title.isEmpty()) return@mapNotNull null
                        BrowseNode(id, title, item.description.subtitle?.toString()?.trim().orEmpty(), item.isBrowsable, item.isPlayable, item.description.iconBitmap)
                    }.take(45)
                    emitBrowseRows(app, slot, st)
                }
                override fun onError(pId: String) {
                    if (browseSlots[slot] !== st) return
                    st.loading = false
                    emitBrowseRows(app, slot, st)
                }
            })
        }.onFailure { st.loading = false; emitBrowseRows(app, slot, st) }
    }
    fun refreshBrowseSlot(ctx: Context, slot: Int) {
        val st = browseSlots[slot] ?: return
        emitBrowseRows(ctx.applicationContext, slot, st)
    }
    private fun emitBrowseRows(app: Context, slot: Int, st: BrowseSlotState) {
        val label = HeliumSettings.clean(appLabelFor(app, st.pkg))
        val isDrmStream = HeliumCore.isDrmStreamingPkg(st.pkg) == true
        val sb = StringBuilder()
        val acts = ArrayList<(Int) -> Unit>()
        val installed = if (isDrmStream) {
            (WebAppEntry.CATALOG.mapNotNull { it.findInstalledPackage(app) } + st.pkg).distinct().take(8)
        } else {
            discoverInstalledAudioPackages(app).toList().take(8)
        }
        if (!isDrmStream && !CarApps.ready.value) {
            val stEng = com.amni.drive.launcher.CarEngine.refresh(app)
            val adbMsg = com.amni.drive.shell.SelfAdb.detail.value.takeIf { it.isNotBlank() }
            val sub = adbMsg ?: stEng.hint
            sb.append("B\tShow full ").append(label).append(" UI on car dash\t").append(HeliumSettings.clean(sub)).append("\t").append(stEng.button).append('\n')
            acts += { browseActionHook?.invoke(slot, 2, st.pkg) }
        }
        if (installed.size >= 2) {
            val labels = installed.map { HeliumSettings.clean(appLabelFor(app, it)).replace('|', '/').take(18) }
            val sel = installed.indexOf(st.pkg).coerceAtLeast(0)
            val rowTitle = if (isDrmStream) "Native streaming app" else "Native music app"
            sb.append("C\t").append(rowTitle).append('\t').append(labels.joinToString("|")).append('\t').append(sel).append('\n')
            acts += { k ->
                val nextPkg = installed.getOrNull(k)
                if (nextPkg != null && nextPkg != st.pkg) {
                    if (isDrmStream) openNativeApp(app, nextPkg)
                    val cb = st.onRows
                    if (cb != null) openBrowseSession(app, nextPkg, slot, cb)
                }
            }
        }
        if (!isDrmStream) {
            val customActs = MediaSessionBridge.customActions(st.pkg)
            if (customActs.isNotEmpty() || MediaSessionBridge.canSeek(st.pkg)) {
                sb.append("H\tLIVE ").append(label.uppercase()).append(" CONTROLS\n")
                acts += {}
                if (MediaSessionBridge.canSeek(st.pkg)) {
                    sb.append("C\tSeek playback\t-15s|+15s\t-1\n")
                    acts += { k ->
                        MediaSessionBridge.seekBy(st.pkg, if (k == 0) -15_000L else 15_000L)
                        main.postDelayed({ emitBrowseRows(app, slot, st) }, 250L)
                    }
                }
                customActs.take(7).forEach { (actionId, actionName) ->
                    val cleanAct = HeliumSettings.clean(actionName).take(44)
                    sb.append("B\t").append(cleanAct).append("\tLive ").append(label).append(" session control\tTAP\n")
                    acts += {
                        MediaSessionBridge.sendCustomAction(st.pkg, actionId)
                        main.postDelayed({ emitBrowseRows(app, slot, st) }, 350L)
                    }
                }
            }
        }
        if (isDrmStream) {
            sb.append("N\t").append(label).append(" is running natively with car speaker audio. Android DRM blocks screen-sharing on streaming video, so playback runs directly in the native app with live dash controls.\n")
            acts += {}
        }
        if (st.folderStack.size > 1) {
            val curFolder = HeliumSettings.clean(st.folderStack.last().second)
            sb.append("B\t<- Back\tIn ").append(curFolder).append("\tBACK\n")
            acts += {
                if (st.folderStack.size > 1) {
                    st.folderStack.removeAt(st.folderStack.lastIndex)
                    subscribeBrowseFolder(app, slot, st, st.folderStack.last().first)
                }
            }
        }
        if (st.items.isNotEmpty()) {
            val hdr = HeliumSettings.clean(st.folderStack.lastOrNull()?.second ?: "$label LIBRARY").uppercase()
            sb.append("H\t").append(hdr).append('\n')
            acts += {}
            st.items.forEach { node ->
                val t = HeliumSettings.clean(node.title).take(48)
                val sub = HeliumSettings.clean(node.subtitle.ifBlank { if (node.browsable) "Folder" else label }).take(58)
                val btn = if (node.browsable && !node.playable) "OPEN" else "PLAY"
                sb.append("B\t").append(t).append('\t').append(sub).append('\t').append(btn).append('\n')
                acts += {
                    if (node.browsable && !node.playable) {
                        st.folderStack.add(node.id to node.title)
                        subscribeBrowseFolder(app, slot, st, node.id)
                    } else {
                        playMediaNode(app, st, node)
                        main.postDelayed({ emitBrowseRows(app, slot, st) }, 450L)
                    }
                }
            }
        } else if (st.loading) {
            sb.append("N\tLoading ").append(label).append(" library...\n")
            acts += {}
        }
        val queue = MediaSessionBridge.queueItems(st.pkg)
        if (queue.isNotEmpty()) {
            sb.append("H\tUP NEXT IN ").append(label.uppercase()).append('\n')
            acts += {}
            queue.take(25).forEach { (qId, node) ->
                sb.append("B\t").append(HeliumSettings.clean(node.title).take(48)).append('\t').append(HeliumSettings.clean(node.subtitle.ifBlank { "Queue track" }).take(58)).append("\tPLAY\n")
                acts += {
                    MediaSessionBridge.skipToQueueItem(st.pkg, qId)
                    main.postDelayed({ emitBrowseRows(app, slot, st) }, 350L)
                }
            }
        }
        sb.append("H\tNATIVE ").append(label.uppercase()).append(" ACTIONS\n")
        acts += {}
        sb.append("B\tOpen ").append(label).append(" native app\tLaunches the installed ").append(label).append(" Android app directly.\tOPEN APP\n")
        acts += { openNativeApp(app, st.pkg) }
        if (!isDrmStream) {
            sb.append("B\tPlay any song, artist, or playlist by voice\tSay \"Play <name>\" to search and play natively in ").append(label).append(".\tVOICE\n")
            acts += { browseActionHook?.invoke(slot, 1, st.pkg) }
        }
        st.rowActions = acts
        st.onRows?.invoke(label, sb.toString())
    }
    @Volatile var browseActionHook: ((slot: Int, kind: Int, pkg: String) -> Unit)? = null
    fun tapBrowseRow(packed: Int, slot: Int) {
        val st = browseSlots[slot] ?: return
        st.rowActions.getOrNull(packed / 64)?.invoke(packed % 64)
    }
    private fun playMediaNode(app: Context, st: BrowseSlotState, node: BrowseNode) {
        DashChoices.setMediaPkg(app, st.pkg)
        if (MediaSessionBridge.playMediaId(st.pkg, node.id)) return
        val mc = st.controller
        if (mc != null) {
            runCatching { mc.transportControls.playFromMediaId(node.id, Bundle()) }
            return
        }
        wakeAndPlay(app, st.pkg)
    }
    fun wakeAndPlay(ctx: Context, pkg: String, searchQuery: String? = null) {
        val app = ctx.applicationContext
        if (isExcludedPkg(pkg)) { dispatchGlobalPlay(app); return }
        DashChoices.setMediaPkg(app, pkg)
        MediaSessionBridge.ensureStarted(app)
        if (!searchQuery.isNullOrBlank()) { if (MediaSessionBridge.playSearch(pkg, searchQuery)) return }
        else if (MediaSessionBridge.playPackage(pkg)) return
        if (searchQuery.isNullOrBlank()) sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY)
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
                    }.onFailure {
                        if (!searchQuery.isNullOrBlank()) launchNativeSearchIntent(ctx, pkg, searchQuery) else dispatchGlobalPlay(app)
                    }
                    main.postDelayed({ runCatching { b.disconnect() } }, 9500L)
                }
                override fun onConnectionFailed() {
                    if (!searchQuery.isNullOrBlank() && launchNativeSearchIntent(ctx, pkg, searchQuery)) return
                    sendTargetedMediaButton(app, pkg, KeyEvent.KEYCODE_MEDIA_PLAY)
                    dispatchGlobalPlay(app)
                }
            }
            val hints = Bundle().apply { putBoolean("android.service.media.extra.RECENT", true) }
            browserRef = MediaBrowserCompat(app, cn, cb, hints)
            runCatching { browserRef.connect() }.onFailure {
                if (!searchQuery.isNullOrBlank()) launchNativeSearchIntent(ctx, pkg, searchQuery) else dispatchGlobalPlay(app)
            }
        } else if (!searchQuery.isNullOrBlank()) {
            launchNativeSearchIntent(ctx, pkg, searchQuery)
        } else {
            main.postDelayed({ if (!MediaSessionBridge.playPackage(pkg)) dispatchGlobalPlay(app) }, 450L)
        }
    }
    fun sendTargetedMediaButton(ctx: Context, pkg: String, keyCode: Int) {
        if (isExcludedPkg(pkg)) return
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
        val recentPkg = MediaSessionBridge.nowPlaying.value?.pkg?.takeIf { p -> !isExcludedPkg(p) && runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) }
        val pref = (DashChoices.mediaPkg(app)?.takeIf { p -> !isExcludedPkg(p) && runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) }) ?: recentPkg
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
            val key = "${sbn.key}|${sbn.postTime}"
            val was = MessageFeed.latest.value
            MessageFeed.post(IncomingMsg(sbn.packageName, label, sender, text, sbn.postTime), key)
            if (MessageFeed.latest.value !== was && CarSession.live.value) {
                val app = applicationContext as? AmniDriveApp ?: return
                CoroutineScope(Dispatchers.Main.immediate).launch {
                    val cfg = runCatching { app.configStore.config.first() }.getOrNull() ?: return@launch
                    if (cfg.msgAutoRead) CarVoiceSpeaker.speak(app, if (text.isNotBlank()) "Message from $sender on $label: $text" else "New message from $sender on $label")
                }
            }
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
        activeControllers = list.orEmpty().filter { it.packageName != ctx.packageName && !MediaBrowserHub.isExcludedPkg(it.packageName) }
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
        if (MediaBrowserHub.isExcludedPkg(pkg)) return false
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
        if (MediaBrowserHub.isExcludedPkg(sbn.packageName)) return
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
        if (np.title.isBlank() || MediaBrowserHub.isExcludedPkg(np.pkg)) return
        val cur = _nowPlaying.value
        if (!overwriteExisting && cur != null && cur.title.isNotBlank()) return
        val mergedArt = np.art ?: cur?.takeIf { it.pkg == np.pkg && it.title == np.title }?.art
        val next = np.copy(art = mergedArt)
        _nowPlaying.value = next
        persistRecent(app, next)
    }
    private fun hydratePersisted(app: Context) {
        val prefs = app.getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
        val rawPkg = prefs.getString("pkg", null)
        if (rawPkg != null && MediaBrowserHub.isExcludedPkg(rawPkg)) {
            prefs.edit().clear().apply()
            return
        }
        val pkg = rawPkg?.takeIf { p -> p.isNotBlank() && runCatching { app.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false) } ?: return
        val title = prefs.getString("title", null)?.takeIf { it.isNotBlank() } ?: return
        val artist = prefs.getString("artist", "").orEmpty()
        val album = prefs.getString("album", "").orEmpty()
        val label = prefs.getString("label", null)?.takeIf { it.isNotBlank() } ?: MediaBrowserHub.appLabelFor(app, pkg)
        val artFile = File(app.cacheDir, ART_FILE)
        val art = if (artFile.isFile) runCatching { BitmapFactory.decodeFile(artFile.absolutePath) }.getOrNull() else null
        _nowPlaying.value = NowPlaying(pkg, label, title, artist, art, false, album)
    }
    private fun persistRecent(app: Context, np: NowPlaying) {
        if (np.title.isBlank() || np.pkg.isBlank() || MediaBrowserHub.isExcludedPkg(np.pkg)) return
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
    fun playMediaId(pkg: String, mediaId: String): Boolean = findController(pkg)?.let { it.transportControls.playFromMediaId(mediaId, Bundle()); true } ?: compatController?.takeIf { compatPkg.equals(pkg, true) }?.let { it.transportControls.playFromMediaId(mediaId, Bundle()); true } ?: false
    fun openSessionActivity(pkg: String): Boolean = findController(pkg)?.sessionActivity?.let { pi -> runCatching { pi.send(); true }.getOrDefault(false) } ?: compatController?.takeIf { compatPkg.equals(pkg, true) }?.sessionActivity?.let { pi -> runCatching { pi.send(); true }.getOrDefault(false) } ?: false
    fun queueItems(pkg: String): List<Pair<Long, BrowseNode>> {
        val q = findController(pkg)?.queue.orEmpty()
        if (q.isNotEmpty()) {
            return q.mapNotNull { item ->
                val t = item.description.title?.toString()?.trim().orEmpty()
                if (t.isEmpty()) null else item.queueId to BrowseNode(item.description.mediaId.orEmpty(), t, item.description.subtitle?.toString()?.trim().orEmpty(), false, true)
            }
        }
        return compatController?.takeIf { compatPkg.equals(pkg, true) }?.queue.orEmpty().mapNotNull { item ->
            val t = item.description.title?.toString()?.trim().orEmpty()
            if (t.isEmpty()) null else item.queueId to BrowseNode(item.description.mediaId.orEmpty(), t, item.description.subtitle?.toString()?.trim().orEmpty(), false, true)
        }
    }
    fun skipToQueueItem(pkg: String, queueId: Long): Boolean = findController(pkg)?.let { it.transportControls.skipToQueueItem(queueId); true } ?: compatController?.takeIf { compatPkg.equals(pkg, true) }?.let { it.transportControls.skipToQueueItem(queueId); true } ?: false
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
    fun canSeek(pkg: String?): Boolean {
        val c = findController(pkg)
        if (c != null) return ((c.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO) != 0L
        val mc = compatController?.takeIf { pkg.isNullOrBlank() || compatPkg.equals(pkg, true) } ?: return false
        return ((mc.playbackState?.actions ?: 0L) and PlaybackStateCompat.ACTION_SEEK_TO) != 0L
    }
    fun seekBy(pkg: String?, deltaMs: Long): Boolean {
        val c = findController(pkg)
        if (c != null) {
            val ps = c.playbackState ?: return false
            val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            val playing = ps.state == PlaybackState.STATE_PLAYING
            val elapsed = if (playing && ps.lastPositionUpdateTime > 0L) (SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime).coerceAtLeast(0L) else 0L
            val base = ps.position + if (playing) (elapsed * ps.playbackSpeed).toLong() else 0L
            val next = if (dur > 0L) (base + deltaMs).coerceIn(0L, dur) else (base + deltaMs).coerceAtLeast(0L)
            c.transportControls.seekTo(next)
            return true
        }
        val mc = compatController?.takeIf { pkg.isNullOrBlank() || compatPkg.equals(pkg, true) } ?: return false
        val ps = mc.playbackState ?: return false
        val dur = mc.metadata?.getLong(MediaMetadataCompat.METADATA_KEY_DURATION) ?: 0L
        val playing = ps.state == PlaybackStateCompat.STATE_PLAYING
        val elapsed = if (playing && ps.lastPositionUpdateTime > 0L) (SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime).coerceAtLeast(0L) else 0L
        val base = ps.position + if (playing) (elapsed * ps.playbackSpeed).toLong() else 0L
        val next = if (dur > 0L) (base + deltaMs).coerceIn(0L, dur) else (base + deltaMs).coerceAtLeast(0L)
        mc.transportControls.seekTo(next)
        return true
    }
    fun customActions(pkg: String?): List<Pair<String, String>> {
        val c = findController(pkg)
        if (c != null) {
            return c.playbackState?.customActions.orEmpty().mapNotNull { a ->
                val act = a.action?.trim().orEmpty()
                val name = a.name?.toString()?.trim().orEmpty().ifBlank { act.substringAfterLast('.').replace('_', ' ') }
                if (act.isEmpty() || name.isEmpty()) null else act to name
            }
        }
        val mc = compatController?.takeIf { pkg.isNullOrBlank() || compatPkg.equals(pkg, true) } ?: return emptyList()
        return mc.playbackState?.customActions.orEmpty().mapNotNull { a ->
            val act = a.action?.trim().orEmpty()
            val name = a.name?.toString()?.trim().orEmpty().ifBlank { act.substringAfterLast('.').replace('_', ' ') }
            if (act.isEmpty() || name.isEmpty()) null else act to name
        }
    }
    fun sendCustomAction(pkg: String?, action: String): Boolean {
        val c = findController(pkg)
        if (c != null) { c.transportControls.sendCustomAction(action, Bundle()); return true }
        val mc = compatController?.takeIf { pkg.isNullOrBlank() || compatPkg.equals(pkg, true) } ?: return false
        mc.transportControls.sendCustomAction(action, Bundle())
        return true
    }
    fun controllers(): List<MediaController> = activeControllers
    fun mediaKey(ctx: Context, keyCode: Int, down: Boolean): Boolean = CarMediaControl.onKey(ctx, keyCode, down)
}
