package com.amni.drive.ui
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.text.format.DateFormat
import android.view.Surface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amni.drive.launcher.CarEmbed
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.media.NowPlaying
import com.amni.drive.voice.VoiceSearch
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DriveDash(location: Location?, onApps: () -> Unit, onSettings: () -> Unit, onAskLocation: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    var metric by remember { mutableStateOf(Dash.metric(ctx)) }
    var voiceMsg by remember { mutableStateOf<String?>(null) }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { tick++; MediaSessionBridge.ensureStarted(ctx) } }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val np by MediaSessionBridge.nowPlaying.collectAsStateWithLifecycle()
    val mediaOk = remember(tick) { MediaSessionBridge.hasAccess(ctx) }
    val locOk = remember(tick, location) { listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED } }
    val compass = rememberCompass()
    val gpsHeading = location?.takeIf { it.hasBearing() && it.hasSpeed() && it.speed > 1.4f }?.bearing
    val heading = gpsHeading ?: compass
    val clock by produceState("", ctx) { while (true) { value = DateFormat.getTimeFormat(ctx).format(System.currentTimeMillis()); delay(1000L - System.currentTimeMillis() % 1000L) } }
    val toggleUnit = { metric = !metric; Dash.setMetric(ctx, metric) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Dash.bg).semantics { testTagsAsResourceId = true }.safeDrawingPadding().padding(12.dp)) {
        val wide = maxWidth > maxHeight || maxWidth >= 600.dp
        val short = wide && maxHeight < 500.dp
        val speed = @Composable { m: Modifier -> SpeedPanel(location, metric, clock, heading, gpsHeading != null, toggleUnit, m) }
        val map = @Composable { m: Modifier -> MapPanel(location, locOk, onAskLocation, m) }
        val media = @Composable { m: Modifier -> MediaPanel(np?.takeIf { it.title.isNotBlank() || it.playing }, mediaOk, voiceMsg, short, m) }
        val rail = LocalDashLook.current.rail.takeIf { wide } ?: 1
        val thumbs = @Composable { ThumbBar(rail != 1, { openOrInstallAmniMap(ctx, scope) }, onApps, { voicePlay(ctx) { voiceMsg = it } }, onSettings) }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rail == 0) thumbs()
            if (wide) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(if (short) 0.5f else 0.43f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        speed(Modifier.weight(1f).fillMaxWidth())
                        media(Modifier.fillMaxWidth())
                    }
                    map(Modifier.weight(if (short) 0.5f else 0.57f).fillMaxHeight())
                }
                if (rail == 1) thumbs()
            } else Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                speed(Modifier.fillMaxWidth().height(177.dp))
                map(Modifier.weight(1f).fillMaxWidth())
                media(Modifier.fillMaxWidth())
                thumbs()
            }
            if (rail == 2) thumbs()
        }
    }
}
@Composable
private fun rememberCompass(): Float? {
    val ctx = LocalContext.current
    val view = LocalView.current
    var az by remember { mutableFloatStateOf(Float.NaN) }
    DisposableEffect(ctx) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val s = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val m = FloatArray(9)
        val o = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(m, e.values)
                SensorManager.getOrientation(m, o)
                az = ((Math.toDegrees(o[0].toDouble()).toFloat() + (view.display?.rotation ?: 0) * 90f) % 360f + 360f) % 360f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        s?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm?.unregisterListener(l) }
    }
    return az.takeUnless { it.isNaN() }
}
private fun cardinal(d: Float) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((d % 360f) + 382.5f) / 45f).toInt() % 8]
@Composable
private fun SpeedPanel(location: Location?, metric: Boolean, clock: String, heading: Float?, fromGps: Boolean, onUnit: () -> Unit, modifier: Modifier) {
    val v = location?.takeIf { it.hasSpeed() }?.speed?.let { (it * if (metric) 3.6f else 2.23694f).roundToInt().coerceAtLeast(0) }
    BoxWithConstraints(modifier.dashPanel().testTag("dash_speed").padding(12.dp)) {
    val tight = maxHeight < 137.dp
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val big = with(LocalDensity.current) { min(maxHeight * 0.7f, maxWidth * 0.5f).toSp() }
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Text(v?.toString() ?: "--", color = Dash.ink, fontFamily = Dash.sans, fontWeight = FontWeight.Bold, fontSize = big, lineHeight = big, maxLines = 1, modifier = Modifier.testTag("dash_speed_value"))
                Text(if (v == null) (if (location == null) "No GPS signal" else "Speed not reported") else if (metric) "km/h" else "mph", color = Dash.soft, fontFamily = Dash.sans, fontSize = 15.sp, maxLines = 1)
            }
        }
        Column(Modifier.width(117.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
            Text(clock, color = Dash.ink, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, maxLines = 1, modifier = Modifier.testTag("dash_clock"))
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.testTag("dash_heading")) {
                Text(heading?.let { "${cardinal(it)} ${it.roundToInt() % 360}°" } ?: "--", color = if (heading != null) Dash.gold else Dash.soft, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, maxLines = 1)
                Text(if (heading == null) "No heading" else if (fromGps) "GPS heading" else "Compass", color = Dash.soft, fontFamily = Dash.sans, fontSize = 13.sp, maxLines = 1)
            }
            if (!tight) DashButton(if (metric) "km/h" else "mph", Modifier.fillMaxWidth(), tag = "dash_unit", onClick = onUnit)
        }
        if (tight) DashButton(if (metric) "km/h" else "mph", Modifier.width(77.dp).align(Alignment.CenterVertically), tag = "dash_unit", onClick = onUnit)
    }
    }
}
@Composable
private fun MapPanel(location: Location?, locOk: Boolean, onAskLocation: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dpi = ctx.resources.displayMetrics.densityDpi
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val hasMap = remember(tick) { CarEmbed.supports(ctx, CarEmbed.MAP_PKG) }
    var surface by remember { mutableStateOf<Triple<Surface, Int, Int>?>(null) }
    var query by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    val kb by CarEmbed.kbPulse.collectAsStateWithLifecycle()
    val vp by CarEmbed.voicePulse.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(kb) { if (kb > 0L) typing = true }
    LaunchedEffect(vp) { if (vp > 0L) VoiceSearch.listen(ctx, { }, { q -> if (!q.isNullOrBlank()) CarEmbed.sendQuery(q, submit = true, autoGo = true) }) }
    LaunchedEffect(typing) { if (typing) runCatching { focus.requestFocus() } }
    LaunchedEffect(hasMap, surface) { if (hasMap) { CarEmbed.attach(ctx, CarEmbed.MAP_PKG); surface?.let { CarEmbed.surface(it.first, it.second, it.third, dpi) } } }
    LaunchedEffect(location) { location?.let { CarEmbed.sendLocation(it) } }
    val light = LocalDashLook.current.mapLight
    LaunchedEffect(hasMap, light) { if (hasMap) AmniMapStudio.syncHostTheme(ctx, light, "rect") }
    Column(modifier.dashPanel(true).testTag("dash_map")) {
        if (typing) Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(query, { query = it; CarEmbed.sendQuery(it, submit = false) }, Modifier.weight(1f).height(48.dp).border(1.dp, Dash.edge, LocalDashLook.current.shape).padding(horizontal = 12.dp, vertical = 13.dp).focusRequester(focus).testTag("dash_map_search"), textStyle = TextStyle(color = Dash.ink, fontFamily = Dash.sans, fontSize = 17.sp), singleLine = true, cursorBrush = SolidColor(Dash.gold), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { CarEmbed.sendQuery(query, submit = true); typing = false }))
            DashButton("Close", Modifier.width(97.dp), tag = "dash_map_search_close") { typing = false }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (hasMap) AmniMapSurface(Modifier.fillMaxSize().testTag("dash_amnimap"), true, dpi) { surface = it }
            else Column(Modifier.widthIn(max = 360.dp).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Amni-Map isn't installed", color = Dash.ink, fontFamily = Dash.serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, textAlign = TextAlign.Center)
                Text(if (locOk) "The dash map, search and routes run on Amni-Map." else "Install Amni-Map and allow location to see the map.", color = Dash.soft, fontFamily = Dash.sans, fontSize = 15.sp, textAlign = TextAlign.Center)
                DashButton("Install Amni-Map", Modifier.widthIn(min = 177.dp), tag = "dash_install_map") { openOrInstallAmniMap(ctx, scope) }
                if (!locOk) DashButton("Allow Location", Modifier.widthIn(min = 177.dp), tag = "dash_allow_location", onClick = onAskLocation)
            }
        }
    }
}
@Composable
private fun MediaPanel(np: NowPlaying?, mediaOk: Boolean, voiceMsg: String?, inline: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val title = np?.title?.takeIf { it.isNotBlank() } ?: if (!mediaOk) "Media access is off" else if (np != null) np.appLabel else "Nothing playing"
    val sub = voiceMsg ?: np?.let { listOf(it.artist, it.appLabel).filter { s -> s.isNotBlank() }.distinct().joinToString(" · ") } ?: if (!mediaOk) "Allow it to show what's playing here." else "Start music in any app and it shows here."
    val info = @Composable { m: Modifier ->
        Row(m.height(56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).dashPanel(), contentAlignment = Alignment.Center) {
                np?.art?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(LocalDashLook.current.shape)) } ?: Icon(Icons.Rounded.MusicNote, null, tint = Dash.soft, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = Dash.ink, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("dash_media_title"))
                Text(sub, color = Dash.soft, fontFamily = Dash.sans, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!mediaOk) DashButton("Allow", Modifier.width(97.dp), tag = "dash_allow_media") { MediaSessionBridge.requestAccess(ctx) }
        }
    }
    val controls = @Composable { m: Modifier, w: Modifier ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DashButton("", w.height(56.dp), enabled = np != null, icon = Icons.Rounded.SkipPrevious, tag = "dash_prev") { MediaSessionBridge.prev(np?.pkg) }
            DashButton("", w.height(56.dp), enabled = np != null, icon = if (np?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tag = "dash_play") { np?.let { MediaSessionBridge.playPausePackage(it.pkg) } }
            DashButton("", w.height(56.dp), enabled = np != null, icon = Icons.Rounded.SkipNext, tag = "dash_next") { MediaSessionBridge.next(np?.pkg) }
        }
    }
    if (inline && mediaOk) Row(modifier.dashPanel(true).testTag("dash_media").padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        info(Modifier.weight(1f))
        controls(Modifier, Modifier.width(56.dp))
    } else Column(modifier.dashPanel(true).testTag("dash_media").padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        info(Modifier.fillMaxWidth())
        controls(Modifier.fillMaxWidth(), Modifier.weight(1f))
    }
}
@Composable
private fun ThumbBar(side: Boolean, onNav: () -> Unit, onApps: () -> Unit, onVoice: () -> Unit, onSettings: () -> Unit) {
    val items = listOf(Triple("Navigate", Icons.Rounded.Navigation, onNav), Triple("Apps", Icons.Rounded.Apps, onApps), Triple("Voice", Icons.Rounded.Mic, onVoice), Triple("Settings", Icons.Rounded.Settings, onSettings))
    val cells = @Composable { m: Modifier -> items.forEach { (l, i, f) -> DashButton(l, m, icon = i, tag = "dash_thumb_${l.lowercase()}", onClick = f) } }
    if (side) Column(Modifier.width(97.dp).fillMaxHeight().testTag("dash_thumbs"), verticalArrangement = Arrangement.spacedBy(12.dp)) { cells(Modifier.weight(1f).fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth().height(67.dp).testTag("dash_thumbs"), horizontalArrangement = Arrangement.spacedBy(12.dp)) { cells(Modifier.weight(1f).fillMaxHeight()) }
}
