package com.amni.drive.helium
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import org.json.JSONObject
class CarWebPanelView(context: Context, private val carMode: Boolean = false) : FrameLayout(context) {
    var onRequestKeyboard: ((searchMode: Boolean, initialText: String, hintText: String) -> Unit)? = null
    private val mainHandler = Handler(Looper.getMainLooper())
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
    private val searchBtn = TextView(context)
    private val typeBtn = TextView(context)
    private val reloadBtn = TextView(context)
    private val modeBtn = TextView(context)
    private val signInBtn = TextView(context)
    private val fullscreenSlot = FrameLayout(context).apply { visibility = View.GONE; setBackgroundColor(Color.BLACK) }
    private val serviceChips = LinkedHashMap<String, TextView>()
    private var rawDefaultUa: String = ""
    private val web: WebView = buildWebView()
    init {
        isFocusable = true
        isFocusableInTouchMode = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        setBackgroundColor(pal.bg)
        topBar.setPadding(dp(7), dp(5), dp(7), dp(5))
        configurePill(backBtn, "<") { if (web.canGoBack()) web.goBack() }
        configurePill(fwdBtn, ">") { if (web.canGoForward()) web.goForward() }
        configurePill(searchBtn, "SEARCH") { onRequestKeyboard?.invoke(true, "", "Search ${currentEntry.label} or URL...") }
        configurePill(typeBtn, "TYPE") { triggerTypeAction() }
        configurePill(reloadBtn, "RELOAD") { web.reload() }
        configurePill(modeBtn, "MOBILE") { toggleDesktopMode() }
        configurePill(signInBtn, "SIGN IN") { WebLoginActivity.open(context, web.url ?: currentEntry.url, currentEntry.label) }
        topBar.addView(backBtn, chipLp())
        topBar.addView(fwdBtn, chipLp())
        topBar.addView(searchBtn, chipLp())
        topBar.addView(typeBtn, chipLp())
        topBar.addView(serviceScroll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(5); rightMargin = dp(5) })
        topBar.addView(reloadBtn, chipLp())
        topBar.addView(modeBtn, chipLp())
        topBar.addView(signInBtn, chipLp())
        WebAppEntry.CATALOG.forEach { entry ->
            val chip = TextView(context)
            configurePill(chip, entry.label) { openEntry(entry, null) }
            serviceChips[entry.id] = chip
            serviceRow.addView(chip, chipLp())
        }
        drmBanner.setPadding(dp(10), dp(5), dp(10), dp(5))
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
    private inner class WebInputBridge {
        @JavascriptInterface
        fun onEditableFocus(curVal: String?) {
            val v = curVal.orEmpty()
            mainHandler.post {
                if (carMode) onRequestKeyboard?.invoke(false, v, "Type in ${currentEntry.label}...")
                else showPhoneIme()
            }
        }
    }
    private fun showPhoneIme() {
        web.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(web, InputMethodManager.SHOW_IMPLICIT)
    }
    private fun triggerTypeAction() {
        web.requestFocus()
        val script = "(function(){function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();if(t==='TEXTAREA')return !e.disabled&&!e.readOnly;if(t!=='INPUT'||e.disabled||e.readOnly)return false;var k=(e.type||'text').toLowerCase();return ['button','submit','reset','checkbox','radio','range','file','hidden','image','color'].indexOf(k)<0;}var a=document.activeElement;if(!ed(a))a=window.__amniEl;if(!ed(a)){var all=document.querySelectorAll('input,textarea,[contenteditable=\"true\"],[contenteditable=\"\"]');for(var i=0;i<all.length;i++){var r=all[i].getBoundingClientRect();if(ed(all[i])&&r.width>8&&r.height>8){a=all[i];break;}}}if(ed(a)){window.__amniEl=a;a.focus();return JSON.stringify({ok:1,v:(a.isContentEditable?(a.textContent||''):(a.value||''))});}var sb=document.querySelector('button[aria-label*=\"search\" i],a[aria-label*=\"search\" i],[role=\"button\"][aria-label*=\"search\" i]');if(sb){sb.click();return JSON.stringify({ok:2,v:''});}return JSON.stringify({ok:0,v:''});})()"
        web.evaluateJavascript(script) { raw ->
            val clean = runCatching { if (raw != null && raw.startsWith("\"")) JSONObject("{\"r\":$raw}").getString("r") else raw.orEmpty() }.getOrDefault("")
            val obj = runCatching { JSONObject(clean) }.getOrNull()
            val ok = obj?.optInt("ok", 0) ?: 0
            val cur = obj?.optString("v", "").orEmpty()
            when {
                ok == 1 && !carMode -> showPhoneIme()
                ok == 1 -> onRequestKeyboard?.invoke(false, cur, "Type in ${currentEntry.label}...")
                ok == 2 -> mainHandler.postDelayed({
                    if (carMode) onRequestKeyboard?.invoke(false, "", "Type in ${currentEntry.label}...") else showPhoneIme()
                }, 250L)
                else -> onRequestKeyboard?.invoke(true, "", "Search ${currentEntry.label} or URL...")
            }
        }
    }
    fun resolveSearchOrUrl(rawQuery: String): String {
        val q = rawQuery.trim()
        if (q.startsWith("http://", true) || q.startsWith("https://", true)) return q
        if (!q.contains(' ') && q.contains('.') && q.length >= 4 && !q.startsWith('.')) return "https://$q"
        return currentEntry.buildSearchUrl(q)
    }
    fun setInputText(text: String) {
        val q = JSONObject.quote(text)
        val js = "(function(v){function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();return t==='TEXTAREA'||t==='INPUT';}var a=document.activeElement;if(!ed(a))a=window.__amniEl;if(!ed(a)){var all=document.querySelectorAll('input,textarea,[contenteditable=\"true\"]');for(var i=0;i<all.length;i++){var r=all[i].getBoundingClientRect();if(r.width>8&&r.height>8){a=all[i];break;}}}if(!a)return 0;window.__amniEl=a;a.focus();if(a.isContentEditable){a.textContent=v;}else{var p=a.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;var d=Object.getOwnPropertyDescriptor(p,'value');if(d&&d.set)d.set.call(a,v);else a.value=v;}a.dispatchEvent(new InputEvent('input',{bubbles:true,data:v,inputType:'insertText'}));a.dispatchEvent(new Event('change',{bubbles:true}));return 1;})($q)"
        web.evaluateJavascript(js, null)
    }
    fun clearInput() = setInputText("")
    fun submitOrSearch(text: String, forceSearch: Boolean) {
        val trimmed = text.trim()
        if (forceSearch) {
            if (trimmed.isNotEmpty()) web.loadUrl(resolveSearchOrUrl(trimmed))
            return
        }
        val q = JSONObject.quote(text)
        val js = "(function(v){function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();return t==='TEXTAREA'||t==='INPUT';}var a=document.activeElement;if(!ed(a))a=window.__amniEl;if(!ed(a))return '0';a.focus();if(a.isContentEditable){a.textContent=v;}else{var p=a.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;var d=Object.getOwnPropertyDescriptor(p,'value');if(d&&d.set)d.set.call(a,v);else a.value=v;}a.dispatchEvent(new InputEvent('input',{bubbles:true,data:v}));a.dispatchEvent(new Event('change',{bubbles:true}));var ko={key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true};a.dispatchEvent(new KeyboardEvent('keydown',ko));a.dispatchEvent(new KeyboardEvent('keypress',ko));a.dispatchEvent(new KeyboardEvent('keyup',ko));if(a.form){if(a.form.requestSubmit)a.form.requestSubmit();else a.form.submit();}return '1';})($q)"
        web.evaluateJavascript(js) { res ->
            if (res == "\"1\"") {
                web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            } else if (trimmed.isNotEmpty()) {
                web.loadUrl(resolveSearchOrUrl(trimmed))
            }
        }
    }
    private fun injectFocusHook() {
        val hook = "(function(){if(window.__amniHooked)return;window.__amniHooked=true;function ed(e){if(!e)return false;if(e.isContentEditable)return true;var t=(e.tagName||'').toUpperCase();if(t==='TEXTAREA')return !e.disabled&&!e.readOnly;if(t!=='INPUT'||e.disabled||e.readOnly)return false;var k=(e.type||'text').toLowerCase();return ['button','submit','reset','checkbox','radio','range','file','hidden','image','color'].indexOf(k)<0;}function notify(ev){var t=ev.target;if(ed(t)){window.__amniEl=t;if(window.AmniWebInput)window.AmniWebInput.onEditableFocus(t.isContentEditable?(t.textContent||''):(t.value||''));}}document.addEventListener('focusin',notify,true);document.addEventListener('click',notify,true);})()"
        web.evaluateJavascript(hook, null)
    }
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt().coerceAtLeast(1)
    private fun chipLp() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(3); rightMargin = dp(3) }
    private fun pillBg(fill: Int, stroke: Int) = GradientDrawable().apply { cornerRadius = dp(9).toFloat(); setColor(fill); setStroke(dp(1), stroke) }
    private fun configurePill(v: TextView, label: String, onClick: () -> Unit) {
        v.text = label
        v.setSingleLine(true)
        v.gravity = Gravity.CENTER
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        v.setPadding(dp(9), dp(5), dp(9), dp(5))
        v.setOnClickListener { onClick() }
    }
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun buildWebView(): WebView = WebView(context).apply {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isFocusable = true
        isFocusableInTouchMode = true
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
        addJavascriptInterface(WebInputBridge(), "AmniWebInput")
        setOnTouchListener { v, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN && !v.hasFocus()) v.requestFocus()
            false
        }
        runCatching { val w = this; CookieManager.getInstance().apply { setAcceptCookie(true); setAcceptThirdPartyCookies(w, true) } }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                val sch = u.scheme?.lowercase()
                return !(sch == "http" || sch == "https")
            }
            override fun onPageCommitVisible(view: WebView?, url: String?) {
                injectFocusHook()
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                injectFocusHook()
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
            if (intent != null) runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) else false
        } else false
        if (!launched) {
            val url = web.url ?: currentEntry.url
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
        web.requestFocus()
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
        val controls = listOf(backBtn, fwdBtn, typeBtn, reloadBtn, drmDismissBtn)
        controls.forEach { v ->
            v.typeface = tf
            v.setTextColor(pal.ink)
            v.background = pillBg(pal.panel2, pal.line)
        }
        searchBtn.typeface = tf
        searchBtn.setTextColor(pal.onAcc)
        searchBtn.background = pillBg(pal.acc, pal.acc)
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
    fun goBack() {
        if (web.canGoBack()) web.goBack()
    }
    fun destroyWeb() {
        hideCustomView()
        runCatching { CookieManager.getInstance().flush() }
        runCatching { web.stopLoading(); web.loadUrl("about:blank"); web.destroy() }
    }
}
