package com.amni.drive.ui
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amni.drive.helium.HeliumCore
data class CarDensity(override val density: Float, val user: Float) : Density {
    override val fontScale: Float get() = user
    override fun TextUnit.toDp(): Dp = (HeliumCore.textDp(value, user) ?: (value * 1.12f * user)).dp
    override fun Dp.toSp(): TextUnit = (value / (1.12f * user)).sp
}
