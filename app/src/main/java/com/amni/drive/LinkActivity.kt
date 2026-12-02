package com.amni.drive
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.amni.drive.helium.HeliumDashFrame
import com.amni.drive.link.LinkDiscovery
import com.amni.drive.link.LinkHost
import com.amni.drive.link.LinkProto
import com.amni.drive.link.LinkReceiver
import com.amni.drive.ui.AmniPreset
import com.amni.drive.ui.paletteFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
class LinkActivity : ComponentActivity() {
    private var host: LinkHost? = null
    private var receiver: LinkReceiver? = null
    private var discovery: LinkDiscovery? = null
    private var dashFrame: HeliumDashFrame? = null
    private var lastFrame: Bitmap? = null
    @Volatile private var huMode = false
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt().coerceAtLeast(1)
    private fun boxBg(fill: Int, stroke: Int, r: Int = 14) = GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(fill); setStroke(dp(1), stroke) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val role = intent.getStringExtra(EXTRA_ROLE) ?: ROLE_PICK
        val app = application as AmniDriveApp
        discovery = LinkDiscovery(this)
        if (role != ROLE_PICK) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            lifecycleScope.launch { huMode = runCatching { app.configStore.config.first().huFullscreen }.getOrDefault(true); if (huMode) applyImmersive() }
        }
        when (role) {
            ROLE_HOST -> showHost(app)
            ROLE_RECV -> showRecv()
            else -> showPick()
        }
    }
    private fun applyInsets(v: View) {
        ViewCompat.setOnApplyWindowInsetsListener(v) { view, ins ->
            val sys = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(sys.left, sys.top, sys.right, sys.bottom)
            ins
        }
    }
    private fun showPick() {
        val p = paletteFor(AmniPreset.AMNI_DARK, null)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p.bg); val pad = dp(22); setPadding(pad, pad, pad, pad); gravity = Gravity.CENTER_HORIZONTAL }
        col.addView(TextView(this).apply { text = "AMNI LINK"; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f) })
        col.addView(TextView(this).apply { text = "Stream full Helium Amni-Drive UI over Wi-Fi (port ${LinkProto.PORT})"; setTextColor(p.soft); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(0, dp(6), 0, dp(18)) })
        fun card(title: String, body: String, role: String) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = boxBg(p.panel2, p.line)
                val pad = dp(16)
                setPadding(pad, pad, pad, pad)
                setOnClickListener { startActivity(Intent(this@LinkActivity, LinkActivity::class.java).putExtra(EXTRA_ROLE, role)) }
                addView(TextView(this@LinkActivity).apply { text = title; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f) })
                addView(TextView(this@LinkActivity).apply { text = body; setTextColor(p.soft); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, dp(4), 0, 0) })
            }
            col.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        }
        card("PHONE HOST", "Run Amni-Drive here and stream it to your Android head unit over Wi-Fi.", ROLE_HOST)
        card("HEAD-UNIT RECEIVER", "Install on the dash Android unit. Discovers your phone and displays full-screen.", ROLE_RECV)
        col.addView(TextView(this).apply { text = "BACK"; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setPadding(dp(16), dp(14), dp(16), dp(14)); setOnClickListener { finish() } })
        val scroll = ScrollView(this).apply { setBackgroundColor(p.bg); addView(col) }
        applyInsets(scroll)
        setContentView(scroll)
    }
    private fun showHost(app: AmniDriveApp) {
        val p = paletteFor(AmniPreset.AMNI_DARK, null)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p.bg) }
        val statusView = TextView(this).apply { text = "HOST - starting"; setTextColor(p.soft); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setSingleLine(true) }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(p.panel)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(TextView(this@LinkActivity).apply { text = "AMNI LINK HOST  "; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f) })
            addView(statusView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@LinkActivity).apply { text = "EXIT"; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { finish() } })
        }
        val frame = HeliumDashFrame(this, DriveController(this, app.configStore), forceTutorial = false)
        dashFrame = frame
        root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(frame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        applyInsets(root)
        setContentView(root)
        frame.startHost()
        app.tracker.acquire(this)
        val h = LinkHost()
        h.status = { s -> runOnUiThread { statusView.text = s } }
        h.onClient = { ok -> runOnUiThread { statusView.text = if (ok) "LIVE" else "WAITING" } }
        h.start { window.decorView.findViewById(android.R.id.content) }
        host = h
        discovery?.advertise { s -> runOnUiThread { statusView.text = s } }
    }
    private fun showRecv() {
        val p = paletteFor(AmniPreset.AMNI_DARK, null)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val picker = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p.bg); val pad = dp(18); setPadding(pad, pad, pad, pad) }
        val statusView = TextView(this).apply { text = "RECV - searching"; setTextColor(p.soft); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, dp(4), 0, dp(10)) }
        val peerList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val ipInput = EditText(this).apply { hint = "IP of phone"; setHintTextColor(p.dim); setTextColor(p.ink); setSingleLine(true); background = boxBg(p.panel2, p.line, 10); setPadding(dp(10), dp(10), dp(10), dp(10)) }
        val liveLayer = FrameLayout(this).apply { visibility = View.GONE; setBackgroundColor(Color.BLACK) }
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val liveStatus = TextView(this).apply { text = "LIVE"; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setBackgroundColor(0x88000000.toInt()); setPadding(dp(8), dp(6), dp(8), dp(6)) }
        val liveExit = TextView(this).apply { text = "EXIT"; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setBackgroundColor(0x88000000.toInt()); setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { finish() } }
        liveLayer.addView(img, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        liveLayer.addView(liveStatus, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { setMargins(dp(8), dp(8), 0, 0) })
        liveLayer.addView(liveExit, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(8), dp(8), 0) })
        img.setOnTouchListener { v, ev ->
            val w = v.width.coerceAtLeast(1).toFloat()
            val h = v.height.coerceAtLeast(1).toFloat()
            val act = when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> LinkProto.TOUCH_DOWN
                MotionEvent.ACTION_MOVE -> LinkProto.TOUCH_MOVE
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> LinkProto.TOUCH_UP
                else -> LinkProto.TOUCH_CANCEL
            }
            receiver?.sendTouch(act, (ev.x / w).coerceIn(0f, 1f), (ev.y / h).coerceIn(0f, 1f))
            true
        }
        fun connect(ip: String, port: Int = LinkProto.PORT) {
            receiver?.stop()
            val nr = LinkReceiver()
            nr.status = { s -> runOnUiThread { statusView.text = s; liveStatus.text = "LIVE $s" } }
            nr.onFrame = { bmp -> runOnUiThread { val old = lastFrame; lastFrame = bmp; img.setImageBitmap(bmp); old?.recycle() } }
            nr.connected = { ok -> runOnUiThread { liveLayer.visibility = if (ok) View.VISIBLE else View.GONE; picker.visibility = if (ok) View.GONE else View.VISIBLE } }
            nr.connect(ip, port)
            receiver = nr
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val connBtn = TextView(this).apply { text = "CONNECT"; setTextColor(p.onAcc); typeface = Typeface.MONOSPACE; background = boxBg(p.acc, p.acc, 10); setPadding(dp(14), dp(12), dp(14), dp(12)); setOnClickListener { val ip = ipInput.text?.toString()?.trim().orEmpty(); if (ip.isNotEmpty()) connect(ip) } }
        row.addView(ipInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(connBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        picker.addView(TextView(this).apply { text = "AMNI LINK RECEIVER"; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f) })
        picker.addView(statusView)
        picker.addView(ScrollView(this).apply { addView(peerList) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        picker.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10); bottomMargin = dp(10) })
        picker.addView(TextView(this).apply { text = "BACK"; setTextColor(p.acc); typeface = Typeface.MONOSPACE; setPadding(dp(8), dp(8), dp(8), dp(8)); setOnClickListener { finish() } })
        applyInsets(picker)
        root.addView(picker, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(liveLayer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
        val seen = HashSet<String>()
        discovery?.browse(onPeer = { peer ->
            runOnUiThread {
                if (seen.add(peer.host)) {
                    val tv = TextView(this).apply {
                        text = "${peer.name}  (${peer.host}:${peer.port})"
                        setTextColor(p.ink)
                        typeface = Typeface.MONOSPACE
                        background = boxBg(p.panel2, p.line, 10)
                        setPadding(dp(12), dp(12), dp(12), dp(12))
                        setOnClickListener { connect(peer.host, peer.port) }
                    }
                    peerList.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                }
            }
        }, onStatus = { s -> runOnUiThread { statusView.text = s } })
    }
    private fun applyImmersive() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus && huMode) applyImmersive() }
    override fun onDestroy() {
        (application as? AmniDriveApp)?.tracker?.release(this)
        dashFrame?.destroyHost(); dashFrame = null
        host?.stop(); receiver?.stop(); discovery?.stop()
        lastFrame?.recycle(); lastFrame = null
        super.onDestroy()
    }
    companion object {
        const val EXTRA_ROLE = "role"
        const val ROLE_PICK = "pick"
        const val ROLE_HOST = "host"
        const val ROLE_RECV = "recv"
    }
}
