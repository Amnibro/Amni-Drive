package com.amni.drive.helium
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.amni.drive.AmniDriveApp
import com.amni.drive.DriveController
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.launcher.MapEmbedDensity
import com.amni.drive.map.HeliumMapView
import com.amni.drive.ui.AmniMapStudio
import com.amni.drive.ui.AmniPalette
import com.amni.drive.ui.AmniPreset
import com.amni.drive.ui.AppFont
import com.amni.drive.ui.DashChoices
import com.amni.drive.ui.WebAppEntry
import com.amni.drive.ui.WebLoginActivity
import com.amni.drive.ui.paletteFor
import com.amni.drive.ui.voicePlay
import com.amni.drive.voice.VoiceSearch
import com.amni.drive.wire.CarSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
private fun applyPodOutline(view: View, shape: String) {
    val d = view.resources.displayMetrics.density
    view.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(v: View, outline: Outline) {
            val w = v.width
            val h = v.height
            if (w <= 0 || h <= 0) return
            when (shape) {
                "circle" -> outline.setOval(0, 0, w, h)
                "capsule" -> outline.setRoundRect(0, 0, w, h, minOf(w, h) * 0.28f)
                else -> outline.setRoundRect(0, 0, w, h, 20f * d)
            }
        }
    }
    view.clipToOutline = true
    view.invalidateOutline()
}
class AppTileView(context: Context, private val slotName: String = CarApps.TILE, private val navDpi: Boolean = false) : TextureView(context), TextureView.SurfaceTextureListener {
    private var curSurface: Surface? = null
    private var curW = 0
    private var curH = 0
    private var lastDpi = 0
    private var curShape = "rect"
    var passThroughHit: ((Float, Float) -> Boolean)? = null
    private fun computeDpi(w: Int, h: Int): Int = if (navDpi) MapEmbedDensity.dpi(w, h, 220).coerceIn(140, 320) else CarApps.phoneDpi(w, h)
    init {
        isOpaque = false
        surfaceTextureListener = this
        visibility = GONE
        tag = "helium_app_$slotName"
        contentDescription = "App window $slotName"
        applyPodOutline(this, curShape)
    }
    fun setShape(shape: String) {
        if (shape != curShape) {
            curShape = shape
            applyPodOutline(this, shape)
        }
    }
    fun updateArea() {
        if (visibility != VISIBLE || width <= 0 || height <= 0) {
            CarApps.area(slotName, null)
            return
        }
        val loc = IntArray(2)
        getLocationInWindow(loc)
        CarApps.area(slotName, intArrayOf(loc[0], loc[1], loc[0] + width, loc[1] + height))
    }
    fun rebindSurface() {
        val s = curSurface
        if (visibility == VISIBLE && s != null && s.isValid && curW > 0 && curH > 0) {
            val dpi = lastDpi.takeIf { it > 0 } ?: computeDpi(curW, curH)
            lastDpi = dpi
            CarApps.surface(context, slotName, s, curW, curH, dpi)
            updateArea()
        }
    }
    private fun pushSurface(st: SurfaceTexture, w: Int, h: Int) {
        st.setDefaultBufferSize(w, h)
        val old = curSurface
        val s = Surface(st)
        curSurface = s
        curW = w
        curH = h
        val dpi = computeDpi(w, h)
        lastDpi = dpi
        if (visibility == VISIBLE) CarApps.surface(context, slotName, s, w, h, dpi)
        old?.let { if (it !== s) runCatching { it.release() } }
        updateArea()
    }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (changedView !== this) return
        if (visibility != VISIBLE) CarApps.area(slotName, null) else rebindSurface()
    }
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (width > 0 && height > 0) pushSurface(surface, width, height)
    }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (width > 0 && height > 0) {
            surface.setDefaultBufferSize(width, height)
            val s = curSurface
            if (s != null && s.isValid) {
                curW = width
                curH = height
                lastDpi = computeDpi(width, height)
                if (visibility == VISIBLE) CarApps.surface(context, slotName, s, width, height, lastDpi)
                updateArea()
            } else pushSurface(surface, width, height)
        }
    }
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        CarApps.surface(context, slotName, null, 0, 0, 0)
        CarApps.area(slotName, null)
        curSurface?.let { runCatching { it.release() } }
        curSurface = null
        return true
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) invalidateOutline()
        updateArea()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!CarApps.attached(slotName)) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (curShape == "circle") {
                val rx = width * 0.5f
                val ry = height * 0.5f
                val dx = event.x - rx
                val dy = event.y - ry
                val r = minOf(rx, ry)
                if (dx * dx + dy * dy > r * r) return false
            }
            if (passThroughHit?.invoke(left + event.x, top + event.y) == true) return false
        }
        CarApps.touchIn(slotName, event)
        return true
    }
}
class AmniMapSurfaceView(context: Context, private val localPhone: Boolean) : TextureView(context), TextureView.SurfaceTextureListener {
    private var curSurface: Surface? = null
    private var curW = 0
    private var curH = 0
    private var lastDpi = 0
    private var curShape = "rect"
    private var lastLight = false
    var onReady: ((Boolean) -> Unit)? = null
    var passThroughHit: ((Float, Float) -> Boolean)? = null
    init {
        isOpaque = false
        surfaceTextureListener = this
        applyPodOutline(this, curShape)
    }
    fun setShape(shape: String, isLight: Boolean) {
        lastLight = isLight
        if (shape != curShape) {
            curShape = shape
            applyPodOutline(this, shape)
        }
    }
    fun updateArea() {
        if (visibility != VISIBLE || width <= 0 || height <= 0) { if (!localPhone) CarEmbed.area(null); return }
        if (!localPhone) {
            val loc = IntArray(2)
            getLocationInWindow(loc)
            CarEmbed.area(intArrayOf(loc[0], loc[1], loc[0] + width, loc[1] + height))
        }
    }
    private fun pushSurface(st: SurfaceTexture, w: Int, h: Int) {
        st.setDefaultBufferSize(w, h)
        val old = curSurface
        val s = Surface(st)
        curSurface = s
        curW = w
        curH = h
        val baseDpi = resources.displayMetrics.densityDpi
        val dpi = MapEmbedDensity.dpi(w, h, baseDpi)
        lastDpi = dpi
        if (!localPhone || (windowVisibility == VISIBLE && visibility == VISIBLE)) {
            CarEmbed.attach(context, CarEmbed.MAP_PKG)
            CarEmbed.surface(s, w, h, dpi, local = localPhone)
            AmniMapStudio.syncHostTheme(context, lastLight, curShape)
        }
        old?.let { if (it !== s) runCatching { it.release() } }
        updateArea()
        onReady?.invoke(true)
    }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (!localPhone || changedView !== this) return
        if (visibility != VISIBLE) {
            curSurface?.let { CarEmbed.release(it) }
        } else if (windowVisibility == VISIBLE) {
            val s = curSurface
            if (s != null && s.isValid && curW > 0 && curH > 0) {
                CarEmbed.attach(context, CarEmbed.MAP_PKG)
                CarEmbed.surface(s, curW, curH, lastDpi.coerceAtLeast(160), local = true)
                AmniMapStudio.syncHostTheme(context, lastLight, curShape)
            }
        }
    }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (!localPhone) return
        if (visibility != VISIBLE) {
            curSurface?.let { CarEmbed.release(it) }
        } else if (this.visibility == VISIBLE) {
            val s = curSurface
            if (s != null && s.isValid && curW > 0 && curH > 0) {
                CarEmbed.attach(context, CarEmbed.MAP_PKG)
                CarEmbed.surface(s, curW, curH, lastDpi.coerceAtLeast(160), local = true)
                AmniMapStudio.syncHostTheme(context, lastLight, curShape)
            }
        }
    }
    fun reattach() {
        CarEmbed.reattach(context, CarEmbed.MAP_PKG)
        val s = curSurface
        if (s != null && s.isValid && curW > 0 && curH > 0) CarEmbed.surface(s, curW, curH, lastDpi.coerceAtLeast(160), local = localPhone)
    }
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (width > 0 && height > 0) pushSurface(surface, width, height)
    }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (width > 0 && height > 0) {
            surface.setDefaultBufferSize(width, height)
            val s = curSurface
            if (s != null && s.isValid) {
                curW = width
                curH = height
                val dpi = MapEmbedDensity.dpi(width, height, resources.displayMetrics.densityDpi)
                lastDpi = dpi
                if (!localPhone || (windowVisibility == VISIBLE && visibility == VISIBLE)) {
                    CarEmbed.surface(s, width, height, dpi, local = localPhone)
                    AmniMapStudio.syncHostTheme(context, lastLight, curShape)
                }
                updateArea()
            } else pushSurface(surface, width, height)
        }
    }
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        curSurface?.let {
            CarEmbed.release(it)
            runCatching { it.release() }
        }
        curSurface = null
        if (!localPhone) CarEmbed.area(null)
        onReady?.invoke(false)
        return true
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) invalidateOutline()
        updateArea()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (curShape == "circle") {
                val rx = width * 0.5f
                val ry = height * 0.5f
                val dx = event.x - rx
                val dy = event.y - ry
                val r = minOf(rx, ry)
                if (dx * dx + dy * dy > r * r) return false
            }
            if (passThroughHit?.invoke(left + event.x, top + event.y) == true) return false
        }
        if (localPhone) {
            CarEmbed.touch(event, 0f, 0f, width.toFloat(), height.toFloat())
            return true
        }
        return super.onTouchEvent(event)
    }
}
class CarKeyboardView(
    context: Context,
    private val onChar: (String) -> Unit,
    private val onBack: () -> Unit,
    private val onClear: () -> Unit,
    private val onGo: () -> Unit,
    private val onVoice: () -> Unit,
    private val onClose: () -> Unit
) : LinearLayout(context) {
    private val previewView: TextView
    private val buf = StringBuilder()
    private val keyViews = ArrayList<TextView>()
    private val rows = listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
    init {
        orientation = VERTICAL
        setBackgroundColor(0xEE0B0E14.toInt())
        val pad = dp(8)
        setPadding(pad, pad, pad, pad)
        val top = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        previewView = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.MONOSPACE
            hint = "Type or tap VOICE..."
            setHintTextColor(0xFF8899AA.toInt())
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = pillBg(0xFF1A202C.toInt(), 0xFF3A4556.toInt())
        }
        top.addView(previewView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        top.addView(keyBtn("VOICE", 0xFF00C982.toInt(), 0xFF05070A.toInt()) { onVoice() }, btnParams(dp(72)))
        top.addView(keyBtn("CLR", 0xFF283140.toInt(), Color.WHITE) { buf.clear(); updatePreview(); onClear() }, btnParams(dp(56)))
        top.addView(keyBtn("X", 0xFF4A2028.toInt(), Color.WHITE) { onClose() }, btnParams(dp(48)))
        addView(top, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        rows.forEach { row ->
            val rl = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
            row.forEach { ch ->
                val s = ch.toString()
                rl.addView(keyBtn(s, 0xFF1F2633.toInt(), Color.WHITE) { buf.append(s.lowercase()); updatePreview(); onChar(s.lowercase()) }, LayoutParams(0, dp(42), 1f).apply { setMargins(dp(2), dp(3), dp(2), dp(2)) })
            }
            addView(rl, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        val bot = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
        bot.addView(keyBtn("@", 0xFF1F2633.toInt(), Color.WHITE) { buf.append('@'); updatePreview(); onChar("@") }, LayoutParams(0, dp(44), 0.55f).apply { setMargins(dp(2), dp(4), dp(2), 0) })
        bot.addView(keyBtn(".", 0xFF1F2633.toInt(), Color.WHITE) { buf.append('.'); updatePreview(); onChar(".") }, LayoutParams(0, dp(44), 0.55f).apply { setMargins(dp(2), dp(4), dp(2), 0) })
        bot.addView(keyBtn("SPACE", 0xFF1F2633.toInt(), Color.WHITE) { buf.append(' '); updatePreview(); onChar(" ") }, LayoutParams(0, dp(44), 2.1f).apply { setMargins(dp(3), dp(4), dp(3), 0) })
        bot.addView(keyBtn("BKSP", 0xFF2C3646.toInt(), Color.WHITE) { if (buf.isNotEmpty()) buf.deleteCharAt(buf.length - 1); updatePreview(); onBack() }, LayoutParams(0, dp(44), 1.1f).apply { setMargins(dp(3), dp(4), dp(3), 0) })
        bot.addView(keyBtn("GO", 0xFF00FF9D.toInt(), 0xFF05070A.toInt()) { onGo() }, LayoutParams(0, dp(44), 1.2f).apply { setMargins(dp(3), dp(4), dp(3), 0) })
        addView(bot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    fun resetText(t: String = "", hintText: String = "Type or tap VOICE...") {
        buf.clear()
        buf.append(t)
        previewView.hint = hintText
        updatePreview()
    }
    fun currentText(): String = buf.toString()
    fun applyTypeface(tf: Typeface) {
        previewView.typeface = tf
        keyViews.forEach { it.typeface = tf }
    }
    private fun updatePreview() { previewView.text = buf.toString() }
    private fun keyBtn(lbl: String, bg: Int, fg: Int, act: () -> Unit): TextView = TextView(context).apply {
        text = lbl
        setTextColor(fg)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = pillBg(bg, 0xFF3A4556.toInt())
        setOnClickListener { act() }
        keyViews += this
    }
    private fun btnParams(w: Int) = LayoutParams(w, dp(38)).apply { marginStart = dp(6) }
    private fun pillBg(fill: Int, stroke: Int) = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(fill); setStroke(dp(1), stroke) }
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt().coerceAtLeast(1)
}
class HeliumDashFrame(
    context: Context,
    controller: DriveController,
    forceTutorial: Boolean = false,
    private val carMode: Boolean = false,
    private val surfaceDisplayId: Int = Display.DEFAULT_DISPLAY,
    startSettingsTab: Int = -1
) : FrameLayout(context) {
    private enum class KbTarget { MAP, TILE, WEB_TYPE, WEB_SEARCH }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val dash = HeliumDriveView(context, controller, forceTutorial, carMode, surfaceDisplayId, startSettingsTab)
    private val app = context.applicationContext as AmniDriveApp
    private var amniMapView: AmniMapSurfaceView? = null
    private var fallbackMapView: HeliumMapView? = null
    private var navTileView: AppTileView? = null
    private var mediaTileView: AppTileView? = null
    private var tileView: AppTileView? = null
    private var webPanelView: CarWebPanelView? = null
    private var keyboardView: CarKeyboardView? = null
    private var kbTarget: KbTarget = KbTarget.MAP
    private var focusDockPill: TextView? = null
    private var mapInstalled = false
    private var lastKbPulse = 0L
    private var lastVoicePulse = 0L
    private var lastGmapsPulse = 0L
    private var lastCookiePulse = 0L
    private var currentFont = AppFont.ATKINSON_BOLD
    private var currentPalette: AmniPalette = paletteFor(AmniPreset.AMNI_DARK, null)
    private var webModeActive = false
    private var lastLightBars: Boolean? = null
    private var lastOverlaySnap: HeliumDriveView.LayoutSnapshot? = null
    init {
        mapInstalled = runCatching { context.packageManager.getPackageInfo(CarEmbed.MAP_PKG, 0); true }.getOrDefault(false)
        addView(dash, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        dash.onLayoutSnapshot = { snap -> lastOverlaySnap = snap; syncOverlays(snap) }
        dash.onTileOpen = { entry ->
            webModeActive = false
            hideKeyboard()
            webPanelView?.let { it.pauseWeb(); it.visibility = View.GONE }
            mediaTileView?.let { it.visibility = View.GONE; CarApps.area(CarApps.MEDIA, null) }
            CarApps.close(CarApps.MEDIA)
            val tv = ensureTileView()
            tv.setShape("rect")
            tv.visibility = View.VISIBLE
            tv.rebindSurface()
            CarApps.open(context, CarApps.TILE, entry.packageName)
        }
        dash.onWebOpen = { entry, sourcePkg ->
            webModeActive = true
            hideKeyboard()
            tileView?.let { it.visibility = View.GONE; CarApps.area(CarApps.TILE, null) }
            val wv = ensureWebPanelView()
            wv.applyStyle(currentPalette, AppFont.typefaceFor(context, currentFont))
            wv.openEntry(entry, sourcePkg)
            wv.resumeWeb()
            wv.visibility = View.VISIBLE
        }
        dash.onNavFocus = {
            webModeActive = false
            hideKeyboard()
            webPanelView?.let { it.pauseWeb(); it.visibility = View.GONE }
            tileView?.let { it.visibility = View.GONE; CarApps.area(CarApps.TILE, null) }
            CarApps.close(CarApps.TILE)
            if (DashChoices.resolveMapPkg(context) == CarEmbed.MAP_PKG) amniMapView?.reattach()
            lastOverlaySnap?.let { s -> syncOverlays(s) }
        }
        dash.onTileBack = {
            if (webModeActive) webPanelView?.goBack()
            else CarApps.sendKeyCode(CarApps.TILE, KeyEvent.KEYCODE_BACK)
        }
        dash.onTileKeyboard = {
            if (webModeActive) showKeyboard(KbTarget.WEB_TYPE, "", "Type into page...")
            else {
                CarApps.lastEditorSlot = CarApps.TILE
                showKeyboard(KbTarget.TILE, "", "Type into app...")
            }
        }
    }
    private fun ensureMapView(): View {
        val useAmniMap = mapInstalled && (carMode || !CarEmbed.carMap.value)
        if (useAmniMap) {
            fallbackMapView?.visibility = View.GONE
            return amniMapView ?: AmniMapSurfaceView(context, localPhone = !carMode).also { v ->
                v.passThroughHit = { px, py -> dash.hasUiButtonAt(px, py) }
                amniMapView = v
                addView(v, LayoutParams(0, 0))
            }
        }
        amniMapView?.visibility = View.GONE
        return fallbackMapView ?: HeliumMapView(context, app.tileStore).also { v ->
            v.passThroughHit = { px, py -> dash.hasUiButtonAt(px, py) }
            fallbackMapView = v
            addView(v, LayoutParams(0, 0))
        }
    }
    private fun ensureNavTileView(): AppTileView = navTileView ?: AppTileView(context, CarApps.NAV, navDpi = true).also { v ->
        v.passThroughHit = { px, py -> dash.hasUiButtonAt(px, py) }
        navTileView = v
        addView(v, LayoutParams(0, 0))
    }
    private fun ensureMediaTileView(): AppTileView = mediaTileView ?: AppTileView(context, CarApps.MEDIA).also { v ->
        v.passThroughHit = { px, py -> dash.hasUiButtonAt(px, py) }
        mediaTileView = v
        addView(v, LayoutParams(0, 0))
    }
    private fun ensureTileView(): AppTileView = tileView ?: AppTileView(context, CarApps.TILE).also { v ->
        v.passThroughHit = { px, py -> dash.hasUiButtonAt(px, py) }
        tileView = v
        addView(v, LayoutParams(0, 0))
    }
    private fun ensureWebPanelView(): CarWebPanelView = webPanelView ?: CarWebPanelView(context, carMode).also { v ->
        v.onRequestKeyboard = { searchMode, initialText, hintText ->
            showKeyboard(if (searchMode) KbTarget.WEB_SEARCH else KbTarget.WEB_TYPE, initialText, hintText)
        }
        webPanelView = v
        addView(v, LayoutParams(0, 0))
    }
    private fun showKeyboard(target: KbTarget, initial: String = "", hintText: String = "Type or tap VOICE...") {
        kbTarget = target
        val kb = keyboardView ?: CarKeyboardView(
            context,
            onChar = { s ->
                val cur = keyboardView?.currentText().orEmpty()
                when (kbTarget) {
                    KbTarget.TILE -> CarApps.sendText(CarApps.lastEditorSlot, s)
                    KbTarget.WEB_TYPE -> webPanelView?.setInputText(cur)
                    KbTarget.WEB_SEARCH -> Unit
                    KbTarget.MAP -> if (DashChoices.resolveMapPkg(context) == CarEmbed.MAP_PKG) CarEmbed.sendQuery(cur, submit = false)
                }
            },
            onBack = {
                val cur = keyboardView?.currentText().orEmpty()
                when (kbTarget) {
                    KbTarget.TILE -> CarApps.sendKeyCode(CarApps.lastEditorSlot, KeyEvent.KEYCODE_DEL)
                    KbTarget.WEB_TYPE -> webPanelView?.setInputText(cur)
                    KbTarget.WEB_SEARCH -> Unit
                    KbTarget.MAP -> if (DashChoices.resolveMapPkg(context) == CarEmbed.MAP_PKG) CarEmbed.sendQuery(cur, submit = false)
                }
            },
            onClear = {
                when (kbTarget) {
                    KbTarget.WEB_TYPE -> webPanelView?.clearInput()
                    KbTarget.MAP -> if (DashChoices.resolveMapPkg(context) == CarEmbed.MAP_PKG) CarEmbed.sendQuery("", submit = false)
                    else -> Unit
                }
            },
            onGo = {
                val cur = keyboardView?.currentText().orEmpty()
                when (kbTarget) {
                    KbTarget.TILE -> CarApps.sendKeyCode(CarApps.lastEditorSlot, KeyEvent.KEYCODE_ENTER)
                    KbTarget.WEB_TYPE -> webPanelView?.submitOrSearch(cur, forceSearch = false)
                    KbTarget.WEB_SEARCH -> webPanelView?.submitOrSearch(cur, forceSearch = true)
                    KbTarget.MAP -> {
                        val chosenMap = DashChoices.resolveMapPkg(context)
                        if (chosenMap == CarEmbed.MAP_PKG) CarEmbed.sendQuery(cur, submit = true, autoGo = false)
                        else if (cur.isNotBlank()) CarApps.openGeoQuery(context, CarApps.NAV, chosenMap, cur, navigate = false)
                    }
                }
                hideKeyboard()
            },
            onVoice = {
                val mode = kbTarget
                hideKeyboard()
                if (mode == KbTarget.WEB_SEARCH || mode == KbTarget.WEB_TYPE) VoiceSearch.listen(context, {}) { spoken ->
                    val q = spoken?.trim().orEmpty()
                    if (q.isNotEmpty()) webPanelView?.submitOrSearch(q, forceSearch = mode == KbTarget.WEB_SEARCH)
                } else dash.triggerVoiceSearch()
            },
            onClose = { hideKeyboard() }
        ).also { v ->
            keyboardView = v
            addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        }
        kb.applyTypeface(AppFont.typefaceFor(context, currentFont))
        kb.resetText(initial, hintText)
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
        if (lastLightBars != snap.isLight) {
            lastLightBars = snap.isLight
            (context as? android.app.Activity)?.window?.let { win ->
                androidx.core.view.WindowInsetsControllerCompat(win, win.decorView).apply {
                    isAppearanceLightStatusBars = snap.isLight
                    isAppearanceLightNavigationBars = snap.isLight
                }
            }
        }
        val fontChanged = snap.appFont != currentFont
        if (fontChanged) {
            currentFont = snap.appFont
            keyboardView?.applyTypeface(AppFont.typefaceFor(context, currentFont))
        }
        currentPalette = snap.palette
        if (webPanelView != null) webPanelView?.applyStyle(currentPalette, AppFont.typefaceFor(context, currentFont))
        val chosenMapPkg = DashChoices.resolveMapPkg(context)
        val useThirdPartyNav = chosenMapPkg != CarEmbed.MAP_PKG
        val allowLiveWindowHere = CarApps.ready.value && (carMode || !CarSession.live.value)
        val mapRectOk = snap.screen == 0 && snap.mapRect.width() > 40 && snap.mapRect.height() > 40
        val showMap = if (useThirdPartyNav) (mapRectOk && allowLiveWindowHere) else mapRectOk
        if (!useThirdPartyNav && showMap) {
            navTileView?.let { if (it.visibility == View.VISIBLE) { it.visibility = View.GONE; CarApps.area(CarApps.NAV, null) } }
            CarApps.close(CarApps.NAV)
            val mv = ensureMapView()
            place(mv, snap.mapRect)
            if (mv is HeliumMapView) {
                applyPodOutline(mv, snap.mapShape)
                mv.setBasemap(snap.basemap, snap.isLight)
                mv.setAccent(snap.accentArgb)
                mv.setLocation(app.tracker.location.value)
            } else if (mv is AmniMapSurfaceView) {
                mv.setShape(snap.mapShape, snap.isLight)
                mv.updateArea()
            }
        } else if (useThirdPartyNav && showMap) {
            amniMapView?.let { it.visibility = View.GONE; if (carMode) CarEmbed.area(null) }
            fallbackMapView?.visibility = View.GONE
            val ntv = ensureNavTileView()
            ntv.setShape(snap.mapShape)
            place(ntv, snap.mapRect)
            ntv.rebindSurface()
            CarApps.open(context, CarApps.NAV, chosenMapPkg)
        } else {
            amniMapView?.let { it.visibility = View.GONE; if (carMode) CarEmbed.area(null) }
            fallbackMapView?.visibility = View.GONE
            navTileView?.let { if (it.visibility == View.VISIBLE) { it.visibility = View.GONE; CarApps.area(CarApps.NAV, null) } }
        }
        val liveMediaPkg = dash.resolveDashMediaPkg()
        val showMedia = snap.screen == 0 && allowLiveWindowHere && liveMediaPkg != null && snap.mediaRect.width() > 110 && snap.mediaRect.height() > 110
        if (showMedia) {
            CarApps.close(CarApps.TILE)
            val mtv = ensureMediaTileView()
            mtv.setShape(snap.mediaShape)
            place(mtv, snap.mediaRect)
            mtv.rebindSurface()
            CarApps.open(context, CarApps.MEDIA, liveMediaPkg!!)
        } else {
            mediaTileView?.let { if (it.visibility == View.VISIBLE) { it.visibility = View.GONE; CarApps.area(CarApps.MEDIA, null) } }
            if (snap.screen == 5) CarApps.close(CarApps.MEDIA)
        }
        val mapLiveReady = if (useThirdPartyNav) (showMap && CarApps.attached(CarApps.NAV)) else showMap
        val mediaLiveReady = showMedia && CarApps.attached(CarApps.MEDIA)
        dash.setEmbedFlags(HeliumCore.embedMaskForSlots(mapLiveReady, mediaLiveReady))
        val tileAreaOk = snap.screen == 5 && snap.tileRect.width() > 40 && snap.tileRect.height() > 40
        if (tileAreaOk && webModeActive) {
            tileView?.let { it.visibility = View.GONE; CarApps.area(CarApps.TILE, null) }
            val wv = ensureWebPanelView()
            place(wv, snap.tileRect)
            wv.resumeWeb()
        } else {
            webPanelView?.let { if (it.visibility == View.VISIBLE) { it.pauseWeb(); it.visibility = View.GONE } }
            if (snap.screen != 5) {
                webModeActive = false
                if (kbTarget != KbTarget.MAP && !(snap.screen == 0 && (showMedia || (useThirdPartyNav && showMap)) && kbTarget == KbTarget.TILE)) hideKeyboard()
            }
            val showTile = tileAreaOk && CarApps.ready.value
            if (showTile) {
                val tv = ensureTileView()
                tv.setShape("rect")
                place(tv, snap.tileRect)
                tv.rebindSurface()
            } else {
                tileView?.let { it.visibility = View.GONE; CarApps.area(CarApps.TILE, null) }
            }
        }
        val showFocusPill = snap.screen == 0 && snap.focusMode
        if (showFocusPill) {
            val pill = ensureFocusDockPill()
            val d = resources.displayMetrics.density
            pill.typeface = AppFont.typefaceFor(context, currentFont)
            pill.setTextColor(snap.palette.ink)
            pill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20f * d
                setColor((snap.palette.panel and 0x00FFFFFF) or 0xEB000000.toInt())
                setStroke((1.5f * d).toInt().coerceAtLeast(1), snap.palette.acc)
            }
            pill.visibility = View.VISIBLE
            pill.bringToFront()
        } else {
            focusDockPill?.visibility = View.GONE
        }
        keyboardView?.takeIf { it.visibility == View.VISIBLE }?.bringToFront()
    }
    private fun ensureFocusDockPill(): TextView = focusDockPill ?: TextView(context).apply {
        val d = resources.displayMetrics.density
        text = "SHOW DOCK"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
        gravity = Gravity.CENTER
        elevation = 16f * d
        setOnClickListener { dash.exitFocusMode() }
        val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            topMargin = (38 * d).toInt()
            rightMargin = (27 * d).toInt()
        }
        addView(this, lp)
    }.also { focusDockPill = it }
    fun startHost() {
        if (carMode) app.tracker.acquire(this)
        dash.startHost()
        scope.launch {
            app.tracker.location.collectLatest { loc ->
                if (loc != null) {
                    if (mapInstalled) CarEmbed.sendLocation(loc)
                    fallbackMapView?.setLocation(loc)
                }
            }
        }
        scope.launch {
            WebLoginActivity.syncPulse.collectLatest { ts ->
                if (ts > 0L && ts != lastCookiePulse) {
                    lastCookiePulse = ts
                    if (webModeActive) webPanelView?.reloadCookies()
                }
            }
        }
        lastKbPulse = CarEmbed.kbPulse.value
        lastVoicePulse = CarEmbed.voicePulse.value
        lastGmapsPulse = CarEmbed.gmapsPulse.value?.at ?: 0L
        scope.launch {
            CarEmbed.kbPulse.collectLatest { ts ->
                if (ts > 0L && ts != lastKbPulse) {
                    lastKbPulse = ts
                    if (carMode || !CarEmbed.carMap.value) showKeyboard(KbTarget.MAP, "", "Search Amni-Map or tap VOICE...")
                }
            }
        }
        scope.launch {
            CarEmbed.voicePulse.collectLatest { ts ->
                if (ts > 0L && ts != lastVoicePulse) {
                    lastVoicePulse = ts
                    if (carMode || !CarEmbed.carMap.value) dash.triggerVoiceSearch()
                }
            }
        }
        scope.launch {
            CarEmbed.gmapsPulse.collectLatest { req ->
                if (req != null && req.at > 0L && req.at != lastGmapsPulse) {
                    lastGmapsPulse = req.at
                    if (carMode || !CarEmbed.carMap.value) {
                        val gmapsOk = runCatching { context.packageManager.getLaunchIntentForPackage(DashChoices.GMAPS_PKG) != null }.getOrDefault(false)
                        val targetPkg = if (gmapsOk) DashChoices.GMAPS_PKG else DashChoices.resolveMapPkg(context)
                        if (targetPkg != CarEmbed.MAP_PKG) DashChoices.setMapPkg(context, targetPkg)
                        CarApps.openGeoQuery(context, CarApps.NAV, if (targetPkg != CarEmbed.MAP_PKG) targetPkg else DashChoices.GMAPS_PKG, req.query, navigate = false)
                        VoiceSearch.postStatus("Searching ${req.query} in Google Maps", 3800L)
                        lastOverlaySnap?.let { s -> syncOverlays(s) }
                    }
                }
            }
        }
        scope.launch { DashChoices.changed.collectLatest { lastOverlaySnap?.let { s -> syncOverlays(s) } } }
        scope.launch { CarApps.ready.collectLatest { lastOverlaySnap?.let { s -> syncOverlays(s) } } }
        scope.launch { CarApps.attachedSlots.collectLatest { lastOverlaySnap?.let { s -> syncOverlays(s) } } }
        scope.launch { dash.activeMediaPkg.collectLatest { lastOverlaySnap?.let { s -> syncOverlays(s) } } }
        scope.launch { CarSession.live.collectLatest { lastOverlaySnap?.let { s -> syncOverlays(s) } } }
        scope.launch {
            CarApps.editor.collectLatest { ed -> if (ed != null && (carMode || !CarSession.live.value)) showKeyboard(KbTarget.TILE, "", "Type into app...") }
        }
        if (!carMode) {
            scope.launch {
                CarEmbed.carMap.collectLatest { lastOverlaySnap?.let { s -> syncOverlays(s) } }
            }
        }
    }
    fun stopHost() {
        if (carMode) app.tracker.release(this)
        webPanelView?.pauseWeb()
        dash.stopHost()
    }
    fun destroyHost() {
        if (carMode) app.tracker.release(this)
        hideKeyboard()
        scope.cancel()
        webPanelView?.destroyWeb()
        webPanelView = null
        fallbackMapView?.destroy()
        dash.destroyHost()
    }
}
