package com.amni.drive.shell
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.amni.drive.helium.HeliumCore
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarMirror
import com.amni.drive.wire.CarBluetooth
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Collections
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
object SelfAdb {
    const val ACTION_CODE = "com.amni.drive.SELF_ADB_CODE"
    const val KEY_CODE = "code"
    private const val CHANNEL = "amni_helper"
    private const val NOTE_ID = 7717
    private const val TAG = "Amni.SelfAdb"
    private const val TLS_PAIR = "_adb-tls-pairing._tcp"
    private const val TLS_CONN = "_adb-tls-connect._tcp"
    private const val TCP_CONN = "_adb._tcp"
    enum class State { UNPAIRED, PAIRING, PAIRED, CONNECTING, RUNNING, FAILED }
    val state = MutableStateFlow(State.UNPAIRED)
    val detail = MutableStateFlow("")
    private val scope = CoroutineScope(Dispatchers.IO)
    private val nsdExec = Executors.newCachedThreadPool()
    private val lock = Mutex()
    private var pairStop: (() -> Unit)? = null
    @Volatile private var pairHost: String? = null
    @Volatile private var pairPort = -1
    private var retry: Job? = null
    private class Manager(private val key: PrivateKey, private val cert: Certificate) : AbsAdbConnectionManager() {
        init {
            setApi(Build.VERSION.SDK_INT)
            setTimeout(8L, TimeUnit.SECONDS)
        }
        override fun getPrivateKey(): PrivateKey = key
        override fun getCertificate(): Certificate = cert
        override fun getDeviceName(): String = "Amni-Drive"
    }
    private fun dir(ctx: Context): File = File(ctx.noBackupFilesDir, "selfadb").apply { mkdirs() }
    fun paired(ctx: Context): Boolean = File(dir(ctx), "paired").exists()
    fun wssGranted(ctx: Context): Boolean = ContextCompat.checkSelfPermission(ctx, "android.permission.WRITE_SECURE_SETTINGS") == 0
    fun wirelessSettingOn(ctx: Context): Boolean = runCatching { Settings.Global.getInt(ctx.contentResolver, "adb_wifi_enabled") != 0 }.getOrDefault(false)
    @Suppress("DEPRECATION")
    private fun wifiNetworks(ctx: Context): List<Network> = runCatching {
        val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching emptyList()
        cm.allNetworks.filter { n ->
            val nc = cm.getNetworkCapabilities(n)
            nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    }.getOrDefault(emptyList())
    @Suppress("DEPRECATION")
    fun wifiConnected(ctx: Context): Boolean = runCatching {
        val app = ctx.applicationContext
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val anyWifi = wifiNetworks(app).isNotEmpty()
        val activeWifi = cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val wm = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val mgrOn = wm != null && wm.isWifiEnabled && runCatching { wm.connectionInfo?.networkId != -1 }.getOrDefault(false)
        HeliumCore.adbWifiAvailable(anyWifi, activeWifi, mgrOn)
    }.getOrDefault(false)
    private fun localIpsCsv(): String = runCatching {
        Collections.list(NetworkInterface.getNetworkInterfaces()).flatMap { Collections.list(it.inetAddresses) }.mapNotNull { it.hostAddress }.joinToString(",")
    }.getOrDefault("127.0.0.1,::1")
    private fun connectHosts(host: String): List<String> =
        listOf("127.0.0.1", "::1", host.substringBefore('%')).filter { it.isNotBlank() }.distinct()
    private fun portReachable(host: String, port: Int): Boolean {
        if (port <= 0) return false
        for (h in connectHosts(host)) {
            if (runCatching { Socket().use { it.connect(InetSocketAddress(h, port), 550); true } }.getOrDefault(false)) return true
        }
        return false
    }
    private fun sysPropPort(): Int = runCatching {
        val v = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java, String::class.java).invoke(null, "service.adb.tls.port", "") as? String
        val p = v?.trim()?.toIntOrNull() ?: -1
        if (p in 1024..65535 && portReachable("127.0.0.1", p)) p else -1
    }.getOrDefault(-1)
    private fun tryResolved(si: NsdServiceInfo, csv: String, onHit: (String, Int) -> Unit) {
        val p = si.port
        if (p <= 0) return
        val addrs = if (Build.VERSION.SDK_INT >= 34) {
            si.hostAddresses.sortedByDescending { it is Inet4Address }.mapNotNull { it.hostAddress?.substringBefore('%') }
        } else {
            @Suppress("DEPRECATION")
            listOfNotNull(si.host?.hostAddress?.substringBefore('%'))
        }
        val anyLocal = addrs.any { it.isNotEmpty() && HeliumCore.adbIsLocalIp(it, csv) }
        if ((anyLocal || addrs.isEmpty()) && portReachable("127.0.0.1", p)) {
            onHit("127.0.0.1", p)
            return
        }
        for (h in addrs) {
            if (h.isNotEmpty() && (HeliumCore.adbIsLocalIp(h, csv) || portReachable(h, p)) && portReachable(h, p)) {
                onHit(if (portReachable("127.0.0.1", p)) "127.0.0.1" else h, p)
                return
            }
        }
    }
    @Suppress("DEPRECATION")
    private fun watchNsd(ctx: Context, type: String, onHit: (String, Int) -> Unit): () -> Unit {
        val app = ctx.applicationContext
        val nsd = app.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return {}
        val mlock = runCatching { (app.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createMulticastLock("amni_selfadb_nsd")?.apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val csv = localIpsCsv()
        val infoCbs = CopyOnWriteArrayList<Any>()
        val discs = CopyOnWriteArrayList<NsdManager.DiscoveryListener>()
        fun makeDisc() = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= 34) {
                        val cb = object : NsdManager.ServiceInfoCallback {
                            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                            override fun onServiceUpdated(si: NsdServiceInfo) { tryResolved(si, csv, onHit) }
                            override fun onServiceLost() {}
                            override fun onServiceInfoCallbackUnregistered() {}
                        }
                        infoCbs.add(cb)
                        nsd.registerServiceInfoCallback(serviceInfo, nsdExec, cb)
                    } else {
                        nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(si: NsdServiceInfo, code: Int) {}
                            override fun onServiceResolved(si: NsdServiceInfo) { tryResolved(si, csv, onHit) }
                        })
                    }
                }
            }
        }
        val dDef = makeDisc()
        if (runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, dDef); true }.getOrDefault(false)) discs.add(dDef)
        if (Build.VERSION.SDK_INT >= 33) {
            for (net in wifiNetworks(app)) {
                val dn = makeDisc()
                if (runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, net, nsdExec, dn); true }.getOrDefault(false)) discs.add(dn)
            }
        }
        return {
            if (Build.VERSION.SDK_INT >= 34) infoCbs.forEach { cb -> runCatching { nsd.unregisterServiceInfoCallback(cb as NsdManager.ServiceInfoCallback) } }
            discs.forEach { d -> runCatching { nsd.stopServiceDiscovery(d) } }
            runCatching { if (mlock?.isHeld == true) mlock.release() }
        }
    }
    private fun discoverEndpoint(ctx: Context, waitMs: Long): Pair<String, Int>? {
        val spProp = sysPropPort()
        if (spProp > 0) return "127.0.0.1" to spProp
        val hit = AtomicReference<Pair<String, Int>?>(null)
        val latch = CountDownLatch(1)
        val s1 = watchNsd(ctx, TLS_CONN) { h, p -> if (hit.compareAndSet(null, h to p)) latch.countDown() }
        val s2 = watchNsd(ctx, TCP_CONN) { h, p -> if (hit.get() == null && hit.compareAndSet(null, h to p)) latch.countDown() }
        try {
            latch.await(waitMs, TimeUnit.MILLISECONDS)
        } finally {
            s1()
            s2()
        }
        hit.get()?.let { ep -> return (if (portReachable("127.0.0.1", ep.second)) "127.0.0.1" else ep.first) to ep.second }
        val saved = runCatching { File(dir(ctx), "endpoint").readText().trim() }.getOrDefault("")
        val sh = saved.substringBefore(':', "127.0.0.1")
        val sp = saved.substringAfter(':', "-1").toIntOrNull() ?: -1
        val picked = HeliumCore.adbPickPort(-1, if (portReachable("127.0.0.1", 5555)) 5555 else -1, if (portReachable(sh, sp)) sp else -1)
        return if (picked > 0) (if (portReachable("127.0.0.1", picked)) "127.0.0.1" else if (picked == sp) sh else "127.0.0.1") to picked else null
    }
    fun refresh(ctx: Context) {
        if (state.value == State.PAIRING || state.value == State.CONNECTING) return
        state.value = if (paired(ctx)) State.PAIRED else State.UNPAIRED
    }
    private fun manager(ctx: Context): Manager {
        val d = dir(ctx)
        val kf = File(d, "key.pk8")
        val cf = File(d, "cert.der")
        if (!kf.exists() || !cf.exists()) {
            val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=Amni-Drive")
            val now = System.currentTimeMillis()
            val cert = X509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 86_400_000L), Date(now + 315_360_000_000L), name, SubjectPublicKeyInfo.getInstance(kp.public.encoded)).build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private))
            kf.writeBytes(kp.private.encoded)
            cf.writeBytes(cert.encoded)
        }
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(kf.readBytes()))
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(cf.readBytes()))
        return Manager(key, cert)
    }
    fun beginPairing(ctx: Context) {
        val app = ctx.applicationContext
        state.value = State.PAIRING
        val onWifi = wifiConnected(app)
        detail.value = if (onWifi) "Open Wireless debugging, tap Pair device with pairing code, then type the 6-digit code in the Amni-Drive notification (or CODE:PORT if VPN blocks discovery)." else "Connect phone to Wi-Fi once, open Wireless debugging -> Pair device with pairing code, then enter the code in the Amni-Drive notification."
        pairStop?.invoke()
        pairPort = -1
        pairStop = watchNsd(app, TLS_PAIR) { host, port ->
            pairHost = host
            pairPort = port
            Log.i(TAG, "pairing service on $host:$port")
        }
        val devOn = runCatching { Settings.Global.getInt(app.contentResolver, "development_settings_enabled") }.getOrDefault(0) != 0
        if (!devOn) detail.value = "Turn on Developer options first: Settings > About phone > tap Build number 7 times. Then open Wireless debugging."
        val intent = if (devOn) Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS").putExtra(":settings:fragment_args_key", "toggle_adb_wireless") else Intent("android.settings.DEVICE_INFO_SETTINGS")
        postCodeNote(app, intent)
        CarBluetooth.startOnDefaultDisplay(ctx, intent)
    }
    private fun postCodeNote(ctx: Context, settingsIntent: Intent) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Amni-Drive helper", NotificationManager.IMPORTANCE_HIGH))
        val mutFlags = (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0) or PendingIntent.FLAG_UPDATE_CURRENT
        val immFlags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, CodeReceiver::class.java).setAction(ACTION_CODE), mutFlags)
        val openPi = PendingIntent.getActivity(ctx, 2, Intent(settingsIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), immFlags)
        val ri = RemoteInput.Builder(KEY_CODE).setLabel("Pairing code (or code:port)").build()
        val act = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Enter code", pi).addRemoteInput(ri).build()
        val openAct = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_preferences, "Open Wireless Debugging", openPi).build()
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setContentTitle("Pair Amni-Drive with Wireless debugging").setContentText("Tap to open Wireless debugging -> Pair device with pairing code, then enter the code here. One time only.").setContentIntent(openPi).setOngoing(true).setOnlyAlertOnce(true).addAction(openAct).addAction(act).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTE_ID, n) }
    }
    private fun note(ctx: Context, text: String) {
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setContentTitle("Amni-Drive helper").setContentText(text).setAutoCancel(true).setTimeoutAfter(15_000L).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTE_ID, n) }
    }
    fun submitCode(ctx: Context, code: String) {
        val app = ctx.applicationContext
        scope.launch {
            lock.withLock {
                val manualPort = HeliumCore.adbExtractPort(code)
                val tokens = Regex("\\d+").findAll(code).map { it.value }.toList()
                val clean = tokens.firstOrNull { it.length == 6 } ?: tokens.firstOrNull { it != manualPort.toString() } ?: code.filter { it.isDigit() }
                var port = if (manualPort > 0) manualPort else pairPort
                var waited = 0
                while (port <= 0 && waited < 24) {
                    delay(500L)
                    waited++
                    port = pairPort
                }
                val host = pairHost ?: "127.0.0.1"
                val ok = if (port > 0) connectHosts(host).any { h ->
                    runCatching { manager(app).use { it.pair(h, port, clean) } }.getOrDefault(false)
                } else false
                pairStop?.invoke()
                pairStop = null
                if (ok) {
                    File(dir(app), "paired").writeText(System.currentTimeMillis().toString())
                    state.value = State.PAIRED
                    note(app, "Paired. Apps now open inside the car windows by themselves.")
                } else {
                    state.value = State.FAILED
                    detail.value = if (port <= 0) "Pairing service not found. Keep the Pair device dialog open or enter CODE:PORT if VPN blocks local discovery." else "That code didn't pair. Get a fresh code and try again."
                    note(app, detail.value)
                }
            }
            if (state.value == State.PAIRED) startAngel(app)
        }
    }
    fun startAngel(ctx: Context, onDone: ((Boolean) -> Unit)? = null) {
        val app = ctx.applicationContext
        if (!paired(app) && !portReachable("127.0.0.1", 5555)) {
            if (wirelessSettingOn(app)) detail.value = "Wireless debugging is ON - pair Amni-Drive once in Settings > Apps using a 6-digit pairing code."
            onDone?.invoke(false)
            return
        }
        scope.launch {
            val ok = lock.withLock { runAngel(app) }
            onDone?.invoke(ok)
        }
    }
    private suspend fun runAngel(app: Context): Boolean {
        val curVer = CarApps.angelVersion()
        val hasWifi = wifiConnected(app)
        val wirelessOn = wirelessSettingOn(app)
        val tcp5555 = portReachable("127.0.0.1", 5555)
        if (!HeliumCore.adbShouldUpgradeAngel(curVer, ShellAngel.VERSION, ShellAngel.MIN_COMPAT, hasWifi, wirelessOn, tcp5555)) {
            CarApps.probe()
            CarMirror.setup(app)
            state.value = State.RUNNING
            return true
        }
        state.value = State.CONNECTING
        val cr = app.contentResolver
        if (wssGranted(app) && !wirelessOn && hasWifi) {
            runCatching { Settings.Global.putInt(cr, "adb_wifi_enabled", 1) }.onFailure { Log.w(TAG, "adb_wifi on: ${it.message}") }
            delay(2500L)
        }
        val ep = discoverEndpoint(app, 7500L)
        val sent = runCatching {
            val hosts = if (ep != null) connectHosts(ep.first) else emptyList()
            var activeMgr: Manager? = null
            var usedHost = "127.0.0.1"
            try {
                if (ep != null) {
                    for (h in hosts) {
                        val cand = manager(app)
                        val ok = runCatching { cand.connect(h, ep.second) }.getOrDefault(false)
                        if (ok) {
                            activeMgr = cand
                            usedHost = h
                            break
                        }
                        runCatching { cand.close() }
                    }
                } else {
                    val cand = manager(app)
                    if (runCatching { cand.autoConnect(app, 5500L) }.getOrDefault(false)) activeMgr = cand else runCatching { cand.close() }
                }
                val m = activeMgr ?: error(if (!wifiConnected(app)) "Connect phone to Wi-Fi once to start live car app windows (persists across drives)" else if (wirelessSettingOn(app)) "Wireless debugging is ON, waiting for local ADB port - toggle Wireless debugging off/on once if VPN blocked discovery" else "Turn on Wireless debugging once to start car windows")
                if (ep != null) runCatching { File(dir(app), "endpoint").writeText("$usedHost:${ep.second}") }
                if (curVer in 0 until ShellAngel.VERSION) shell(m, "kill \$(cat /data/local/tmp/amni_angel.pid 2>/dev/null) \$(ps -ef | awk '/ShellAngel/{print \$2}') 2>/dev/null; rm -f /data/local/tmp/amni_angel.pid; sleep 1")
                shell(m, ShellAngel.SH)
                if (!wssGranted(app)) runCatching { shell(m, "pm grant ${app.packageName} android.permission.WRITE_SECURE_SETTINGS") }.onFailure { Log.w(TAG, "grant: ${it.message}") }
                true
            } finally {
                runCatching { activeMgr?.close() }
            }
        }.onFailure {
            Log.w(TAG, "angel start failed: ${it.message}")
            detail.value = it.message ?: "start failed"
        }.getOrDefault(false)
        var up = false
        val limit = if (sent) 17 else 4
        var i = 0
        while (i < limit && !up) {
            up = CarApps.pingNow()
            if (!up) delay(400L)
            i++
        }
        if (up) {
            CarApps.probe()
            CarMirror.setup(app)
            detail.value = ""
        }
        state.value = if (up) State.RUNNING else State.FAILED
        Log.i(TAG, "angel via self-adb: $up")
        return up
    }
    private fun shell(m: AbsAdbConnectionManager, cmd: String): String = m.openStream("exec:$cmd").use { st ->
        val sb = StringBuilder()
        val buf = ByteArray(4097)
        val ins = st.openInputStream()
        while (true) {
            val n = runCatching { ins.read(buf) }.getOrDefault(-1)
            if (n <= 0) break
            sb.append(String(buf, 0, n, Charsets.UTF_8))
        }
        sb.toString()
    }
    fun keepAlive(ctx: Context, afterMs: Long = 0L) {
        val app = ctx.applicationContext
        if ((!paired(app) && !portReachable("127.0.0.1", 5555)) || retry?.isActive == true) return
        retry = scope.launch {
            if (afterMs > 0L) delay(afterMs)
            var tries = 0
            while (tries < 40) {
                if (CarApps.pingNow()) {
                    state.value = State.RUNNING
                    return@launch
                }
                lock.withLock { runAngel(app) }
                if (state.value == State.RUNNING) return@launch
                tries++
                delay(if (tries < 7) 5000L else 30_000L)
            }
        }
    }
    class CodeReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.toString().orEmpty()
            if (code.isNotBlank()) {
                note(ctx.applicationContext, "Pairing…")
                submitCode(ctx, code)
            }
        }
    }
}
