package com.amni.drive.wire
import android.app.Activity
import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Log
import com.amni.drive.config.ConfigStore
import com.amni.drive.config.DriveConfig
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
class AoaBulkIo(
pfd: ParcelFileDescriptor,
private val log: (String) -> Unit
) : AaByteIo {
private val fis = FileInputStream(pfd.fileDescriptor)
private val fos = FileOutputStream(pfd.fileDescriptor)
private val lock = Object()
private val acc = ByteArrayOutputStream()
private val running = AtomicBoolean(true)
private val thread = Thread({
val tmp = ByteArray(16_384)
var rxCount = 0
while (running.get()) {
val n = try { fis.read(tmp) } catch (e: Exception) {
log("BULK RX err ${e.message}")
break
}
if (n < 0) {
log("BULK RX EOF")
break
}
if (n == 0) continue
synchronized(lock) {
acc.write(tmp, 0, n)
lock.notifyAll()
}
if (rxCount < 4) {
rxCount++
log("BULK RX #$rxCount $n head=${AaAapVersion.hexHead(tmp, n.coerceAtMost(24))}")
}
}
running.set(false)
synchronized(lock) { lock.notifyAll() }
}, "aoa-bulk-rx").also {
it.isDaemon = true
it.start()
}
override fun write(bytes: ByteArray) {
synchronized(fos) {
fos.write(bytes)
fos.flush()
}
}
override fun waitDrain(timeoutMs: Long): ByteArray {
val t0 = System.currentTimeMillis()
synchronized(lock) {
while (acc.size() == 0 && running.get() && System.currentTimeMillis() - t0 < timeoutMs) {
try { lock.wait(40) } catch (_: InterruptedException) { break }
}
if (acc.size() == 0) return ByteArray(0)
val out = acc.toByteArray()
acc.reset()
return out
}
}
fun peekSize(): Int = synchronized(lock) { acc.size() }
override fun isAlive(): Boolean = running.get() && thread.isAlive
override fun close() {
running.set(false)
try { fis.close() } catch (_: Exception) {}
try { fos.close() } catch (_: Exception) {}
thread.interrupt()
}
}
interface AaByteIo {
    fun write(bytes: ByteArray)
    fun waitDrain(timeoutMs: Long): ByteArray
    fun isAlive(): Boolean
    fun close()
}
class TcpAaIo(
    private val socket: Socket,
    private val log: (String) -> Unit
) : AaByteIo {
    private val inp: InputStream
    private val out: OutputStream
    private val lock = Object()
    private val acc = ByteArrayOutputStream()
    private val running = AtomicBoolean(true)
    private val thread: Thread
    init {
        runCatching {
            socket.tcpNoDelay = true
            socket.keepAlive = true
            socket.receiveBufferSize = 65_536
            socket.sendBufferSize = 65_536
        }
        inp = socket.getInputStream()
        out = socket.getOutputStream()
        thread = Thread({
            val tmp = ByteArray(16_384)
            var rxCount = 0
            while (running.get()) {
                val n = try {
                    inp.read(tmp)
                } catch (e: Exception) {
                    if (running.get()) log("TCP RX err ${e.message}")
                    break
                }
                if (n < 0) {
                    log("TCP RX EOF")
                    break
                }
                if (n == 0) continue
                synchronized(lock) {
                    acc.write(tmp, 0, n)
                    lock.notifyAll()
                }
                if (rxCount < 4) {
                    rxCount++
                    log("TCP RX #$rxCount $n head=${AaAapVersion.hexHead(tmp, n.coerceAtMost(24))}")
                }
            }
            running.set(false)
            synchronized(lock) { lock.notifyAll() }
        }, "waa-tcp-rx").also {
            it.isDaemon = true
            it.start()
        }
    }
    override fun write(bytes: ByteArray) {
        synchronized(out) {
            out.write(bytes)
            out.flush()
        }
    }
    override fun waitDrain(timeoutMs: Long): ByteArray {
        val t0 = System.currentTimeMillis()
        synchronized(lock) {
            while (acc.size() == 0 && running.get() && System.currentTimeMillis() - t0 < timeoutMs) {
                try {
                    lock.wait(40)
                } catch (_: InterruptedException) {
                    break
                }
            }
            if (acc.size() == 0) return ByteArray(0)
            val data = acc.toByteArray()
            acc.reset()
            return data
        }
    }
    override fun isAlive(): Boolean = running.get() && thread.isAlive && !socket.isClosed
    override fun close() {
        running.set(false)
        runCatching { inp.close() }
        runCatching { out.close() }
        runCatching { socket.close() }
        thread.interrupt()
        synchronized(lock) { lock.notifyAll() }
    }
}
class AoaAttachActivity : Activity() {
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
val acc = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)
else @Suppress("DEPRECATION") intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY)
val projecting = CarLink.projecting
Log.i(AoaProbeService.TAG, "AoaAttachActivity projecting=$projecting accessory=$acc")
AaSessionWatchService.tick(this)
AoaProbeService.onAttach(this, acc)
finish()
}
}
object CarLink {
    const val CONNECTION_TYPE_NOT_CONNECTED = 0
    const val CONNECTION_TYPE_NATIVE = 1
    const val CONNECTION_TYPE_PROJECTION = 2
    private val typeFlow = MutableStateFlow(CONNECTION_TYPE_NOT_CONNECTED)
    val type: StateFlow<Int> = typeFlow
    val projecting: Boolean get() = typeFlow.value == CONNECTION_TYPE_PROJECTION || CarSession.live.value
    val connected: Boolean get() = typeFlow.value != CONNECTION_TYPE_NOT_CONNECTED || CarSession.live.value
    private var started = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        val uiMode = runCatching { (app.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType }.getOrNull()
        if (uiMode == Configuration.UI_MODE_TYPE_CAR) typeFlow.value = CONNECTION_TYPE_NATIVE
        scope.launch {
            CarSession.live.collect { live ->
                typeFlow.value = if (live) CONNECTION_TYPE_PROJECTION else {
                    val m = runCatching { (app.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType }.getOrNull()
                    if (m == Configuration.UI_MODE_TYPE_CAR) CONNECTION_TYPE_NATIVE else CONNECTION_TYPE_NOT_CONNECTED
                }
            }
        }
    }
}
