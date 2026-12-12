package com.amni.drive.shell
import android.content.AttributionSource
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.LocalServerSocket
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
internal object AngelLog {
    private val logFile = File("/data/local/tmp/amni_angel.log")
    @Volatile var lastErr: String = ""
    @Volatile var lastTier: Int = -1
    fun reset() { runCatching { logFile.writeText("") } }
    fun log(m: String) {
        System.err.println(m)
        runCatching { Log.i("Amni.Angel", m) }
        runCatching { FileOutputStream(logFile, true).use { it.write("${System.currentTimeMillis()} $m\n".toByteArray()) } }
    }
    fun err(m: String) {
        lastErr = m.take(180)
        log("ERR: $m")
    }
    fun root(t: Throwable): String {
        var cur = t
        while ((cur is InvocationTargetException || cur is ExceptionInInitializerError) && cur.cause != null) cur = cur.cause!!
        val top = cur.stackTrace.firstOrNull()?.let { " at $it" } ?: ""
        return "$cur$top"
    }
}
internal object AngelDisplays {
    const val AUTHORITY = "com.amni.drive.tile"
    private const val SHELL = "com.android.shell"
    private const val FLAG_PUBLIC = 1
    private const val FLAG_PRESENTATION = 2
    private const val FLAG_OWN_CONTENT_ONLY = 8
    private const val FLAG_SUPPORTS_TOUCH = 64
    private const val FLAG_ROTATES_WITH_CONTENT = 128
    private const val FLAG_DESTROY_CONTENT_ON_REMOVAL = 256
    private const val FLAG_TRUSTED = 1024
    private const val FLAG_OWN_DISPLAY_GROUP = 2048
    private const val FLAG_ALWAYS_UNLOCKED = 4096
    private const val FLAG_TOUCH_FEEDBACK_DISABLED = 8192
    private const val FLAG_OWN_FOCUS = 16384
    private const val FLAG_DEVICE_DISPLAY_GROUP = 32768
    private const val FLAG_ALLOWS_CONTENT_MODE_SWITCH = 131072
    private val displays = HashMap<String, VirtualDisplay>()
    val context: Context by lazy {
        if (Looper.getMainLooper() == null) runCatching { Looper.prepareMainLooper() }
        val cls = Class.forName("android.app.ActivityThread")
        val at = runCatching { cls.getMethod("systemMain").invoke(null) }.getOrNull() ?: run {
            val inst = cls.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            cls.getDeclaredField("sCurrentActivityThread").apply { isAccessible = true }.set(null, inst)
            runCatching { cls.getDeclaredField("mSystemThread").apply { isAccessible = true }.setBoolean(inst, true) }
            inst
        }
        runCatching {
            val ccField = cls.getDeclaredField("mConfigurationController").apply { isAccessible = true }
            if (ccField.get(at) == null) {
                val cc = Class.forName("android.app.ConfigurationController").getDeclaredConstructor(Class.forName("android.app.ActivityThreadInternal")).apply { isAccessible = true }.newInstance(at)
                ccField.set(at, cc)
            }
        }
        runCatching {
            val baField = cls.getDeclaredField("mBoundApplication").apply { isAccessible = true }
            if (baField.get(at) == null) {
                val bindCls = Class.forName("android.app.ActivityThread\$AppBindData")
                val bind = bindCls.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
                val ai = android.content.pm.ApplicationInfo().apply { packageName = SHELL }
                bindCls.getDeclaredField("appInfo").apply { isAccessible = true }.set(bind, ai)
                baField.set(at, bind)
            }
        }
        val sys = cls.getDeclaredMethod("getSystemContext").invoke(at) as Context
        object : ContextWrapper(sys) {
            override fun getPackageName() = SHELL
            override fun getOpPackageName() = SHELL
            override fun getAttributionSource() = AttributionSource.Builder(Process.myUid()).setPackageName(SHELL).build()
            override fun getDeviceId(): Int = 0
            override fun createPackageContext(packageName: String?, flags: Int): Context = this
            override fun getApplicationContext(): Context = this
        }
    }
    private fun hideIme(id: Int) = runCatching {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "window") as IBinder
        val wm = Class.forName("android.view.IWindowManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)
        wm.javaClass.getMethod("setDisplayImePolicy", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(wm, id, 2)
        AngelLog.log("ime hidden on display $id")
    }.onFailure { AngelLog.log("ime policy $id: ${AngelLog.root(it)}") }
    private fun callProvider(method: String, arg: String): Bundle? = runCatching {
        val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
        val token = Binder()
        val holder = am.javaClass.getMethod("getContentProviderExternal", String::class.java, Int::class.javaPrimitiveType, IBinder::class.java, String::class.java).invoke(am, AUTHORITY, 0, token, "amni-angel") ?: return@runCatching null
        try {
            val prov = holder.javaClass.getField("provider").get(holder)
            val bundle = if (Build.VERSION.SDK_INT >= 31) {
                val attr = AttributionSource.Builder(Process.myUid()).setPackageName(SHELL).build()
                runCatching { prov.javaClass.getMethod("call", AttributionSource::class.java, String::class.java, String::class.java, String::class.java, Bundle::class.java).invoke(prov, attr, AUTHORITY, method, arg, null) as? Bundle }.getOrNull()
            } else null
            bundle ?: runCatching { prov.javaClass.getMethod("call", String::class.java, String::class.java, String::class.java, String::class.java, Bundle::class.java).invoke(prov, SHELL, AUTHORITY, method, arg, null) as? Bundle }.getOrNull()
        } finally {
            runCatching { am.javaClass.getMethod("removeContentProviderExternalAsUser", String::class.java, IBinder::class.java, Int::class.javaPrimitiveType).invoke(am, AUTHORITY, token, 0) }
        }
    }.onFailure { AngelLog.err("provider $method/$arg: ${AngelLog.root(it)}") }.getOrNull()
    fun fetchAuthToken(): String? = callProvider("auth", "")?.getString("token")?.takeIf { it.length >= 32 }
    private fun fetchSurface(name: String): Surface? = callProvider("surface", name)?.let { b ->
        b.classLoader = Surface::class.java.classLoader
        @Suppress("DEPRECATION")
        b.getParcelable("surface") as? Surface
    }
    private fun flagTier(tier: Int): Int {
        val pubBase = FLAG_PUBLIC or FLAG_PRESENTATION or FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH or FLAG_ROTATES_WITH_CONTENT or FLAG_DESTROY_CONTENT_ON_REMOVAL
        val api33Ext = FLAG_TRUSTED or FLAG_OWN_DISPLAY_GROUP or FLAG_ALWAYS_UNLOCKED or FLAG_TOUCH_FEEDBACK_DISABLED
        val api34Ext = FLAG_OWN_FOCUS or FLAG_DEVICE_DISPLAY_GROUP
        val api37Base = FLAG_PUBLIC or FLAG_PRESENTATION or FLAG_SUPPORTS_TOUCH or FLAG_ROTATES_WITH_CONTENT or FLAG_DESTROY_CONTENT_ON_REMOVAL or FLAG_ALLOWS_CONTENT_MODE_SWITCH
        return when (tier) {
            0 -> if (Build.VERSION.SDK_INT >= 37) (api37Base or api33Ext or api34Ext) else if (Build.VERSION.SDK_INT >= 34) (pubBase or api33Ext or api34Ext) else if (Build.VERSION.SDK_INT >= 33) (pubBase or api33Ext) else pubBase
            1 -> if (Build.VERSION.SDK_INT >= 34) (pubBase or api33Ext or api34Ext) else if (Build.VERSION.SDK_INT >= 33) (pubBase or FLAG_TRUSTED or FLAG_OWN_DISPLAY_GROUP or FLAG_TOUCH_FEEDBACK_DISABLED) else pubBase
            2 -> if (Build.VERSION.SDK_INT >= 33) (pubBase or FLAG_TRUSTED or FLAG_OWN_DISPLAY_GROUP or FLAG_TOUCH_FEEDBACK_DISABLED) else (pubBase or FLAG_TOUCH_FEEDBACK_DISABLED)
            3 -> pubBase or FLAG_TOUCH_FEEDBACK_DISABLED
            4 -> FLAG_PUBLIC or FLAG_PRESENTATION or FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH or FLAG_DESTROY_CONTENT_ON_REMOVAL
            5 -> FLAG_PUBLIC or FLAG_PRESENTATION or FLAG_OWN_CONTENT_ONLY
            else -> -1
        }
    }
    fun activeSummary(): String = synchronized(this) { displays.entries.joinToString(",") { "${it.key}=${it.value.display.displayId}" } }
    @Synchronized fun set(name: String, w: Int, h: Int, dpi: Int): Int = runCatching {
        val existing = displays[name]
        if (w <= 0 || h <= 0) {
            runCatching { existing?.surface = null }
            return@runCatching existing?.display?.displayId ?: -1
        }
        val surf = fetchSurface(name) ?: run { AngelLog.err("no surface for $name"); return@runCatching -1 }
        if (existing != null) {
            val reused = runCatching {
                if (existing.display?.isValid != true) -1 else {
                    existing.resize(w, h, dpi)
                    existing.surface = surf
                    existing.display.displayId
                }
            }.getOrDefault(-1)
            if (reused >= 0) return@runCatching reused
            runCatching { existing.release() }
            displays.remove(name)
        }
        val dm = DisplayManager::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }.newInstance(context)
        var lastEx: Throwable? = null
        var tier = 0
        while (tier <= 5) {
            val flags = flagTier(tier)
            if (flags < 0) break
            val vd = runCatching { dm.createVirtualDisplay("AmniDriveTile-$name", w, h, dpi, surf, flags) }.onFailure { lastEx = it; AngelLog.log("display $name tier $tier flags=$flags failed: ${AngelLog.root(it)}") }.getOrNull()
            if (vd != null) {
                displays[name] = vd
                AngelLog.lastTier = tier
                AngelLog.lastErr = ""
                AngelLog.log("display ${vd.display.displayId} for $name ${w}x$h@$dpi tier=$tier flags=$flags")
                hideIme(vd.display.displayId)
                return@runCatching vd.display.displayId
            }
            tier++
        }
        AngelLog.err("display $name all tiers failed: ${lastEx?.let { AngelLog.root(it) } ?: "null"}")
        -1
    }.onFailure { AngelLog.err("display $name: ${AngelLog.root(it)}") }.getOrDefault(-1)
}
object ShellAngel {
    const val NAME = "amni-drive-shell"
    const val PORT = 37717
    val LOOPBACKS = arrayOf("127.0.0.1", "::1")
    const val PKG = "com.amni.drive"
    const val VERSION = 10
    const val MIN_COMPAT = 7
    const val START = 1
    const val TOUCH = 2
    const val KEY = 3
    const val STOP = 4
    const val KEEP = 5
    const val HELLO = 6
    const val TASKS = 7
    const val DISPLAY = 8
    const val RELINK = 9
    const val INTENT = 10
    const val DIAG = 11
    const val AUTH = 12
    const val SH = "(CLASSPATH=\$(pm path com.amni.drive|head -1|cut -d: -f2) nohup setsid app_process / com.amni.drive.shell.ShellAngel </dev/null >/data/local/tmp/amni_angel.log 2>&1 &); sleep 1"
    const val COMMAND = "adb shell '$SH'"
    private val inject: Pair<Any, Method> by lazy {
        runCatching {
            val c = Class.forName("android.hardware.input.InputManagerGlobal")
            c.getMethod("getInstance").invoke(null)!! to c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        }.getOrElse {
            runCatching {
                val c = Class.forName("android.hardware.input.InputManager")
                c.getMethod("getInstance").invoke(null)!! to c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            }.getOrElse {
                val im = AngelDisplays.context.getSystemService(Context.INPUT_SERVICE)!!
                im to im.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            }
        }
    }
    private val setDisplay: Method by lazy { InputEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType) }
    private val keep = HashMap<String, Int>()
    @Volatile private var keeperUp = false
    @Volatile private var cachedToken: String? = null
    private val atm: Any? by lazy { runCatching { Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null) }.getOrNull() }
    private fun send(ev: InputEvent, display: Int) {
        runCatching {
            setDisplay.invoke(ev, display)
            inject.second.invoke(inject.first, ev, 0)
        }.onFailure { AngelLog.err("inject disp=$display: ${AngelLog.root(it)}") }
    }
    private fun sh(vararg cmd: String): String = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out
    }.getOrElse { it.toString() }
    private fun appUid(): Int? = Regex("uid:(\\d+)").find(sh("cmd", "package", "list", "packages", "-U", PKG))?.groupValues?.get(1)?.toIntOrNull()
    private fun peerUid(s: Socket): Int? {
        for (path in listOf("/proc/net/tcp6", "/proc/net/tcp")) {
            val lines = runCatching { File(path).readLines() }.getOrDefault(emptyList()).drop(1)
            val hit = lines.map { it.trim().split(Regex("\\s+")) }.firstOrNull { cols ->
                cols.size > 7 && cols[1].substringAfterLast(':').toInt(16) == s.port && cols[2].substringAfterLast(':').toInt(16) == PORT
            }
            val u = hit?.get(7)?.toIntOrNull()
            if (u != null) return u
        }
        return null
    }
    private fun tokenMatches(got: String): Boolean {
        if (got.length < 32) return false
        val gotBytes = got.toByteArray(Charsets.UTF_8)
        val cur = cachedToken ?: AngelDisplays.fetchAuthToken()?.also { cachedToken = it }
        if (cur != null && MessageDigest.isEqual(gotBytes, cur.toByteArray(Charsets.UTF_8))) return true
        val fresh = AngelDisplays.fetchAuthToken()?.also { cachedToken = it } ?: return false
        return MessageDigest.isEqual(gotBytes, fresh.toByteArray(Charsets.UTF_8))
    }
    private fun movePkgToDisplay(pkg: String, want: Int): Boolean {
        if (pkg.isBlank() || want < 0) return false
        val svc = atm ?: return false
        return runCatching {
            @Suppress("UNCHECKED_CAST")
            val tasks = svc.javaClass.getMethod("getAllRootTaskInfos").invoke(svc) as List<Any>
            var hitAny = false
            for (t in tasks) {
                val c = t.javaClass
                val disp = runCatching { c.getField("displayId").getInt(t) }.getOrDefault(-1)
                val tid = runCatching { c.getField("taskId").getInt(t) }.getOrDefault(-1)
                val pkgs = listOf("topActivity", "baseActivity").mapNotNull { f -> runCatching { (c.getField(f).get(t) as? ComponentName)?.packageName }.getOrNull() }
                if (tid >= 0 && pkg in pkgs) {
                    hitAny = true
                    if (disp != want) {
                        val moved = runCatching { svc.javaClass.getMethod("moveRootTaskToDisplay", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(svc, tid, want); true }.getOrDefault(false)
                        if (!moved) sh("am", "display", "move-stack", tid.toString(), want.toString())
                        log("moved task $tid ($pkg) -> display $want")
                    }
                    focus(want)
                }
            }
            hitAny
        }.onFailure { log("move $pkg->$want: ${AngelLog.root(it)}") }.getOrDefault(false)
    }
    private fun launchComp(disp: Int, comp: String): String {
        val pkg = comp.substringBefore('/')
        movePkgToDisplay(pkg, disp)
        var res = sh("am", "start", "--user", "0", "--display", disp.toString(), "--windowingMode", "1", "-n", comp, "-f", "0x10000000")
        if (res.contains("Error", true) || res.contains("Exception", true) || res.contains("Unknown option", true)) {
            res = sh("am", "start", "--user", "0", "--display", disp.toString(), "-n", comp, "-f", "0x10000000")
        }
        movePkgToDisplay(pkg, disp)
        focus(disp)
        return res
    }
    private fun launchIntent(disp: Int, act: String, uri: String, pkg: String): String {
        if (pkg.isNotEmpty()) movePkgToDisplay(pkg, disp)
        fun build(withWinMode: Boolean): Array<String> {
            val cmd = mutableListOf("am", "start", "--user", "0", "--display", disp.toString())
            if (withWinMode) { cmd += "--windowingMode"; cmd += "1" }
            cmd += listOf("-a", act, "-f", "0x14000000")
            if (uri.isNotEmpty()) { cmd += "-d"; cmd += uri }
            if (pkg.isNotEmpty()) { cmd += "-p"; cmd += pkg }
            return cmd.toTypedArray()
        }
        var res = sh(*build(true))
        if (res.contains("Error", true) || res.contains("Exception", true) || res.contains("Unknown option", true)) res = sh(*build(false))
        if (pkg.isNotEmpty()) movePkgToDisplay(pkg, disp)
        focus(disp)
        return res
    }
    private fun handleOp(op: Int, din: DataInputStream, dout: DataOutputStream, downAtRef: LongArray) {
        when (op) {
            START -> {
                val disp = din.readInt()
                val comp = din.readUTF()
                din.readBoolean()
                val res = launchComp(disp, comp)
                log("start $comp on $disp: ${res.trim().takeLast(160)}")
                synchronized(dout) { dout.writeUTF(res.takeLast(300)); dout.flush() }
            }
            TOUCH -> {
                val disp = din.readInt()
                val act = din.readInt()
                val x = din.readFloat()
                val y = din.readFloat()
                val now = SystemClock.uptimeMillis()
                if (act == MotionEvent.ACTION_DOWN) {
                    downAtRef[0] = now
                    focus(disp)
                }
                val t0 = if (downAtRef[0] > 0L) downAtRef[0] else now
                val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER })
                val coords = arrayOf(MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) 0f else 1f; size = 0.07f })
                val ev = MotionEvent.obtain(t0, now, act, 1, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
                send(ev, disp)
                ev.recycle()
            }
            KEY -> {
                val disp = din.readInt()
                val code = din.readInt()
                val act = din.readInt()
                if (act == KeyEvent.ACTION_DOWN) focus(disp)
                val now = SystemClock.uptimeMillis()
                send(KeyEvent(now, now, act, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD), disp)
            }
            STOP -> sh("am", "force-stop", din.readUTF())
            KEEP -> {
                val disp = din.readInt()
                val pkg = din.readUTF()
                synchronized(keep) {
                    keep.entries.removeAll { it.value == disp }
                    if (pkg.isNotEmpty()) keep[pkg] = disp
                }
                log("keep '$pkg' on $disp")
                keeper()
            }
            HELLO -> synchronized(dout) { dout.writeInt(VERSION); dout.flush() }
            TASKS -> {
                val n = tasksOn(din.readInt())
                synchronized(dout) { dout.writeInt(n); dout.flush() }
            }
            DISPLAY -> {
                val id = AngelDisplays.set(din.readUTF(), din.readInt(), din.readInt(), din.readInt())
                synchronized(dout) { dout.writeInt(id); dout.flush() }
            }
            RELINK -> {
                log("usb relink: ${sh("svc", "usb", "resetUsbGadget").trim()}")
                synchronized(dout) { dout.writeInt(1); dout.flush() }
            }
            INTENT -> {
                val disp = din.readInt()
                val act = din.readUTF()
                val uri = din.readUTF()
                val pkg = din.readUTF()
                val res = launchIntent(disp, act, uri, pkg)
                log("intent $act $uri ($pkg) on $disp: ${res.trim().takeLast(150)}")
                synchronized(dout) { dout.writeUTF(res.takeLast(300)); dout.flush() }
            }
            DIAG -> {
                val summary = "v$VERSION tier=${AngelLog.lastTier} disp=[${AngelDisplays.activeSummary()}]" + if (AngelLog.lastErr.isNotEmpty()) " err=${AngelLog.lastErr}" else ""
                synchronized(dout) { dout.writeUTF(summary.take(300)); dout.flush() }
            }
        }
    }
    private fun serve(s: Closeable, peer: Int?, uid: Int, ins: InputStream, outs: OutputStream) {
        val din = DataInputStream(BufferedInputStream(ins, 8192))
        val dout = DataOutputStream(outs)
        val downAtRef = LongArray(1)
        runCatching {
            var authed = peer != null && peer == uid
            while (true) {
                val op = din.readInt()
                if (op == AUTH) {
                    val tok = din.readUTF()
                    val ok = authed || tokenMatches(tok)
                    synchronized(dout) { dout.writeInt(if (ok) 1 else 0); dout.flush() }
                    if (!ok) {
                        log("refused peer auth token mismatch (peer=$peer)")
                        break
                    }
                    authed = true
                    continue
                }
                if (!authed) {
                    log("refused unauthenticated peer uid $peer op=$op")
                    break
                }
                handleOp(op, din, dout, downAtRef)
            }
        }
        runCatching { s.close() }
    }
    private fun keeper() {
        if (keeperUp) return
        keeperUp = true
        Thread {
            while (true) {
                val snap = synchronized(keep) { HashMap(keep) }
                if (snap.isNotEmpty()) {
                    runCatching {
                        val svc = atm ?: return@runCatching
                        @Suppress("UNCHECKED_CAST")
                        val tasks = svc.javaClass.getMethod("getAllRootTaskInfos").invoke(svc) as List<Any>
                        for (t in tasks) {
                            val c = t.javaClass
                            val disp = runCatching { c.getField("displayId").getInt(t) }.getOrDefault(-1)
                            val tid = runCatching { c.getField("taskId").getInt(t) }.getOrDefault(-1)
                            val pkgs = listOf("topActivity", "baseActivity").mapNotNull { f -> runCatching { (c.getField(f).get(t) as? ComponentName)?.packageName }.getOrNull() }
                            val want = pkgs.firstNotNullOfOrNull { snap[it] } ?: continue
                            if (tid >= 0 && disp != want) {
                                val moved = runCatching { svc.javaClass.getMethod("moveRootTaskToDisplay", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(svc, tid, want); true }.getOrDefault(false)
                                if (!moved) sh("am", "display", "move-stack", tid.toString(), want.toString())
                                focus(want)
                                log("kept task $tid (${pkgs.firstOrNull()}) on display $want")
                            }
                        }
                    }.onFailure { log("keeper: $it") }
                }
                Thread.sleep(if (snap.isEmpty()) 1000L else 150L)
            }
        }.apply { isDaemon = true }.start()
    }
    private fun log(m: String) = AngelLog.log(m)
    private fun focus(display: Int) {
        val svc = atm ?: return
        if (runCatching { svc.javaClass.getMethod("focusTopTask", Int::class.javaPrimitiveType).invoke(svc, display); true }.getOrDefault(false)) return
        runCatching {
            @Suppress("UNCHECKED_CAST")
            val tasks = svc.javaClass.getMethod("getAllRootTaskInfos").invoke(svc) as List<Any>
            val hit = tasks.firstOrNull { it.javaClass.getField("displayId").getInt(it) == display } ?: return@runCatching
            svc.javaClass.getMethod("setFocusedRootTask", Int::class.javaPrimitiveType).invoke(svc, hit.javaClass.getField("taskId").getInt(hit))
        }.onFailure { log("focus $display: $it") }
    }
    private fun tasksOn(display: Int): Int = runCatching {
        val svc = atm ?: return@runCatching -1
        val pinned = synchronized(keep) { keep.filterValues { it == display }.keys }
        @Suppress("UNCHECKED_CAST")
        val tasks = svc.javaClass.getMethod("getAllRootTaskInfos").invoke(svc) as List<Any>
        tasks.count { t ->
            val c = t.javaClass
            val d = runCatching { c.getField("displayId").getInt(t) }.getOrDefault(-1)
            d == display || listOf("topActivity", "baseActivity").any { f -> runCatching { (c.getField(f).get(t) as? ComponentName)?.packageName }.getOrNull() in pinned }
        }
    }.getOrDefault(-1)
    private fun bindTcp(): ServerSocket? {
        repeat(10) {
            for (host in LOOPBACKS) {
                val ss = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(InetAddress.getByName(host), PORT), 17)
                    }
                }.getOrNull()
                if (ss != null) return ss
            }
            Thread.sleep(250L)
        }
        return null
    }
    @JvmStatic fun main(args: Array<String>) {
        AngelLog.reset()
        val uid = args.firstOrNull()?.toIntOrNull() ?: appUid() ?: run { log("usage: ShellAngel [uid]"); return }
        val local = runCatching { LocalServerSocket(NAME) }.getOrNull()
        val tcp = bindTcp()
        if (local == null && tcp == null) { log("angel already up"); return }
        runCatching { File("/data/local/tmp/amni_angel.pid").writeText(Process.myPid().toString()) }
        println("amni-drive shell angel v$VERSION up on @$NAME and 127.0.0.1:$PORT for uid $uid")
        log("shell angel v$VERSION up uid=$uid local=${local != null} tcp=${tcp != null}")
        keeper()
        Thread {
            log("media projection op: ${sh("appops", "set", PKG, "PROJECT_MEDIA", "allow").trim().ifEmpty { "allowed" }}")
            log("overlay op: ${sh("appops", "set", PKG, "SYSTEM_ALERT_WINDOW", "allow").trim().ifEmpty { "allowed" }}")
            log("wss grant: ${sh("pm", "grant", PKG, "android.permission.WRITE_SECURE_SETTINGS").trim().ifEmpty { "ok" }}")
            log("notif listener: ${sh("cmd", "notification", "allow_listener", "$PKG/com.amni.drive.media.AmniNotifListener").trim().ifEmpty { "ok" }}")
        }.apply { isDaemon = true }.start()
        System.getenv("CLASSPATH")?.let { cp ->
            Thread {
                while (File(cp).exists()) Thread.sleep(2000L)
                runCatching { local?.close() }
                runCatching { tcp?.close() }
                Thread.sleep(1500L)
                val respawn = sh("sh", "-c", SH).trim()
                log("apk replaced; respawned angel: $respawn")
                val u = sh("dumpsys", "usb")
                val i = u.indexOf("current_accessory={")
                val m = if (i < 0) -1 else u.indexOf("manufacturer=", i)
                if (i >= 0 && m > i && m - i < 70) {
                    Thread.sleep(2000L)
                    log("apk replaced in car; usb relink: ${sh("svc", "usb", "resetUsbGadget")}")
                }
                log("apk replaced; exiting old angel")
                System.exit(0)
            }.apply { isDaemon = true }.start()
        }
        if (local != null) {
            Thread {
                while (true) {
                    val s = runCatching { local.accept() }.getOrNull() ?: continue
                    Thread { serve(s, runCatching { s.peerCredentials.uid }.getOrNull(), uid, s.inputStream, s.outputStream) }.start()
                }
            }.start()
        }
        while (tcp == null) Thread.sleep(3_600_000L)
        while (true) {
            val s = runCatching { tcp.accept() }.getOrNull() ?: continue
            s.tcpNoDelay = true
            Thread { serve(s, peerUid(s), uid, s.getInputStream(), s.getOutputStream()) }.start()
        }
    }
}
