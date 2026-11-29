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
import androidx.compose.runtime.CompositionLocalProvider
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
    val bg = Color(0xFF0B0D10)
    val panel = Color(0xFF15181D)
    val edge = Color(0xFF353B46)
    val ink = Color(0xFFF2F1EC)
    val soft = Color(0xFFA7AEB8)
    val gold = Color(0xFFE8B04B)
    val goldDeep = Color(0xFFC89B4E)
    val sans = FontFamily(Font(R.font.archivo_regular, FontWeight.Normal), Font(R.font.archivo_semibold, FontWeight.SemiBold), Font(R.font.archivo_bold, FontWeight.Bold))
    val serif = FontFamily(Font(R.font.source_serif_regular, FontWeight.Normal), Font(R.font.source_serif_semibold, FontWeight.SemiBold))
    private fun sp(c: Context) = c.getSharedPreferences("amni_dash", Context.MODE_PRIVATE)
    fun metric(c: Context) = sp(c).getBoolean("metric", false)
    fun setMetric(c: Context, v: Boolean) = sp(c).edit().putBoolean("metric", v).apply()
    fun walked(c: Context) = sp(c).getBoolean("walkthrough_v1", false)
    fun setWalked(c: Context) = sp(c).edit().putBoolean("walkthrough_v1", true).apply()
    fun asked(c: Context, k: String) = sp(c).getBoolean("asked_$k", false)
    fun markAsked(c: Context, k: String) = sp(c).edit().putBoolean("asked_$k", true).apply()
}
data class DashLook(val shape: Shape = RoundedCornerShape(4.dp), val accent: Color = Dash.gold, val rail: Int = 1, val mapLight: Boolean = false)
val LocalDashLook = compositionLocalOf { DashLook() }
@Composable
fun ProvideDashLook(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val theme by (ctx.applicationContext as AmniDriveApp).themeStore.theme.collectAsStateWithLifecycle(UiTheme())
    val p = rememberPalette(theme)
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDashLook provides DashLook(RoundedCornerShape(p.cornerRadiusDp.dp), p.acc, theme.dockPosition, theme.basemap == 1 || (theme.basemap == -1 && p.isLight)), LocalDensity provides Density(d.density, d.fontScale * listOf(0.9f, 1f, 1.17f)[theme.tileScale.coerceIn(0, 2)]), content = content)
}
fun Modifier.dashPanel(accent: Boolean = false): Modifier = composed { val l = LocalDashLook.current; clip(l.shape).background(Dash.panel).border(if (accent) 2.dp else 1.dp, if (accent) l.accent else Dash.edge, l.shape) }
@Composable
fun DashButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, icon: ImageVector? = null, tag: String = label, onClick: () -> Unit) {
    val fg = if (primary) Dash.bg else if (enabled) Dash.ink else Dash.soft.copy(alpha = 0.5f)
    val shape = LocalDashLook.current.shape
    Box(modifier.heightIn(min = 48.dp).clip(shape).background(if (primary) Dash.gold else Dash.panel).border(1.dp, if (primary) Dash.goldDeep else Dash.edge, shape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).testTag(tag).padding(horizontal = 12.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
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
fun AmniMapSurface(modifier: Modifier, local: Boolean, dpi: Int, onSurface: (Triple<Surface, Int, Int>?) -> Unit) {
    AndroidView({ c ->
        object : TextureView(c) {
            override fun onTouchEvent(e: MotionEvent): Boolean = if (local) { CarEmbed.touch(e); true } else super.onTouchEvent(e)
        }.apply {
            isOpaque = true
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                private var surf: Surface? = null
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { surf?.release(); onSurface(Triple(Surface(st).also { surf = it }, w, h)) }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { onSurface(Triple(surf ?: Surface(st).also { surf = it }, w, h)) }
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { onSurface(null); CarEmbed.surface(null, 0, 0, dpi); surf?.release(); surf = null; return true }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
            }
        }
    }, modifier.background(Color.Black))
}
