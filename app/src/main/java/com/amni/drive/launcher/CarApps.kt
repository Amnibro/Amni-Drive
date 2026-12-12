package com.amni.drive.launcher
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import com.amni.drive.helium.HeliumCore
import com.amni.drive.shell.ShellAngel
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
object CarApps {
    private const val TAG = "Amni.Apps"
    const val MAP = "map"
    const val NAV = "nav"
    const val MEDIA = "media"
    const val TILE = "phone-tile"
    class Slot(val name: String) {
        var vd: VirtualDisplay? = null
        var pkg: String? = null
        var area: IntArray? = null
        var w = 0
        var h = 0
        var attached = false
        var keep = false
        var remote = -1
        var started: String? = null
        var pendingUri: String? = null
        var dpi = 0
        var surf: Surface? = null
    }
    private data class Conn(val closeable: Closeable, val out: DataOutputStream, val inp: DataInputStream)
    private val gens = HashMap<String, Int>()
    private val offers = HashMap<String, Surface>()
    private val slots = HashMap<String, Slot>()
    private val io = Executors.newSingleThreadExecutor()
    private val tokenVal: String by lazy {
        val b = ByteArray(32)
        SecureRandom().nextBytes(b)
        b.joinToString("") { "%02x".format(it) }
    }
    private var sock: Closeable? = null
    private var out: DataOutputStream? = null
    private var inp: DataInputStream? = null
    private var touched: Slot? = null
    val ready = MutableStateFlow(false)
    val shown = MutableStateFlow<Map<String, String>>(emptyMap())
    val attachedSlots = MutableStateFlow<Set<String>>(emptySet())
    val lastDiag = MutableStateFlow("")
    val editor = MutableStateFlow<Pair<String, Long>?>(null)
    @Volatile var lastEditorSlot: String = TILE
    fun authToken(): String = tokenVal
    fun phoneDpi(w: Int, h: Int): Int = HeliumCore.phoneTileDpi(w, h) ?: ((minOf(w, h) * 160f / 380f).toInt().coerceIn(120, 420))
    fun offered(name: String): Surface? = synchronized(offers) { offers[name]?.takeIf { it.isValid } }
    private fun idOf(s: Slot): Int? = if (s.remote >= 0) s.remote else s.vd?.display?.displayId
    private fun live(s: Slot): Boolean = s.attached && (s.remote >= 0 || s.vd != null)
    private fun syncAttached() {
        val next = synchronized(slots) { slots.values.filter { live(it) }.map { it.name }.toSet() }
        if (attachedSlots.value != next) attachedSlots.value = next
    }
    private fun slot(name: String): Slot = synchronized(slots) { slots.getOrPut(name) { Slot(name) } }
    private fun tcp(timeout: Int): Socket {
        for (host in ShellAngel.LOOPBACKS) {
            val s = runCatching { Socket().apply { connect(InetSocketAddress(host, ShellAngel.PORT), timeout); tcpNoDelay = true } }.getOrNull()
            if (s != null) return s
        }
        throw IOException("angel not listening")
    }
    private fun openAuthTcp(connectMs: Int, readMs: Int): Conn? = runCatching {
        val s = tcp(connectMs)
        s.soTimeout = 2500
        val o = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 8192))
        val i = DataInputStream(s.getInputStream())
        o.writeInt(ShellAngel.AUTH)
        o.writeUTF(tokenVal)
        o.flush()
        if (i.readInt() != 1) { runCatching { s.close() }; return@runCatching null }
        s.soTimeout = readMs
        Conn(s, o, i)
    }.getOrNull()
    private fun openLocal(readMs: Int): Conn? = runCatching {
        val ls = LocalSocket()
        ls.connect(LocalSocketAddress(ShellAngel.NAME, LocalSocketAddress.Namespace.ABSTRACT))
        if (readMs > 0) ls.soTimeout = readMs
        Conn(ls, DataOutputStream(BufferedOutputStream(ls.outputStream, 8192)), DataInputStream(ls.inputStream))
    }.getOrNull()
    private fun openLegacyTcp(connectMs: Int, readMs: Int): Conn? = runCatching {
        val s = tcp(connectMs)
        s.soTimeout = readMs
        Conn(s, DataOutputStream(BufferedOutputStream(s.getOutputStream(), 8192)), DataInputStream(s.getInputStream()))
    }.getOrNull()
    private fun openConn(connectMs: Int, readMs: Int): Conn =
        openAuthTcp(connectMs, readMs) ?: openLocal(readMs) ?: openLegacyTcp(connectMs, readMs) ?: throw IOException("angel unreachable")
    private fun <T> rpc(readMs: Int, block: (DataOutputStream, DataInputStream) -> T): T {
        val c = openConn(500, readMs)
        return c.closeable.use { block(c.out, c.inp) }
    }
    private fun remoteDisplay(name: String, w: Int, h: Int, dpi: Int): Int = runCatching {
        rpc(4000) { o, i ->
            o.writeInt(ShellAngel.DISPLAY)
            o.writeUTF(name)
            o.writeInt(w)
            o.writeInt(h)
            o.writeInt(dpi)
            o.flush()
            i.readInt()
        }
    }.onFailure { Log.w(TAG, "remote display $name: ${it.message}") }.getOrDefault(-1)
    fun fetchDiag(): String = runCatching {
        rpc(1200) { o, i ->
            o.writeInt(ShellAngel.DIAG)
            o.flush()
            i.readUTF()
        }
    }.onSuccess { lastDiag.value = it }.getOrDefault(lastDiag.value)
    fun editorFocused(displayId: Int) {
        val hit = synchronized(slots) { slots.values.firstOrNull { live(it) && idOf(it) == displayId } } ?: return
        lastEditorSlot = hit.name
        editor.value = hit.name to SystemClock.uptimeMillis()
    }
    fun probe() { io.execute { if (link()) fetchDiag() } }
    fun relinkUsb(): Boolean = runCatching {
        rpc(6000) { o, i ->
            o.writeInt(ShellAngel.RELINK)
            o.flush()
            i.readInt() == 1
        }
    }.onFailure { Log.w(TAG, "relink: ${it.message}") }.getOrDefault(false)
    fun pingNow(): Boolean = HeliumCore.angelVersionUsable(angelVersion(), ShellAngel.MIN_COMPAT)
    fun angelVersion(): Int {
        val v = runCatching {
            rpc(1500) { o, i ->
                o.writeInt(ShellAngel.HELLO)
                o.flush()
                runCatching { i.readInt() }.getOrDefault(0)
            }
        }.getOrDefault(-1)
        if (!HeliumCore.angelVersionUsable(v, ShellAngel.MIN_COMPAT) && ready.value) {
            io.execute {
                runCatching { sock?.close() }
                sock = null
                out = null
                inp = null
                resetRemoteSlots()
                ready.value = false
            }
        }
        return v
    }
    private fun resetRemoteSlots() {
        synchronized(slots) {
            slots.values.forEach { s ->
                if (s.remote >= 0) {
                    s.remote = -1
                    s.attached = false
                    s.started = null
                }
            }
        }
        syncAttached()
    }
    fun tasksOn(name: String): Int {
        val s = synchronized(slots) { slots[name] } ?: return -1
        val id = idOf(s) ?: return -1
        return runCatching {
            rpc(900) { o, i ->
                o.writeInt(ShellAngel.TASKS)
                o.writeInt(id)
                o.flush()
                i.readInt()
            }
        }.getOrDefault(-1)
    }
    fun keep(name: String, pkg: String?) {
        val s = synchronized(slots) { slots[name] } ?: return
        val id = idOf(s) ?: return
        tx { o ->
            o.writeInt(ShellAngel.KEEP)
            o.writeInt(id)
            o.writeUTF(pkg ?: "")
        }
    }
    fun attached(name: String): Boolean = synchronized(slots) { slots[name]?.let { live(it) } == true }
    fun displayOf(name: String): Int? = synchronized(slots) { slots[name]?.takeIf { live(it) }?.let { idOf(it) } }
    fun kick(ctx: Context) {
        synchronized(slots) { slots.values.filter { live(it) && it.pkg != null }.toList() }.forEach { s ->
            val comp = ctx.packageManager.getLaunchIntentForPackage(s.pkg!!)?.component?.flattenToShortString()
            if (comp != null) start(s, comp, false)
        }
    }
    fun touchIn(name: String, ev: MotionEvent) {
        val s = synchronized(slots) { slots[name] } ?: return
        val id = idOf(s) ?: return
        if (!s.attached) return
        val act = ev.actionMasked
        if ((ev.getPointerId(ev.actionIndex) != 0 && act != MotionEvent.ACTION_MOVE) || act == MotionEvent.ACTION_POINTER_DOWN || act == MotionEvent.ACTION_POINTER_UP) return
        val idx = ev.findPointerIndex(0).coerceAtLeast(0)
        val x = HeliumCore.clampTouchCoord(ev.getX(idx), 0f, s.w.toFloat(), s.w)
        val y = HeliumCore.clampTouchCoord(ev.getY(idx), 0f, s.h.toFloat(), s.h)
        tx { o ->
            o.writeInt(ShellAngel.TOUCH)
            o.writeInt(id)
            o.writeInt(act)
            o.writeFloat(x)
            o.writeFloat(y)
        }
    }
    private fun link(): Boolean {
        if (sock != null && out != null) { ready.value = true; return true }
        val ok = runCatching {
            val c = openConn(700, 0)
            sock = c.closeable
            out = c.out
            inp = c.inp
            true
        }.getOrElse { sock = null; out = null; inp = null; false }
        ready.value = ok
        return ok
    }
    private fun tx(block: (DataOutputStream) -> Unit) {
        io.execute {
            if (!link()) return@execute
            runCatching { out?.let { block(it); it.flush() } }.onFailure { e ->
                Log.w(TAG, "angel link lost: ${e.message}")
                runCatching { sock?.close() }
                sock = null
                out = null
                inp = null
                resetRemoteSlots()
                ready.value = false
            }
        }
    }
    fun open(ctx: Context, name: String, pkg: String) {
        val s = slot(name)
        s.keep = true
        val comp = ctx.packageManager.getLaunchIntentForPackage(pkg)?.component?.flattenToShortString() ?: return
        val same = s.pkg == pkg && live(s)
        if (same && s.started == pkg && shown.value[name] == pkg) return
        s.pkg = pkg
        if (shown.value[name] != pkg) shown.value = shown.value + (name to pkg)
        if (live(s) && (!same || s.started != pkg)) start(s, comp, false)
        pin(s)
    }
    private fun pin(s: Slot) {
        if (s.remote < 0) return
        val id = s.remote
        val pkg = s.pkg ?: ""
        tx { o -> o.writeInt(ShellAngel.KEEP); o.writeInt(id); o.writeUTF(pkg) }
    }
    private fun start(s: Slot, comp: String, fresh: Boolean) {
        val id = idOf(s) ?: return
        s.started = s.pkg
        tx { o ->
            o.writeInt(ShellAngel.START)
            o.writeInt(id)
            o.writeUTF(comp)
            o.writeBoolean(fresh)
            o.flush()
            val res = inp?.readUTF()?.trim()?.takeLast(150)
            Log.i(TAG, "start $comp on ${s.name}#$id: $res")
        }
    }
    private fun startIntent(s: Slot, uri: String, pkg: String) {
        val id = idOf(s) ?: return
        s.started = pkg
        s.pendingUri = null
        tx { o ->
            o.writeInt(ShellAngel.INTENT)
            o.writeInt(id)
            o.writeUTF(Intent.ACTION_VIEW)
            o.writeUTF(uri)
            o.writeUTF(pkg)
            o.flush()
            val res = inp?.readUTF()?.trim()?.takeLast(150)
            Log.i(TAG, "intent $uri ($pkg) on ${s.name}#$id: $res")
        }
    }
    fun openIntentOnDisplay(displayId: Int, action: String, uri: String = "", pkg: String = ""): Boolean {
        if (!ready.value || action.isBlank()) return false
        tx { o ->
            o.writeInt(ShellAngel.INTENT)
            o.writeInt(displayId)
            o.writeUTF(action)
            o.writeUTF(uri)
            o.writeUTF(pkg)
            o.flush()
            inp?.readUTF()
        }
        return true
    }
    fun openComponentOnDisplay(displayId: Int, component: String): Boolean {
        if (!ready.value || component.isBlank()) return false
        tx { o ->
            o.writeInt(ShellAngel.START)
            o.writeInt(displayId)
            o.writeUTF(component)
            o.writeBoolean(false)
            o.flush()
            inp?.readUTF()
        }
        return true
    }
    fun openGeoQuery(ctx: Context, name: String, pkg: String, query: String, navigate: Boolean = false) {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val uri = when {
            navigate && pkg == "com.google.android.apps.maps" -> "google.navigation:q=$enc"
            pkg == "com.waze" -> "https://waze.com/ul?q=$enc${if (navigate) "&navigate=yes" else ""}"
            else -> "geo:0,0?q=$enc"
        }
        val s = slot(name)
        s.keep = true
        s.pkg = pkg
        if (shown.value[name] != pkg) shown.value = shown.value + (name to pkg)
        if (ready.value && live(s)) {
            startIntent(s, uri, pkg)
            pin(s)
        } else if (ready.value) {
            s.pendingUri = uri
        } else {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
                if (runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)) setPackage(pkg)
            }
            RealApps.openOnPhone(ctx, i)
        }
    }
    fun close(name: String) {
        val s = slot(name)
        if (s.pkg == null && s.started == null && name !in shown.value) return
        s.pkg = null
        s.started = null
        s.pendingUri = null
        pin(s)
        shown.value = shown.value - name
    }
    fun surface(ctx: Context, name: String, surface: Surface?, w: Int, h: Int, dpi: Int) {
        if (name == MAP) localSurface(ctx, name, surface, w, h, dpi) else remoteSurface(ctx, name, surface, w, h, dpi)
    }
    private fun localSurface(ctx: Context, name: String, surface: Surface?, w: Int, h: Int, dpi: Int) {
        val s = slot(name)
        if (surface == null || !surface.isValid || w <= 0 || h <= 0) {
            runCatching { s.vd?.surface = null }
            s.attached = false
            s.area = null
            syncAttached()
            return
        }
        val d = if (s.keep || name != MAP) dpi.coerceIn(120, 640) else (dpi * 0.78f).toInt().coerceIn(180, 320)
        val fresh = s.vd == null || !s.attached
        if (fresh) s.started = null
        runCatching {
            val vd = s.vd
            if (vd != null) {
                if (s.w != w || s.h != h) vd.resize(w, h, d)
                vd.surface = surface
            } else {
                val dm = ctx.applicationContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
                s.vd = dm.createVirtualDisplay("AmniDrivePanel-$name", w, h, d, surface, 10)
            }
        }.onFailure { Log.w(TAG, "panel $name failed: ${it.message}") }
        s.w = w
        s.h = h
        s.attached = s.vd != null
        syncAttached()
        Log.i(TAG, "panel $name ${w}x$h@$d display=${s.vd?.display?.displayId}")
        if (fresh && s.attached) {
            val comp = s.pkg?.let { ctx.packageManager.getLaunchIntentForPackage(it)?.component?.flattenToShortString() }
            if (comp != null) start(s, comp, false)
        }
    }
    private fun remoteSurface(ctx: Context, name: String, surface: Surface?, w: Int, h: Int, dpi: Int) {
        val s = slot(name)
        s.keep = true
        if (surface == null || !surface.isValid || w <= 0 || h <= 0) {
            synchronized(offers) { offers.remove(name) }
            if (s.remote < 0 && s.vd != null) { localSurface(ctx, name, null, 0, 0, dpi); return }
            s.attached = false
            s.area = null
            syncAttached()
            io.execute { remoteDisplay(name, 0, 0, 0) }
            return
        }
        synchronized(offers) { offers[name] = surface }
        val d = dpi.coerceIn(120, 640)
        val gen = synchronized(gens) { ((gens[name] ?: 0) + 1).also { gens[name] = it } }
        io.execute {
            if (synchronized(gens) { gens[name] } != gen) return@execute
            if (s.remote >= 0 && s.attached && s.w == w && s.h == h && s.dpi == d && s.surf == surface) return@execute
            val id = remoteDisplay(name, w, h, d)
            if (id < 0) {
                fetchDiag()
                if (name == MAP) {
                    synchronized(offers) { offers.remove(name) }
                    Handler(Looper.getMainLooper()).post { localSurface(ctx, name, surface, w, h, dpi) }
                } else {
                    s.attached = false
                    s.remote = -1
                    syncAttached()
                }
                return@execute
            }
            if (s.vd != null) {
                runCatching { s.vd?.release() }
                s.vd = null
            }
            val same = live(s) && s.remote == id
            s.w = w
            s.h = h
            s.dpi = d
            s.surf = surface
            s.remote = id
            s.attached = true
            if (!same) s.started = null
            syncAttached()
            fetchDiag()
            Log.i(TAG, "$name ${w}x$h@$d display=$id")
            val pend = s.pendingUri
            if (pend != null && s.pkg != null) {
                startIntent(s, pend, s.pkg!!)
            } else if (!same || s.started != s.pkg) {
                val comp = s.pkg?.let { ctx.packageManager.getLaunchIntentForPackage(it)?.component?.flattenToShortString() }
                if (comp != null) start(s, comp, false)
            }
            pin(s)
        }
    }
    fun area(name: String, a: IntArray?) { slot(name).area = a }
    fun pick(ev: MotionEvent): Boolean {
        val hit = synchronized(slots) {
            slots.values.firstOrNull { s ->
                val a = s.area
                a != null && ev.x >= a[0] && ev.x < a[2] && ev.y >= a[1] && ev.y < a[3] && live(s) && ready.value
            }
        }
        touched = hit
        return hit != null
    }
    fun touch(ev: MotionEvent) {
        val s = touched ?: return
        val a = s.area ?: return
        val id = idOf(s) ?: return
        val act = ev.actionMasked
        val x = HeliumCore.clampTouchCoord(ev.x, a[0].toFloat(), (a[2] - a[0]).toFloat(), s.w)
        val y = HeliumCore.clampTouchCoord(ev.y, a[1].toFloat(), (a[3] - a[1]).toFloat(), s.h)
        tx { o -> o.writeInt(ShellAngel.TOUCH); o.writeInt(id); o.writeInt(act); o.writeFloat(x); o.writeFloat(y) }
    }
    fun key(name: String, ev: KeyEvent): Boolean {
        val id = idOf(slot(name)) ?: return false
        if (!ready.value) return false
        val code = ev.keyCode
        val act = ev.action
        tx { o -> o.writeInt(ShellAngel.KEY); o.writeInt(id); o.writeInt(code); o.writeInt(act) }
        return true
    }
    fun sendKeyCode(name: String, keyCode: Int) {
        key(name, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        key(name, KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }
    fun sendText(name: String, text: String) {
        if (text.isEmpty() || !ready.value) return
        val evs = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray()) ?: return
        evs.forEach { key(name, it) }
    }
    fun drop() {
        synchronized(slots) {
            slots.values.forEach { s ->
                runCatching { s.vd?.release() }
                s.vd = null
                s.area = null
                s.attached = false
            }
        }
        syncAttached()
    }
}
