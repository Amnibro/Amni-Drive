package com.amni.drive.ui
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch
private val SPIN = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private fun wrap(d: Float, n: Int) = d - n * floor(d / n + 0.5f)
@Composable
fun DashDial(node: Dial, modifier: Modifier, gap: Dp, content: @Composable BoxScope.(Slot, Frame, PaddingValues) -> Unit) {
    val look = LocalDashLook.current
    val n = node.kids.size
    val pos = remember(n) { Animatable((n / 2).toFloat()) }
    val scope = rememberCoroutineScope()
    val go: (Float) -> Unit = { to -> scope.launch { if (look.t.reduceMotion) pos.snapTo(to) else pos.animateTo(to, tween(700, easing = SPIN)) } }
    val toward: (Int) -> Unit = { i -> go(pos.targetValue.roundToInt() + wrap(i - pos.targetValue.roundToInt().toFloat(), n)) }
    val cur = Math.floorMod(pos.targetValue.roundToInt(), n)
    val rimH = look.target + 12.dp
    BoxWithConstraints(modifier) {
        val px = LocalDensity.current
        val fw = with(px) { maxWidth.toPx() }
        val fh = with(px) { (maxHeight - rimH - gap).toPx() }.coerceAtLeast(1f)
        val gp = with(px) { gap.toPx() }
        val tile = fw * 0.78f
        val arm = max(fh * 2.1f, (tile + gp) * 1.3f)
        val step = asin((tile + gp) / arm)
        val deg = step * 180f / PI.toFloat()
        val rw = fw - 2 * with(px) { (look.target + 7.dp + gap).toPx() }
        val rarm = max(arm, (rw / n) * (rw / n) / with(px) { 24.dp.toPx() })
        val rstep = asin((rw / n / rarm).coerceIn(0.01f, 0.9f))
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().height(rimH), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                DashButton("", Modifier.width(look.target + 7.dp).semantics { contentDescription = "Previous tile" }, icon = Icons.Rounded.ChevronLeft, tag = "dial_prev") { go(pos.targetValue.roundToInt() - 1f) }
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clipToBounds().testTag("dial_rim").pointerInput(n, rarm, fw) { detectHorizontalDragGestures(onDragEnd = { go(pos.value.roundToInt().toFloat()) }) { ch, dx -> ch.consume(); scope.launch { pos.snapTo(pos.value - dx / (rarm * sin(rstep))) } } }) {
                    val rh = with(px) { maxHeight.toPx() }
                    val lw = maxWidth / n - gap
                    val step = rstep
                    val deg = step * 180f / PI.toFloat()
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2, rh * 0.86f + rarm)
                        val sw = 1.5.dp.toPx()
                        drawArc(Dash.gold.copy(alpha = 0.75f), -90f - 60f, 120f, false, Offset(c.x - rarm, c.y - rarm), Size(rarm * 2, rarm * 2), style = Stroke(sw))
                        drawArc(Dash.gold, -90f - deg / 2, deg, false, Offset(c.x - rarm, c.y - rarm), Size(rarm * 2, rarm * 2), style = Stroke(sw * 3))
                        val tk = step / 7f
                        val first = floor((-1.2f + pos.value * step) / tk).toInt()
                        for (j in first..first + (2.4f / tk).toInt() + 1) {
                            val a = j * tk - pos.value * step
                            val edge = Math.floorMod(j, 7) == 0
                            val len = (if (edge) 12.dp else 6.dp).toPx()
                            drawLine(Dash.gold.copy(alpha = if (edge) 0.9f else 0.35f), Offset(c.x + rarm * sin(a), c.y - rarm * cos(a)), Offset(c.x + (rarm + len) * sin(a), c.y - (rarm + len) * cos(a)), if (edge) sw else sw * 0.7f)
                        }
                    }
                    node.kids.forEachIndexed { i, k ->
                        val a = wrap(i - pos.value, n) * step
                        val on = i == cur
                        Box(Modifier.align(Alignment.TopCenter).width(lw).height(look.target).offset { IntOffset((rarm * sin(a)).roundToInt(), (rarm * (1 - cos(a))).roundToInt()) }.graphicsLayer { alpha = (1f - abs(a) / (step * 1.6f)).coerceIn(0.35f, 1f) }.clickable { toward(i) }.testTag("dial_${k.slot.name.lowercase()}"), contentAlignment = Alignment.Center) {
                            Text(k.slot.name, color = if (on) Dash.gold else Dash.soft, fontFamily = Dash.sans, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 2.sp)
                        }
                    }
                }
                DashButton("", Modifier.width(look.target + 7.dp).semantics { contentDescription = "Next tile" }, icon = Icons.Rounded.ChevronRight, tag = "dial_next") { go(pos.targetValue.roundToInt() + 1f) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                node.kids.forEachIndexed { i, k ->
                    val d = wrap(i - pos.value, n)
                    val front = i == cur && abs(d) < 0.01f
                    Box(Modifier.align(Alignment.Center).width(with(px) { tile.toDp() }).fillMaxHeight().zIndex(-abs(d)).graphicsLayer { transformOrigin = TransformOrigin(0.5f, 0.5f + arm / fh); rotationZ = d * deg; alpha = if (abs(d) <= 1f) 1f - abs(d) * 0.55f else (0.9f * (1.5f - abs(d))).coerceAtLeast(0f) }) {
                        Box(Modifier.fillMaxSize().then(if (front) Modifier else Modifier.clearAndSetSemantics {})) { DashSlots(k, Modifier.fillMaxSize(), gap, content) }
                        if (!front) Box(Modifier.matchParentSize().clickable { toward(i) }.semantics { contentDescription = "Bring ${k.slot.name.lowercase()} forward" })
                    }
                }
            }
        }
    }
}
