package com.amni.drive.helium
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.amni.drive.ui.AmniPalette
import com.amni.drive.ui.AmniPreset
import com.amni.drive.ui.WebAppEntry
import com.amni.drive.ui.WebLoginActivity
import com.amni.drive.ui.paletteFor
class CarWebPanelView(context: Context, private val carMode: Boolean = false) : FrameLayout(context) {
    private var pal: AmniPalette = paletteFor(AmniPreset.AMNI_DARK, null)
    private var tf: Typeface = Typeface.DEFAULT_BOLD
    private var currentEntry: WebAppEntry = WebAppEntry.CATALOG.first()
    private var desktopMode: Boolean = false
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var fallbackPkg: String? = null
    private val mainCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val topBar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val serviceRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val serviceScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(serviceRow) }
    private val drmBanner = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE }
    private val drmText = TextView(context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); maxLines = 2 }
    private val phoneFallbackBtn = TextView(context)
    private val drmDismissBtn = TextView(context)
    private val backBtn = TextView(context)
    private val fwdBtn = TextView(context)
    private val reloadBtn = TextView(context)
    private val modeBtn = TextView(context)
    private val signInBtn = TextView(context)
    private val fullscreenSlot = FrameLayout(context).apply { visibility = View.GONE; setBackgroundColor(Color.BLACK) }
    private val serviceChips = LinkedHashMap<String, TextView>()
    private val web: WebView = buildWebView()
    private var rawDefaultUa: String = ""
    init {
        setBackgroundColor(pal.bg)
        topBar.setPadding(dp(8), dp(6), dp(8), dp(6))
        configurePill(backBtn, "<") { if (web.canGoBack()) web.goBack() }
        configurePill(fwdBtn, ">") { if (web.canGoForward()) web.goForward() }
        configurePill(reloadBtn, "RELOAD") { web.reload() }
        configurePill(modeBtn, "MOBILE") { toggleDesktopMode() }
        configurePill(signInBtn, "SIGN IN") { WebLoginActivity.open(context, web.url ?: currentEntry.url, currentEntry.label) }
        topBar.addView(backBtn, chipLp())
        topBar.addView(fwdBtn, chipLp())
        topBar.addView(reloadBtn, chipLp())
        topBar.addView(serviceScroll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(6); rightMargin = dp(6) })
        topBar.addView(modeBtn, chipLp())
        topBar.addView(signInBtn, chipLp())
        WebAppEntry.CATALOG.take(12).forEach { entry ->
            val chip = TextView(context)
            configurePill(chip, entry.label) { openEntry(entry, null) }
            serviceChips[entry.id] = chip
            serviceRow.addView(chip, chipLp())
        }
        drmBanner.setPadding(dp(10), dp(6), dp(10), dp(6))
        configurePill(phoneFallbackBtn, "PHONE + CAR AUDIO") { openOnPhoneForCarAudio() }
        configurePill(drmDismissBtn, "HIDE") { drmBanner.visibility = View.GONE }
        drmBanner.addView(drmText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        drmBanner.addView(phoneFallbackBtn, chipLp())
        drmBanner.addView(drmDismissBtn, chipLp())
        mainCol.addView(topBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        mainCol.addView(drmBanner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        mainCol.addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(mainCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(fullscreenSlot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        applyStyle(pal, tf)
    }
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt().coerceAtLeast(1)
    private fun chipLp() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(4); rightMargin = dp(4) }
    private fun pillBg(fill: Int, stroke: Int) = GradientDrawable().apply { cornerRadius = dp(9).toFloat(); setColor(fill); setStroke(dp(1), stroke) }
    private fun configurePill(v: TextView, label: String, onClick: () -> Unit) {
        v.text = label
        v.setSingleLine(true)
        v.gravity = Gravity.CENTER
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        v.setPadding(dp(10), dp(6), dp(10), dp(6))
        v.setOnClickListener { onClick() }
    }
    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(): WebView = WebView(context).apply {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        rawDefaultUa = settings.userAgentString
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.userAgentString = WebLoginActivity.cleanChromeUserAgent(rawDefaultUa)
        runCatching { val w = this; CookieManager.getInstance().apply { setAcceptCookie(true); setAcceptThirdPartyCookies(w, true) } }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                val sch = u.scheme?.lowercase()
                if (sch == "http" || sch == "https") return false
                return true
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                runCatching { CookieManager.getInstance().flush() }
            }
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    drmText.text = "${currentEntry.label} could not load in-panel. Tap PHONE + CAR AUDIO or SIGN IN."
                    drmBanner.visibility = View.VISIBLE
                }
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest?) {
                val r = request ?: return
                val allowed = r.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }.toTypedArray()
                if (allowed.isNotEmpty()) r.grant(allowed) else r.deny()
            }
            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                hideCustomView()
                customView = view
                customCallback = callback
                fullscreenSlot.removeAllViews()
                fullscreenSlot.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                fullscreenSlot.visibility = View.VISIBLE
                fullscreenSlot.bringToFront()
            }
            override fun onHideCustomView() {
                hideCustomView()
            }
        }
    }
    private fun hideCustomView() {
        customView?.let { fullscreenSlot.removeView(it) }
        customView = null
        customCallback?.onCustomViewHidden()
        customCallback = null
        fullscreenSlot.visibility = View.GONE
    }
    private fun applyUserAgent() {
        val ua = if (desktopMode) WebLoginActivity.desktopUserAgent(rawDefaultUa) else WebLoginActivity.cleanChromeUserAgent(rawDefaultUa)
        web.settings.userAgentString = ua
        modeBtn.text = if (desktopMode) "DESKTOP" else "MOBILE"
    }
    private fun toggleDesktopMode() {
        desktopMode = !desktopMode
        applyUserAgent()
        stylePills()
        web.reload()
    }
    private fun openOnPhoneForCarAudio() {
        val pkg = fallbackPkg
        val launched = if (!pkg.isNullOrBlank()) {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) else false
        } else false
        if (!launched) {
            val url = web.url ?: currentEntry.url
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
    fun openEntry(entry: WebAppEntry, sourcePkg: String? = null) {
        currentEntry = entry
        fallbackPkg = sourcePkg
        desktopMode = entry.desktop
        applyUserAgent()
        if (entry.drmStrict) {
            drmText.text = if (carMode) "${entry.label}: EME DRM browser active. If HDCP L1 blocks car video, tap PHONE + CAR AUDIO." else "${entry.label}: DRM-safe EME browser. Tap SIGN IN to sync cookies or PHONE + CAR AUDIO for app playback."
            drmBanner.visibility = View.VISIBLE
        } else {
            drmBanner.visibility = View.GONE
        }
        stylePills()
        web.loadUrl(entry.url)
    }
    fun reloadCookies() {
        runCatching { CookieManager.getInstance().flush() }
        web.reload()
    }
    fun applyStyle(palette: AmniPalette, typeface: Typeface) {
        pal = palette
        tf = typeface
        setBackgroundColor(pal.bg)
        topBar.setBackgroundColor(pal.panel)
        drmBanner.setBackgroundColor(pal.panel2)
        drmText.setTextColor(pal.ink)
        drmText.typeface = tf
        stylePills()
    }
    private fun stylePills() {
        val controls = listOf(backBtn, fwdBtn, reloadBtn, drmDismissBtn)
        controls.forEach { v ->
            v.typeface = tf
            v.setTextColor(pal.ink)
            v.background = pillBg(pal.panel2, pal.line)
        }
        modeBtn.typeface = tf
        modeBtn.setTextColor(if (desktopMode) pal.onAcc else pal.ink)
        modeBtn.background = pillBg(if (desktopMode) pal.acc else pal.panel2, if (desktopMode) pal.acc else pal.line)
        signInBtn.typeface = tf
        signInBtn.setTextColor(pal.onAcc)
        signInBtn.background = pillBg(pal.acc, pal.acc)
        phoneFallbackBtn.typeface = tf
        phoneFallbackBtn.setTextColor(pal.onAcc)
        phoneFallbackBtn.background = pillBg(pal.acc, pal.acc)
        serviceChips.forEach { (id, v) ->
            val sel = id == currentEntry.id
            v.typeface = tf
            v.setTextColor(if (sel) pal.onAcc else pal.ink)
            v.background = pillBg(if (sel) pal.acc else pal.panel2, if (sel) pal.acc else pal.line)
        }
    }
    fun pauseWeb() {
        runCatching { CookieManager.getInstance().flush() }
        runCatching { web.onPause() }
    }
    fun resumeWeb() {
        runCatching { web.onResume() }
    }
    fun destroyWeb() {
        hideCustomView()
        runCatching { CookieManager.getInstance().flush() }
        runCatching { web.stopLoading(); web.loadUrl("about:blank"); web.destroy() }
    }
}
