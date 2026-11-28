package com.amni.drive.ui
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amni.drive.AmniDriveApp
import com.amni.drive.aa.AaNavState
import com.amni.drive.gate.AppCategory
import com.amni.drive.gate.GateDecision
import com.amni.drive.launcher.AppEntry
import com.amni.drive.launcher.RealApps
import com.amni.drive.map.NavGuide
import com.amni.drive.media.MediaSessionBridge
import com.amni.drive.map.RouteResult
import kotlinx.coroutines.delay
/**
 * What the phone's own screen shows while the car is connected: step-by-step directions (next maneuver, distance, street,
 * the steps after it) or the real apps / now-playing, instead of a second copy of the dashboard.
 * Directions come from the same route the car screen is following ([AaNavState.route]) and the live GPS fix.
 */
@Composable
fun PhoneDriveScreen(
    apps: List<AppEntry>,
    onLaunch: (AppEntry) -> GateDecision,
    onFullDashboard: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalAmni.current
    val ctx = LocalContext.current
    val app = ctx.applicationContext as AmniDriveApp
    val loc by app.tracker.location.collectAsState()
    var route by remember { mutableStateOf<RouteResult?>(AaNavState.route) }
    LaunchedEffect(Unit) { while (true) { if (AaNavState.route !== route) route = AaNavState.route; delay(700) } }
    var userTab by remember { mutableStateOf<Int?>(null) }
    val tab = userTab ?: if (route != null) 0 else 1
    var stepIdx by remember { mutableStateOf(0) }
    LaunchedEffect(route) { stepIdx = 0 }
    val plan = remember(route, loc, stepIdx) { route?.let { r -> loc?.let { l -> NavGuide.plan(r, l.latitude, l.longitude, stepIdx) } } }
    LaunchedEffect(plan?.now?.idx) { plan?.now?.idx?.let { if (it != stepIdx) stepIdx = it } }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if (notice != null) { delay(3500); notice = null } }
    val speedMph = ((loc?.speed ?: 0f) * 2.23694f).toInt()
    BoxWithConstraints(modifier.fillMaxSize().background(p.bg).safeScreen().padding(10.dp)) {
        val wide = maxWidth > maxHeight * 1.15f
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipFlow(gap = 6.dp) {
                PhoneChip("↰ DIRECTIONS", tab == 0) { userTab = 0 }
                PhoneChip("♪ APPS & MEDIA", tab == 1) { userTab = 1 }
                PhoneChip("▦ FULL DASHBOARD", false) { onFullDashboard() }
                PhoneChip("⚙", false) { onOpenSettings() }
            }
            notice?.let { Text(it, color = p.gold, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0) DirectionsPane(plan, route != null, wide, speedMph, { AaNavState.clear(); route = null }, onFullDashboard)
                else AppsPane(apps, wide, onLaunch = { e -> val d = onLaunch(e); if (!d.allow) notice = d.reason.ifBlank { "${e.label} is blocked while you're moving" } })
            }
        }
    }
}
@Composable
private fun DirectionsPane(plan: NavGuide.Plan?, hasRoute: Boolean, wide: Boolean, speedMph: Int, onEnd: () -> Unit, onSearch: () -> Unit) {
    val p = LocalAmni.current
    if (plan == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("↑", color = p.dim, fontSize = 64.sp, fontWeight = FontWeight.Bold)
            Text(if (hasRoute) "WAITING FOR GPS…" else "NO ROUTE YET", color = p.ink, fontFamily = FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(if (hasRoute) "Directions appear here as soon as the phone has a location fix." else "Pick a destination on the car screen, or open the full dashboard to search. Step-by-step directions show here.", color = p.soft, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp))
            Spacer(Modifier.height(12.dp))
            if (!hasRoute) PhoneChip("🔎 SET DESTINATION", true) { onSearch() }
        }
        return
    }
    val hero: @Composable (Modifier) -> Unit = { m ->
        Column(m.clip(RoundedCornerShape(18.dp)).background(p.panel).border(1.dp, p.acc.copy(alpha = 0.55f), RoundedCornerShape(18.dp)).then(if (wide) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(plan.now.arrow, color = p.acc, fontSize = if (wide) 64.sp else 92.sp, fontWeight = FontWeight.Bold, lineHeight = if (wide) 70.sp else 100.sp)
            Text(if (plan.arrived) "ARRIVED" else plan.now.distText, color = p.ink, fontFamily = FontFamily.Monospace, fontSize = if (wide) 30.sp else 40.sp, fontWeight = FontWeight.Bold)
            Text(plan.now.text, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 22.sp)
            if (plan.now.street.isNotBlank() && !plan.now.text.contains(plan.now.street, ignoreCase = true)) Text(plan.now.street, color = p.soft, fontFamily = FontFamily.Monospace, fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("${NavGuide.remainText(plan.remainingM)} LEFT · ${NavGuide.etaText(plan.remainingS)} · $speedMph MPH", color = p.dim, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
    val list: @Composable (Modifier) -> Unit = { m ->
        Column(if (wide) m.verticalScroll(rememberScrollState()) else m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (plan.next.isEmpty()) "THIS IS THE LAST STEP" else "THEN", color = p.dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            plan.next.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panel2.copy(alpha = 0.85f)).border(1.dp, p.hairline, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(r.arrow, color = p.acc, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 28.dp), textAlign = TextAlign.Center)
                    Text(r.text, color = p.ink, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(r.distText, color = p.soft, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(4.dp))
            PhoneChip("■ END ROUTE", false) { onEnd() }
        }
    }
    if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { hero(Modifier.weight(1f).fillMaxHeight()); list(Modifier.weight(1f).fillMaxHeight()) }
    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { hero(Modifier.fillMaxWidth()); list(Modifier.fillMaxWidth()) }
}
@Composable
private fun AppsPane(apps: List<AppEntry>, wide: Boolean, onLaunch: (AppEntry) -> Unit) {
    val p = LocalAmni.current
    val ctx = LocalContext.current
    val np by MediaSessionBridge.nowPlaying.collectAsState()
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { MediaSessionBridge.ensureStarted(ctx) }
    val access = remember(tick, np) { MediaSessionBridge.hasAccess(ctx) }
    val media = remember(apps) { RealApps.mediaApps(ctx, apps) }
    val nav = remember(apps) { apps.filter { it.category == AppCategory.NAV }.sortedBy { it.label.lowercase() } }
    val nowCard: @Composable (Modifier) -> Unit = { m ->
        Column(m.clip(RoundedCornerShape(18.dp)).background(p.panel).border(1.dp, p.hairline, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val n = np
            if (n == null) {
                Text("NOTHING PLAYING", color = p.dim, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(if (access) "Start a song in any app below and the controls appear here." else "Turn on media access so Amni-Drive can show and control what's playing.", color = p.soft, fontSize = 12.sp, textAlign = TextAlign.Center)
                if (!access) PhoneChip("ENABLE MEDIA ACCESS", true) { MediaSessionBridge.requestAccess(ctx); tick++ }
            } else {
                n.art?.let { Image(it.asImageBitmap(), null, Modifier.size(if (wide) 84.dp else 120.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
                Text(n.title.ifBlank { n.appLabel }, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(n.artist, n.appLabel).filter { it.isNotBlank() }.joinToString(" · "), color = p.soft, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TransportBtn("⏮", false) { MediaSessionBridge.prev(n.pkg) }
                    TransportBtn(if (n.playing) "⏸" else "▶", true) { MediaSessionBridge.playPausePackage(n.pkg) }
                    TransportBtn("⏭", false) { MediaSessionBridge.next(n.pkg) }
                }
            }
        }
    }
    val grid: @Composable (Modifier) -> Unit = { m ->
        Column(m.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (media.isNotEmpty()) {
                Text("MEDIA APPS · OPENS THE REAL APP", color = p.dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                ChipFlow(gap = 6.dp) { media.forEach { e -> PhoneChip(e.label, false) { onLaunch(e) } } }
            }
            if (nav.isNotEmpty()) {
                Text("NAVIGATION APPS", color = p.dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                ChipFlow(gap = 6.dp) { nav.forEach { e -> PhoneChip(e.label, false) { onLaunch(e) } } }
            }
            if (media.isEmpty() && nav.isEmpty()) Text("No media or navigation apps found on this phone.", color = p.soft, fontSize = 12.sp)
        }
    }
    if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { nowCard(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())); grid(Modifier.weight(1f).fillMaxHeight()) }
    else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) { nowCard(Modifier.fillMaxWidth()); grid(Modifier.weight(1f).fillMaxWidth()) }
}
@Composable
private fun TransportBtn(label: String, big: Boolean, onClick: () -> Unit) {
    val p = LocalAmni.current
    Box(
        Modifier.size(if (big) 64.dp else 52.dp).clip(RoundedCornerShape(99.dp)).background(if (big) p.acc else p.panel2).border(1.dp, if (big) p.acc else p.hairline, RoundedCornerShape(99.dp)).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (big) (if (p.isLight) Color.White else Color(0xFF05070A)) else p.ink, fontSize = if (big) 24.sp else 20.sp) }
}
@Composable
private fun PhoneChip(label: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalAmni.current
    Box(
        Modifier.defaultMinSize(minHeight = 44.dp).clip(RoundedCornerShape(11.dp)).background(if (on) p.acc else p.panel2).border(1.dp, if (on) p.acc else p.hairline, RoundedCornerShape(11.dp)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (on) (if (p.isLight) Color.White else Color(0xFF05070A)) else p.ink, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}
