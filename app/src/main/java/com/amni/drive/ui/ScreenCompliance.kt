package com.amni.drive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Screen-compliance helpers shared by every phone-side page.
 *
 * Rule: nothing may be clipped or off-screen at 320-360dp wide, landscape, max text/UI scale,
 * and system bars / display cutouts / IME must be respected.
 */

/** Pads a page root by status bar, nav bar, display cutout and IME so nothing renders underneath them. */
@Composable
fun Modifier.safeScreen(): Modifier = this.windowInsetsPadding(WindowInsets.safeDrawing)

/** Like [safeScreen] but without the IME inset (dashboards that keep their own keyboard handling). */
@Composable
fun Modifier.safeBars(): Modifier = this.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

/** A row of selection chips that wraps onto extra lines instead of running past the right edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(
    modifier: Modifier = Modifier,
    gap: Dp = 7.dp,
    content: @Composable () -> Unit
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) { content() }
}

/** Widest a phone-style settings/wizard page should ever get (tablet / unfolded Fold stay readable). */
val PageMaxWidth: Dp = 720.dp
