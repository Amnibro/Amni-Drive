package com.amni.drive.ui
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.MirrorTouch
import com.amni.drive.launcher.RealApps
import com.amni.drive.media.MediaSessionBridge
/**
 * Every permission / special access Amni-Drive actually uses, in the order a first drive needs them.
 * Each one has a one-line reason, a Grant action (runtime prompt or the exact Settings page), a live status that is
 * re-read whenever the wizard resumes, and a per-item Skip.
 */
object PermissionGuide {
    enum class Id { LOCATION, NOTIFICATIONS, NEARBY, MIC, OVERLAY, MEDIA_ACCESS, ENGINE, ACCESSIBILITY, INSTALL, BATTERY }
    data class Item(val id: Id, val emoji: String, val title: String, val why: String, val optional: Boolean)
    data class Summary(val granted: Int, val skipped: Int, val total: Int) {
        val pending: Int get() = total - granted - skipped
        val done: Boolean get() = pending <= 0
    }
    fun items(sdk: Int = Build.VERSION.SDK_INT): List<Item> = buildList {
        add(Item(Id.LOCATION, "📍", "Location", "Live map, heading and turn-by-turn need your GPS.", false))
        if (sdk >= 33) add(Item(Id.NOTIFICATIONS, "🔔", "Notifications", "Shows the drive-session and Wi-Fi/USB link notices the car connection runs on.", false))
        if (sdk >= 31) add(Item(Id.NEARBY, "🔵", "Nearby devices (Bluetooth)", "Pairs with your car stereo or wireless Android Auto adapter.", false))
        add(Item(Id.MIC, "🎤", "Microphone", "Voice destination and song search from the car screen.", true))
        add(Item(Id.OVERLAY, "🪟", "Display over other apps", "Lets Amni-Drive come up on its own when you plug in with the phone locked.", false))
        add(Item(Id.MEDIA_ACCESS, "🎵", "Media & notification access", "Reads and controls what Spotify, YouTube Music and others are playing, plus message banners.", false))
        add(Item(Id.ENGINE, "🚗", "Real apps on the car screen", "Needs the car app engine so Spotify, YouTube Music and other installed apps run as the real app, not a mirror.", true))
        add(Item(Id.ACCESSIBILITY, "👆", "Touch for shared screen", "Only used if you choose screen sharing instead of the engine: lets car touches reach the phone app.", true))
        add(Item(Id.INSTALL, "⬇", "Install updates", "Lets Amni-Drive install its own signed updates and the Amni companion apps.", true))
        add(Item(Id.BATTERY, "🔋", "Keep running in background", "Stops battery saver from killing the car link mid-drive.", true))
    }
    fun summarize(states: List<Pair<Boolean, Boolean>>): Summary =
        Summary(states.count { it.first }, states.count { !it.first && it.second }, states.size)
    fun <T> nextPending(list: List<T>, granted: (T) -> Boolean, skipped: (T) -> Boolean): T? = list.firstOrNull { !granted(it) && !skipped(it) }
    private fun has(ctx: Context, perm: String) = ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED
    fun runtimePerms(id: Id, sdk: Int = Build.VERSION.SDK_INT): Array<String>? = when (id) {
        Id.LOCATION -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        Id.NOTIFICATIONS -> if (sdk >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else null
        Id.NEARBY -> if (sdk >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else null
        Id.MIC -> arrayOf(Manifest.permission.RECORD_AUDIO)
        else -> null
    }
    fun accessibilityOn(ctx: Context): Boolean {
        val me = ComponentName(ctx, MirrorTouch::class.java).flattenToString()
        val short = ComponentName(ctx, MirrorTouch::class.java).flattenToShortString()
        val s = runCatching { Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) }.getOrNull().orEmpty()
        return s.split(':').any { it.equals(me, true) || it.equals(short, true) }
    }
    fun isGranted(ctx: Context, id: Id): Boolean = when (id) {
        Id.LOCATION -> has(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
        Id.NOTIFICATIONS -> Build.VERSION.SDK_INT < 33 || has(ctx, Manifest.permission.POST_NOTIFICATIONS)
        Id.NEARBY -> Build.VERSION.SDK_INT < 31 || has(ctx, Manifest.permission.BLUETOOTH_CONNECT)
        Id.MIC -> has(ctx, Manifest.permission.RECORD_AUDIO)
        Id.OVERLAY -> Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)
        Id.MEDIA_ACCESS -> MediaSessionBridge.hasAccess(ctx)
        Id.ENGINE -> CarApps.ready.value
        Id.ACCESSIBILITY -> accessibilityOn(ctx)
        Id.INSTALL -> Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()
        Id.BATTERY -> Build.VERSION.SDK_INT < 23 || (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }
    /** The exact Settings page for the non-runtime ones. */
    fun settingsIntent(ctx: Context, id: Id): Intent? = when (id) {
        Id.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        Id.MEDIA_ACCESS -> if (Build.VERSION.SDK_INT >= 30)
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, com.amni.drive.media.AmniNotifListener::class.java).flattenToString())
        else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        Id.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        Id.INSTALL -> Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
        Id.BATTERY -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        else -> null
    }
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("amni_perm_skip", Context.MODE_PRIVATE)
    fun isSkipped(ctx: Context, id: Id) = prefs(ctx).getBoolean(id.name, false)
    fun setSkipped(ctx: Context, id: Id, v: Boolean) { prefs(ctx).edit().putBoolean(id.name, v).apply() }
    /** Opens the right prompt/page. [runtime] launches a runtime permission request. Falls back to the app's own details page. */
    fun grant(ctx: Context, id: Id, runtime: (Array<String>) -> Unit) {
        if (id == Id.ENGINE) { RealApps.startEngine(ctx); return }
        runtimePerms(id)?.let { runtime(it); return }
        val i = settingsIntent(ctx, id) ?: return
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
/** The guided list. [refreshTick] must change on every resume so statuses are re-read after returning from a Settings page. */
@Composable
fun PermissionGuideList(refreshTick: Int, onRuntime: (Array<String>) -> Unit) {
    val p = LocalAmni.current
    val ctx = LocalContext.current
    var skipTick by remember { mutableStateOf(0) }
    val engineReady by CarApps.ready.collectAsState()
    androidx.compose.runtime.LaunchedEffect(refreshTick) { CarApps.probe() }
    val list = remember { PermissionGuide.items() }
    val granted = remember(refreshTick, skipTick, engineReady) { list.associate { it.id to PermissionGuide.isGranted(ctx, it.id) } }
    val skipped = remember(refreshTick, skipTick) { list.associate { it.id to PermissionGuide.isSkipped(ctx, it.id) } }
    val sum = PermissionGuide.summarize(list.map { (granted[it.id] == true) to (skipped[it.id] == true) })
    val next = PermissionGuide.nextPending(list, { granted[it.id] == true }, { skipped[it.id] == true })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (sum.done) "ALL SET · ${sum.granted} GRANTED${if (sum.skipped > 0) " · ${sum.skipped} SKIPPED" else ""}" else "${sum.granted} OF ${sum.total} DONE · ${sum.pending} LEFT",
                color = if (sum.done) p.acc else p.ink, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
            )
            if (next != null) {
                Box(
                    Modifier.defaultMinSize(minHeight = 40.dp).clip(RoundedCornerShape(10.dp)).background(p.acc)
                        .clickable { PermissionGuide.grant(ctx, next.id, onRuntime) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text("GRANT NEXT →", color = if (p.isLight) Color.White else Color(0xFF05070A), fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(p.panel2)) {
            Box(Modifier.fillMaxWidth(((sum.granted + sum.skipped).toFloat() / sum.total.coerceAtLeast(1)).coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(99.dp)).background(p.acc))
        }
        list.forEach { item ->
            PermRow(item, granted[item.id] == true, skipped[item.id] == true, next?.id == item.id,
                onGrant = { PermissionGuide.grant(ctx, item.id, onRuntime) },
                onSkip = { PermissionGuide.setSkipped(ctx, item.id, !(skipped[item.id] == true)); skipTick++ })
        }
    }
}
@Composable
private fun PermRow(item: PermissionGuide.Item, ok: Boolean, skipped: Boolean, current: Boolean, onGrant: () -> Unit, onSkip: () -> Unit) {
    val p = LocalAmni.current
    val fs = LocalConfiguration.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 440.dp || fs >= 1.3f
        val shape = RoundedCornerShape(13.dp)
        val cardMod = Modifier.fillMaxWidth().clip(shape)
            .background(if (ok) p.accDim.copy(alpha = 0.55f) else p.panel2.copy(alpha = if (skipped) 0.45f else 0.85f))
            .border(if (current) 1.5.dp else 1.dp, if (ok) p.acc.copy(alpha = 0.65f) else if (current) p.acc else p.hairline, shape)
            .padding(12.dp)
        val body: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${item.emoji} ${item.title}", color = p.ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(item.why, color = p.soft, fontSize = 11.5.sp, lineHeight = 16.sp)
                Text((if (ok) "● GRANTED" else if (skipped) "○ SKIPPED" else "○ NOT GRANTED") + (if (item.optional) " · OPTIONAL" else ""), color = if (ok) p.acc else p.dim, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
        }
        val buttons: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!ok) {
                    Box(
                        Modifier.defaultMinSize(minWidth = 76.dp, minHeight = 44.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (skipped) p.panel2 else p.acc).border(1.dp, if (skipped) p.hairline else p.acc, RoundedCornerShape(10.dp))
                            .clickable { onGrant() }.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("GRANT", color = if (skipped) p.ink else if (p.isLight) Color.White else Color(0xFF05070A), fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
                    Box(
                        Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 44.dp).clip(RoundedCornerShape(10.dp)).clickable { onSkip() }.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(if (skipped) "UNDO" else "SKIP", color = p.soft, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        if (stacked) Column(cardMod, verticalArrangement = Arrangement.spacedBy(8.dp)) { body(Modifier.fillMaxWidth()); buttons() }
        else Row(cardMod, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { body(Modifier.weight(1f)); buttons() }
    }
}
