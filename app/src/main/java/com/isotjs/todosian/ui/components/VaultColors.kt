package com.isotjs.todosian.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.data.VaultSettings

/** The vault colors, as ARGB, readable on light and dark backgrounds. Index = `Vault.colorIndex`. */
val VAULT_COLORS_ARGB: List<Long> = listOf(
    0xFF14B8A6, // teal
    0xFFF59E0B, // amber
    0xFF8B5CF6, // violet
    0xFFEF4444, // red
    0xFF3B82F6, // blue
    0xFF22C55E, // green
    0xFFEC4899, // pink
    0xFF78716C, // stone
).also { check(it.size == VaultSettings.VAULT_COLOR_COUNT) }

fun vaultColor(colorIndex: Int): Color = Color(VAULT_COLORS_ARGB[colorIndex.mod(VAULT_COLORS_ARGB.size)])

/** A small dot in the vault's color; [colorIndex] null draws the "all vaults" dot (all colors in [allColors]). */
@Composable
fun VaultDot(colorIndex: Int?, modifier: Modifier = Modifier, size: Dp = 10.dp, allColors: List<Int> = emptyList()) {
    val background = if (colorIndex != null) {
        Modifier.background(vaultColor(colorIndex), CircleShape)
    } else {
        val colors = allColors.map(::vaultColor).ifEmpty { listOf(Color.Gray) }
        Modifier.background(Brush.sweepGradient(colors + colors.first()), CircleShape)
    }
    Box(modifier = modifier.size(size).then(background))
}
