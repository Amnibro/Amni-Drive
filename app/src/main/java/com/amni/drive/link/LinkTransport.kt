package com.amni.drive.link
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
object LinkProto {
const val MAGIC = 0x414D4E49
const val VERSION = 2
const val PORT = 17321
const val VIDEO_PORT = 17322
const val SERVICE_TYPE = "_amni-link._tcp."
const val SERVICE_NAME = "AmniDrive"
const val HELLO: Byte = 1
const val HELLO_ACK: Byte = 2
const val VIDEO_CFG: Byte = 3
const val FRAME: Byte = 4
const val TOUCH: Byte = 5
const val PING: Byte = 6
const val PONG: Byte = 7
const val BYE: Byte = 8
const val TOUCH_DOWN = 0
const val TOUCH_MOVE = 1
const val TOUCH_UP = 2
const val TOUCH_CANCEL = 3
fun write(out: OutputStream, type: Byte, payload: ByteArray = ByteArray(0)) {
com.amni.drive.helium.HeliumCore.linkEncodeFrame(type.toInt() and 0xFF, payload)?.let { out.write(it); out.flush(); return }
val dos = DataOutputStream(out)
dos.writeInt(MAGIC)
dos.writeByte(VERSION)
dos.writeByte(type.toInt())
dos.writeByte(0)
dos.writeInt(payload.size)
if (payload.isNotEmpty()) dos.write(payload)
dos.flush()
}
fun read(inp: InputStream): Pair<Byte, ByteArray>? {
val dis = DataInputStream(inp)
val hdr = ByteArray(11)
try { dis.readFully(hdr) } catch (_: Exception) { return null }
val packed = com.amni.drive.helium.HeliumCore.linkDecodeHdr(hdr)
val type: Byte
val len: Int
if (packed != null) {
if (packed < 0L) return null
type = ((packed ushr 32) and 0xFFL).toByte()
len = (packed and 0xFFFFFFFFL).toInt()
} else {
val h = DataInputStream(ByteArrayInputStream(hdr))
if (h.readInt() != MAGIC || h.readUnsignedByte() != VERSION) return null
type = h.readByte()
h.readByte()
len = h.readInt()
if (len < 0 || len > 8_000_000) return null
}
val payload = ByteArray(len)
if (len > 0) dis.readFully(payload)
return type to payload
}
fun helloPayload(role: String, name: String): ByteArray {
val bos = ByteArrayOutputStream()
val dos = DataOutputStream(bos)
dos.writeUTF(role)
dos.writeUTF(name)
return bos.toByteArray()
}
fun parseHello(p: ByteArray): Pair<String, String> {
val dis = DataInputStream(ByteArrayInputStream(p))
return dis.readUTF() to dis.readUTF()
}
fun videoCfg(w: Int, h: Int, fps: Int, quality: Int): ByteArray {
val bos = ByteArrayOutputStream()
val dos = DataOutputStream(bos)
dos.writeInt(w); dos.writeInt(h); dos.writeInt(fps); dos.writeInt(quality)
return bos.toByteArray()
}
fun parseVideoCfg(p: ByteArray): IntArray {
val dis = DataInputStream(ByteArrayInputStream(p))
return intArrayOf(dis.readInt(), dis.readInt(), dis.readInt(), dis.readInt())
}
fun touchPayload(action: Int, x: Float, y: Float, pointerId: Int = 0): ByteArray {
com.amni.drive.helium.HeliumCore.aaTouchEncode(action, x, y, pointerId)?.let { return it }
val bos = ByteArrayOutputStream()
val dos = DataOutputStream(bos)
dos.writeInt(action); dos.writeFloat(x); dos.writeFloat(y); dos.writeInt(pointerId)
return bos.toByteArray()
}
fun parseTouch(p: ByteArray): FloatArray {
val dis = DataInputStream(ByteArrayInputStream(p))
return floatArrayOf(dis.readInt().toFloat(), dis.readFloat(), dis.readFloat(), dis.readInt().toFloat())
}
}
class LinkDiscovery(context: Context) {
private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
private var reg: NsdManager.RegistrationListener? = null
private var disc: NsdManager.DiscoveryListener? = null
data class Peer(val name: String, val host: String, val port: Int)
fun advertise(onStatus: (String) -> Unit = {}) {
val info = NsdServiceInfo().apply {
serviceName = "${LinkProto.SERVICE_NAME}-${Build.MODEL}".take(40)
serviceType = LinkProto.SERVICE_TYPE
port = LinkProto.PORT
}
val listener = object : NsdManager.RegistrationListener {
override fun onServiceRegistered(s: NsdServiceInfo) { onStatus("NSD · advertising ${s.serviceName}") }
override fun onRegistrationFailed(s: NsdServiceInfo, c: Int) { onStatus("NSD · advertise fail $c") }
override fun onServiceUnregistered(s: NsdServiceInfo) { onStatus("NSD · unregistered") }
override fun onUnregistrationFailed(s: NsdServiceInfo, c: Int) {}
}
reg = listener
try { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) } catch (e: Exception) { onStatus("NSD · ${e.message}") }
}
fun browse(onPeer: (Peer) -> Unit, onStatus: (String) -> Unit = {}) {
val listener = object : NsdManager.DiscoveryListener {
override fun onDiscoveryStarted(r: String) { onStatus("NSD · browsing") }
override fun onServiceFound(service: NsdServiceInfo) {
if (!service.serviceType.contains("amni-link")) return
nsd.resolveService(service, object : NsdManager.ResolveListener {
override fun onResolveFailed(s: NsdServiceInfo, c: Int) { onStatus("NSD · resolve fail $c") }
override fun onServiceResolved(s: NsdServiceInfo) {
val host = s.host?.hostAddress ?: return
onPeer(Peer(s.serviceName, host, s.port))
onStatus("NSD · found ${s.serviceName} @ $host:${s.port}")
}
})
}
override fun onServiceLost(s: NsdServiceInfo) { onStatus("NSD · lost ${s.serviceName}") }
override fun onDiscoveryStopped(r: String) {}
override fun onStartDiscoveryFailed(r: String, c: Int) { onStatus("NSD · browse fail $c") }
override fun onStopDiscoveryFailed(r: String, c: Int) {}
}
disc = listener
try { nsd.discoverServices(LinkProto.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) } catch (e: Exception) { onStatus("NSD · ${e.message}") }
}
fun stop() {
reg?.let { try { nsd.unregisterService(it) } catch (_: Exception) {} }
disc?.let { try { nsd.stopServiceDiscovery(it) } catch (_: Exception) {} }
reg = null; disc = null
}
}
class LinkHost(
private val width: Int = 1920,
private val height: Int = 720,
private val fps: Int = 12,
private val quality: Int = 55
) {
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val running = AtomicBoolean(false)
private val control = AtomicReference<Socket?>(null)
private val video = AtomicReference<Socket?>(null)
private var ctrlServer: ServerSocket? = null
private var videoServer: ServerSocket? = null
private var acceptJob: Job? = null
private var videoAcceptJob: Job? = null
private var pumpJob: Job? = null
private var readJob: Job? = null
private val main = Handler(Looper.getMainLooper())
var status: (String) -> Unit = {}
var onClient: (Boolean) -> Unit = {}
fun start(captureRoot: () -> View?) {
if (!running.compareAndSet(false, true)) return
acceptJob = scope.launch {
try {
ctrlServer = ServerSocket(LinkProto.PORT).also { it.reuseAddress = true }
status("HOST · control :${LinkProto.PORT} · video :${LinkProto.VIDEO_PORT}")
while (isActive && running.get()) {
val s = try { ctrlServer?.accept() } catch (_: Exception) { null } ?: break
control.getAndSet(s)?.closeQuiet()
status("HOST · control ${s.inetAddress.hostAddress}")
onClient(true)
startControlSession(s, captureRoot)
}
} catch (e: Exception) { status("HOST · control error ${e.message}") }
}
videoAcceptJob = scope.launch {
try {
videoServer = ServerSocket(LinkProto.VIDEO_PORT).also { it.reuseAddress = true }
while (isActive && running.get()) {
val s = try { videoServer?.accept() } catch (_: Exception) { null } ?: break
video.getAndSet(s)?.closeQuiet()
status("HOST · video channel ${s.inetAddress.hostAddress}")
}
} catch (_: Exception) {}
}
}
private fun startControlSession(s: Socket, captureRoot: () -> View?) {
readJob?.cancel(); pumpJob?.cancel()
readJob = scope.launch {
try {
LinkProto.write(s.getOutputStream(), LinkProto.HELLO_ACK, LinkProto.helloPayload("HOST", "AmniDrive"))
LinkProto.write(s.getOutputStream(), LinkProto.VIDEO_CFG, LinkProto.videoCfg(width, height, fps, quality))
while (isActive && running.get() && !s.isClosed) {
val msg = LinkProto.read(s.getInputStream()) ?: break
when (msg.first) {
LinkProto.TOUCH -> injectTouch(captureRoot(), msg.second)
LinkProto.PING -> LinkProto.write(s.getOutputStream(), LinkProto.PONG)
LinkProto.BYE -> break
LinkProto.HELLO -> LinkProto.write(s.getOutputStream(), LinkProto.HELLO_ACK, LinkProto.helloPayload("HOST", "AmniDrive"))
else -> {}
}
}
} catch (_: Exception) {
} finally {
s.closeQuiet(); control.compareAndSet(s, null); onClient(false); status("HOST · control gone · waiting")
}
}
pumpJob = scope.launch {
val interval = (1000L / fps.coerceIn(4, 30))
val jpeg = ByteArrayOutputStream(width * height / 4)
while (isActive && running.get() && control.get() === s && !s.isClosed) {
val view = withContext(Dispatchers.Main) { captureRoot() }
if (view != null && view.width > 0 && view.height > 0) {
val bmp = withContext(Dispatchers.Main) { grab(view, width, height) }
if (bmp != null) {
jpeg.reset()
bmp.compress(Bitmap.CompressFormat.JPEG, quality, jpeg)
bmp.recycle()
val bytes = jpeg.toByteArray()
val sink = video.get()?.takeIf { !it.isClosed } ?: s
try { LinkProto.write(sink.getOutputStream(), LinkProto.FRAME, bytes) } catch (_: Exception) {
if (sink !== s) video.set(null)
else break
}
}
}
delay(interval)
}
}
}
private fun grab(view: View, tw: Int, th: Int): Bitmap? {
return try {
val src = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
val c = Canvas(src)
view.draw(c)
val scaled = Bitmap.createScaledBitmap(src, tw, th, true)
if (scaled !== src) src.recycle()
scaled
} catch (_: Exception) { null }
}
private fun injectTouch(view: View?, payload: ByteArray) {
if (view == null) return
val t = LinkProto.parseTouch(payload)
val action = t[0].toInt()
val x = t[1].coerceIn(0f, 1f) * view.width
val y = t[2].coerceIn(0f, 1f) * view.height
val meAction = when (action) {
LinkProto.TOUCH_DOWN -> MotionEvent.ACTION_DOWN
LinkProto.TOUCH_MOVE -> MotionEvent.ACTION_MOVE
LinkProto.TOUCH_UP -> MotionEvent.ACTION_UP
else -> MotionEvent.ACTION_CANCEL
}
val now = SystemClock.uptimeMillis()
main.post {
val ev = MotionEvent.obtain(now, now, meAction, x, y, 0)
view.dispatchTouchEvent(ev)
ev.recycle()
}
}
fun stop() {
running.set(false)
acceptJob?.cancel(); videoAcceptJob?.cancel(); readJob?.cancel(); pumpJob?.cancel()
control.getAndSet(null)?.closeQuiet()
video.getAndSet(null)?.closeQuiet()
try { ctrlServer?.close() } catch (_: Exception) {}
try { videoServer?.close() } catch (_: Exception) {}
ctrlServer = null; videoServer = null
scope.cancel()
status("HOST · stopped")
onClient(false)
}
private fun Socket.closeQuiet() = try { close() } catch (_: Exception) {}
}
class LinkReceiver {
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val running = AtomicBoolean(false)
private val ctrl = AtomicReference<Socket?>(null)
private val video = AtomicReference<Socket?>(null)
private var job: Job? = null
private var videoJob: Job? = null
private var pingJob: Job? = null
var status: (String) -> Unit = {}
var onFrame: (Bitmap) -> Unit = {}
var onVideoSize: (Int, Int) -> Unit = { _, _ -> }
var connected: (Boolean) -> Unit = {}
fun connect(host: String, port: Int = LinkProto.PORT) {
if (!running.compareAndSet(false, true)) return
job = scope.launch {
try {
status("RECV · control $host:$port")
val s = Socket()
s.tcpNoDelay = true
s.connect(InetSocketAddress(host, port), 8000)
ctrl.set(s)
connected(true)
status("RECV · control linked")
LinkProto.write(s.getOutputStream(), LinkProto.HELLO, LinkProto.helloPayload("RECV", android.os.Build.MODEL))
launchVideo(host)
pingJob = launch {
while (isActive && running.get() && !s.isClosed) {
try { LinkProto.write(s.getOutputStream(), LinkProto.PING) } catch (_: Exception) { break }
delay(3000)
}
}
while (isActive && running.get() && !s.isClosed) {
val msg = LinkProto.read(s.getInputStream()) ?: break
when (msg.first) {
LinkProto.FRAME -> decodeFrame(msg.second)
LinkProto.VIDEO_CFG -> {
val cfg = LinkProto.parseVideoCfg(msg.second)
onVideoSize(cfg[0], cfg[1])
status("RECV · video ${cfg[0]}x${cfg[1]} @${cfg[2]}fps")
}
LinkProto.PONG, LinkProto.HELLO_ACK, LinkProto.HELLO -> {}
LinkProto.BYE -> break
else -> {}
}
}
} catch (e: Exception) {
status("RECV · ${e.message ?: "failed"}")
} finally {
ctrl.getAndSet(null)?.closeQuiet()
video.getAndSet(null)?.closeQuiet()
connected(false)
running.set(false)
status("RECV · disconnected")
}
}
}
private fun launchVideo(host: String) {
videoJob = scope.launch {
try {
val vs = Socket()
vs.tcpNoDelay = true
vs.connect(InetSocketAddress(host, LinkProto.VIDEO_PORT), 3000)
video.set(vs)
status("RECV · video channel linked :${LinkProto.VIDEO_PORT}")
while (isActive && running.get() && !vs.isClosed) {
val msg = LinkProto.read(vs.getInputStream()) ?: break
if (msg.first == LinkProto.FRAME) decodeFrame(msg.second)
}
} catch (_: Exception) {
status("RECV · video channel optional (using control for frames)")
}
}
}
private fun decodeFrame(bytes: ByteArray) {
val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
if (bmp != null) onFrame(bmp)
}
fun sendTouch(action: Int, xNorm: Float, yNorm: Float) {
val s = ctrl.get() ?: return
scope.launch {
try { LinkProto.write(s.getOutputStream(), LinkProto.TOUCH, LinkProto.touchPayload(action, xNorm, yNorm)) } catch (_: Exception) {}
}
}
fun stop() {
running.set(false)
pingJob?.cancel(); videoJob?.cancel(); job?.cancel()
ctrl.getAndSet(null)?.closeQuiet()
video.getAndSet(null)?.closeQuiet()
scope.cancel()
connected(false)
status("RECV · stopped")
}
private fun Socket.closeQuiet() = try { close() } catch (_: Exception) {}
}
