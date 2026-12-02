package com.amni.drive.ui
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
object DashChoices {
    val changed = MutableStateFlow(0)
    private fun sp(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences("amni_dash_choices", Context.MODE_PRIVATE)
    fun mediaPkg(ctx: Context): String? = sp(ctx).getString("media_pkg", null)
    fun setMediaPkg(ctx: Context, pkg: String?) {
        sp(ctx).edit().putString("media_pkg", pkg).apply()
        changed.value++
    }
    fun mapBuiltIn(ctx: Context): Boolean = sp(ctx).getBoolean("map_builtin", false)
    fun setMapBuiltIn(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean("map_builtin", v).apply()
        changed.value++
    }
}
