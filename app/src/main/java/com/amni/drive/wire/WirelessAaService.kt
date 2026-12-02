package com.amni.drive.wire
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.MacAddress
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
object WirelessAaProto {
    val AA_WIRELESS_UUID: UUID = UUID.fromString("4de17a00-52cb-11e6-bdf4-0800200c9a66")
    const val DEFAULT_TCP_PORT = 5277
    const val MSG_WIFI_START_REQUEST = 1
    const val MSG_WIFI_INFO_REQUEST = 2
    const val MSG_WIFI_INFO_RESPONSE = 3
    const val MSG_WIFI_VERSION_REQUEST = 4
    const val MSG_WIFI_VERSION_RESPONSE = 5
    const val MSG_WIFI_CONNECT_STATUS = 6
    const val MSG_WIFI_START_RESPONSE = 7
    const val SEC_OPEN = 1
    const val SEC_WPA_PERSONAL = 4
    const val SEC_WPA2_PERSONAL = 5
    const val SEC_WPA_WPA2_PERSONAL = 6
    const val SEC_WPA3_PERSONAL = 10
    data class Frame(val msgId: Int, val payload: ByteArray)
    data class WifiStartRequest(val ipAddress: String, val port: Int)
    data class WifiInfoResponse(
        val ssid: String,
        val key: String,
        val bssid: String = "",
        val securityMode: Int = SEC_WPA2_PERSONAL,
        val apType: Int = 0
    )
    data class WifiVersion(val major: Int, val minor: Int)
    fun encodeFrame(msgId: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        com.amni.drive.helium.HeliumCore.waaEncodeFrame(msgId, payload)?.let { return it }
        val len = payload.size
        val out = ByteArray(4 + len)
        out[0] = ((len ushr 8) and 0xFF).toByte()
        out[1] = (len and 0xFF).toByte()
        out[2] = ((msgId ushr 8) and 0xFF).toByte()
        out[3] = (msgId and 0xFF).toByte()
        if (len > 0) System.arraycopy(payload, 0, out, 4, len)
        return out
    }
    fun readFrame(inp: InputStream): Frame? {
        val hdr = readExact(inp, 4) ?: return null
        val packed = com.amni.drive.helium.HeliumCore.waaDecodeHdr(hdr)
        val len = if (packed != null && packed >= 0L) (packed and 0xFFFFL).toInt() else (((hdr[0].toInt() and 0xFF) shl 8) or (hdr[1].toInt() and 0xFF))
        val msgId = if (packed != null && packed >= 0L) ((packed ushr 32) and 0xFFFFL).toInt() else (((hdr[2].toInt() and 0xFF) shl 8) or (hdr[3].toInt() and 0xFF))
        if (len < 0 || len > 65_535) return null
        val body = if (len > 0) (readExact(inp, len) ?: return null) else ByteArray(0)
        return Frame(msgId, body)
    }
    fun writeFrame(out: OutputStream, msgId: Int, payload: ByteArray = ByteArray(0)) {
        val bytes = encodeFrame(msgId, payload)
        synchronized(out) {
            out.write(bytes)
            out.flush()
        }
    }
    fun encodeWifiStartRequest(ip: String, port: Int = DEFAULT_TCP_PORT): ByteArray =
        AaPb.cat(AaPb.str(1, ip), AaPb.u32(2, port))
    fun encodeWifiStartResponse(ip: String, port: Int = DEFAULT_TCP_PORT, status: Int = 0): ByteArray =
        AaPb.cat(AaPb.str(1, ip), AaPb.u32(2, port), AaPb.u32(3, status))
    fun encodeWifiVersionResponse(major: Int = 1, minor: Int = 7, status: Int = 0): ByteArray =
        AaPb.cat(AaPb.u32(1, major), AaPb.u32(2, minor), AaPb.u32(3, status))
    fun encodeWifiConnectStatus(status: Int = 0): ByteArray =
        AaPb.u32(1, status)
    fun parseWifiStartRequest(body: ByteArray): WifiStartRequest {
        var ip = ""
        var port = DEFAULT_TCP_PORT
        val p = intArrayOf(0)
        while (p[0] < body.size) {
            val tag = readVarint(body, p).toInt()
            val f = tag ushr 3
            val w = tag and 7
            when {
                f == 1 && w == 2 -> ip = readString(body, p) ?: break
                f == 2 && w == 0 -> port = readVarint(body, p).toInt().takeIf { it in 1..65535 } ?: DEFAULT_TCP_PORT
                !skipField(body, p, w) -> break
            }
        }
        return WifiStartRequest(ip, port)
    }
    fun parseWifiInfoResponse(body: ByteArray): WifiInfoResponse {
        var ssid = ""
        var key = ""
        var bssid = ""
        var sec = SEC_WPA2_PERSONAL
        var apType = 0
        val p = intArrayOf(0)
        while (p[0] < body.size) {
            val tag = readVarint(body, p).toInt()
            val f = tag ushr 3
            val w = tag and 7
            when {
                f == 1 && w == 2 -> ssid = readString(body, p) ?: break
                f == 2 && w == 2 -> key = readString(body, p) ?: break
                f == 3 && w == 2 -> bssid = readString(body, p) ?: break
                f == 4 && w == 0 -> sec = readVarint(body, p).toInt()
                f == 5 && w == 0 -> apType = readVarint(body, p).toInt()
                !skipField(body, p, w) -> break
            }
        }
        return WifiInfoResponse(ssid, key, bssid, sec, apType)
    }
    fun parseWifiVersion(body: ByteArray): WifiVersion {
        var major = 1
        var minor = 7
        val p = intArrayOf(0)
        while (p[0] < body.size) {
            val tag = readVarint(body, p).toInt()
            val f = tag ushr 3
            val w = tag and 7
            when {
                f == 1 && w == 0 -> major = readVarint(body, p).toInt()
                f == 2 && w == 0 -> minor = readVarint(body, p).toInt()
                !skipField(body, p, w) -> break
            }
        }
        return WifiVersion(major, minor)
    }
    private fun readExact(inp: InputStream, count: Int): ByteArray? {
        val out = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = inp.read(out, off, count - off)
            if (n <= 0) return null
            off += n
        }
        return out
    }
    private fun readVarint(buf: ByteArray, pos: IntArray): Long {
        var i = pos[0]
        var n = 0L
        var shift = 0
        while (i < buf.size) {
            val x = buf[i++].toInt() and 0xFF
            n = n or ((x and 0x7F).toLong() shl shift)
            if (x and 0x80 == 0) break
            shift += 7
        }
        pos[0] = i
        return n
    }
    private fun readString(buf: ByteArray, pos: IntArray): String? {
        val len = readVarint(buf, pos).toInt()
        if (len < 0 || pos[0] + len > buf.size) return null
        val s = String(buf, pos[0], len, Charsets.UTF_8)
        pos[0] += len
        return s
    }
    private fun skipField(buf: ByteArray, pos: IntArray, wire: Int): Boolean {
        when (wire) {
            0 -> readVarint(buf, pos)
            1 -> pos[0] += 8
            2 -> {
                val len = readVarint(buf, pos).toInt()
                if (len < 0 || pos[0] + len > buf.size) return false
                pos[0] += len
            }
            5 -> pos[0] += 4
            else -> return false
        }
        return pos[0] <= buf.size
    }
}
object AaWireRunner {
    data class SessionSummary(
        val aapOk: Boolean,
        val tlsOk: Boolean,
        val postOk: Boolean,
        val rxFrames: Int,
        val notes: String
    )
    fun runSession(
        ctx: Context,
        io: AaByteIo,
        label: String,
        onStatus: (String) -> Unit,
        log: (String) -> Unit
    ): SessionSummary {
        var aapOk = false
        var tlsOk = false
        var postOk = false
        var rxFrames = 0
        var notes = ""
        val seed = ByteArrayOutputStream()
        var repliedVersion = false
        var sslSeed = emptyList<ByteArray>()
        val t0 = System.currentTimeMillis()
        while (io.isAlive() && System.currentTimeMillis() - t0 < 1_200L) {
            val chunk = io.waitDrain(80)
            if (chunk.isEmpty()) continue
            seed.write(chunk)
            val frames = AaAapVersion.scanFrames(seed.toByteArray(), log, "$label-A")
            val req = frames.firstOrNull { it.msgId == AaAapVersion.MSG_VERSION_REQUEST }
            if (req != null && !repliedVersion) {
                val maj = if (req.payload.size >= 2) ((req.payload[0].toInt() and 0xFF) shl 8) or (req.payload[1].toInt() and 0xFF) else 1
                val min = if (req.payload.size >= 4) ((req.payload[2].toInt() and 0xFF) shl 8) or (req.payload[3].toInt() and 0xFF) else 1
                val (rMaj, rMin) = AaAapVersion.cappedVersionReply(maj, min)
                val rsp = AaAapVersion.versionResponse(rMaj, rMin, AaAapVersion.STATUS_OK)
                io.write(rsp)
                repliedVersion = true
                aapOk = true
                log("$label TX VersionResponse hu=$maj.$min reply=$rMaj.$rMin ${rsp.size}B")
                seed.reset()
            }
            val ssl = AaAapVersion.sslBodiesOf(frames)
            if (ssl.isNotEmpty()) {
                sslSeed = ssl
                if (repliedVersion) break
            }
            if (repliedVersion && System.currentTimeMillis() - t0 > 900L) break
        }
        onStatus("$label · AAP version")
        runCatching {
            if (repliedVersion) {
                if (sslSeed.isEmpty()) {
                    val wait = ByteArrayOutputStream()
                    val tw = System.currentTimeMillis()
                    while (io.isAlive() && System.currentTimeMillis() - tw < 2_500L) {
                        val c = io.waitDrain(80)
                        if (c.isNotEmpty()) wait.write(c)
                        val fr = AaAapVersion.scanFrames(wait.toByteArray(), log, "$label-AAP")
                        sslSeed = AaAapVersion.sslBodiesOf(fr)
                        if (sslSeed.isNotEmpty()) break
                    }
                }
                aapOk = true
            } else {
                val neg = AaAapVersion.negotiateBulk(io, log, 12_000L, seed.toByteArray())
                aapOk = neg.ok
                if (sslSeed.isEmpty()) sslSeed = neg.sslBodies
            }
        }.onFailure { log("$label AAP negotiate error: ${it.message}") }
        onStatus("$label · TLS")
        var ssl: AoaSslSession? = null
        runCatching {
            ssl = AoaSslSession.fromBulk(ctx, io, log)
            tlsOk = ssl!!.handshakeFramedBulk(io, 12_000L, sslSeed)
            log("$label TLS ok=$tlsOk aap=$aapOk")
        }.onFailure { log("$label TLS error: ${it.message}") }
        if (tlsOk && ssl != null) {
            onStatus("$label · Amni-Drive Live")
            runCatching {
                val post = AaPostTls.runLiveSession(io, ssl!!, log, 3_600_000L) { spec ->
                    val eng = AmniProjectionEngine(
                        context = ctx.applicationContext,
                        width = spec.width,
                        height = spec.height,
                        dpi = spec.dpi,
                        fps = spec.fps,
                        widthMargin = spec.widthMargin,
                        heightMargin = spec.heightMargin
                    )
                    eng.onLog = { log("$label proj $it") }
                    ProjectionHostService.active = eng
                    eng
                }
                postOk = post.discovery || post.rxFrames > 0
                rxFrames = post.rxFrames
                notes = post.notes
                if (ProjectionHostService.active != null) ProjectionHostService.active = null
                log("$label session end discovery=${post.discovery} videoCh=${post.videoChannel} rx=$rxFrames notes=$notes")
            }.onFailure {
                if (ProjectionHostService.active != null) ProjectionHostService.active = null
                log("$label post-TLS error: ${it.message}")
            }
        }
        return SessionSummary(aapOk, tlsOk, postOk, rxFrames, notes)
    }
}
class WirelessAaService : Service() {
    data class WirelessState(
        val running: Boolean = false,
        val phase: String = "Stopped",
        val peer: String = "",
        val ssid: String = "",
        val lastLog: String = ""
    )
    private val running = AtomicBoolean(false)
    private val sessionActive = AtomicBoolean(false)
    private val activeIo = AtomicReference<TcpAaIo?>(null)
    private val rfcommServer = AtomicReference<BluetoothServerSocket?>(null)
    private val tcpServer = AtomicReference<ServerSocket?>(null)
    private val wifiCallback = AtomicReference<ConnectivityManager.NetworkCallback?>(null)
    private val boundNetwork = AtomicReference<Network?>(null)
    private var rfcommThread: Thread? = null
    private var tcpAcceptThread: Thread? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        if (Build.VERSION.SDK_INT >= 34) {
            val t = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                (if (com.amni.drive.map.LocationTracker.hasLocationPermission(this)) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
            startForeground(NOTIF_ID, buildNotif("Wireless AA ready (:5277 + BT)"), t)
        } else {
            startForeground(NOTIF_ID, buildNotif("Wireless AA ready (:5277 + BT)"))
        }
        running.set(true)
        updateState("Listening (BT RFCOMM + TCP :5277)")
        startRfcommListener()
        startTcpServerListener()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CONNECT_TCP -> {
                val host = intent.getStringExtra(EXTRA_HOST)?.trim().orEmpty()
                val port = intent.getIntExtra(EXTRA_PORT, WirelessAaProto.DEFAULT_TCP_PORT)
                if (host.isNotEmpty()) {
                    Thread({ connectTcpAndRun(host, port, boundNetwork.get()) }, "waa-direct-tcp").also {
                        it.isDaemon = true
                        it.start()
                    }
                }
            }
            else -> {
                if (rfcommThread == null || rfcommThread?.isAlive != true) startRfcommListener()
                if (tcpAcceptThread == null || tcpAcceptThread?.isAlive != true) startTcpServerListener()
            }
        }
        return START_STICKY
    }
    override fun onDestroy() {
        running.set(false)
        runCatching { activeIo.getAndSet(null)?.close() }
        runCatching { rfcommServer.getAndSet(null)?.close() }
        runCatching { tcpServer.getAndSet(null)?.close() }
        releaseWifiNetwork()
        rfcommThread?.interrupt()
        tcpAcceptThread?.interrupt()
        _state.value = WirelessState(running = false, phase = "Stopped")
        super.onDestroy()
    }
    @SuppressLint("MissingPermission")
    private fun startRfcommListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            log("BT RFCOMM skipped (BLUETOOTH_CONNECT not granted yet — TCP :5277 still active)")
            return
        }
        rfcommThread = Thread({
            val btMgr = getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter? = btMgr?.adapter
            if (adapter == null || !adapter.isEnabled) {
                log("Bluetooth adapter off — waiting on TCP :5277")
                return@Thread
            }
            while (running.get()) {
                var srv: BluetoothServerSocket? = null
                try {
                    srv = adapter.listenUsingRfcommWithServiceRecord("Android Auto", WirelessAaProto.AA_WIRELESS_UUID)
                    rfcommServer.set(srv)
                    log("RFCOMM listening on AA Wireless UUID")
                    val sock = srv.accept()
                    runCatching { srv.close() }
                    rfcommServer.set(null)
                    if (sock != null && running.get()) {
                        handleRfcommClient(sock)
                    }
                } catch (e: Exception) {
                    runCatching { srv?.close() }
                    rfcommServer.set(null)
                    if (!running.get()) break
                    log("RFCOMM listen err: ${e.message}")
                    try { Thread.sleep(3_000L) } catch (_: InterruptedException) { break }
                }
            }
        }, "waa-rfcomm").also {
            it.isDaemon = true
            it.start()
        }
    }
    private fun handleRfcommClient(sock: BluetoothSocket) {
        val peerName = runCatching { sock.remoteDevice?.address ?: "car-bt" }.getOrDefault("car-bt")
        updateState("BT connected ($peerName)", peer = peerName)
        log("RFCOMM peer connected: $peerName")
        try {
            val inp = sock.inputStream
            val out = sock.outputStream
            var targetIp = ""
            var targetPort = WirelessAaProto.DEFAULT_TCP_PORT
            WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_INFO_REQUEST)
            log("RFCOMM TX WifiInfoRequest")
            val deadline = System.currentTimeMillis() + 25_000L
            while (running.get() && System.currentTimeMillis() < deadline) {
                val frame = WirelessAaProto.readFrame(inp) ?: break
                log("RFCOMM RX msg=${frame.msgId} len=${frame.payload.size}")
                when (frame.msgId) {
                    WirelessAaProto.MSG_WIFI_VERSION_REQUEST -> {
                        val ver = WirelessAaProto.parseWifiVersion(frame.payload)
                        WirelessAaProto.writeFrame(
                            out,
                            WirelessAaProto.MSG_WIFI_VERSION_RESPONSE,
                            WirelessAaProto.encodeWifiVersionResponse(ver.major, ver.minor, 0)
                        )
                        log("RFCOMM TX WifiVersionResponse ${ver.major}.${ver.minor}")
                    }
                    WirelessAaProto.MSG_WIFI_START_REQUEST -> {
                        val req = WirelessAaProto.parseWifiStartRequest(frame.payload)
                        targetIp = req.ipAddress
                        targetPort = req.port
                        val localIp = findLocalWifiIpv4()
                        WirelessAaProto.writeFrame(
                            out,
                            WirelessAaProto.MSG_WIFI_START_RESPONSE,
                            WirelessAaProto.encodeWifiStartResponse(localIp.ifEmpty { targetIp }, targetPort, 0)
                        )
                        log("RFCOMM RX WifiStartRequest ip=$targetIp port=$targetPort")
                        if (targetIp.isNotEmpty() && boundNetwork.get() != null) {
                            launchTcpClient(targetIp, targetPort, boundNetwork.get())
                        }
                    }
                    WirelessAaProto.MSG_WIFI_INFO_RESPONSE -> {
                        val info = WirelessAaProto.parseWifiInfoResponse(frame.payload)
                        log("RFCOMM RX WifiInfoResponse ssid=${info.ssid} sec=${info.securityMode} bssid=${info.bssid}")
                        updateState("Joining car Wi-Fi: ${info.ssid}", peer = peerName, ssid = info.ssid)
                        val net = joinCarWifi(info)
                        val status = if (net != null) 0 else -1
                        WirelessAaProto.writeFrame(out, WirelessAaProto.MSG_WIFI_CONNECT_STATUS, WirelessAaProto.encodeWifiConnectStatus(status))
                        log("RFCOMM TX WifiConnectStatus=$status")
                        if (net != null) {
                            val localIp = findLocalWifiIpv4()
                            if (localIp.isNotEmpty()) {
                                WirelessAaProto.writeFrame(
                                    out,
                                    WirelessAaProto.MSG_WIFI_START_REQUEST,
                                    WirelessAaProto.encodeWifiStartRequest(localIp, WirelessAaProto.DEFAULT_TCP_PORT)
                                )
                                log("RFCOMM TX WifiStartRequest phoneIp=$localIp:5277")
                            }
                            if (targetIp.isNotEmpty()) {
                                launchTcpClient(targetIp, targetPort, net)
                            }
                            break
                        }
                    }
                    WirelessAaProto.MSG_WIFI_START_RESPONSE -> {
                        val req = WirelessAaProto.parseWifiStartRequest(frame.payload)
                        if (req.ipAddress.isNotEmpty()) {
                            launchTcpClient(req.ipAddress, req.port, boundNetwork.get())
                        }
                    }
                }
            }
        } catch (e: Exception) {
            log("RFCOMM session err: ${e.message}")
        } finally {
            runCatching { sock.close() }
        }
    }
    private fun joinCarWifi(info: WirelessAaProto.WifiInfoResponse): Network? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || info.ssid.isBlank()) return null
        releaseWifiNetwork()
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val builder = WifiNetworkSpecifier.Builder().setSsid(info.ssid)
        if (info.key.isNotEmpty()) {
            if (info.securityMode == WirelessAaProto.SEC_WPA3_PERSONAL) {
                builder.setWpa3Passphrase(info.key)
            } else {
                builder.setWpa2Passphrase(info.key)
            }
        }
        if (info.bssid.isNotBlank()) {
            runCatching { builder.setBssid(MacAddress.fromString(info.bssid)) }
        }
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(builder.build())
            .build()
        val latch = CountDownLatch(1)
        val result = AtomicReference<Network?>(null)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                result.set(network)
                boundNetwork.set(network)
                latch.countDown()
            }
            override fun onUnavailable() {
                latch.countDown()
            }
            override fun onLost(network: Network) {
                if (boundNetwork.compareAndSet(network, null)) {
                    log("Car Wi-Fi AP lost")
                }
            }
        }
        wifiCallback.set(cb)
        return try {
            cm.requestNetwork(req, cb)
            latch.await(15, TimeUnit.SECONDS)
            result.get()
        } catch (e: Exception) {
            log("WifiNetworkSpecifier join err: ${e.message}")
            null
        }
    }
    private fun releaseWifiNetwork() {
        val cb = wifiCallback.getAndSet(null) ?: return
        boundNetwork.set(null)
        runCatching {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(cb)
        }
    }
    private fun startTcpServerListener() {
        tcpAcceptThread = Thread({
            while (running.get()) {
                var srv: ServerSocket? = null
                try {
                    srv = ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(WirelessAaProto.DEFAULT_TCP_PORT))
                    }
                    tcpServer.set(srv)
                    log("Wireless AA TCP server listening on :${WirelessAaProto.DEFAULT_TCP_PORT}")
                    while (running.get() && !srv.isClosed) {
                        val sock = srv.accept()
                        val remote = sock.remoteSocketAddress?.toString().orEmpty()
                        log("Wireless AA TCP inbound from $remote")
                        if (!sessionActive.get()) {
                            Thread({ runTcpSession(sock, "WAA-IN($remote)") }, "waa-session-in").also {
                                it.isDaemon = true
                                it.start()
                            }
                        } else {
                            log("Wireless AA already active — closing duplicate inbound $remote")
                            runCatching { sock.close() }
                        }
                    }
                } catch (e: Exception) {
                    if (!running.get()) break
                    log("TCP :5277 server err: ${e.message}")
                    try { Thread.sleep(2_000L) } catch (_: InterruptedException) { break }
                } finally {
                    runCatching { srv?.close() }
                    tcpServer.set(null)
                }
            }
        }, "waa-tcp-accept").also {
            it.isDaemon = true
            it.start()
        }
    }
    private fun launchTcpClient(host: String, port: Int, net: Network?) {
        Thread({ connectTcpAndRun(host, port, net) }, "waa-tcp-client").also {
            it.isDaemon = true
            it.start()
        }
    }
    private fun connectTcpAndRun(host: String, port: Int, net: Network?) {
        if (sessionActive.get()) return
        updateState("Connecting TCP $host:$port…", peer = "$host:$port")
        log("Wireless AA TCP connect -> $host:$port (boundNet=${net != null})")
        var sock: Socket? = null
        try {
            sock = net?.socketFactory?.createSocket() ?: Socket()
            sock.connect(InetSocketAddress(host, port), 8_000)
            runTcpSession(sock, "WAA-OUT($host:$port)")
        } catch (e: Exception) {
            runCatching { sock?.close() }
            log("TCP connect $host:$port failed: ${e.message}")
            updateState("Connect failed: ${e.message}")
        }
    }
    private fun runTcpSession(sock: Socket, tag: String) {
        if (!sessionActive.compareAndSet(false, true)) {
            runCatching { sock.close() }
            return
        }
        val io = TcpAaIo(sock) { log(it) }
        activeIo.set(io)
        try {
            val summary = AaWireRunner.runSession(
                ctx = this,
                io = io,
                label = tag,
                onStatus = { st ->
                    updateState(st, peer = tag)
                    updateNotif(st)
                },
                log = { log(it) }
            )
            updateState("Session ended (rx=${summary.rxFrames}) · listening", peer = "")
            updateNotif("Wireless AA listening (:5277 + BT)")
        } finally {
            activeIo.compareAndSet(io, null)
            io.close()
            sessionActive.set(false)
        }
    }
    private fun findLocalWifiIpv4(): String = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && (it.name.startsWith("wlan") || it.name.startsWith("ap") || it.name.startsWith("p2p")) }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress.orEmpty()
    }.getOrDefault("")
    private fun log(msg: String) {
        Log.i(TAG, msg)
        _state.value = _state.value.copy(lastLog = msg)
    }
    private fun updateState(phase: String, peer: String = _state.value.peer, ssid: String = _state.value.ssid) {
        _state.value = _state.value.copy(running = running.get(), phase = phase, peer = peer, ssid = ssid)
    }
    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Amni Wire Wireless AA", NotificationManager.IMPORTANCE_LOW))
    }
    private fun buildNotif(text: String): Notification {
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL)
        else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setContentTitle("Amni-Drive Wireless AA")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .build()
    }
    private fun updateNotif(text: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_ID, buildNotif(text))
        }
    }
    companion object {
        const val TAG = "Amni.WirelessAA"
        const val CHANNEL = "amni_wire_wireless"
        const val NOTIF_ID = 7735
        const val ACTION_START = "com.amni.drive.wire.WAA_START"
        const val ACTION_STOP = "com.amni.drive.wire.WAA_STOP"
        const val ACTION_CONNECT_TCP = "com.amni.drive.wire.WAA_CONNECT_TCP"
        const val EXTRA_HOST = "host"
        const val EXTRA_PORT = "port"
        private val _state = MutableStateFlow(WirelessState())
        val state: StateFlow<WirelessState> = _state
        fun start(ctx: Context) {
            val i = Intent(ctx, WirelessAaService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }
        fun stop(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, WirelessAaService::class.java).setAction(ACTION_STOP)) }
        }
        fun connectTcp(ctx: Context, host: String, port: Int = WirelessAaProto.DEFAULT_TCP_PORT) {
            val i = Intent(ctx, WirelessAaService::class.java).apply {
                action = ACTION_CONNECT_TCP
                putExtra(EXTRA_HOST, host)
                putExtra(EXTRA_PORT, port)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }
    }
}
