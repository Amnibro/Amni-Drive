package com.amni.drive.debug
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.amni.drive.helium.HeliumCore
import com.amni.drive.wire.AmniProjectionEngine
import java.io.File
import kotlinx.coroutines.launch
class CarSim : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val x = i.getFloatExtra("x", 0f)
        val y = i.getFloatExtra("y", 0f)
        when (i.getStringExtra("cmd")) {
            "start" -> start(ctx.applicationContext, i.getIntExtra("w", 1920), i.getIntExtra("h", 1080))
            "tap" -> SystemClock.uptimeMillis().let { t -> engine?.injectTouch(x, y, MotionEvent.ACTION_DOWN, t, t); engine?.injectTouch(x, y, MotionEvent.ACTION_UP, t, t + 77) }
            "drag" -> SystemClock.uptimeMillis().let { t -> val x2 = i.getFloatExtra("x2", x); val y2 = i.getFloatExtra("y2", y); engine?.injectTouch(x, y, MotionEvent.ACTION_DOWN, t, t); (1..7).forEach { k -> engine?.injectTouch(x + (x2 - x) * k / 7f, y + (y2 - y) * k / 7f, MotionEvent.ACTION_MOVE, t, t + k * 27L) }; engine?.injectTouch(x2, y2, MotionEvent.ACTION_UP, t, t + 217) }
            "shot" -> shot(File(ctx.getExternalFilesDir(null), i.getStringExtra("name") ?: "carsim.png"))
            "tree" -> tree(File(ctx.getExternalFilesDir(null), "tree.txt"))
            "key" -> engine?.dispatchKey(i.getIntExtra("code", 0), i.getBooleanExtra("down", true))
            "layout" -> kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) { (ctx.applicationContext as com.amni.drive.AmniDriveApp).themeStore.setTileLayout(com.amni.drive.ui.TileLayout.valueOf(i.getStringExtra("name") ?: "MAP_FOCUS")) }
            "fontscale" -> kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) { (ctx.applicationContext as com.amni.drive.AmniDriveApp).themeStore.setFontScale(i.getFloatExtra("scale", 1f)) }
            "ota" -> com.amni.drive.update.OtaBannerHook.forceAvailable = i.getBooleanExtra("on", true)
            "stop" -> { engine?.stop(); engine = null; reader?.close(); reader = null }
        }
        Log.i("Amni.CarSim", "${i.getStringExtra("cmd")} $x,$y")
    }
    companion object {
        private var engine: AmniProjectionEngine? = null
        private var reader: ImageReader? = null
        private var last: Bitmap? = null
        private val bg by lazy { Handler(HandlerThread("carsim").apply { start() }.looper) }
        fun start(ctx: Context, w: Int, h: Int) {
            if (engine != null) return
            reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3).apply { setOnImageAvailableListener({ r -> r.acquireLatestImage()?.use { im -> val pl = im.planes[0]; val b = Bitmap.createBitmap(pl.rowStride / pl.pixelStride, h, Bitmap.Config.ARGB_8888); b.copyPixelsFromBuffer(pl.buffer); last = Bitmap.createBitmap(b, 0, 0, w, h) } }, bg) }
            engine = AmniProjectionEngine(ctx, w, h, 160, directSurface = reader!!.surface).also { it.start() }
        }
        private fun walkViews(v: View, out: StringBuilder) {
            val loc = IntArray(2)
            v.getLocationInWindow(loc)
            out.append("${loc[0]},${loc[1]},${loc[0] + v.width},${loc[1] + v.height} vis=${v.visibility} cls=${v.javaClass.simpleName} tag=${v.tag ?: ""}\n")
            if (v is ViewGroup) for (i in 0 until v.childCount) walkViews(v.getChildAt(i), out)
        }
        fun tree(f: File) = Handler(Looper.getMainLooper()).post {
            val sb = StringBuilder()
            val cnt = HeliumCore.uiGetPref(11, 1).coerceIn(0, 256)
            for (i in 0 until cnt) {
                val b = 100 + i * 6
                val x = HeliumCore.uiGetPref(b, 1)
                val y = HeliumCore.uiGetPref(b + 1, 1)
                val w = HeliumCore.uiGetPref(b + 2, 1)
                val h = HeliumCore.uiGetPref(b + 3, 1)
                sb.append("hit $x,$y,${x + w},${y + h} kind=${HeliumCore.uiGetPref(b + 4, 1)} arg=${HeliumCore.uiGetPref(b + 5, 1)}\n")
            }
            val p = engine?.let { e -> AmniProjectionEngine::class.java.getDeclaredField("presentation").apply { isAccessible = true }.get(e) as? android.app.Presentation }
            p?.window?.decorView?.let { walkViews(it, sb) }
            f.writeText(sb.toString())
        }
        fun shot(f: File) = bg.post { last?.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    }
}
