package com.amni.drive.shell
import android.content.ComponentName
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Process
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.Method
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
object ShellAngel {
    const val NAME = "amni-drive-shell"
    const val PORT = 37717
    val LOOPBACKS = arrayOf("127.0.0.1", "::1")
    const val PKG = "com.amni.drive"
    const val VERSION = 6
    const val START = 1
    const val TOUCH = 2
    const val KEY = 3
    const val STOP = 4
    const val KEEP = 5
    const val HELLO = 6
    const val TASKS = 7
    const val DISPLAY = 8
    const val RELINK = 9
    const val SH = "(CLASSPATH=\$(pm path com.amni.drive|head -1|cut -d: -f2) nohup setsid app_process / com.amni.drive.shell.ShellAngel </dev/null >/dev/null 2>&1 &); sleep 1"
    const val COMMAND = "adb shell '$SH'"
    private val inject: Pair<Any, Method> by lazy {
        runCatching {
            val c = Class.forName("android.hardware.input.InputManagerGlobal")
            c.getMethod("getInstance").invoke(null)!! to c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        }.getOrElse {
            val c = Class.forName("android.hardware.input.InputManager")
            c.getMethod("getInstance").invoke(null)!! to c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        }
    }
    private val setDisplay: Method by lazy { InputEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType) }
    private val keep = HashMap<String, Int>()
    @Volatile private var keeperUp = false
    private val atm: Any? by lazy { runCatching { Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null) }.getOrNull() }
    private fun send(ev: InputEvent, display: Int) {
        runCatching {
            setDisplay.invoke(ev, display)
            inject.second.invoke(inject.first, ev, 0)
        }.onFailure { log("inject failed: $it") }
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
    private fun serve(s: Closeable, peer: Int?, uid: Int, ins: InputStream, outs: OutputStream) {
        if (peer == null || peer != uid) {
            log("refused peer uid $peer")
            s.close()
            return
        }
        val din = DataInputStream(BufferedInputStream(ins, 8192))
        val dout = DataOutputStream(outs)
        var downAt = 0L
        runCatching {
            while (true) {
                when (din.readInt()) {
                    START -> {
                        val disp = din.readInt()
                        val comp = din.readUTF()
                        din.readBoolean()
                        val res = sh("am", "start", "--display", disp.toString(), "--windowingMode", "1", "-n", comp, "-f", "0x10000000")
                        log("start $comp on $disp: ${res.trim().takeLast(160)}")
                        synchronized(dout) { dout.writeUTF(res.takeLast(300)); dout.flush() }
                    }
                    TOUCH -> {
                        val disp = din.readInt()
                        val act = din.readInt()
                        val x = din.readFloat()
                        val y = din.readFloat()
                        val now = SystemClock.uptimeMillis()
                        if (act == MotionEvent.ACTION_DOWN) downAt = now
                        val ev = MotionEvent.obtain(downAt, now, act, x, y, 0)
                        ev.source = InputDevice.SOURCE_TOUCHSCREEN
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
                }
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
    @JvmStatic fun main(args: Array<String>) {
        val uid = args.firstOrNull()?.toIntOrNull() ?: appUid() ?: run { log("usage: ShellAngel [uid]"); return }
        val local = runCatching { LocalServerSocket(NAME) }.getOrNull()
        val tcp = runCatching { ServerSocket(PORT, 7, InetAddress.getByName(LOOPBACKS[0])) }.recoverCatching { ServerSocket(PORT, 7, InetAddress.getLoopbackAddress()) }.getOrNull()
        if (local == null && tcp == null) { log("angel already up"); return }
        runCatching { File("/data/local/tmp/amni_angel.pid").writeText(Process.myPid().toString()) }
        println("amni-drive shell angel up on @$NAME and 127.0.0.1:$PORT for uid $uid")
        keeper()
        val op = sh("appops", "set", PKG, "PROJECT_MEDIA", "allow").trim().ifEmpty { "allowed" }
        log("media projection op: $op")
        System.getenv("CLASSPATH")?.let { cp ->
            Thread {
                while (File(cp).exists()) Thread.sleep(2000L)
                val u = sh("dumpsys", "usb")
                val i = u.indexOf("current_accessory={")
                val m = if (i < 0) -1 else u.indexOf("manufacturer=", i)
                if (i >= 0 && m > i && m - i < 60) {
                    Thread.sleep(3000L)
                    log("apk replaced in car; usb relink: ${sh("svc", "usb", "resetUsbGadget")}")
                }
                log("apk replaced; exiting")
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
