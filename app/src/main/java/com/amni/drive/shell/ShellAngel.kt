package com.amni.drive.shell
import android.net.LocalServerSocket
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
object ShellAngel {
    const val PKG = "com.amni.drive"
    const val NAME = "amni-drive-shell"
    const val PORT = 37717
    const val START = 1
    const val TOUCH = 2
    const val KEY = 3
    const val STOP = 4
    const val SH = "CLASSPATH=\$(pm path $PKG|head -1|cut -d: -f2) setsid app_process / com.amni.drive.shell.ShellAngel </dev/null >/dev/null 2>&1 &"
    const val COMMAND = "adb shell '$SH'"
    private val inject by lazy { runCatching { Class.forName("android.hardware.input.InputManagerGlobal").let { c -> c.getMethod("getInstance").invoke(null) to c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType) } }.getOrElse { Class.forName("android.hardware.input.InputManager").let { c -> c.getMethod("getInstance").invoke(null) to c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType) } } }
    private val setDisplay by lazy { InputEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType) }
    private fun send(ev: InputEvent, display: Int) { runCatching { setDisplay.invoke(ev, display); inject.second.invoke(inject.first, ev, 0) }.onFailure { System.err.println("inject failed: $it") } }
    private fun sh(vararg cmd: String): String = runCatching { ProcessBuilder(*cmd).redirectErrorStream(true).start().let { p -> p.inputStream.bufferedReader().readText().also { p.waitFor() } } }.getOrElse { it.toString() }
    private fun appUid(): Int? = Regex("uid:(\\d+)").find(sh("cmd", "package", "list", "packages", "-U", PKG))?.groupValues?.get(1)?.toIntOrNull()
    private fun peerUid(s: Socket): Int? = listOf("/proc/net/tcp6", "/proc/net/tcp").firstNotNullOfOrNull { f -> runCatching { File(f).readLines() }.getOrDefault(emptyList()).drop(1).map { it.trim().split(Regex("\\s+")) }.firstOrNull { c -> c.size > 7 && c[1].substringAfterLast(':').toInt(16) == s.port && c[2].substringAfterLast(':').toInt(16) == PORT }?.get(7)?.toIntOrNull() }
    private fun serve(s: Closeable, peer: Int?, uid: Int, ins: InputStream, outs: OutputStream) {
        if (peer != uid) { System.err.println("refused peer uid $peer"); s.close(); return }
        val i = DataInputStream(ins.buffered())
        val o = DataOutputStream(outs)
        var down = 0L
        runCatching {
            while (true) when (i.readInt()) {
                START -> { val display = i.readInt(); val comp = i.readUTF(); val fresh = i.readBoolean(); val out = sh(*(listOf("am", "start", "--display", "$display", "--windowingMode", "1", "-n", comp, "-f", "0x10000000") + (if (fresh) listOf("-S") else emptyList())).toTypedArray()); synchronized(o) { o.writeUTF(out.takeLast(300)); o.flush() } }
                TOUCH -> { val display = i.readInt(); val action = i.readInt(); val x = i.readFloat(); val y = i.readFloat(); val now = SystemClock.uptimeMillis(); if (action == MotionEvent.ACTION_DOWN) down = now; MotionEvent.obtain(down, now, action, x, y, 0).let { ev -> ev.source = InputDevice.SOURCE_TOUCHSCREEN; send(ev, display); ev.recycle() } }
                KEY -> { val display = i.readInt(); val code = i.readInt(); val action = i.readInt(); val now = SystemClock.uptimeMillis(); send(KeyEvent(now, now, action, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD), display) }
                STOP -> sh("am", "force-stop", i.readUTF())
            }
        }
        runCatching { s.close() }
    }
    @JvmStatic
    fun main(args: Array<String>) {
        val uid = args.firstOrNull()?.toIntOrNull() ?: appUid() ?: return System.err.println("usage: ShellAngel [uid]")
        val local = runCatching { LocalServerSocket(NAME) }.getOrNull()
        val tcp = runCatching { ServerSocket(PORT, 7, InetAddress.getLoopbackAddress()) }.getOrNull()
        if (local == null && tcp == null) return System.err.println("angel already up")
        println("amni-drive shell angel up on @$NAME and 127.0.0.1:$PORT for uid $uid")
        local?.let { l -> Thread { while (true) runCatching { l.accept() }.getOrNull()?.let { s -> Thread { serve(s, runCatching { s.peerCredentials.uid }.getOrNull(), uid, s.inputStream, s.outputStream) }.start() } }.start() }
        while (tcp == null) Thread.sleep(3_600_000L)
        while (true) runCatching { tcp.accept() }.getOrNull()?.let { s -> s.tcpNoDelay = true; Thread { serve(s, peerUid(s), uid, s.getInputStream(), s.getOutputStream()) }.start() }
    }
}
