package com.amni.drive.ui
import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amni.drive.AmniDriveApp
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.R
import com.amni.drive.media.MediaBrowserHub
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.update.OtaUpdater
import com.amni.drive.voice.VoiceSearch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
object Dash {
    val bg: Color @Composable @ReadOnlyComposable get() = LocalDashLook.current.p.bg
    val panel: Color @Composable @ReadOnlyComposable get() = LocalDashLook.current.p.panel
    val edge: Color @Composable @ReadOnlyComposable get() = LocalDashLook.current.p.line2
    val ink: Color @Composable @ReadOnlyComposable get() = LocalDashLook.current.p.ink
    val soft: Color @Composable @ReadOnlyComposable get() = LocalDashLook.current.p.soft
    val gold = Color(0xFFE8B04B)
    val goldDeep = Color(0xFFC89B4E)
    val sans = FontFamily(Font(R.font.archivo_regular, FontWeight.Normal), Font(R.font.archivo_semibold, FontWeight.SemiBold), Font(R.font.archivo_bold, FontWeight.Bold))
    val serif = FontFamily(Font(R.font.source_serif_regular, FontWeight.Normal), Font(R.font.source_serif_semibold, FontWeight.SemiBold))
    private fun sp(c: Context) = c.getSharedPreferences("amni_dash", Context.MODE_PRIVATE)
    fun metric(c: Context) = sp(c).getBoolean("metric", false)
    fun heading(c: Context) = sp(c).getFloat("heading", -1f).takeIf { it >= 0f }
    fun heading(c: Context, h: Float) = sp(c).edit().putFloat("heading", h).apply()
    fun setMetric(c: Context, v: Boolean) = sp(c).edit().putBoolean("metric", v).apply()
    fun walked(c: Context) = sp(c).getBoolean("walkthrough_v1", false)
    fun setWalked(c: Context) = sp(c).edit().putBoolean("walkthrough_v1", true).apply()
    fun asked(c: Context, k: String) = sp(c).getBoolean("asked_$k", false)
    fun markAsked(c: Context, k: String) = sp(c).edit().putBoolean("asked_$k", true).apply()
}
data class DashLook(val p: AmniPalette, val t: UiTheme = UiTheme()) {
    val shape: Shape get() = RoundedCornerShape(p.cornerRadiusDp.dp)
    val target: Dp get() = if (t.largeTargets) 57.dp else 48.dp
    val mapLight: Boolean get() = t.basemap == 1 || (t.basemap == -1 && p.isLight)
}
val LocalDashLook = compositionLocalOf { DashLook(paletteFor(AmniPreset.AMNI_DARK, null, cornerStyle = 0)) }
@Composable
fun ProvideDashLook(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val theme by (ctx.applicationContext as AmniDriveApp).themeStore.theme.collectAsStateWithLifecycle(UiTheme())
    val p = rememberPalette(theme)
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDashLook provides DashLook(p, theme), LocalDensity provides Density(d.density, d.fontScale * theme.fontScale * listOf(0.9f, 1f, 1.17f)[theme.tileScale.coerceIn(0, 2)]), content = content)
}
fun Modifier.dashPanel(accent: Boolean = false, shape: Shape? = null): Modifier = composed { val l = LocalDashLook.current; val sh = shape ?: l.shape; clip(sh).background(Dash.panel).border(if (accent) 2.dp else 1.dp, if (accent) l.p.acc else Dash.edge, sh) }
@Composable
fun DashButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, icon: ImageVector? = null, tag: String = label, onClick: () -> Unit) {
    val fg = if (primary) Dash.bg else if (enabled) Dash.ink else Dash.soft.copy(alpha = 0.5f)
    val shape = LocalDashLook.current.shape
    Box(modifier.heightIn(min = LocalDashLook.current.target).clip(shape).background(if (primary) Dash.gold else Dash.panel).border(1.dp, if (primary) Dash.goldDeep else Dash.edge, shape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).testTag(tag).padding(horizontal = 12.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            icon?.let { Icon(it, label, tint = fg, modifier = Modifier.size(if (label.isEmpty()) 28.dp else 24.dp)) }
            if (label.isNotEmpty()) Text(label, color = fg, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
fun openOrInstallAmniMap(ctx: Context, scope: CoroutineScope) {
    val launch = ctx.packageManager.getLaunchIntentForPackage("com.amniscient.map")
    if (launch != null) runCatching { ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } else scope.launch {
        if (!OtaUpdater.installBundledAmniMap(ctx)) {
            Toast.makeText(ctx, "Amni-Map isn't installed yet. Get it from Amni Apps.", Toast.LENGTH_LONG).show()
            runCatching { ctx.startActivity(Intent(ctx, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_TAB, "UPDATES").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
fun voicePlay(ctx: Context, onState: (String?) -> Unit) = VoiceSearch.listen(ctx, { onState(it) }, { q ->
    onState(null)
    if (!q.isNullOrBlank()) MediaBrowserHub.wakeAndPlay(ctx, MediaSessionBridge.nowPlaying.value?.pkg ?: "com.spotify.music", q)
})
@Composable
fun AmniMapSurface(modifier: Modifier, local: Boolean, dpi: Int, onFrame: () -> Unit = {}, onSurface: (Triple<Surface, Int, Int>?) -> Unit) {
    val frame by rememberUpdatedState(onFrame)
    val emit by rememberUpdatedState(onSurface)
    AndroidView({ c ->
        object : TextureView(c) {
            override fun onTouchEvent(e: MotionEvent): Boolean = if (local) { CarEmbed.touch(e); true } else super.onTouchEvent(e)
        }.apply {
            isOpaque = true
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                private var surf: Surface? = null
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { surf?.release(); emit(Triple(Surface(st).also { surf = it }, w, h)) }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { emit(Triple(surf ?: Surface(st).also { surf = it }, w, h)) }
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { emit(null); CarEmbed.surface(null, 0, 0, dpi, local); surf?.release(); surf = null; return true }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = frame()
            }
        }
    }, modifier.background(Color.Black))
}
