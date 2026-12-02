package com.amni.drive.helium
import android.content.Context
import android.graphics.PixelFormat
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.launcher.MapEmbedDensity
class AmniMapSurfaceView(context: Context, private val localPhone: Boolean) : SurfaceView(context), SurfaceHolder.Callback {
    private var curSurface: Surface? = null
    private var curW = 0
    private var curH = 0
    private var lastDpi = 0
    var onReady: ((Boolean) -> Unit)? = null
    init {
        setZOrderMediaOverlay(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(this)
    }
    fun updateArea() {
        if (visibility != VISIBLE || width <= 0 || height <= 0) { if (!localPhone) CarEmbed.area(null); return }
        if (!localPhone) {
            val loc = IntArray(2)
            getLocationInWindow(loc)
            CarEmbed.area(intArrayOf(loc[0], loc[1], loc[0] + width, loc[1] + height))
        }
    }
    private fun pushSurface(s: Surface, w: Int, h: Int) {
        curSurface = s
        curW = w
        curH = h
        val baseDpi = resources.displayMetrics.densityDpi
        val dpi = MapEmbedDensity.dpi(w, h, baseDpi)
        lastDpi = dpi
        CarEmbed.attach(context, CarEmbed.MAP_PKG)
        CarEmbed.surface(s, w, h, dpi, local = localPhone)
        updateArea()
        onReady?.invoke(true)
    }
    fun reattach() {
        CarEmbed.reattach(context, CarEmbed.MAP_PKG)
        val s = curSurface
        if (s != null && s.isValid && curW > 0 && curH > 0) CarEmbed.surface(s, curW, curH, lastDpi.coerceAtLeast(160), local = localPhone)
    }
    override fun surfaceCreated(holder: SurfaceHolder) {
        if (width > 0 && height > 0) pushSurface(holder.surface, width, height)
    }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (width > 0 && height > 0) pushSurface(holder.surface, width, height)
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        curSurface?.let { CarEmbed.release(it) }
        curSurface = null
        if (!localPhone) CarEmbed.area(null)
        onReady?.invoke(false)
    }
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updateArea()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (localPhone) {
            CarEmbed.touch(event, 0f, 0f, width.toFloat(), height.toFloat())
            return true
        }
        return super.onTouchEvent(event)
    }
}
