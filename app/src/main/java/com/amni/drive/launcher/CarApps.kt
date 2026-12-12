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
    private val gens = HashMap<String, Int>()
    private val offers = HashMap<String, Surface>()
    private val slots = HashMap<String, Slot>()
    private val io = Executors.newSingleThreadExecutor()
    private var sock: Closeable? = null
    private var out: DataOutputStream? = null
    private var inp: DataInputStream? = null
    private var touched: Slot? = null
    val ready = MutableStateFlow(false)
    val shown = MutableStateFlow<Map<String, String>>(emptyMap())
    val editor = MutableStateFlow<Pair<String, Long>?>(null)
    @Volatile var lastEditorSlot: String = TILE
    fun phoneDpi(w: Int, h: Int): Int = HeliumCore.phoneTileDpi(w, h) ?: ((minOf(w, h) * 160f / 380f).toInt().coerceIn(120, 420))
    fun offered(name: String): Surface? = synchronized(offers) { offers[name]?.takeIf { it.isValid } }
    private fun idOf(s: Slot): Int? = if (s.remote >= 0) s.remote else s.vd?.display?.displayId
    private fun live(s: Slot): Boolean = s.attached && (s.remote >= 0 || s.vd != null)
    private fun remoteDisplay(name: String, w: Int, h: Int, dpi: Int): Int = runCatching {
        tcp(500).use { s ->
            s.soTimeout = 4000
            val o = DataOutputStream(s.getOutputStream())
            o.writeInt(ShellAngel.DISPLAY)
            o.writeUTF(name)
            o.writeInt(w)
            o.writeInt(h)
            o.writeInt(dpi)
            o.flush()
            DataInputStream(s.getInputStream()).readInt()
        }
    }.onFailure { Log.w(TAG, "remote display $name: ${it.message}") }.getOrDefault(-1)
    fun editorFocused(displayId: Int) {
        val hit = slots.values.firstOrNull { live(it) && idOf(it) == displayId } ?: return
        lastEditorSlot = hit.name
        editor.value = hit.name to SystemClock.uptimeMillis()
    }
    private fun slot(name: String): Slot = slots.getOrPut(name) { Slot(name) }
    fun probe() { io.execute { link() } }
    private fun tcp(timeout: Int): Socket {
        for (host in ShellAngel.LOOPBACKS) {
            val s = runCatching { Socket().apply { connect(InetSocketAddress(host, ShellAngel.PORT), timeout) } }.getOrNull()
            if (s != null) return s
        }
        throw IOException("angel not listening")
    }
    fun relinkUsb(): Boolean = runCatching {
        tcp(500).use { s ->
            s.soTimeout = 6000
            val o = DataOutputStream(s.getOutputStream())
            o.writeInt(ShellAngel.RELINK)
            o.flush()
            DataInputStream(s.getInputStream()).readInt() == 1
        }
    }.onFailure { Log.w(TAG, "relink: ${it.message}") }.getOrDefault(false)
    fun pingNow(): Boolean = angelVersion() >= ShellAngel.VERSION
    fun angelVersion(): Int {
        val v = runCatching {
            tcp(500).use { s ->
                s.soTimeout = 700
                val o = DataOutputStream(s.getOutputStream())
                o.writeInt(ShellAngel.HELLO)
                o.flush()
                runCatching { DataInputStream(s.getInputStream()).readInt() }.getOrDefault(0)
            }
        }.getOrDefault(-1)
        if (v < ShellAngel.VERSION && ready.value) {
            io.execute {
                runCatching { sock?.close() }
                sock = null
                out = null
                ready.value = false
            }
        }
        return v
    }
    fun tasksOn(name: String): Int {
        val s = slots[name] ?: return -1
        val id = idOf(s) ?: return -1
        return runCatching {
            tcp(500).use { sk ->
                sk.soTimeout = 800
                val o = DataOutputStream(sk.getOutputStream())
                o.writeInt(ShellAngel.TASKS)
                o.writeInt(id)
                o.flush()
                DataInputStream(sk.getInputStream()).readInt()
            }
        }.getOrDefault(-1)
    }
    fun keep(name: String, pkg: String?) {
        val s = slots[name] ?: return
        val id = idOf(s) ?: return
        tx { o ->
            o.writeInt(ShellAngel.KEEP)
            o.writeInt(id)
            o.writeUTF(pkg ?: "")
        }
    }
    fun attached(name: String): Boolean = slots[name]?.let { live(it) } == true
    fun displayOf(name: String): Int? = slots[name]?.takeIf { live(it) }?.let { idOf(it) }
    fun kick(ctx: Context) {
        slots.values.filter { live(it) && it.pkg != null }.forEach { s ->
            val comp = ctx.packageManager.getLaunchIntentForPackage(s.pkg!!)?.component?.flattenToShortString()
            if (comp != null) start(s, comp, false)
        }
    }
    fun touchIn(name: String, ev: MotionEvent) {
        val s = slots[name] ?: return
        val id = idOf(s) ?: return
        if (!s.attached) return
        val act = ev.actionMasked
        if ((ev.getPointerId(ev.actionIndex) != 0 && act != MotionEvent.ACTION_MOVE) || act == MotionEvent.ACTION_POINTER_DOWN || act == MotionEvent.ACTION_POINTER_UP) return
        val idx = ev.findPointerIndex(0).coerceAtLeast(0)
        val x = ev.getX(idx).coerceIn(0f, (s.w - 1).toFloat())
        val y = ev.getY(idx).coerceIn(0f, (s.h - 1).toFloat())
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
            val ls = LocalSocket()
            ls.connect(LocalSocketAddress(ShellAngel.NAME, LocalSocketAddress.Namespace.ABSTRACT))
            sock = ls
            out = DataOutputStream(BufferedOutputStream(ls.outputStream, 8192))
            inp = DataInputStream(ls.inputStream)
            true
        }.recoverCatching {
            val s = tcp(700)
            s.tcpNoDelay = true
            sock = s
            out = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 8192))
            inp = DataInputStream(s.getInputStream())
            true
        }.getOrElse { sock = null; out = null; false }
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
            val res = inp?.readUTF()?.trim()?.takeLast(160)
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
                if (name == MAP) {
                    synchronized(offers) { offers.remove(name) }
                    Handler(Looper.getMainLooper()).post { localSurface(ctx, name, surface, w, h, dpi) }
                } else {
                    s.attached = false
                    s.remote = -1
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
            Log.i(TAG, "$name ${w}x$h@$d trusted display=$id")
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
        val hit = slots.values.firstOrNull { s ->
            val a = s.area
            a != null && ev.x >= a[0] && ev.x < a[2] && ev.y >= a[1] && ev.y < a[3] && live(s) && ready.value
        }
        touched = hit
        return hit != null
    }
    fun touch(ev: MotionEvent) {
        val s = touched ?: return
        val a = s.area ?: return
        val id = idOf(s) ?: return
        val act = ev.actionMasked
        val x = ev.x - a[0]
        val y = ev.y - a[1]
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
        slots.values.forEach { s ->
            runCatching { s.vd?.release() }
            s.vd = null
            s.area = null
            s.attached = false
        }
    }
}
