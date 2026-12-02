package com.amni.drive.helium
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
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
        bot.addView(keyBtn("SPACE", 0xFF1F2633.toInt(), Color.WHITE) { buf.append(' '); updatePreview(); onChar(" ") }, LayoutParams(0, dp(44), 2.6f).apply { setMargins(dp(3), dp(4), dp(3), 0) })
        bot.addView(keyBtn("BKSP", 0xFF2C3646.toInt(), Color.WHITE) { if (buf.isNotEmpty()) buf.deleteCharAt(buf.length - 1); updatePreview(); onBack() }, LayoutParams(0, dp(44), 1.2f).apply { setMargins(dp(3), dp(4), dp(3), 0) })
        bot.addView(keyBtn("GO", 0xFF00FF9D.toInt(), 0xFF05070A.toInt()) { onGo() }, LayoutParams(0, dp(44), 1.3f).apply { setMargins(dp(3), dp(4), dp(3), 0) })
        addView(bot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    fun resetText(t: String = "") { buf.clear(); buf.append(t); updatePreview() }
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
