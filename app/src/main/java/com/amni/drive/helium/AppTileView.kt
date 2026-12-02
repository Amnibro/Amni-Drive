package com.amni.drive.helium
import android.content.Context
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.amni.drive.launcher.CarApps
class AppTileView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    init {
        holder.addCallback(this)
        setZOrderMediaOverlay(true)
        visibility = GONE
        tag = "helium_app_tile"
        contentDescription = "App tile"
    }
    override fun surfaceCreated(holder: SurfaceHolder) {}
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        CarApps.surface(context, CarApps.TILE, holder.surface, width, height, resources.displayMetrics.densityDpi)
        CarApps.area(CarApps.TILE, intArrayOf(0, 0, width, height))
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        CarApps.surface(context, CarApps.TILE, null, 0, 0, 0)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        CarApps.touchIn(CarApps.TILE, event)
        return true
    }
}
