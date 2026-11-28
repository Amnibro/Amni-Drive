package com.amni.drive.ui
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amni.drive.launcher.AppEntry
import com.amni.drive.launcher.CarApps
import com.amni.drive.launcher.RealApps
/** What the Media box shows for a real installed app while the car app engine is off. Fallbacks are an explicit choice, never automatic. */
object MediaFallback { const val MIRROR = "MIRROR"; const val WEB = "WEB"; const val CONTROLS = "CONTROLS" }
@Composable
fun RealAppNeedsEngineTile(
    app: AppEntry,
    modifier: Modifier,
    hasWeb: Boolean,
    hasControls: Boolean,
    onChoose: (String) -> Unit,
    onChangeApp: () -> Unit,
    onClose: () -> Unit
) {
    val p = LocalAmni.current
    val ctx = LocalContext.current
    LaunchedEffect(app.packageName) { CarApps.probe() }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(p.panel).border(1.dp, p.hairline, shape).verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text("${app.label.uppercase()} · REAL APP", color = p.acc, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(
            "${app.label} is installed and runs as the real app on the car screen through the car app engine. The engine isn't on yet.",
            color = p.soft, fontSize = 12.sp, lineHeight = 17.sp
        )
        Box(
            Modifier.defaultMinSize(minHeight = 44.dp).clip(RoundedCornerShape(11.dp)).background(p.acc).clickable { RealApps.startEngine(ctx) }.padding(horizontal = 16.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) { Text("TURN ON CAR APP ENGINE", color = if (p.isLight) Color.White else Color(0xFF05070A), fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        Text("OR USE A STAND-IN (YOUR CHOICE)", color = p.dim, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        ChipFlow(gap = 6.dp) {
            if (hasControls) FallbackChip("♪ MEDIA CONTROLS", p) { onChoose(MediaFallback.CONTROLS) }
            if (hasWeb) FallbackChip("🌐 WEB VERSION", p) { onChoose(MediaFallback.WEB) }
            FallbackChip("📱 SHARE PHONE SCREEN", p) { onChoose(MediaFallback.MIRROR) }
        }
        ChipFlow(gap = 6.dp) {
            FallbackChip("APP ▾", p, accent = true) { onChangeApp() }
            FallbackChip("✕ CLOSE", p) { onClose() }
        }
    }
}
@Composable
private fun FallbackChip(label: String, p: AmniPalette, accent: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.defaultMinSize(minHeight = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (accent) p.accDim else p.panel2)
            .border(1.dp, if (accent) p.acc.copy(alpha = 0.7f) else p.hairline, RoundedCornerShape(10.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (accent) p.acc else p.ink, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
}
