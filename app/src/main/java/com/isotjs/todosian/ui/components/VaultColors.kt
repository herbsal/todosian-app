package com.isotjs.todosian.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.data.Vault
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

/**
 * The color of each vault, for the dots that tell vaults apart; empty while there is only one
 * vault, so nothing extra is drawn then.
 */
val LocalVaultColors = compositionLocalOf<Map<Uri, Int>> { emptyMap() }

/** The current vaults; changes when a vault is added, removed, renamed or recolored. */
@Composable
fun rememberVaults(): List<Vault> {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    val version by vaultSettings.version.collectAsState()
    return remember(version) { vaultSettings.vaults() }
}

/** The colors for [LocalVaultColors]: one per vault when there are several, else none. */
fun vaultColorsOf(vaults: List<Vault>): Map<Uri, Int> =
    if (vaults.size > 1) vaults.associate { it.uri to it.colorIndex } else emptyMap()
