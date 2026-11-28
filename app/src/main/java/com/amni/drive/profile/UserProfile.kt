package com.amni.drive.profile
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
/**
 * The device owner's own first name, used only for the dashboard greeting. There is deliberately no default: it is blank
 * until the person types it in (setup wizard or Settings), and a blank name greets with just "Good morning".
 * Nothing is read from contacts or accounts, so no extra permission is needed.
 */
object UserProfile {
    private const val PREFS = "amni_profile"
    private const val KEY = "first_name"
    const val MAX_LEN = 24
    private val flow = MutableStateFlow("")
    private var loaded = false
    val name: StateFlow<String> get() = flow
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        flow.value = sanitize(ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: "")
    }
    fun set(ctx: Context, raw: String) {
        val v = sanitize(raw)
        flow.value = v
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, v).apply()
    }
    /** Trim, drop control characters, collapse spaces, cap length. */
    fun sanitize(raw: String): String =
        raw.filter { !it.isISOControl() }.trim().replace(Regex("\\s+"), " ").take(MAX_LEN).trim()
    /** "Good morning" or "Good morning, Sam". */
    fun greeting(hour: Int, name: String): String {
        val base = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
        return if (name.isBlank()) base else "$base, $name"
    }
}
