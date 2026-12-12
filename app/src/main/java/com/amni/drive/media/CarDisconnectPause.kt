package com.amni.drive.media
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.amni.drive.helium.HeliumCore
import com.amni.drive.wire.AaAudioStreamer
import com.amni.drive.wire.CarBluetooth
import com.amni.drive.wire.CarSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
object CarDisconnectPause {
    private const val TAG = "Amni.CarPause"
    private const val GRACE_MS = 4000L
    const val NOISY = 1
    const val USB = 2
    const val BLUETOOTH = 3
    const val SESSION = 4
    private var installed = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private fun kindOf(action: String?): Int = when (action) {
        AudioManager.ACTION_AUDIO_BECOMING_NOISY -> NOISY
        UsbManager.ACTION_USB_ACCESSORY_DETACHED -> USB
        BluetoothDevice.ACTION_ACL_DISCONNECTED -> BLUETOOTH
        else -> 0
    }
    fun onEvent(ctx: Context, kind: Int, majorClass: Int = -1) {
        val btActive = (kind == USB || kind == SESSION) && CarBluetooth.isAudioConnected(ctx)
        if (!HeliumCore.disconnectPauseBt(kind, majorClass, btActive, AaAudioStreamer.streaming.value)) return
        Log.i(TAG, "kind=$kind paused=${CarMediaControl.pauseActive(ctx)}")
    }
    @Synchronized fun install(app: Application) {
        if (installed) return
        installed = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val kind = kindOf(i.action)
                if (kind == 0) return
                val major = if (kind == BLUETOOTH) runCatching { @Suppress("DEPRECATION") i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?.bluetoothClass?.majorDeviceClass ?: -1 }.getOrDefault(-1) else -1
                onEvent(c, kind, major)
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        scope.launch {
            var was = false
            CarSession.live.collectLatest { live ->
                val ended = was && !live
                was = live
                if (ended) {
                    delay(GRACE_MS)
                    onEvent(app, SESSION)
                }
            }
        }
    }
}
