package com.amni.drive.helium
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amni.drive.ui.LocalAmni
import com.amni.drive.ui.UiTheme
import com.amni.drive.weather.WeatherNow
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
/** Three bitmaps so the UI can draw one while the next is being filled; one direct buffer for the native renderer. */
private class FrameRing(val w: Int, val h: Int) {
    private val bmps = Array(3) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
    private val buf = ByteBuffer.allocateDirect(w * h * 4)
    private var n = 0
    fun render(presetIdx: Int, speedMph: Int, tempF: Int, angle: Float): Bitmap? {
        val wrote = HeliumCore.renderCockpitRgba(buf, w, h, presetIdx, 10, 0, speedMph, tempF, 5, angle)
        if (wrote != w * h * 4) return null
        buf.rewind()
        val b = bmps[n++ % 3]
        b.copyPixelsFromBuffer(buf)
        return b
    }
}
@Composable
fun HeliumDrumCockpit(
    theme: UiTheme,
    speedMph: Int,
    weather: WeatherNow?,
    mapContent: @Composable (Modifier) -> Unit,
    mediaContent: @Composable (Modifier) -> Unit,
    appsContent: @Composable (Modifier) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val p = LocalAmni.current
    val phys = remember { DrumPhysics() }
    var angleDeg by remember { mutableFloatStateOf(0f) }
    var activeSlot by remember { mutableIntStateOf(0) }
    var moving by remember { mutableStateOf(false) }
    var kick by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf<Bitmap?>(null) }
    var shownVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { HeliumCore.ensureFontLoaded(ctx) }
    fun sync() {
        angleDeg = phys.angle
        val a = phys.active
        if (a != activeSlot) {
            activeSlot = a
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    // Physics runs on the frame clock only while something is moving; an idle drum costs no frames.
    LaunchedEffect(kick) {
        if (kick == 0) return@LaunchedEffect
        var last = 0L
        var live = true
        while (live) {
            withFrameNanos { ns ->
                val dt = if (last == 0L) 1f / 60f else ((ns - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                last = ns
                live = phys.step(dt)
                sync()
            }
        }
        moving = false
        sync()
    }
    val tempF = weather?.tempF ?: 72
    val presetIdx = theme.preset.ordinal
    val slotLabels = listOf("AMNI-MAP 3D", "MEDIA", "VOICE & APPS", "VEHICLE")
    val overlayAlpha by animateFloatAsState(if (!moving) 1f else 0f, tween(if (moving) 60 else 180), label = "drumOverlay")
    val drag = Modifier.pointerInput(phys) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            val slop = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                phys.dragStart(); moving = true
                phys.dragBy(-over * DrumPhysics.degPerPx(size.height.toFloat()))
                sync()
            }
            if (slop != null) {
                val ok = verticalDrag(slop.id) { change ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    phys.dragBy(-(change.positionChange().y) * DrumPhysics.degPerPx(size.height.toFloat()))
                    sync()
                }
                val vy = if (ok) tracker.calculateVelocity().y else 0f
                phys.release(-vy * DrumPhysics.degPerPx(size.height.toFloat()))
                kick++
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().background(p.bg).then(drag)) {
        // Render at the container's own aspect ratio so the drum is never stretched and the content window lines up with the face.
        val rw = (constraints.maxWidth / 2).coerceIn(480, 960)
        val rh = (rw.toLong() * constraints.maxHeight / constraints.maxWidth.coerceAtLeast(1)).toInt().coerceIn(200, 960)
        val full = remember(rw, rh) { FrameRing(rw, rh) }
        val lite = remember(rw, rh) { FrameRing((rw * 6 / 10).coerceAtLeast(240), (rh * 6 / 10).coerceAtLeast(135)) }
        var face by remember(rw, rh, presetIdx) { mutableStateOf<DrumFace.Rect?>(null) }
        val accentArgb = p.acc.toArgb()
        val renderThread = remember { Executors.newSingleThreadExecutor { r -> Thread(r, "drum-render").apply { isDaemon = true } } }
        val renderDispatcher = remember(renderThread) { renderThread.asCoroutineDispatcher() }
        DisposableEffect(renderThread) { onDispose { renderThread.shutdown() } }
        // Native render happens off the main thread, at lower resolution while moving and full resolution once it lands.
        LaunchedEffect(full, lite, presetIdx, speedMph, tempF) {
            if (!HeliumCore.available) return@LaunchedEffect
            snapshotFlow { angleDeg to moving }.collectLatest { (a, mv) ->
                val bm = withContext(renderDispatcher) {
                    val b = (if (mv) lite else full).render(presetIdx, speedMph, tempF, a)
                    // Once per frame size/theme, at rest: find where the native face is so the content window lines up with it.
                    if (b != null && !mv && face == null) {
                        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
                        face = DrumFace.find(px, b.width, b.height, accentArgb)
                    }
                    b
                }
                if (bm != null) { shown = bm; shownVersion++ }
            }
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                val b = shown
                @Suppress("UNUSED_EXPRESSION") shownVersion
                if (b != null) drawImage(b.asImageBitmap(), srcOffset = IntOffset.Zero, srcSize = IntSize(b.width, b.height), dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low)
            }
        )
        val relDeg = (((activeSlot * DrumPhysics.STEP - angleDeg) + 92f) % 184f + 184f) % 184f - 92f
        val tiltX = (relDeg * 0.55f).coerceIn(-35f, 35f)
        val scaleY = cos(Math.toRadians(relDeg.toDouble())).toFloat().coerceIn(0.45f, 1f)
        if (overlayAlpha > 0.02f && activeSlot != 3) {
            Box(
                Modifier
                    .padding(start = maxWidth * (face?.left ?: 0.12f), top = maxHeight * (face?.top ?: 0.19f))
                    .width(maxWidth * (face?.width ?: 0.76f))
                    .height(maxHeight * (face?.height ?: 0.62f))
                    .graphicsLayer { rotationX = tiltX; this.scaleY = scaleY; cameraDistance = 14f * density; alpha = overlayAlpha }
                    .clip(RoundedCornerShape(24.dp))
                    .border(2.dp, p.acc, RoundedCornerShape(24.dp))
            ) {
                when (activeSlot) {
                    0 -> mapContent(Modifier.fillMaxSize())
                    1 -> mediaContent(Modifier.fillMaxSize())
                    2 -> appsContent(Modifier.fillMaxSize())
                }
            }
        }
        val goTo: (Int) -> Unit = { idx -> phys.snapTo(idx); moving = true; kick++ }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp, start = 8.dp, end = 8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(p.panel.copy(alpha = 0.92f))
                .border(1.dp, p.line2, RoundedCornerShape(99.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            slotLabels.forEachIndexed { idx, label ->
                val on = idx == activeSlot
                Box(
                    Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (on) p.acc else Color.Transparent)
                        .clickable { goTo(idx) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (on) (if (p.isLight) Color.White else Color(0xFF05070A)) else p.soft,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Box(
                Modifier
                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(p.panel2)
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Text("⚙", color = p.ink, fontSize = 14.sp)
            }
        }
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight(0.5f).width(44.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            repeat(4) { i ->
                Box(Modifier.width(44.dp).defaultMinSize(minHeight = 44.dp).clickable { goTo(i) }, contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .width(if (i == activeSlot) 10.dp else 7.dp)
                            .height(if (i == activeSlot) 22.dp else 7.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (i == activeSlot) p.acc else p.dim)
                    )
                }
            }
        }
    }
}
