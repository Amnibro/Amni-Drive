package com.amni.drive.wire
import android.content.Context
import android.hardware.usb.UsbManager
import android.util.Log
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
import kotlinx.coroutines.launch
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
