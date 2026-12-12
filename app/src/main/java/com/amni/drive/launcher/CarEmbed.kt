package com.amni.drive.launcher
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.database.Cursor
import android.location.Location
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import com.amni.drive.helium.HeliumCore
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
object MapEmbedDensity {
    const val WIDE_DP = 600f
    const val CLEAR_DP = 624f
    const val MIN_SCALE = 0.7f
    fun overlaps(wPx: Int, hPx: Int, dpi: Int): Boolean = HeliumCore.mapEmbedOverlaps(wPx, hPx, dpi) ?: false
    fun dpi(wPx: Int, hPx: Int, deviceDpi: Int): Int = HeliumCore.mapEmbedDpi(wPx, hPx, deviceDpi) ?: deviceDpi
}
class TileSurfaceProvider : ContentProvider() {
    override fun onCreate(): Boolean = true
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val uid = Binder.getCallingUid()
        if (uid != 2000 && uid != 0 && uid != Process.myUid()) return null
        if (method == "auth") return Bundle().apply { putString("token", CarApps.authToken()) }
        if (method != "surface" || arg == null) return null
        val s = CarApps.offered(arg) ?: return null
        return Bundle().apply { putParcelable("surface", s) }
    }
}
object CarEmbed {
    const val ACTION = "com.amniscient.DASH_INPUT"
    const val MAP_PKG = "com.amniscient.map"
    private const val HELLO = 1
    private const val TOUCH = 2
    private const val KEY = 3
    private const val SURFACE = 4
    private const val GONE = 5
    private const val LOCATION = 6
    private const val TEXT = 7
    private const val VOICE_REQ = 8
    private const val KB_REQ = 9
    private const val CONFIG = 10
    private const val GMAPS_REQ = 11
    private const val TAG = "Amni.Embed"
    data class Shown(val pkg: String, val label: String, val displayId: Int, val at: Long, val front: Boolean = true, val mirror: Boolean = false, val slot: String? = null)
    data class GmapsReq(val query: String, val lat: Double?, val lon: Double?, val at: Long)
    val shown = MutableStateFlow<Shown?>(null)
    val voicePulse = MutableStateFlow(0L)
    val kbPulse = MutableStateFlow(0L)
    val gmapsPulse = MutableStateFlow<GmapsReq?>(null)
    private var remote: Messenger? = null
    private var conn: ServiceConnection? = null
    private var bound: Context? = null
    private var target = 0
    private var downAt = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var frame: Bundle? = null
    private val owners = LinkedHashMap<Surface, Pair<Boolean, Bundle>>()
    val carMap = MutableStateFlow(false)
    private var pendingQuery: Bundle? = null
    private var latestConfig: Bundle? = null
    @Volatile var overlayBlocking: Boolean = false
    @Volatile var tileKeyboardBlocking: Boolean = false
    @Volatile var interceptHit: ((Float, Float) -> Boolean)? = null
    private var area: IntArray? = null
    private val main = Handler(Looper.getMainLooper())
    private val idleUnbind = Runnable {
        if (owners.isEmpty() && shown.value?.front != true && conn != null) {
            Log.i(TAG, "no active map surfaces — unbinding DashInput")
            unbind()
        }
    }
    private val ipcThread = HandlerThread("amni-embed-ipc").apply { isDaemon = true; start() }
    private val ipc = Handler(ipcThread.looper)
    private val pendingMove = AtomicReference<MotionEvent?>(null)
    private val inbox = Messenger(Handler(Looper.getMainLooper()) { m ->
        when (m.what) {
            GONE -> if (shown.value?.let { SystemClock.uptimeMillis() - it.at > 777 } == true) { Log.i(TAG, "app asked to go back home"); home() }
            VOICE_REQ -> voicePulse.value = SystemClock.uptimeMillis()
            KB_REQ -> kbPulse.value = SystemClock.uptimeMillis()
            GMAPS_REQ -> m.data?.let { b ->
                val q = b.getString("q")?.trim().orEmpty()
                if (q.isNotEmpty()) {
                    val hasLoc = b.getBoolean("hasLoc", false)
                    gmapsPulse.value = GmapsReq(q, if (hasLoc) b.getDouble("lat") else null, if (hasLoc) b.getDouble("lon") else null, SystemClock.uptimeMillis())
                }
            }
        }
        true
    })
    fun supports(ctx: Context, pkg: String): Boolean = runCatching { ctx.packageManager.resolveService(Intent(ACTION).setPackage(pkg), PackageManager.MATCH_DISABLED_COMPONENTS) != null }.getOrDefault(false) || version(ctx, pkg) > 0
    fun up(s: Shown?, displayId: Int?): Boolean = s != null && s.front && displayId != null && s.displayId == displayId
    fun on(displayId: Int?): Shown? = shown.value?.takeIf { up(it, displayId) }
    fun open(ctx: Context, entry: AppEntry, displayId: Int): Boolean {
        main.removeCallbacks(idleUnbind)
        val cur = shown.value
        if (cur?.pkg != entry.packageName || cur.displayId != displayId || conn == null) { if (!bind(ctx.applicationContext, entry.packageName)) return false }
        shown.value = Shown(entry.packageName, entry.label, displayId, SystemClock.uptimeMillis())
        cancelActiveDrag()
        Log.i(TAG, "show ${entry.packageName} on display $displayId")
        return true
    }
    fun mirror(ctx: Context, entry: AppEntry, displayId: Int): Boolean {
        if (CarMirror.locked(ctx)) return false
        shown.value = Shown(entry.packageName, entry.label, displayId, SystemClock.uptimeMillis(), mirror = true)
        cancelActiveDrag()
        CarMirror.open(ctx, entry.packageName)
        Log.i(TAG, "mirror ${entry.packageName} on display $displayId")
        return true
    }
    fun slot(pkg: String, label: String, displayId: Int, slot: String) { shown.value = Shown(pkg, label, displayId, SystemClock.uptimeMillis(), slot = slot); cancelActiveDrag() }
    fun attach(ctx: Context, pkg: String) { main.removeCallbacks(idleUnbind); if (conn == null) bind(ctx.applicationContext, pkg) }
    fun reattach(ctx: Context, pkg: String) { main.removeCallbacks(idleUnbind); bind(ctx.applicationContext, pkg) }
    fun version(ctx: Context, pkg: String): Long = runCatching { ctx.packageManager.getPackageInfo(pkg, 0).longVersionCode }.getOrDefault(0L)
    fun pinch(w: Int, h: Int, grow: Boolean) {
        val t0 = SystemClock.uptimeMillis()
        val near = minOf(w, h) * 0.07f
        val far = minOf(w, h) * 0.3f
        val props = Array(2) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val ev = { k: Int, act: Int, n: Int, u: Float -> MotionEvent.obtain(t0, t0 + k * 17L, act, n, props.copyOf(n).requireNoNulls(), Array(n) { i -> MotionEvent.PointerCoords().apply { val d = (if (grow) near + (far - near) * u else far - (far - near) * u) * (if (i == 0) -1 else 1); x = w / 2f + d; y = h / 2f; pressure = 1f; size = 1f } }, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0) }
        val seq = listOf(ev(0, MotionEvent.ACTION_DOWN, 1, 0f), ev(1, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, 0f)) + (1..14).map { ev(it + 1, MotionEvent.ACTION_MOVE, 2, it / 14f) } + listOf(ev(16, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, 1f), ev(17, MotionEvent.ACTION_UP, 1, 1f))
        seq.forEachIndexed { k, e -> ipc.postDelayed({ sendTouchNow(e) }, k * 17L) }
    }
    fun full(pkg: String, displayId: Int, mirror: Boolean) { shown.value = Shown(pkg, pkg, displayId, SystemClock.uptimeMillis(), mirror = mirror) }
    fun home() { shown.value = shown.value?.copy(front = false); cancelActiveDrag() }
    fun drop(displayId: Int) { cancelActiveDrag(); shown.value = null; area = null; overlayBlocking = false; tileKeyboardBlocking = false; CarMirror.area = null; CarApps.drop(); val a = bound; unbind(); owners.values.removeAll { !it.first }; carMap.value = false; if (owners.isNotEmpty()) a?.let { bind(it, MAP_PKG) } }
    fun surface(s: Surface?, w: Int, h: Int, dpi: Int, local: Boolean = false) { if (s != null) { main.removeCallbacks(idleUnbind); owners.remove(s); owners[s] = local to Bundle().apply { putParcelable("s", s); putInt("w", w); putInt("h", h); putInt("dpi", dpi) }; pick() } }
    fun release(s: Surface?) { if (s != null && owners.remove(s) != null) pick() }
    private fun current(): Bundle? = owners.values.let { v -> (v.lastOrNull { !it.first } ?: v.lastOrNull())?.second }
    private fun pick() {
        carMap.value = owners.values.any { !it.first }
        val f = current()
        if (f == null || f !== frame) { frame = f ?: Bundle().apply { putParcelable("s", null); putInt("w", 0); putInt("h", 0) }; sendFrame() }
        main.removeCallbacks(idleUnbind)
        if (f == null && shown.value?.front != true && conn != null) main.postDelayed(idleUnbind, 2_000L)
    }
    fun area(a: IntArray?) { if (a == null && target == 1) cancelActiveDrag(); area = a }
    private fun hit(a: IntArray?, ev: MotionEvent): Boolean = a != null && ev.x >= a[0] && ev.x < a[2] && ev.y >= a[1] && ev.y < a[3]
    private fun sendTouchNow(ev: MotionEvent) {
        try { remote?.send(Message.obtain(null, TOUCH).apply { obj = ev }) }
        catch (e: Exception) { Log.w(TAG, "send TOUCH failed: ${e.message}") }
        finally { runCatching { ev.recycle() } }
    }
    private fun cancelActiveDrag() {
        val was = target
        target = 0
        pendingMove.getAndSet(null)?.let { runCatching { it.recycle() } }
        if (was == 1 && remote != null) {
            val now = SystemClock.uptimeMillis()
            val t0 = if (downAt > 0L) downAt else now
            val c = MotionEvent.obtain(t0, now, MotionEvent.ACTION_CANCEL, lastX, lastY, 0)
            ipc.post { sendTouchNow(c) }
        }
        downAt = 0L
    }
    fun route(root: View, ev: MotionEvent, displayId: Int): Boolean {
        if (overlayBlocking || tileKeyboardBlocking) {
            cancelActiveDrag()
            return root.dispatchTouchEvent(ev)
        }
        val act = ev.actionMasked
        if (act == MotionEvent.ACTION_DOWN) {
            if (target == 1) cancelActiveDrag()
            val blockedByUi = interceptHit?.invoke(ev.x, ev.y) == true
            target = if (blockedByUi) 0 else if (CarApps.pick(ev)) 3 else if (hit(CarMirror.area, ev)) 2 else if (hit(area, ev) && remote != null) 1 else 0
            if (target == 1) downAt = ev.downTime
        }
        val cur = target
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) target = 0
        if (cur == 3) { CarApps.touch(ev); return true }
        val a = (if (cur == 2) CarMirror.area else if (cur == 1) area else null)
        if (a == null) {
            if (cur == 1) cancelActiveDrag()
            return root.dispatchTouchEvent(ev)
        }
        if (cur == 2) CarMirror.touch(ev, a[0], a[1]) else touch(ev, a[0].toFloat(), a[1].toFloat(), (a[2] - a[0]).toFloat(), (a[3] - a[1]).toFloat())
        return true
    }
    fun touch(ev: MotionEvent, dx: Float = 0f, dy: Float = 0f, maxW: Float = 0f, maxH: Float = 0f) {
        val n = ev.pointerCount
        val copy = MotionEvent.obtain(
            ev.downTime, ev.eventTime, ev.action, n,
            Array(n) { i -> MotionEvent.PointerProperties().apply { ev.getPointerProperties(i, this); toolType = MotionEvent.TOOL_TYPE_FINGER } },
            Array(n) { i -> MotionEvent.PointerCoords().apply { ev.getPointerCoords(i, this); x -= dx; y -= dy; if (maxW > 1f) x = x.coerceIn(0f, maxW); if (maxH > 1f) y = y.coerceIn(0f, maxH); pressure = 1f; size = 0.07f } },
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        lastX = copy.x
        lastY = copy.y
        if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
            val prev = pendingMove.getAndSet(copy)
            if (prev != null) { runCatching { prev.recycle() }; return }
            ipc.post { pendingMove.getAndSet(null)?.let { sendTouchNow(it) } }
            return
        }
        val flushed = pendingMove.getAndSet(null)
        ipc.post {
            if (flushed != null) {
                if (ev.actionMasked == MotionEvent.ACTION_UP) sendTouchNow(flushed) else runCatching { flushed.recycle() }
            }
            sendTouchNow(copy)
        }
    }
    fun key(ev: KeyEvent, displayId: Int): Boolean = on(displayId)?.let { if (it.slot != null) return CarApps.key(it.slot, ev); if (it.mirror) return (ev.keyCode == KeyEvent.KEYCODE_BACK || ev.keyCode == KeyEvent.KEYCODE_ESCAPE) && (ev.action != KeyEvent.ACTION_UP || CarMirror.back() || true); send(Message.obtain(null, KEY).apply { obj = KeyEvent(ev) }); true } ?: false
    fun sendKeyCode(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        send(Message.obtain(null, KEY).apply { obj = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM) })
        send(Message.obtain(null, KEY).apply { obj = KeyEvent(now, now + 12L, KeyEvent.ACTION_UP, keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM) })
    }
    fun sendQuery(text: String, submit: Boolean = false, autoGo: Boolean = false) {
        val b = Bundle().apply { putString("q", text); putBoolean("go", submit); putBoolean("autoGo", autoGo) }
        pendingQuery = b
        if (remote != null) send(Message.obtain(null, TEXT).apply { data = Bundle(b) })
    }
    fun sendConfig(b: Bundle) {
        val copy = Bundle(b)
        latestConfig = (latestConfig?.let { Bundle(it) } ?: Bundle()).apply { putAll(copy) }
        if (remote != null) send(Message.obtain(null, CONFIG).apply { data = Bundle(copy) })
    }
    fun sendText(text: String) {
        if (text.isEmpty()) return
        ipc.post {
            val kcm = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
            val events = kcm.getEvents(text.toCharArray())
            if (events != null) for (ev in events) runCatching { remote?.send(Message.obtain(null, KEY).apply { obj = KeyEvent(ev) }) }
        }
    }
    @Volatile private var lastLocSentMs: Long = 0L
    @Volatile private var latestLoc: Location? = null
    fun sendLocation(loc: Location) {
        val copy = Location(loc)
        latestLoc = copy
        val now = SystemClock.uptimeMillis()
        if (now - lastLocSentMs < 350L) return
        lastLocSentMs = now
        if (remote != null) send(Message.obtain(null, LOCATION).apply { obj = copy })
    }
    private fun sendFrame() { frame?.let { f -> send(Message.obtain(null, SURFACE).apply { data = Bundle(f) }) } }
    private fun send(m: Message) { ipc.post { runCatching { remote?.send(m) }.onFailure { Log.w(TAG, "send ${m.what} failed: ${it.message}") } } }
    private fun bind(app: Context, pkg: String): Boolean {
        unbind()
        val c = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                remote = Messenger(service).also { r -> runCatching { r.send(Message.obtain(null, HELLO).apply { replyTo = inbox }) } }
                frame = current() ?: frame
                sendFrame()
                latestConfig?.let { cfg -> send(Message.obtain(null, CONFIG).apply { data = Bundle(cfg) }) }
                latestLoc?.let { l -> send(Message.obtain(null, LOCATION).apply { obj = Location(l) }) }
                pendingQuery?.let { q -> send(Message.obtain(null, TEXT).apply { data = Bundle(q) }); pendingQuery = null }
            }
            override fun onServiceDisconnected(name: ComponentName) { remote = null; main.post { if (shown.value?.mirror != true) shown.value = null; cancelActiveDrag() } }
            override fun onBindingDied(name: ComponentName) { Log.w(TAG, "binding died $pkg"); main.post { if (conn === this) { if (owners.isNotEmpty() || shown.value?.front == true) reattach(app, pkg) else unbind() } } }
            override fun onNullBinding(name: ComponentName) { Log.w(TAG, "null binding $pkg") }
        }
        val ok = runCatching { app.bindService(Intent(ACTION).setPackage(pkg), c, Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT or Context.BIND_INCLUDE_CAPABILITIES) }.onFailure { Log.w(TAG, "bind $pkg failed: ${it.message}") }.getOrDefault(false)
        if (ok) { conn = c; bound = app } else Log.w(TAG, "bind $pkg refused")
        return ok
    }
    private fun unbind() { main.removeCallbacks(idleUnbind); conn?.let { c -> runCatching { bound?.unbindService(c) } }; conn = null; bound = null; remote = null; frame = null }
}
