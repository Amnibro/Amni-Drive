package com.amni.drive.ui
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amni.drive.media.MediaSessionBridge
enum class PermState(val label: String) { GRANTED("Allowed"), OPEN("Not allowed yet"), DENIED("Denied. Turn it on in Settings."), BLOCKED("Blocked. Turn it on in Settings.") }
class PermStep(val key: String, val title: String, val why: String, val perms: List<String>, val check: (Context) -> Boolean, val open: (Context) -> Intent)
private fun pkgUri(c: Context) = Uri.parse("package:${c.packageName}")
private fun appDetails(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(c))
private fun granted(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED
private fun isHome(c: Context) = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName
fun permSteps(): List<PermStep> = listOfNotNull(
    PermStep("location", "Location", "Shows your live speed, heading and spot on the map.", listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), { granted(it, Manifest.permission.ACCESS_FINE_LOCATION) }, ::appDetails),
    if (Build.VERSION.SDK_INT >= 33) PermStep("notify", "Notifications", "Shows drive status and update alerts.", listOf(Manifest.permission.POST_NOTIFICATIONS), { granted(it, Manifest.permission.POST_NOTIFICATIONS) }, ::appDetails) else null,
    PermStep("media", "Now Playing", "Reads what's playing so the dash can show it and skip tracks.", emptyList(), MediaSessionBridge::hasAccess, { Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }),
    if (Build.VERSION.SDK_INT >= 31) PermStep("bluetooth", "Bluetooth", "Spots your car's Bluetooth so Amni-Drive can start when you get in.", listOf(Manifest.permission.BLUETOOTH_CONNECT), { granted(it, Manifest.permission.BLUETOOTH_CONNECT) }, ::appDetails) else null,
    PermStep("mic", "Microphone", "Lets you ask for music by voice.", listOf(Manifest.permission.RECORD_AUDIO), { granted(it, Manifest.permission.RECORD_AUDIO) }, ::appDetails),
    PermStep("overlay", "Open Over Other Apps", "Lets Amni-Drive come up when your car connects.", emptyList(), { Settings.canDrawOverlays(it) }, { Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri(it)) }),
    PermStep("install", "Install Apps", "Lets Amni-Drive install Amni-Map and its own updates.", emptyList(), { it.packageManager.canRequestPackageInstalls() }, { Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri(it)) }),
    PermStep("home", "Home Screen", "Optional. Makes Amni-Drive your home screen. Skip to keep yours.", emptyList(), ::isHome, { Intent(Settings.ACTION_HOME_SETTINGS) })
)
fun permState(a: Activity, s: PermStep): PermState = if (s.check(a)) PermState.GRANTED else if (!Dash.asked(a, s.key)) PermState.OPEN else if (s.perms.isNotEmpty() && s.perms.none { ActivityCompat.shouldShowRequestPermissionRationale(a, it) }) PermState.BLOCKED else PermState.DENIED
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PermissionWalkthrough(onDone: () -> Unit) {
    val act = LocalContext.current as Activity
    val owner = LocalLifecycleOwner.current
    val steps = remember { permSteps() }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val finish = { Dash.setWalked(act); onDone() }
    val next = { if (page >= steps.size) finish() else page++ }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> tick++; if (r.values.any { it }) next() }
    BackHandler(page > 0) { page-- }
    val step = steps.getOrNull(page - 1)
    val state = remember(page, tick) { step?.let { permState(act, it) } }
    val title = step?.title ?: "Set up Amni-Drive"
    val why = step?.why ?: "Amni-Drive needs a few permissions to run the dash. Each page says what one is for. Skip any you don't want."
    val primary = when {
        step == null -> "Start"
        state == PermState.GRANTED -> if (page == steps.size) "Open the Dash" else "Next"
        state == PermState.OPEN && step.perms.isNotEmpty() -> "Allow"
        else -> "Open Settings"
    }
    val onPrimary = {
        when {
            step == null || state == PermState.GRANTED -> next()
            state == PermState.OPEN && step.perms.isNotEmpty() -> { Dash.markAsked(act, step.key); ask.launch(step.perms.toTypedArray()) }
            else -> { Dash.markAsked(act, step.key); runCatching { act.startActivity(if (step.perms.isEmpty()) step.open(act) else appDetails(act)) }.onFailure { runCatching { act.startActivity(appDetails(act)) } } }
        }
        Unit
    }
    Box(Modifier.fillMaxSize().background(Dash.bg).semantics { testTagsAsResourceId = true }.safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (step == null) "Welcome" else "Step $page of ${steps.size}", color = Dash.soft, fontFamily = Dash.sans, fontSize = 15.sp, modifier = Modifier.testTag("walk_step"))
            Row(Modifier.fillMaxWidth().height(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                steps.indices.forEach { i -> Box(Modifier.weight(1f).height(4.dp).background(if (i < page) Dash.ink else Dash.edge, Dash.shape)) }
            }
            Spacer(Modifier.weight(1f))
            Text(title, color = Dash.ink, fontFamily = Dash.serif, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, modifier = Modifier.testTag("walk_title"))
            Text(why, color = Dash.soft, fontFamily = Dash.sans, fontSize = 18.sp, lineHeight = 25.sp, modifier = Modifier.testTag("walk_why"))
            state?.let { Text(it.label, color = if (it == PermState.GRANTED) Dash.ink else Dash.soft, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.border(1.dp, Dash.edge, Dash.shape).padding(horizontal = 12.dp, vertical = 7.dp).testTag("walk_status")) }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DashButton(if (step == null) "Skip Setup" else "Skip", Modifier.weight(1f).height(56.dp), tag = "walk_skip") { if (step == null) finish() else next() }
                DashButton(primary, Modifier.weight(1f).height(56.dp), primary = true, tag = "walk_primary", onClick = onPrimary)
            }
        }
    }
}
