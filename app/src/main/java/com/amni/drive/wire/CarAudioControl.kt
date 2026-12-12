package com.amni.drive.wire
import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import androidx.core.content.ContextCompat
import com.amni.drive.AmniDriveApp
import com.amni.drive.helium.HeliumCore
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEngine
import com.amni.drive.launcher.CarMirror
import com.amni.drive.launcher.MirrorTouch
import com.amni.drive.shell.ShellAngel
import com.amni.drive.voice.VoiceSearch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
object CarBluetooth {
    private const val TAG = "Amni.Bt"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var lastReconnectMs = 0L
    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    @SuppressLint("MissingPermission")
    fun profileMask(ctx: Context): Int {
        if (!hasPermission(ctx)) return 0
        val adapter = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return 0
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return 0
        val a2dp = if (runCatching { adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED }.getOrDefault(false)) 1 else 0
        val hfp = if (runCatching { adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED }.getOrDefault(false)) 2 else 0
        val le = if (Build.VERSION.SDK_INT >= 33 && runCatching { adapter.getProfileConnectionState(BluetoothProfile.LE_AUDIO) == BluetoothProfile.STATE_CONNECTED }.getOrDefault(false)) 4 else 0
        return a2dp or hfp or le
    }
    fun isAudioConnected(ctx: Context): Boolean {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val types = runCatching { am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }?.toIntArray() }.getOrNull() ?: IntArray(0)
        @Suppress("DEPRECATION")
        val legacy = runCatching { am != null && (am.isBluetoothA2dpOn || am.isBluetoothScoOn) }.getOrDefault(false)
        return HeliumCore.btAudioConnected(types, profileMask(ctx), legacy)
    }
    fun isA2dpActive(am: AudioManager, ctx: Context? = null): Boolean {
        val types = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }?.toIntArray() }.getOrNull() ?: IntArray(0)
        val mask = if (ctx != null) (profileMask(ctx) and 5) else 0
        @Suppress("DEPRECATION")
        val legacy = runCatching { am.isBluetoothA2dpOn }.getOrDefault(false)
        return HeliumCore.btAudioConnected(types.filter { it != 7 }.toIntArray(), mask, legacy)
    }
    @SuppressLint("MissingPermission")
    fun ensureCarAudioConnected(ctx: Context?, carBtHint: String = "", force: Boolean = false) {
        val c = ctx?.applicationContext ?: return
        if (AaAudioStreamer.armed.value || !hasPermission(c)) return
        val now = SystemClock.elapsedRealtime()
        if (!force && lastReconnectMs != 0L && now - lastReconnectMs < 15_000L) return
        lastReconnectMs = now
        scope.launch {
            val adapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return@launch
            if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return@launch
            if (carBtHint.isBlank() && (profileMask(c) and 5) != 0) return@launch
            val savedMac = runCatching { (c as? AmniDriveApp)?.configStore?.config?.first()?.carBtMac.orEmpty() }.getOrDefault("")
            val bonded = runCatching { adapter.bondedDevices?.toList().orEmpty() }.getOrDefault(emptyList())
            if (bonded.isEmpty()) return@launch
            val target = bonded.firstOrNull { carBtHint.isNotBlank() && it.address.equals(carBtHint, true) }
                ?: bonded.firstOrNull { savedMac.isNotBlank() && it.address.equals(savedMac, true) }
                ?: bonded.firstOrNull { runCatching { it.bluetoothClass?.majorDeviceClass == 0x0400 }.getOrDefault(false) }
                ?: return@launch
            runCatching {
                adapter.getProfileProxy(c, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        try {
                            if (proxy.getConnectionState(target) == BluetoothProfile.STATE_DISCONNECTED) {
                                val ok = runCatching { proxy.javaClass.getMethod("connect", BluetoothDevice::class.java).invoke(proxy, target) }.isSuccess
                                Log.i(TAG, "car A2DP reconnect ${target.address} invoked=$ok")
                            }
                        } finally {
                            runCatching { adapter.closeProfileProxy(profile, proxy) }
                        }
                    }
                    override fun onServiceDisconnected(profile: Int) {}
                }, BluetoothProfile.A2DP)
            }
        }
    }
    fun startOnDefaultDisplay(ctx: Context, intent: Intent): Boolean {
        var cur: Context? = ctx
        var act: Activity? = null
        while (cur is ContextWrapper) {
            if (cur is Activity) { act = cur; break }
            cur = cur.baseContext
        }
        val actOnPhone = act != null && runCatching { act.display?.displayId == Display.DEFAULT_DISPLAY }.getOrDefault(true)
        if (actOnPhone && act != null && runCatching { act.startActivity(intent); true }.getOrDefault(false)) return true
        val appCtx = ctx.applicationContext
        val full = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startActivity(full, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle())
            else appCtx.startActivity(full)
            true
        }.getOrDefault(false)
        return if (launched) true else CarApps.openIntentOnDisplay(Display.DEFAULT_DISPLAY, full.action.orEmpty(), full.dataString.orEmpty(), full.`package`.orEmpty())
    }
    fun openSettings(ctx: Context) {
        ensureCarAudioConnected(ctx, force = true)
        startOnDefaultDisplay(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }
}
object CarMic {
    private const val TAG = "Amni.CarMic"
    val available = MutableStateFlow(false)
    @Volatile var sampleRate = 16000
    @Volatile var channels = 1
    @Volatile var bytes = 0L
        private set
    @Volatile private var request: ((Boolean) -> Unit)? = null
    @Volatile private var listener: ((ByteArray) -> Unit)? = null
    internal fun attach(rate: Int, ch: Int, send: (Boolean) -> Unit) {
        sampleRate = rate
        channels = ch
        request = send
        available.value = true
        Log.i(TAG, "car mic ready ${rate}Hz/${ch}ch")
    }
    internal fun detach() {
        request = null
        listener = null
        available.value = false
    }
    internal fun onPcm(pcm: ByteArray) {
        bytes += pcm.size
        listener?.invoke(pcm)
    }
    fun start(sink: (ByteArray) -> Unit): Boolean {
        val req = request ?: return false
        listener = sink
        bytes = 0L
        return runCatching { req(true) }.onFailure { Log.w(TAG, "open: ${it.message}") }.isSuccess
    }
    fun stop() {
        val was = listener != null
        listener = null
        if (was) runCatching { request?.invoke(false) }
        Log.i(TAG, "car mic stop, received $bytes bytes")
    }
    fun payload(msgId: Int, body: ByteArray): ByteArray? = when {
        msgId == 0 && body.size > 8 -> body.copyOfRange(8, body.size)
        msgId == 1 -> body
        else -> null
    }
}
object PhoneAudioMute {
    private const val TAG = "Amni.AudioMute"
    private const val PREF = "amni_audio_mute"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var savedVol = -1
    @Volatile private var appCtx: Context? = null
    fun init(ctx: Context) {
        val c = ctx.applicationContext
        appCtx = c
        savedVol = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("saved_vol", -1)
        if (savedVol >= 0) sync(c)
    }
    fun decide(connected: Boolean, speakers: Boolean, btA2dp: Boolean, enabled: Boolean, curVol: Int, saved: Int): Int {
        HeliumCore.autoMuteAction(connected, speakers, btA2dp, enabled, curVol, saved)?.let { return it }
        if (connected && speakers && !btA2dp && enabled && saved < 0 && curVol > 0) return 1
        if (saved >= 0 && (!connected || !speakers || btA2dp || !enabled)) return 2
        return 0
    }
    fun sync(ctx: Context? = appCtx) {
        val c = ctx?.applicationContext ?: return
        appCtx = c
        val app = c as? AmniDriveApp ?: return
        scope.launch {
            val enabled = runCatching { app.configStore.config.first().autoMutePhoneOnCarAudio }.getOrDefault(true)
            applyState(c, CarSession.live.value, AaAudioStreamer.streaming.value, enabled)
        }
    }
    @Synchronized fun applyState(ctx: Context, connected: Boolean, speakers: Boolean, enabled: Boolean) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val bt = CarBluetooth.isA2dpActive(am, ctx)
        val cur = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        when (decide(connected, speakers, bt, enabled, cur, savedVol)) {
            1 -> {
                savedVol = cur
                ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("saved_vol", savedVol).apply()
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
                Log.i(TAG, "auto-muted phone STREAM_MUSIC (saved=$savedVol)")
            }
            2 -> {
                val restore = savedVol
                savedVol = -1
                ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("saved_vol", -1).apply()
                if (cur == 0 && restore > 0) {
                    runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0) }
                    Log.i(TAG, "restored phone STREAM_MUSIC=$restore")
                }
            }
        }
    }
}
object CarSession {
    private const val TAG = "Amni.CarCheck"
    val live = MutableStateFlow(false)
    @Volatile var speakers = false
    @Volatile var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    data class Path(val name: String, val ok: Boolean, val detail: String)
    fun paths(projection: Boolean, speakerSink: Boolean, mic: Boolean, angel: Int, angelWant: Int, keyboardSvc: Boolean, micPerm: Boolean, btAudio: Boolean = false): List<Path> = listOf(
        Path("display", projection, if (projection) "car screen projecting" else "no projection"),
        Path("apps-in-windows", angel >= angelWant, when { angel >= angelWant -> "helper v$angel up"; angel < 0 -> "helper not running"; else -> "helper v$angel is old" }),
        Path("audio", speakerSink || btAudio, if (btAudio) "car Bluetooth audio connected" else if (speakerSink) "USB audio bridge armed" else "connect car Bluetooth for native audio"),
        Path("mic", micPerm || mic, if (micPerm) "phone & Bluetooth microphone ready" else if (mic) "car mic channel open" else "microphone permission missing"),
        Path("keyboard", keyboardSvc, if (keyboardSvc) "car keyboard watcher on" else "keyboard watcher (accessibility) off")
    )
    fun selfCheck() {
        val c = app ?: return
        scope.launch {
            delay(4000L)
            CarApps.probe()
            val btAud = CarBluetooth.isAudioConnected(c)
            if (!btAud && !AaAudioStreamer.armed.value) CarBluetooth.ensureCarAudioConnected(c)
            val ps = paths(live.value, speakers, CarMic.available.value, CarApps.angelVersion(), ShellAngel.VERSION, MirrorTouch.me != null, VoiceSearch.hasMicPermission(c), btAud)
            ps.forEach { Log.i(TAG, "${if (it.ok) "PASS" else "FAIL"} ${it.name}: ${it.detail}") }
            Log.i(TAG, "audio-bridge: armed=${AaAudioStreamer.armed.value} btAudio=$btAud")
            if (ps.any { it.name == "apps-in-windows" && !it.ok }) CarEngine.ensure(c)
            if (ps.any { it.name == "keyboard" && !it.ok }) CarMirror.setup(c)
        }
    }
    fun relinkAfterUpdate(ctx: Context) {
        val c = ctx.applicationContext
        scope.launch {
            delay(15_000L)
            if (live.value) return@launch
            val accs = (c.getSystemService(Context.USB_SERVICE) as UsbManager).accessoryList
            if (accs == null || accs.isEmpty()) {
                Log.i(TAG, "relink: no car accessory, nothing to do")
                return@launch
            }
            repeat(10) {
                if (CarApps.angelVersion() < 0) delay(1500L)
            }
            Log.i(TAG, "relink after update: usb reset sent=${CarApps.relinkUsb()}")
        }
    }
}
