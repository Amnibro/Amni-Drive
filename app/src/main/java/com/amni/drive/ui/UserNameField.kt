package com.amni.drive.ui
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amni.drive.profile.UserProfile
/** "Your name" box for the greeting. Optional; leave empty for a plain "Good morning". */
@Composable
fun UserNameField(modifier: Modifier = Modifier) {
    val p = LocalAmni.current
    val ctx = LocalContext.current
    var text by remember { UserProfile.load(ctx); mutableStateOf(UserProfile.name.value) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("YOUR NAME (FOR THE GREETING · OPTIONAL)", color = p.dim, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(UserProfile.MAX_LEN); UserProfile.set(ctx, text) },
            singleLine = true,
            cursorBrush = SolidColor(p.acc),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            textStyle = TextStyle(color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            decorationBox = { inner -> if (text.isEmpty()) Text("Leave blank for just \"Good morning\"", color = p.dim, fontSize = 14.sp); inner() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(p.panel2).border(1.dp, p.line, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 11.dp)
        )
    }
}
