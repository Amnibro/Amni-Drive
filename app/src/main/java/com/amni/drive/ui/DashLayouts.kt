package com.amni.drive.ui
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
enum class Slot(val tag: String, val accent: Boolean) { SPEED("dash_speed", false), MAP("dash_map", true), MEDIA("dash_media", true) }
enum class Frame(val amniMap: String) { RECT("rect"), CIRCLE("circle"), HEX("hex"), CAPSULE("capsule") }
sealed class Node { abstract val w: Float }
data class Cell(val slot: Slot, val frame: Frame = Frame.RECT, override val w: Float = 1f) : Node()
data class Line(val row: Boolean, val kids: List<Node>, override val w: Float = 1f) : Node()
data class Dial(val kids: List<Cell>, override val w: Float = 1f) : Node()
private fun r(vararg k: Node, w: Float = 1f) = Line(true, k.toList(), w)
private fun c(vararg k: Node, w: Float = 1f) = Line(false, k.toList(), w)
private val S = Slot.SPEED
private val M = Slot.MAP
private val D = Slot.MEDIA
private fun wideSpec(l: TileLayout): Node = when (l) {
    TileLayout.TWIN_CHRONO -> r(Cell(M, Frame.CIRCLE), Cell(S, Frame.CIRCLE, 0.62f), Cell(D, Frame.CIRCLE))
    TileLayout.SOLAR_ORBIT -> r(Cell(S, w = 0.62f), Cell(M, Frame.CIRCLE, 1.6f), Cell(D, w = 0.62f))
    TileLayout.DRUM_3D -> Dial(listOf(Cell(S, Frame.CIRCLE), Cell(M), Cell(D)))
    TileLayout.ORB_CENTER -> r(Cell(S, Frame.CAPSULE, 0.55f), Cell(M, Frame.CIRCLE, 0.9f), Cell(D, w = 0.75f))
    TileLayout.HORIZON_DIALS -> c(Cell(M), r(Cell(S, Frame.CIRCLE), Cell(D, Frame.CIRCLE), w = 0.47f))
    TileLayout.HEX_COCKPIT -> r(Cell(M, Frame.HEX, 1.3f), c(Cell(S, Frame.HEX), Cell(D, Frame.HEX)))
    TileLayout.CAPSULE_DECK -> c(Cell(M, Frame.CAPSULE, 1.3f), r(Cell(S, Frame.CAPSULE), Cell(D, Frame.CAPSULE), w = 0.9f))
    TileLayout.ASYM_TRIPTYCH -> r(Cell(M, w = 1.6f), Cell(D), Cell(S, Frame.CIRCLE, 0.6f))
    TileLayout.BALANCED -> r(Cell(M, w = 1.5f), Cell(D), Cell(S, w = 0.7f))
    TileLayout.SPLIT_50 -> r(Cell(M), Cell(D))
    TileLayout.MAP_FOCUS -> r(Cell(M, w = 2.2f), c(Cell(S), Cell(D), w = 0.77f))
    TileLayout.MEDIA_FOCUS -> r(Cell(M, w = 0.95f), Cell(D, w = 1.4f), Cell(S, w = 0.67f))
    TileLayout.STACKED -> c(Cell(M, w = 1.4f), r(Cell(S), Cell(D)))
    TileLayout.MAP_ONLY -> c(Cell(M), r(Cell(S, Frame.CAPSULE), Cell(D, Frame.CAPSULE), w = 0.24f))
    TileLayout.AUTO -> r(c(Cell(S), Cell(D, w = 0.67f), w = 0.43f), Cell(M, w = 0.57f))
}
private fun Node.turn(): Node = when (this) { is Cell, is Dial -> this; is Line -> copy(row = !row, kids = kids.map { it.turn() }) }
private fun Node.has(s: Slot): Boolean = when (this) { is Cell -> slot == s; is Line -> kids.any { it.has(s) }; is Dial -> kids.any { it.has(s) } }
private fun Cell.swap() = copy(slot = if (slot == M) D else if (slot == D) M else slot)
private fun Node.swap(): Node = when (this) { is Cell -> swap(); is Line -> copy(kids = kids.map { it.swap() }); is Dial -> copy(kids = kids.map { it.swap() }) }
private fun Node.reweigh(k: Float): Node = when (this) { is Cell -> copy(w = w * k); is Line -> copy(w = w * k); is Dial -> copy(w = w * k) }
private fun Node.split(ratio: Float): Node = (this as? Line)?.takeIf { kids.size > 1 && kids.any { it.has(M) } && !kids.all { it.has(M) } }?.let { l -> l.copy(kids = l.kids.map { k -> k.reweigh(if (k.has(M)) ratio / 0.54f else (1f - ratio) / 0.46f) }) } ?: this
fun dashSpec(t: UiTheme, wide: Boolean): Node = (if (wide) wideSpec(t.tileLayout) else if (t.tileLayout == TileLayout.AUTO) c(Cell(S, w = 0.27f), Cell(M), Cell(D, w = 0.24f)) else wideSpec(t.tileLayout).turn()).let { if (t.swapMapMedia) it.swap() else it }.split(t.mapSplitRatio)
@Composable
fun frameShape(f: Frame): Shape = when (f) { Frame.RECT -> LocalDashLook.current.shape; Frame.CIRCLE -> CircleShape; Frame.HEX -> ChamferPolygonShape(24.dp); Frame.CAPSULE -> RoundedCornerShape(50) }
private fun inset(f: Frame, w: Dp, h: Dp): PaddingValues = when (f) {
    Frame.RECT -> PaddingValues(12.dp)
    Frame.CIRCLE -> PaddingValues(minOf(w, h) * 0.1465f + 4.dp)
    Frame.HEX -> PaddingValues(19.dp)
    Frame.CAPSULE -> if (w >= h) PaddingValues(horizontal = h * 0.29f + 7.dp, vertical = 12.dp) else PaddingValues(vertical = w * 0.29f + 7.dp, horizontal = 12.dp)
}
@Composable
fun DashSlots(node: Node, modifier: Modifier, gap: Dp = 12.dp, content: @Composable BoxScope.(Slot, Frame, PaddingValues) -> Unit) {
    when (node) {
        is Line -> if (node.row) Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap)) { node.kids.forEach { DashSlots(it, Modifier.weight(it.w).fillMaxHeight(), gap, content) } }
        else Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) { node.kids.forEach { DashSlots(it, Modifier.weight(it.w).fillMaxWidth(), gap, content) } }
        is Dial -> DashDial(node, modifier, gap, content)
        is Cell -> BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            val round = node.frame == Frame.CIRCLE
            val side = minOf(maxWidth, maxHeight)
            val pad = if (round) inset(node.frame, side, side) else inset(node.frame, maxWidth, maxHeight)
            Box(Modifier.then(if (round) Modifier.width(side).height(side) else Modifier.fillMaxSize()).dashPanel(node.slot.accent, frameShape(node.frame)).testTag(node.slot.tag)) {
                content(node.slot, node.frame, pad)
            }
        }
    }
}
@Composable
fun DashPreview(t: UiTheme, modifier: Modifier) {
    ProvideDashLook {
        BoxWithConstraints(modifier.background(Dash.bg).padding(6.dp)) {
            val wide = maxWidth >= maxHeight * 0.8f
            val rail = if (wide) t.dockPosition else 1
            val bar = @Composable { m: Modifier -> Box(m.dashPanel()) }
            val slots = @Composable { m: Modifier -> DashSlots(dashSpec(t, wide), m, 4.dp) { s, _, _ -> Text(s.name, color = Dash.soft, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center)) } }
            if (rail == 1) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) { slots(Modifier.weight(1f).fillMaxWidth()); bar(Modifier.fillMaxWidth().height(12.dp)) }
            else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { if (rail == 0) bar(Modifier.width(14.dp).fillMaxHeight()); slots(Modifier.weight(1f).fillMaxHeight()); if (rail == 2) bar(Modifier.width(14.dp).fillMaxHeight()) }
        }
    }
}
