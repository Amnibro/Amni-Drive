package com.amni.drive.ui
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.amni.drive.helium.HeliumCore
import kotlinx.coroutines.flow.MutableStateFlow
class WebLoginActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_LABEL = "label"
        val syncPulse = MutableStateFlow(0L)
        fun cleanChromeUserAgent(raw: String): String = HeliumCore.cleanChromeUa(raw) ?: raw.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
        fun desktopUserAgent(raw: String): String = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) ${Regex("Chrome/[\\d.]+").find(raw)?.value ?: "Chrome/131.0.0.0"} Safari/537.36"
        fun open(ctx: Context, url: String, label: String): Boolean {
            val appCtx = ctx.applicationContext
            val intent = Intent(appCtx, WebLoginActivity::class.java).putExtra(EXTRA_URL, url).putExtra(EXTRA_LABEL, label).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle())
                else appCtx.startActivity(intent)
                true
            }.onFailure { Log.w("Amni.WebLogin", "open failed: ${it.message}") }.getOrDefault(false)
        }
    }
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt().coerceAtLeast(1)
    private fun pill(fill: Int, stroke: Int) = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(fill); setStroke(dp(1), stroke) }
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val startUrl = intent.getStringExtra(EXTRA_URL) ?: "https://m.youtube.com"
        val startLabel = intent.getStringExtra(EXTRA_LABEL) ?: "Car Web Sign-In"
        val p = paletteFor(AmniPreset.AMNI_DARK, null)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p.bg) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(p.panel); gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)) }
        var web: WebView? = null
        val back = TextView(this).apply {
            text = "<"
            setTextColor(p.ink)
            typeface = Typeface.DEFAULT_BOLD
            background = pill(p.panel2, p.line)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            setOnClickListener { if (web?.canGoBack() == true) web?.goBack() else finish() }
        }
        val titleView = TextView(this).apply {
            text = startLabel
            setTextColor(p.ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setSingleLine(true)
            setPadding(dp(10), 0, dp(10), 0)
        }
        val save = TextView(this).apply {
            text = "SAVE & SYNC"
            setTextColor(p.onAcc)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            background = pill(p.acc, p.acc)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { runCatching { CookieManager.getInstance().flush() }; syncPulse.value = SystemClock.uptimeMillis(); finish() }
        }
        bar.addView(back)
        bar.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(save)
        val wv = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.userAgentString = cleanChromeUserAgent(settings.userAgentString)
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            runCatching { val w = this; CookieManager.getInstance().apply { setAcceptCookie(true); setAcceptThirdPartyCookies(w, true) } }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    runCatching { CookieManager.getInstance().flush() }
                    view?.title?.takeIf { it.isNotBlank() }?.let { titleView.text = it }
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl(startUrl)
        }
        web = wv
        root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(wv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, ins ->
            val sys = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom)
            ins
        }
        setContentView(root)
    }
    override fun onPause() {
        runCatching { CookieManager.getInstance().flush() }
        syncPulse.value = SystemClock.uptimeMillis()
        super.onPause()
    }
}
