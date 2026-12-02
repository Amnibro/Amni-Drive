package com.amni.drive.helium
import android.content.Context
import android.graphics.Rect
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import com.amni.drive.AmniDriveApp
import com.amni.drive.DriveController
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.map.HeliumMapView
import com.amni.drive.ui.AppFont
import com.amni.drive.ui.voicePlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
class HeliumDashFrame(
    context: Context,
    controller: DriveController,
    forceTutorial: Boolean = false,
    private val carMode: Boolean = false,
    private val surfaceDisplayId: Int = Display.DEFAULT_DISPLAY,
    startSettingsTab: Int = -1
) : FrameLayout(context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val dash = HeliumDriveView(context, controller, forceTutorial, carMode, surfaceDisplayId, startSettingsTab)
    private val app = context.applicationContext as AmniDriveApp
    private var amniMapView: AmniMapSurfaceView? = null
    private var fallbackMapView: HeliumMapView? = null
    private var tileView: AppTileView? = null
    private var keyboardView: CarKeyboardView? = null
    private var mapInstalled = false
    private var lastKbPulse = 0L
    private var currentFont = AppFont.ATKINSON_BOLD
    init {
        mapInstalled = runCatching { context.packageManager.getPackageInfo(CarEmbed.MAP_PKG, 0); true }.getOrDefault(false)
        addView(dash, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        dash.onLayoutSnapshot = { snap -> syncOverlays(snap) }
        dash.onTileOpen = { entry ->
            val tv = ensureTileView()
            CarApps.open(context, CarApps.TILE, entry.packageName)
            tv.visibility = View.VISIBLE
        }
    }
    private fun ensureMapView(): View {
        val useAmniMap = mapInstalled && (carMode || !CarEmbed.carMap.value)
        if (useAmniMap) {
            fallbackMapView?.visibility = View.GONE
            return amniMapView ?: AmniMapSurfaceView(context, localPhone = !carMode).also { v ->
                amniMapView = v
                addView(v, LayoutParams(0, 0))
            }
        }
        amniMapView?.visibility = View.GONE
        return fallbackMapView ?: HeliumMapView(context, app.tileStore).also { v ->
            fallbackMapView = v
            addView(v, LayoutParams(0, 0))
        }
    }
    private fun ensureTileView(): AppTileView = tileView ?: AppTileView(context).also { v ->
        tileView = v
        addView(v, LayoutParams(0, 0))
    }
    private fun showKeyboard(forTile: Boolean) {
        val kb = keyboardView ?: CarKeyboardView(
            context,
            onChar = { s ->
                if (forTile) android.view.KeyCharacterMap.load(android.view.KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(s.toCharArray())?.forEach { CarApps.key(CarApps.TILE, it) }
                else CarEmbed.sendQuery(keyboardView?.currentText().orEmpty(), submit = false)
            },
            onBack = { if (forTile) CarApps.key(CarApps.TILE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)) else CarEmbed.sendQuery(keyboardView?.currentText().orEmpty(), submit = false) },
            onClear = { if (!forTile) CarEmbed.sendQuery("", submit = false) },
            onGo = {
                if (forTile) CarApps.key(CarApps.TILE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                else CarEmbed.sendQuery(keyboardView?.currentText().orEmpty(), submit = true, autoGo = true)
                hideKeyboard()
            },
            onVoice = {
                voicePlay(context) { }
                hideKeyboard()
            },
            onClose = { hideKeyboard() }
        ).also { v ->
            keyboardView = v
            addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        }
        kb.applyTypeface(AppFont.typefaceFor(context, currentFont))
        kb.resetText()
        kb.visibility = View.VISIBLE
        kb.bringToFront()
        CarEmbed.tileKeyboardBlocking = true
    }
    private fun hideKeyboard() {
        keyboardView?.visibility = View.GONE
        CarEmbed.tileKeyboardBlocking = false
    }
    private fun place(v: View, r: Rect) {
        val lp = (v.layoutParams as? LayoutParams) ?: LayoutParams(r.width(), r.height())
        if (lp.width != r.width() || lp.height != r.height() || lp.leftMargin != r.left || lp.topMargin != r.top) {
            lp.width = r.width()
            lp.height = r.height()
            lp.leftMargin = r.left
            lp.topMargin = r.top
            v.layoutParams = lp
        }
        if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
    }
    private fun syncOverlays(snap: HeliumDriveView.LayoutSnapshot) {
        if (snap.appFont != currentFont) {
            currentFont = snap.appFont
            keyboardView?.applyTypeface(AppFont.typefaceFor(context, currentFont))
        }
        val showMap = snap.screen == 0 && snap.mapRect.width() > 40 && snap.mapRect.height() > 40
        if (showMap) {
            val mv = ensureMapView()
            place(mv, snap.mapRect)
            if (mv is HeliumMapView) {
                mv.setBasemap(snap.basemap, snap.isLight)
                mv.setAccent(snap.accentArgb)
                mv.setLocation(app.tracker.location.value)
            } else if (mv is AmniMapSurfaceView) {
                mv.updateArea()
            }
            dash.setEmbedFlags(1)
        } else {
            amniMapView?.let { it.visibility = View.GONE; if (!carMode) Unit else CarEmbed.area(null) }
            fallbackMapView?.visibility = View.GONE
            dash.setEmbedFlags(0)
        }
        val showTile = snap.screen == 5 && snap.tileRect.width() > 40 && snap.tileRect.height() > 40 && CarApps.ready.value
        if (showTile) place(ensureTileView(), snap.tileRect) else tileView?.visibility = View.GONE
        keyboardView?.takeIf { it.visibility == View.VISIBLE }?.bringToFront()
    }
    fun startHost() {
        dash.startHost()
        scope.launch {
            app.tracker.location.collectLatest { loc ->
                if (loc != null) {
                    if (mapInstalled) CarEmbed.sendLocation(loc)
                    fallbackMapView?.setLocation(loc)
                }
            }
        }
        if (carMode) {
            scope.launch {
                CarEmbed.kbPulse.collectLatest { ts ->
                    if (ts > 0L && ts != lastKbPulse) { lastKbPulse = ts; showKeyboard(forTile = false) }
                }
            }
            scope.launch {
                CarApps.editor.collectLatest { ed -> if (ed != null) showKeyboard(forTile = true) }
            }
        }
    }
    fun stopHost() { dash.stopHost() }
    fun destroyHost() {
        hideKeyboard()
        scope.cancel()
        fallbackMapView?.destroy()
        dash.destroyHost()
    }
}
