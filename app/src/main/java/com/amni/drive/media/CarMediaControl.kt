package com.amni.drive.media
import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import com.amni.drive.helium.HeliumCore
import com.amni.drive.ui.DashChoices
object CarMediaControl {
    private const val TAG = "Amni.CarMedia"
    private const val TOGGLE = 1
    private const val PLAY = 2
    private const val PAUSE = 3
    private const val NEXT = 4
    private const val PREVIOUS = 5
    private const val STOP = 7
    private const val FAST_FORWARD = 8
    private const val REWIND = 9
    fun isPlaying(c: MediaController): Boolean = c.playbackState?.state.let { it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING || it == PlaybackState.STATE_CONNECTING }
    private fun usable(app: Context): List<MediaController> = MediaSessionBridge.controllers().filter { it.packageName != app.packageName && it.playbackState?.state != PlaybackState.STATE_ERROR }
    private fun playingMask(list: List<MediaController>): Int = list.foldIndexed(0) { i, m, c -> if (i < 31 && isPlaying(c)) m or (1 shl i) else m }
    fun target(app: Context): MediaController? {
        val list = usable(app)
        val chosen = DashChoices.mediaPkg(app)?.let { p -> list.indexOfFirst { it.packageName == p } } ?: -1
        return list.getOrNull(HeliumCore.mediaPick(chosen, list.size.coerceAtMost(31), playingMask(list)))
    }
    fun onKey(ctx: Context, keyCode: Int, down: Boolean): Boolean {
        val action = HeliumCore.mediaKeyAction(keyCode)
        if (action == 0) return false
        if (down) send(ctx.applicationContext, action, keyCode)
        return true
    }
    private fun send(app: Context, action: Int, keyCode: Int) {
        MediaSessionBridge.ensureStarted(app)
        val c = target(app)
        if (c == null) {
            Log.i(TAG, "no session, key $keyCode to system")
            systemKey(app, keyCode)
            return
        }
        val t = c.transportControls
        val act = HeliumCore.mediaResolve(action, isPlaying(c))
        Log.i(TAG, "key $keyCode action $act -> ${c.packageName}")
        when (act) {
            PLAY -> t.play()
            PAUSE -> t.pause()
            NEXT -> t.skipToNext()
            PREVIOUS -> t.skipToPrevious()
            STOP -> t.stop()
            FAST_FORWARD -> t.fastForward()
            REWIND -> t.rewind()
            else -> if (isPlaying(c)) t.pause() else t.play()
        }
    }
    private fun systemKey(app: Context, keyCode: Int) {
        val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val t = SystemClock.uptimeMillis()
        runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }
    fun pauseActive(ctx: Context): Int {
        val app = ctx.applicationContext
        MediaSessionBridge.ensureStarted(app)
        val playing = usable(app).filter { isPlaying(it) }
        playing.forEach { it.transportControls.pause() }
        if (playing.isEmpty() && (app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.isMusicActive == true) systemKey(app, KeyEvent.KEYCODE_MEDIA_PAUSE)
        return playing.size
    }
}
