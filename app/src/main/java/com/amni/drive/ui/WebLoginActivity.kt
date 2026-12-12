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
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.media.CarMediaControl
import com.amni.drive.media.MediaBrowserHub
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.update.OtaUpdater
import com.amni.drive.voice.VoiceSearch
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
data class WebAppEntry(val id: String, val label: String, val emoji: String, val url: String, val pkgHint: String = "", val desktop: Boolean = false, val drmStrict: Boolean = false, val nativePkgs: List<String> = emptyList()) {
    fun isStreamingApp(): Boolean = nativePkgs.isNotEmpty()
    fun findInstalledPackage(ctx: Context): String? = nativePkgs.firstOrNull { runCatching { ctx.packageManager.getLaunchIntentForPackage(it) != null }.getOrDefault(false) }
    fun buildSearchUrl(query: String): String {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        return when (id) {
            "youtube" -> "https://m.youtube.com/results?search_query=$enc"
            "netflix" -> "https://www.netflix.com/search?q=$enc"
            "disney" -> "https://www.disneyplus.com/search?q=$enc"
            "prime" -> "https://www.amazon.com/s?k=$enc&i=instant-video"
            "max" -> "https://play.max.com/search?q=$enc"
            "hulu" -> "https://www.hulu.com/search?q=$enc"
            "twitch" -> "https://m.twitch.tv/search?term=$enc"
            "plex" -> "https://watch.plex.tv/search?query=$enc"
            "tubi" -> "https://tubitv.com/search/$enc"
            else -> "https://www.google.com/search?q=$enc"
        }
    }
    companion object {
        val CATALOG = listOf(
            WebAppEntry("youtube", "YouTube", "YT", "https://m.youtube.com", "youtube", nativePkgs = listOf("com.google.android.youtube")),
            WebAppEntry("netflix", "Netflix", "NF", "https://www.netflix.com/browse", "netflix", desktop = true, drmStrict = true, nativePkgs = listOf("com.netflix.mediaclient")),
            WebAppEntry("disney", "Disney+", "D+", "https://www.disneyplus.com", "disney", desktop = true, drmStrict = true, nativePkgs = listOf("com.disney.disneyplus")),
            WebAppEntry("prime", "Prime Video", "PV", "https://www.amazon.com/gp/video/storefront", "primevideo", desktop = true, drmStrict = true, nativePkgs = listOf("com.amazon.avod.thirdpartyclient")),
            WebAppEntry("max", "Max", "MX", "https://play.max.com", "wbd.stream", desktop = true, drmStrict = true, nativePkgs = listOf("com.wbd.stream", "com.hbo.hbonow")),
            WebAppEntry("hulu", "Hulu", "HL", "https://www.hulu.com", "hulu", desktop = true, drmStrict = true, nativePkgs = listOf("com.hulu.plus", "com.hulu.livingroomplus")),
            WebAppEntry("twitch", "Twitch", "TW", "https://m.twitch.tv", "twitch", nativePkgs = listOf("tv.twitch.android.app")),
            WebAppEntry("plex", "Plex", "PX", "https://app.plex.tv/desktop", "plex", desktop = true, nativePkgs = listOf("com.plexapp.android")),
            WebAppEntry("tubi", "Tubi", "TB", "https://tubitv.com", "tubi", nativePkgs = listOf("com.tubitv")),
            WebAppEntry("pluto", "Pluto TV", "PL", "https://pluto.tv", "pluto", nativePkgs = listOf("tv.pluto.android")),
            WebAppEntry("amni-weather", "Amni-Weather", "WX", "https://amni-scient.com/weather/", "weather"),
            WebAppEntry("amni-chat", "Amni-Chat Web", "CH", "https://chat.amni-scient.com", "amniscient.chat"),
            WebAppEntry("google", "Web Search", "WW", "https://www.google.com", "")
        )
        fun matchPackage(pkg: String): WebAppEntry? {
            val id = HeliumCore.webAppIdForPkg(pkg)
            if (HeliumCore.available) return if (id != null && id >= 0) CATALOG.getOrNull(id) else null
            val low = pkg.lowercase()
            return when {
                low.contains("weather") -> CATALOG.firstOrNull { it.id == "amni-weather" }
                low.contains("amniscient.chat") -> CATALOG.firstOrNull { it.id == "amni-chat" }
                else -> null
            }
        }
    }
}
fun openOrInstallAmniMap(ctx: Context, scope: CoroutineScope) {
    val launch = ctx.packageManager.getLaunchIntentForPackage(CarEmbed.MAP_PKG)
    if (launch != null) {
        var cur: Context? = ctx
        var act: android.app.Activity? = null
        while (cur is android.content.ContextWrapper) {
            if (cur is android.app.Activity) { act = cur; break }
            cur = cur.baseContext
        }
        runCatching {
            if (act != null) act.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            else ctx.applicationContext.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle())
        }
        return
    }
    val entry = OtaUpdater.state.value.apps.firstOrNull { it.app.id == "amni-map" }?.app ?: OtaUpdater.FALLBACK_CATALOG.first()
    scope.launch(Dispatchers.IO) { OtaUpdater.downloadAndInstall(ctx, entry.id, "${entry.name} ${entry.versionName}", entry.downloadUrl, entry.sha256) }
}
fun voicePlay(ctx: Context, onMapSearch: (() -> Unit)? = null, onState: (String) -> Unit = {}) {
    VoiceSearch.listen(ctx, onState = onState) { spoken ->
        val q = spoken?.trim().orEmpty()
        if (q.isEmpty()) return@listen
        val kind = HeliumCore.voiceIntentKind(q)
        val arg = HeliumCore.voiceIntentQuery(q).ifBlank { q }
        when (kind) {
            3 -> {
                val (pref, inst) = MediaBrowserHub.resolveTargetAudioPkg(ctx)
                val pkg = MediaSessionBridge.nowPlaying.value?.pkg ?: pref ?: inst ?: "com.spotify.music"
                if (!MediaSessionBridge.playSearch(pkg, arg)) MediaBrowserHub.wakeAndPlay(ctx, pkg, arg)
                val msg = "Playing $arg"
                VoiceSearch.postStatus(msg, 3500L)
                onState(msg)
            }
            4 -> {
                MediaBrowserHub.triggerPlayPause(ctx)
                VoiceSearch.postStatus("Resuming music", 3000L)
                onState("Resuming music")
            }
            5 -> {
                CarMediaControl.pauseActive(ctx)
                VoiceSearch.postStatus("Music paused", 3000L)
                onState("Music paused")
            }
            7 -> {
                MediaBrowserHub.triggerNext(ctx)
                VoiceSearch.postStatus("Next track", 3000L)
                onState("Next track")
            }
            8 -> {
                MediaBrowserHub.triggerPrev(ctx)
                VoiceSearch.postStatus("Previous track", 3000L)
                onState("Previous track")
            }
            else -> {
                onMapSearch?.invoke()
                val explicitGmaps = kind == 11 || kind == 12
                val gmapsInstalled = runCatching { ctx.packageManager.getLaunchIntentForPackage(DashChoices.GMAPS_PKG) != null }.getOrDefault(false)
                val targetPkg = if (explicitGmaps && gmapsInstalled) DashChoices.GMAPS_PKG else DashChoices.resolveMapPkg(ctx)
                val autoGo = kind == 2 || kind == 12
                if (targetPkg != CarEmbed.MAP_PKG) {
                    if (explicitGmaps) DashChoices.setMapPkg(ctx, targetPkg)
                    com.amni.drive.launcher.CarApps.openGeoQuery(ctx, com.amni.drive.launcher.CarApps.NAV, targetPkg, arg, navigate = autoGo)
                    val appLbl = DashChoices.mapLabel(ctx, targetPkg)
                    val msg = if (autoGo) "Routing to $arg in $appLbl" else "Searching $arg in $appLbl"
                    VoiceSearch.postStatus(msg, 3800L)
                    onState(msg)
                } else {
                    CarEmbed.attach(ctx, CarEmbed.MAP_PKG)
                    CarEmbed.sendQuery(arg, submit = true, autoGo = autoGo)
                    val msg = if (autoGo) "Routing to $arg" else "Searching $arg"
                    VoiceSearch.postStatus(msg, 3800L)
                    onState(msg)
                }
            }
        }
    }
}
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
