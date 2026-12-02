package com.amni.drive.wire
import android.content.Context
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var savedVol = -1
    @Volatile private var appCtx: Context? = null
    fun init(ctx: Context) { appCtx = ctx.applicationContext }
    fun decide(connected: Boolean, speakers: Boolean, btA2dp: Boolean, enabled: Boolean, curVol: Int, saved: Int): Int {
        HeliumCore.autoMuteAction(connected, speakers, btA2dp, enabled, curVol, saved)?.let { return it }
        if (connected && speakers && !btA2dp && enabled && saved < 0 && curVol > 0) return 1
        if (saved >= 0 && (!connected || !speakers || btA2dp || !enabled)) return 2
        return 0
    }
    private fun isBtA2dpActive(am: AudioManager): Boolean {
        val devs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
        if (devs != null && devs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }) return true
        @Suppress("DEPRECATION")
        return runCatching { am.isBluetoothA2dpOn }.getOrDefault(false)
    }
    fun sync(ctx: Context? = appCtx) {
        val c = ctx?.applicationContext ?: return
        appCtx = c
        val app = c as? AmniDriveApp ?: return
        scope.launch {
            val enabled = runCatching { app.configStore.config.first().autoMutePhoneOnCarAudio }.getOrDefault(true)
            applyState(c, CarSession.live.value, CarSession.speakers, enabled)
        }
    }
    @Synchronized fun applyState(ctx: Context, connected: Boolean, speakers: Boolean, enabled: Boolean) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val bt = isBtA2dpActive(am)
        val cur = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        when (decide(connected, speakers, bt, enabled, cur, savedVol)) {
            1 -> {
                savedVol = cur
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
                Log.i(TAG, "auto-muted phone STREAM_MUSIC (saved=$savedVol)")
            }
            2 -> {
                val restore = savedVol
                savedVol = -1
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
    fun paths(projection: Boolean, speakerSink: Boolean, mic: Boolean, angel: Int, angelWant: Int, keyboardSvc: Boolean, micPerm: Boolean): List<Path> = listOf(
        Path("display", projection, if (projection) "car screen projecting" else "no projection"),
        Path("apps-in-windows", angel >= angelWant, when { angel >= angelWant -> "helper v$angel up"; angel < 0 -> "helper not running"; else -> "helper v$angel is old" }),
        Path("audio", speakerSink, if (speakerSink) "car speakers armed" else "car offered no media audio channel"),
        Path("mic", mic && micPerm, if (!micPerm) "microphone permission missing" else if (mic) "car mic channel open" else "car offered no mic channel"),
        Path("keyboard", keyboardSvc, if (keyboardSvc) "car keyboard watcher on" else "keyboard watcher (accessibility) off")
    )
    fun selfCheck() {
        val c = app ?: return
        scope.launch {
            delay(4000L)
            CarApps.probe()
            val ps = paths(live.value, speakers, CarMic.available.value, CarApps.angelVersion(), ShellAngel.VERSION, MirrorTouch.me != null, VoiceSearch.hasMicPermission(c))
            ps.forEach { Log.i(TAG, "${if (it.ok) "PASS" else "FAIL"} ${it.name}: ${it.detail}") }
            if (speakers && !AaAudioStreamer.armed.value && VoiceSearch.hasMicPermission(c)) {
                runCatching { AudioCaptureGrantActivity.launch(c) }.onFailure { Log.w(TAG, "audio bridge: ${it.message}") }
                delay(3000L)
                Log.i(TAG, "${if (AaAudioStreamer.armed.value) "PASS" else "FAIL"} audio-bridge: ${if (AaAudioStreamer.armed.value) "app sound streaming to car" else "capture not granted"}")
            } else {
                Log.i(TAG, "${if (AaAudioStreamer.armed.value) "PASS" else "FAIL"} audio-bridge: armed=${AaAudioStreamer.armed.value}")
            }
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
