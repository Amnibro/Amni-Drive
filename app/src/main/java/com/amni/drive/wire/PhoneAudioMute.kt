package com.amni.drive.wire
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
import com.amni.drive.AmniDriveApp
import com.amni.drive.helium.HeliumCore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
