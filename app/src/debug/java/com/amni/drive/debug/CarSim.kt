package com.amni.drive.debug
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.amni.drive.wire.AmniProjectionEngine
import java.io.File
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
        private fun roots(v: View): List<ViewRootForTest> = (if (v is ViewRootForTest) listOf(v) else emptyList()) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { roots(g.getChildAt(it)) } } ?: emptyList())
        private fun walk(n: SemanticsNode, out: StringBuilder) {
            val c = n.config
            val t = (c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: "") + (c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "")
            val tag = c.getOrNull(SemanticsProperties.TestTag) ?: ""
            val b = n.boundsInRoot
            if (t.isNotBlank() || tag.isNotBlank() || c.contains(SemanticsActions.OnClick)) out.append("${b.left.toInt()},${b.top.toInt()},${b.right.toInt()},${b.bottom.toInt()} click=${c.contains(SemanticsActions.OnClick)} tag=$tag text=${t.replace('\n', ' ')}\n")
            n.children.forEach { walk(it, out) }
        }
        fun tree(f: File) = android.os.Handler(android.os.Looper.getMainLooper()).post {
            val p = engine?.let { e -> AmniProjectionEngine::class.java.getDeclaredField("presentation").apply { isAccessible = true }.get(e) as? android.app.Presentation }
            val sb = StringBuilder()
            p?.window?.decorView?.let { roots(it) }?.forEach { walk(it.semanticsOwner.unmergedRootSemanticsNode, sb) }
            f.writeText(sb.toString())
        }
        fun shot(f: File) = bg.post { last?.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    }
}
