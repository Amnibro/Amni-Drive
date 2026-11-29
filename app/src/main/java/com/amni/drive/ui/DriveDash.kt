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
import android.os.Bundle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowColumn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import com.amni.drive.weather.Wx
import com.amni.drive.weather.WeatherService
import com.amni.drive.weather.WeatherNow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.PaddingValues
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
    val filter = remember { HeadingFilter(Dash.heading(ctx)) }
    val heading = remember(location, compass) { filter.update(location?.takeIf { it.hasBearing() }?.bearing, location?.takeIf { it.hasSpeed() }?.speed, compass) }
    val gpsHeading = heading.takeIf { filter.fromGps }
    LaunchedEffect(gpsHeading?.div(7f)?.roundToInt()) { gpsHeading?.let { Dash.heading(ctx, it) } }
    val clock by produceState("", ctx) { while (true) { value = DateFormat.getTimeFormat(ctx).format(System.currentTimeMillis()); delay(1000L - System.currentTimeMillis() % 1000L) } }
    val toggleUnit = { metric = !metric; Dash.setMetric(ctx, metric) }
    val look = LocalDashLook.current
    val wxKey = location?.let { (it.latitude * 10).roundToInt() to (it.longitude * 10).roundToInt() }
    val weather by produceState<WeatherNow?>(null, wxKey) { while (wxKey != null) { value = runCatching { WeatherService.fetch(wxKey.first / 10.0, wxKey.second / 10.0) }.getOrNull() ?: value; delay(1_200_000L) } }
    val temp = weather?.let { if (metric) "${((it.tempF - 32) * 5 / 9f).roundToInt()}°C" else "${it.tempF}°F" }
    Box(Modifier.fillMaxSize().background(Dash.bg).semantics { testTagsAsResourceId = true }) {
        if (look.t.weatherBg && !look.t.reduceMotion) WeatherLayer(weather?.wx ?: Wx.NONE, (location?.speed ?: 0f) > 4f, Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
            val wide = maxWidth >= maxHeight * 0.8f
            val rail = if (wide) look.t.dockPosition else 1
            val thumbs = @Composable { ThumbBar(rail != 1, { openOrInstallAmniMap(ctx, scope) }, onApps, { voicePlay(ctx) { voiceMsg = it } }, onSettings) }
            val slots = @Composable { m: Modifier ->
                DashSlots(dashSpec(look.t, wide), m) { slot, frame, pad ->
                    when (slot) {
                        Slot.SPEED -> SpeedPanel(location, metric, clock, temp, heading, gpsHeading != null, toggleUnit, pad)
                        Slot.MAP -> MapPanel(location?.let { l -> Location(l).apply { heading?.let { bearing = it } } }, locOk, onAskLocation, frame, pad)
                        Slot.MEDIA -> MediaPanel(np?.takeIf { it.title.isNotBlank() || it.playing }, mediaOk, voiceMsg, pad)
                    }
                }
            }
            if (rail == 1) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { slots(Modifier.weight(1f).fillMaxWidth()); thumbs() }
            else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { if (rail == 0) thumbs(); slots(Modifier.weight(1f).fillMaxHeight()); if (rail == 2) thumbs() }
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
private fun SpeedPanel(location: Location?, metric: Boolean, clock: String, temp: String?, heading: Float?, fromGps: Boolean, onUnit: () -> Unit, pad: PaddingValues) {
    val v = location?.takeIf { it.hasSpeed() }?.speed?.let { (it * if (metric) 3.6f else 2.23694f).roundToInt().coerceAtLeast(0) }
    val unit = if (metric) "km/h" else "mph"
    val t = LocalDashLook.current.target
    val d = LocalDensity.current
    val value = @Composable { m: Modifier, size: Dp -> Text(v?.toString() ?: "--", m.testTag("dash_speed_value"), color = Dash.ink, fontFamily = Dash.sans, fontWeight = FontWeight.Bold, fontSize = with(d) { size.toSp() }, lineHeight = with(d) { size.toSp() }, maxLines = 1) }
    val unitCtl = @Composable { m: Modifier, room: Dp -> if (room >= t) DashButton(unit, m, tag = "dash_unit", onClick = onUnit) else Text(unit, color = Dash.soft, fontFamily = Dash.sans, fontSize = 15.sp, maxLines = 1) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(pad).testTag("dash_speed_body")) {
        val h = maxHeight
        val w = maxWidth
        if (h < 97.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            value(Modifier, min(h * 0.8f, w * 0.3f))
            unitCtl(Modifier.width(77.dp), h)
            Text(listOfNotNull(clock, temp).joinToString("  "), Modifier.weight(1f).testTag("dash_clock"), color = Dash.ink, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
        } else if (w < 237.dp) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { value(Modifier, min(this.maxHeight * 0.8f, this.maxWidth * 0.47f)) }
            Text(listOfNotNull(clock, temp).joinToString("  "), Modifier.testTag("dash_clock"), color = Dash.soft, fontFamily = Dash.sans, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (h >= 157.dp) unitCtl(Modifier.fillMaxWidth(), t)
        } else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val tight = h < 137.dp
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val big = min(maxHeight * 0.7f, maxWidth * 0.5f)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    value(Modifier, big)
                    Text(if (v == null) (if (location == null) "No GPS signal" else "Speed not reported") else unit, color = Dash.soft, fontFamily = Dash.sans, fontSize = 15.sp, maxLines = 1)
                }
            }
            Column(Modifier.width(117.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                Text(clock, Modifier.testTag("dash_clock"), color = Dash.ink, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, maxLines = 1)
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.testTag("dash_heading")) {
                    Text(heading?.let { "${cardinal(it)} ${it.roundToInt() % 360}°" } ?: "--", color = if (heading != null) LocalDashLook.current.p.acc else Dash.soft, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, maxLines = 1)
                    Text(temp ?: if (heading == null) "No heading" else if (fromGps) "GPS heading" else "Compass", color = Dash.soft, fontFamily = Dash.sans, fontSize = 13.sp, maxLines = 1)
                }
                if (!tight) unitCtl(Modifier.fillMaxWidth(), t)
            }
            if (tight) unitCtl(Modifier.width(77.dp).align(Alignment.CenterVertically), t)
        }
    }
}
@Composable
private fun MapPanel(location: Location?, locOk: Boolean, onAskLocation: () -> Unit, frame: Frame, pad: PaddingValues) {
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
    val legacy = remember(tick) { CarEmbed.version(ctx, CarEmbed.MAP_PKG) < 42 }
    val onCar by CarEmbed.carMap.collectAsStateWithLifecycle()
    var drawn by remember(surface, onCar) { mutableStateOf(false) }
    var stuck by remember(surface, onCar) { mutableStateOf(false) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(hasMap, surface, tick) { if (hasMap) { CarEmbed.attach(ctx, CarEmbed.MAP_PKG); surface?.let { CarEmbed.surface(it.first, it.second, it.third, dpi, true) } } }
    LaunchedEffect(surface, drawn, tries, onCar) { if (hasMap && surface != null && !drawn && !onCar) { delay(4000); if (!drawn) { CarEmbed.reattach(ctx, CarEmbed.MAP_PKG); delay(4000); stuck = !drawn } } }
    LaunchedEffect(location) { location?.let { CarEmbed.sendLocation(it) } }
    val look = LocalDashLook.current
    LaunchedEffect(hasMap, look.mapLight, look.t.basemap, frame) { if (hasMap) AmniMapStudio.syncHostTheme(ctx, look.mapLight, frame.amniMap, if (look.t.basemap == 2) "sat" else null) }
    Column(Modifier.fillMaxSize()) {
        if (typing) Row(Modifier.fillMaxWidth().padding(pad), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(query, { query = it; CarEmbed.sendQuery(it, submit = false) }, Modifier.weight(1f).height(48.dp).border(1.dp, Dash.edge, LocalDashLook.current.shape).padding(horizontal = 12.dp, vertical = 13.dp).focusRequester(focus).testTag("dash_map_search"), textStyle = TextStyle(color = Dash.ink, fontFamily = Dash.sans, fontSize = 17.sp), singleLine = true, cursorBrush = SolidColor(Dash.gold), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { CarEmbed.sendQuery(query, submit = true); typing = false }))
            DashButton("Close", Modifier.width(97.dp), tag = "dash_map_search_close") { typing = false }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (hasMap) AmniMapSurface(Modifier.fillMaxSize().testTag("dash_amnimap"), true, dpi, { if (!drawn) drawn = true }) { surface = it }
            if (hasMap && !drawn) Column(Modifier.fillMaxSize().background(Dash.panel).padding(pad).testTag("dash_map_wait"), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (onCar) "Map is on the car screen" else if (stuck) "Amni-Map isn't drawing" else "Starting Amni-Map", color = Dash.ink, fontFamily = Dash.serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, textAlign = TextAlign.Center)
                if (stuck && !onCar) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DashButton("Retry", tag = "dash_map_retry") { stuck = false; tries++; CarEmbed.reattach(ctx, CarEmbed.MAP_PKG); surface?.let { CarEmbed.surface(it.first, it.second, it.third, dpi, true) } }
                    DashButton("Open Amni-Map", tag = "dash_map_open") { openOrInstallAmniMap(ctx, scope) }
                }
            }
            if (hasMap && drawn && legacy && frame == Frame.CIRCLE) surface?.let { MapKeys(pad, it.second, it.third) }
            else Column(Modifier.widthIn(max = 360.dp).padding(pad), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Amni-Map isn't installed", color = Dash.ink, fontFamily = Dash.serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, textAlign = TextAlign.Center)
                Text(if (locOk) "The dash map, search and routes run on Amni-Map." else "Install Amni-Map and allow location to see the map.", color = Dash.soft, fontFamily = Dash.sans, fontSize = 15.sp, textAlign = TextAlign.Center)
                DashButton("Install Amni-Map", Modifier.widthIn(min = 177.dp), tag = "dash_install_map") { openOrInstallAmniMap(ctx, scope) }
                if (!locOk) DashButton("Allow Location", Modifier.widthIn(min = 177.dp), tag = "dash_allow_location", onClick = onAskLocation)
            }
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.MapKeys(pad: PaddingValues, w: Int, h: Int) {
    var north by remember { mutableStateOf(false) }
    val t = LocalDashLook.current.target
    val cfg = { CarEmbed.sendConfig(Bundle().apply { putBoolean("north", north) }) }
    BoxWithConstraints(Modifier.matchParentSize().padding(pad)) {
        FlowColumn(Modifier.align(Alignment.CenterEnd), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachColumn = ((maxHeight + 12.dp) / (t + 12.dp)).toInt().coerceAtLeast(1)) {
            listOf(Triple("Zoom in", Icons.Rounded.Add) { CarEmbed.pinch(w, h, true) }, Triple("Zoom out", Icons.Rounded.Remove) { CarEmbed.pinch(w, h, false) }, Triple(if (north) "North up" else "Heading up", Icons.Rounded.Explore) { north = !north; cfg() }, Triple("Recenter", Icons.Rounded.MyLocation) { cfg() }).forEach { (label, icon, act) ->
                DashButton("", Modifier.size(t).semantics { contentDescription = label }, icon = icon, tag = "dash_map_" + label.lowercase().replace(' ', '_'), onClick = act)
            }
        }
    }
}
@Composable
private fun MediaPanel(np: NowPlaying?, mediaOk: Boolean, voiceMsg: String?, pad: PaddingValues) {
    val ctx = LocalContext.current
    val t = LocalDashLook.current.target
    val title = np?.title?.takeIf { it.isNotBlank() } ?: if (!mediaOk) "Media access is off" else if (np != null) np.appLabel else "Nothing playing"
    val sub = voiceMsg ?: np?.let { listOf(it.artist, it.appLabel).filter { s -> s.isNotBlank() }.distinct().joinToString(" · ") } ?: if (!mediaOk) "Allow it to show what's playing here." else "Start music in any app and it shows here."
    val allow = @Composable { m: Modifier -> DashButton("Allow", m, tag = "dash_allow_media") { MediaSessionBridge.requestAccess(ctx) } }
    val info = @Composable { m: Modifier ->
        Row(m.height(56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).dashPanel(), contentAlignment = Alignment.Center) {
                np?.art?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(LocalDashLook.current.shape)) } ?: Icon(Icons.Rounded.MusicNote, null, tint = Dash.soft, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = Dash.ink, fontFamily = Dash.sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("dash_media_title"))
                Text(sub, color = Dash.soft, fontFamily = Dash.sans, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!mediaOk) allow(Modifier.width(97.dp))
        }
    }
    val controls = @Composable { m: Modifier, w: Modifier, all: Boolean ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            if (all) DashButton("", w, enabled = np != null, icon = Icons.Rounded.SkipPrevious, tag = "dash_prev") { MediaSessionBridge.prev(np?.pkg) }
            DashButton("", w, enabled = np != null, icon = if (np?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tag = "dash_play") { np?.let { MediaSessionBridge.playPausePackage(it.pkg) } }
            if (all) DashButton("", w, enabled = np != null, icon = Icons.Rounded.SkipNext, tag = "dash_next") { MediaSessionBridge.next(np?.pkg) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
        val btn = maxOf(t, 56.dp)
        val mh = maxHeight
        if (maxHeight >= btn + 68.dp && maxWidth >= 237.dp) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            info(Modifier.fillMaxWidth())
            controls(Modifier.fillMaxWidth().weight(1f), Modifier.weight(1f).fillMaxHeight(), true)
        } else if (maxWidth >= 377.dp && mediaOk) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            info(Modifier.weight(1f))
            controls(Modifier, Modifier.size(minOf(btn, mh)), true)
        } else if (!mediaOk) allow(Modifier.fillMaxWidth())
        else controls(Modifier.fillMaxWidth(), Modifier.size(t), maxWidth >= t * 3 + 24.dp)
    }
}
@Composable
private fun ThumbBar(side: Boolean, onNav: () -> Unit, onApps: () -> Unit, onVoice: () -> Unit, onSettings: () -> Unit) {
    val items = listOf(Triple("Navigate", Icons.Rounded.Navigation, onNav), Triple("Apps", Icons.Rounded.Apps, onApps), Triple("Voice", Icons.Rounded.Mic, onVoice), Triple("Settings", Icons.Rounded.Settings, onSettings))
    val cells = @Composable { m: Modifier -> items.forEach { (l, i, f) -> DashButton(l, m, icon = i, tag = "dash_thumb_${l.lowercase()}", onClick = f) } }
    if (side) Column(Modifier.width(97.dp).fillMaxHeight().testTag("dash_thumbs"), verticalArrangement = Arrangement.spacedBy(12.dp)) { cells(Modifier.weight(1f).fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth().height(LocalDashLook.current.target + 19.dp).testTag("dash_thumbs"), horizontalArrangement = Arrangement.spacedBy(12.dp)) { cells(Modifier.weight(1f).fillMaxHeight()) }
}
