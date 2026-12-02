package com.amni.drive.shell
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.RealApps
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.android.AdbMdns
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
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
    enum class State { UNPAIRED, PAIRING, PAIRED, CONNECTING, RUNNING, FAILED }
    val state = MutableStateFlow(State.UNPAIRED)
    val detail = MutableStateFlow("")
    private val scope = CoroutineScope(Dispatchers.IO)
    private val lock = Mutex()
    private var mdns: AdbMdns? = null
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
        detail.value = "Open Wireless debugging, tap Pair device with pairing code, then type the code in the Amni-Drive notification."
        runCatching { mdns?.stop() }
        mdns = AdbMdns(app, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { addr, port ->
            if (port > 0) {
                pairHost = addr?.hostAddress
                pairPort = port
                Log.i(TAG, "pairing service on port $port")
            }
        }.apply { start() }
        postCodeNote(app)
        val devOn = runCatching { Settings.Global.getInt(app.contentResolver, "development_settings_enabled") }.getOrDefault(0) != 0
        if (!devOn) detail.value = "Turn on Developer options first: Settings > About phone > tap Build number 7 times. Then open Wireless debugging."
        val intent = if (devOn) Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS").putExtra(":settings:fragment_args_key", "toggle_adb_wireless") else Intent("android.settings.DEVICE_INFO_SETTINGS")
        RealApps.openOnPhone(app, intent)
    }
    private fun postCodeNote(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Amni-Drive helper", NotificationManager.IMPORTANCE_HIGH))
        val flags = (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0) or PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, CodeReceiver::class.java).setAction(ACTION_CODE), flags)
        val ri = RemoteInput.Builder(KEY_CODE).setLabel("6-digit pairing code").build()
        val act = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Enter code", pi).addRemoteInput(ri).build()
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setContentTitle("Pair Amni-Drive with Wireless debugging").setContentText("Tap Pair device with pairing code, then enter the code here. One time only.").setOngoing(true).setOnlyAlertOnce(true).addAction(act).build()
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
                val clean = code.filter { it.isDigit() }
                var port = pairPort
                var waited = 0
                while (port <= 0 && waited < 20) {
                    delay(500L)
                    waited++
                    port = pairPort
                }
                val ok = if (port > 0) runCatching { manager(app).use { it.pair(pairHost ?: "127.0.0.1", port, clean) } }.onFailure { Log.w(TAG, "pair failed: ${it.message}") }.getOrDefault(false) else false
                runCatching { mdns?.stop() }
                mdns = null
                if (ok) {
                    File(dir(app), "paired").writeText(System.currentTimeMillis().toString())
                    state.value = State.PAIRED
                    note(app, "Paired. Apps now open inside the car windows by themselves.")
                } else {
                    state.value = State.FAILED
                    detail.value = if (port <= 0) "Pairing service not found. Keep the Pair device dialog open and try again." else "That code didn't pair. Get a fresh code and try again."
                    note(app, detail.value)
                }
            }
            if (state.value == State.PAIRED) startAngel(app)
        }
    }
    fun startAngel(ctx: Context, onDone: ((Boolean) -> Unit)? = null) {
        val app = ctx.applicationContext
        if (!paired(app)) {
            onDone?.invoke(false)
            return
        }
        scope.launch {
            val ok = lock.withLock { runAngel(app) }
            onDone?.invoke(ok)
        }
    }
    private suspend fun runAngel(app: Context): Boolean {
        if (CarApps.pingNow()) {
            state.value = State.RUNNING
            return true
        }
        state.value = State.CONNECTING
        val cr = app.contentResolver
        if (wssGranted(app) && runCatching { Settings.Global.getInt(cr, "adb_wifi_enabled") }.getOrDefault(0) == 0) {
            runCatching { Settings.Global.putInt(cr, "adb_wifi_enabled", 1) }.onFailure { Log.w(TAG, "adb_wifi on: ${it.message}") }
            delay(2500L)
        }
        val sent = runCatching {
            manager(app).use { m ->
                check(m.connectTls(app, 5000L)) { "Wireless debugging didn't answer" }
                val ver = CarApps.angelVersion()
                if (ver in 0 until ShellAngel.VERSION) shell(m, "kill \$(cat /data/local/tmp/amni_angel.pid 2>/dev/null) \$(ps -ef | awk '/ShellAngel/{print \$2}') 2>/dev/null; rm -f /data/local/tmp/amni_angel.pid; sleep 1")
                shell(m, ShellAngel.SH)
                if (!wssGranted(app)) runCatching { shell(m, "pm grant ${app.packageName} android.permission.WRITE_SECURE_SETTINGS") }.onFailure { Log.w(TAG, "grant: ${it.message}") }
                true
            }
        }.onFailure {
            Log.w(TAG, "angel start failed: ${it.message}")
            detail.value = it.message ?: "start failed"
        }.getOrDefault(false)
        var up = false
        val limit = if (sent) 16 else 4
        var i = 0
        while (i < limit && !up) {
            up = CarApps.pingNow()
            if (!up) delay(400L)
            i++
        }
        state.value = if (up) State.RUNNING else State.FAILED
        Log.i(TAG, "angel via self-adb: $up")
        return up
    }
    private fun shell(m: AbsAdbConnectionManager, cmd: String): String = m.openStream("exec:$cmd").use { st ->
        val sb = StringBuilder()
        val buf = ByteArray(4096)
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
        if (!paired(app) || retry?.isActive == true) return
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
