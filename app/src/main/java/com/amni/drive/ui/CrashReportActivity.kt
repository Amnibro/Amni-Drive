package com.amni.drive.ui
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.amni.drive.MainActivity
import com.amni.drive.diag.CrashReporter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
class CrashReportActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PATH = "report_path"
        const val EXTRA_CRASH = "is_crash"
        fun openBugReporter(ctx: Context) {
            val i = Intent(ctx.applicationContext, CrashReportActivity::class.java).putExtra(EXTRA_CRASH, false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.applicationContext.startActivity(i) }
        }
    }
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt().coerceAtLeast(1)
    private fun boxBg(fill: Int, stroke: Int, r: Int = 12) = GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(fill); setStroke(dp(1), stroke) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val isCrash = intent.getBooleanExtra(EXTRA_CRASH, false)
        val existingPath = intent.getStringExtra(EXTRA_PATH)
        val p = paletteFor(AmniPreset.AMNI_DARK, null)
        var reportFile = existingPath?.let(::File)?.takeIf { it.exists() }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p.bg) }
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val pad = dp(16); setPadding(pad, pad, pad, pad) }
        val title = TextView(this).apply {
            text = if (isCrash) "AMNI-DRIVE CRASH CAPTURED" else "REPORT BUG - SCRUBBED LOG"
            setTextColor(if (isCrash) p.gold else p.acc)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(0, 0, 0, dp(8))
        }
        val info = TextView(this).apply {
            text = "Personal data (GPS, addresses, searches, emails, MACs, SSIDs, tokens) is stripped before saving or sending to ${CrashReporter.SUPPORT_EMAIL}."
            setTextColor(p.soft)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(10))
        }
        val status = TextView(this).apply {
            setTextColor(p.acc)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, 0, 0, dp(8))
        }
        val note = EditText(this).apply {
            hint = "Optional: what happened?"
            setHintTextColor(p.dim)
            setTextColor(p.ink)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            background = boxBg(p.panel2, p.line)
            val pad = dp(10)
            setPadding(pad, pad, pad, pad)
        }
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, dp(10)) }
        val sendBtn = TextView(this).apply {
            text = "SEND TO ${CrashReporter.SUPPORT_EMAIL.uppercase()}"
            setTextColor(p.onAcc)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            background = boxBg(p.acc, p.acc)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            isEnabled = false
        }
        val closeBtn = TextView(this).apply {
            text = if (isCrash) "REOPEN" else "CLOSE"
            setTextColor(if (isCrash) p.acc else p.soft)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            background = boxBg(p.panel2, if (isCrash) p.acc else p.line)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener {
                if (isCrash) { CrashReporter.dismissUnsent(applicationContext); startActivity(Intent(this@CrashReportActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
                finish()
            }
        }
        btnRow.addView(sendBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        btnRow.addView(closeBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        val preview = TextView(this).apply {
            text = "Collecting and scrubbing session logs..."
            setTextColor(p.soft)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            background = boxBg(p.panel, p.line)
            val pad = dp(10)
            setPadding(pad, pad, pad, pad)
        }
        inner.addView(title)
        inner.addView(info)
        inner.addView(status)
        inner.addView(note, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        inner.addView(btnRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        inner.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val scroll = ScrollView(this).apply { addView(inner) }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, ins ->
            val sys = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom)
            ins
        }
        setContentView(root)
        sendBtn.setOnClickListener {
            sendBtn.isEnabled = false
            val txt = note.text?.toString().orEmpty().take(700)
            lifecycleScope.launch {
                val f = withContext(Dispatchers.IO) { if (!isCrash && txt.isNotBlank()) CrashReporter.captureReport(applicationContext, "BUG_REPORT", txt) else reportFile ?: CrashReporter.captureReport(applicationContext, "BUG_REPORT", txt) }
                withContext(Dispatchers.IO) { CrashReporter.uploadGatewaySummary(CrashReporter.buildGatewaySummary(if (isCrash) "CRASH" else "BUG", null, f, txt)) }
                CrashReporter.emailReport(this@CrashReportActivity, f, isCrash, txt)
                finish()
            }
        }
        lifecycleScope.launch {
            val f = withContext(Dispatchers.IO) { reportFile ?: CrashReporter.captureReport(applicationContext, if (isCrash) "CRASH" else "BUG_REPORT") }
            reportFile = f
            preview.text = withContext(Dispatchers.IO) { runCatching { f.readText().take(9000) }.getOrDefault("") }
            sendBtn.isEnabled = true
            if (isCrash && !CrashReporter.isUploaded(applicationContext, f)) {
                val ok = withContext(Dispatchers.IO) { CrashReporter.uploadGatewaySummary(CrashReporter.buildGatewaySummary("CRASH", null, f)) }
                if (ok) { CrashReporter.markUploaded(applicationContext, f); status.text = "Scrubbed summary uploaded automatically." }
            } else if (isCrash) status.text = "Scrubbed summary already uploaded."
        }
    }
}
