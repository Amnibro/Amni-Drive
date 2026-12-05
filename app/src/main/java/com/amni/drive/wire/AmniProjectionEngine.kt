package com.amni.drive.wire
import android.content.Context
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowManager
import android.widget.FrameLayout
import com.amni.drive.AmniDriveApp
import com.amni.drive.DriveController
import com.amni.drive.display.RearPresentation
import com.amni.drive.helium.HeliumCore
import com.amni.drive.helium.HeliumDashFrame
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.link.H264Encoder
import com.amni.drive.media.MediaBrowserHub
import com.amni.drive.media.MediaSessionBridge
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
class AmniProjectionEngine(
    private val context: Context,
    private val width: Int = 1920,
    private val height: Int = 720,
    private val dpi: Int = 160,
    private val fps: Int = 30,
    private val widthMargin: Int = 0,
    private val heightMargin: Int = 0,
    private val directSurface: Surface? = null
) {
    private val encoder = H264Encoder(width, height, fps, 2_400_000)
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: RearPresentation? = null
    private var dashFrame: HeliumDashFrame? = null
    private var drainThread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private val sink = AtomicReference<((ByteArray, Boolean) -> Unit)?>(null)
    private val typedSink = AtomicReference<((ByteArray, Boolean, Boolean, Long) -> Unit)?>(null)
    private data class QueuedMove(val x: Float, val y: Float, val downTime: Long, val eventTime: Long)
    private val pendingMove = AtomicReference<QueuedMove?>(null)
    var onLog: (String) -> Unit = { Log.i(TAG, it) }
    fun setFrameSink(cb: ((ByteArray, Boolean) -> Unit)?) { sink.set(cb) }
    fun setFrameSinkTyped(cb: ((bytes: ByteArray, keyFrame: Boolean, codecConfig: Boolean, ptsUs: Long) -> Unit)?) { typedSink.set(cb) }
    fun requestKeyFrame() {
        encoder.requestKeyFrame()
        mainHandler.post { presentation?.window?.decorView?.invalidate() }
    }
    private fun dispatchTouchNow(x: Float, y: Float, action: Int, downTime: Long, eventTime: Long) {
        val root = presentation?.window?.decorView ?: return
        val displayId = virtualDisplay?.display?.displayId ?: -1
        val ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        runCatching {
            if (displayId >= 0) CarEmbed.route(root, ev, displayId) else root.dispatchTouchEvent(ev)
        }.onFailure { onLog("touch err: ${it.message}") }
        ev.recycle()
    }
    fun injectTouch(x: Float, y: Float, action: Int, downTime: Long, eventTime: Long) {
        if (action == MotionEvent.ACTION_MOVE) {
            val prev = pendingMove.getAndSet(QueuedMove(x, y, downTime, eventTime))
            if (prev == null) mainHandler.post { pendingMove.getAndSet(null)?.let { m -> dispatchTouchNow(m.x, m.y, MotionEvent.ACTION_MOVE, m.downTime, m.eventTime) } }
            return
        }
        val flushed = pendingMove.getAndSet(null)
        mainHandler.post {
            if (flushed != null && action == MotionEvent.ACTION_UP) dispatchTouchNow(flushed.x, flushed.y, MotionEvent.ACTION_MOVE, flushed.downTime, flushed.eventTime)
            dispatchTouchNow(x, y, action, downTime, eventTime)
        }
    }
    fun onLive() = MediaBrowserHub.autoPlayOnConnect(context)
    fun dispatchKey(keyCode: Int, down: Boolean) {
        if (MediaSessionBridge.mediaKey(context, keyCode, down)) return
        mainHandler.post {
            val root = presentation?.window?.decorView ?: return@post
            val displayId = virtualDisplay?.display?.displayId ?: -1
            if (isNavigationKey(keyCode) && root.isInTouchMode) runCatching { root.requestFocusFromTouch() }
            val now = SystemClock.uptimeMillis()
            val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
            val mapped = mapRotaryKeyCode(keyCode)
            val meta = if (keyCode == KeyEvent.KEYCODE_NAVIGATE_PREVIOUS) KeyEvent.META_SHIFT_ON else 0
            val ev = KeyEvent(now, now, action, mapped, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM)
            runCatching {
                if (displayId >= 0 && CarEmbed.key(ev, displayId)) return@runCatching
                root.dispatchKeyEvent(ev)
            }.onFailure { onLog("key err: ${it.message}") }
        }
    }
    fun moveFocus(keyCode: Int, steps: Int = 1) {
        val count = steps.coerceIn(1, 10)
        mainHandler.post {
            val root = presentation?.window?.decorView ?: return@post
            if (root.isInTouchMode) runCatching { root.requestFocusFromTouch() }
            val mapped = mapRotaryKeyCode(keyCode)
            val meta = if (keyCode == KeyEvent.KEYCODE_NAVIGATE_PREVIOUS) KeyEvent.META_SHIFT_ON else 0
            repeat(count) {
                val now = SystemClock.uptimeMillis()
                runCatching {
                    root.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, mapped, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM))
                    root.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, mapped, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM))
                }
            }
        }
    }
    private fun isNavigationKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_NAVIGATE_NEXT, KeyEvent.KEYCODE_NAVIGATE_PREVIOUS -> true
        else -> false
    }
    private fun mapRotaryKeyCode(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_NAVIGATE_NEXT, KeyEvent.KEYCODE_NAVIGATE_PREVIOUS -> KeyEvent.KEYCODE_TAB
        else -> keyCode
    }
    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return true
        return try {
            encoder.onAccessUnit = { bytes, key -> sink.get()?.invoke(bytes, key) }
            encoder.onAccessUnitTyped = { bytes, key, cfg, pts -> typedSink.get()?.invoke(bytes, key, cfg, pts) }
            encoder.onError = { onLog("encoder: $it") }
            val surface = directSurface ?: run {
                if (!encoder.start()) { running.set(false); return false }
                encoder.surface() ?: run { running.set(false); return false }
            }
            val carDpi = computeCarDpi(width, height, widthMargin, heightMargin)
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
            val vd = dm.createVirtualDisplay("AmniDriveProjection", width, height, carDpi, surface, flags)
            virtualDisplay = vd
            val display = vd.display ?: throw IllegalStateException("no virtual display")
            onLog("VirtualDisplay id=${display.displayId} ${width}x$height@$fps dpi=$carDpi margins=${widthMargin}x${heightMargin}")
            val app = context.applicationContext as AmniDriveApp
            var uiErr: Throwable? = null
            val buildPresentation = {
                try {
                    val controller = DriveController(context, app.configStore)
                    val padX = (widthMargin / 2).coerceAtLeast(0)
                    val padY = (heightMargin / 2).coerceAtLeast(0)
                    val p = RearPresentation(context, display, createContent = { presCtx ->
                        val frame = HeliumDashFrame(presCtx, controller, forceTutorial = false, carMode = true, surfaceDisplayId = display.displayId)
                        dashFrame = frame
                        frame.startHost()
                        FrameLayout(presCtx).apply {
                            setBackgroundColor(Color.BLACK)
                            setPadding(padX, padY, padX, padY)
                            addView(frame, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                        }
                    }, onRelease = { dashFrame?.destroyHost(); dashFrame = null })
                    p.window?.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
                    presentation = p
                    p.show()
                    onLog("Helium Presentation shown displayId=${display.displayId}")
                } catch (t: Throwable) {
                    uiErr = t
                    onLog("Presentation fail: ${t.message}")
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                buildPresentation()
            } else {
                val latch = CountDownLatch(1)
                mainHandler.post { try { buildPresentation() } finally { latch.countDown() } }
                latch.await(4, TimeUnit.SECONDS)
            }
            uiErr?.let { throw it }
            if (directSurface == null) {
                drainThread = Thread({
                    runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY) }
                    while (running.get()) encoder.drain(15_000L)
                }, "amni-proj-drain").also { it.isDaemon = true; it.start() }
                encoder.requestKeyFrame()
            }
            onLog("projection started - Helium UI on Presentation")
            true
        } catch (e: Exception) {
            onLog("start failed: ${e.message}")
            stop()
            false
        }
    }
    fun stop() {
        running.set(false)
        drainThread?.interrupt()
        drainThread = null
        val droppedId = virtualDisplay?.display?.displayId ?: -1
        mainHandler.post {
            if (droppedId >= 0) runCatching { CarEmbed.drop(droppedId) }
            runCatching { dashFrame?.destroyHost() }
            dashFrame = null
            runCatching { presentation?.dismiss() }
            presentation = null
        }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        encoder.stop()
        sink.set(null)
        typedSink.set(null)
        onLog("projection stopped")
    }
    fun isRunning(): Boolean = running.get()
    fun attachAoaWireSink(out: OutputStream) {
        setFrameSink { nalu, key ->
            try {
                val raw = HeliumCore.aaFrameEncode(3, 3 or (if (key) 0x10 else 0), nalu) ?: return@setFrameSink
                synchronized(out) { out.write(raw); out.flush() }
            } catch (e: Exception) { onLog("wire write fail: ${e.message}") }
        }
    }
    companion object {
        private const val TAG = "Amni.Projection"
        fun computeCarDpi(width: Int, height: Int, widthMargin: Int = 0, heightMargin: Int = 0): Int {
            HeliumCore.carDpi(width, height, widthMargin, heightMargin)?.let { return it }
            val effW = (width - widthMargin).coerceAtLeast(480)
            val effH = (height - heightMargin).coerceAtLeast(360)
            val dpiByH = effH * 160f / 415f
            val dpiByW = effW * 160f / 690f
            return (minOf(dpiByH, dpiByW) + 0.5f).toInt().coerceIn(150, 370)
        }
    }
}
