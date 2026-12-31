package com.dailyledger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object Palette {
    val Primary = Color(0xFF16A34A)
    val Accent = Color(0xFF34D399)
    val Background = Color(0xFF101814)
    val Surface = Color(0xFF18251E)
    val SurfaceAlt = Color(0xFF203329)
    val TextPrimary = Color(0xFFF5F7F5)
    val TextSecondary = Color(0xFFA7B5AA)
}

/** Meaning colors. The light variants are darker so they stay readable on white. */
data class FinanceColors(val income: Color, val expense: Color, val debt: Color)

private val DarkFinance = FinanceColors(Color(0xFF4ADE80), Color(0xFFF87171), Color(0xFFFBBF24))
private val LightFinance = FinanceColors(Color(0xFF15803D), Color(0xFFB91C1C), Color(0xFF92400E))

val LocalFinanceColors = staticCompositionLocalOf { DarkFinance }

private val Dark = darkColorScheme(
    primary = Palette.Primary, onPrimary = Color(0xFF04140A),
    secondary = Palette.Accent, onSecondary = Color(0xFF04140A),
    secondaryContainer = Palette.SurfaceAlt, onSecondaryContainer = Palette.TextPrimary,
    background = Palette.Background, onBackground = Palette.TextPrimary,
    surface = Palette.Background, onSurface = Palette.TextPrimary,
    surfaceVariant = Palette.SurfaceAlt, onSurfaceVariant = Palette.TextSecondary,
    surfaceContainer = Palette.Surface, surfaceContainerHigh = Palette.SurfaceAlt,
    surfaceContainerHighest = Palette.SurfaceAlt, outline = Color(0xFF4B6355),
    error = Color(0xFFF87171),
)

private val Light = lightColorScheme(
    primary = Color(0xFF15803D), secondary = Color(0xFF047857),
    secondaryContainer = Color(0xFFD1FAE5), background = Color(0xFFF6F8F6), surface = Color(0xFFF6F8F6),
    surfaceContainer = Color(0xFFFFFFFF),
)

@Composable
fun DailyLedgerTheme(followSystem: Boolean, content: @Composable () -> Unit) {
    val dark = !followSystem || isSystemInDarkTheme()
    CompositionLocalProvider(LocalFinanceColors provides if (dark) DarkFinance else LightFinance) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = Typography(),
            shapes = Shapes(medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp)),
            content = content,
        )
    }
}
