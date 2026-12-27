package com.tillmark.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The two directions money moves, plus the deep band behind every balance. */
@Immutable
data class MoneyColors(
    val cashIn: Color, val cashOut: Color, val inButton: Color, val outButton: Color,
    val band: Color, val onBand: Color, val marigold: Color,
)

private val lightMoney = MoneyColors(
    cashIn = Color(0xFF0B6E4F), cashOut = Color(0xFFB3301A), inButton = Color(0xFF0B6E4F), outButton = Color(0xFFB3301A),
    band = Color(0xFF4A1D45), onBand = Color.White, marigold = Color(0xFFF4B63F),
)
private val darkMoney = MoneyColors(
    cashIn = Color(0xFF6FD6AE), cashOut = Color(0xFFFF9C86), inButton = Color(0xFF0E7A58), outButton = Color(0xFFB93A24),
    band = Color(0xFF34132F), onBand = Color(0xFFF8EDF5), marigold = Color(0xFFF4B63F),
)

val LocalMoneyColors = staticCompositionLocalOf { lightMoney }

private val light = lightColorScheme(
    primary = Color(0xFF6B2C64), onPrimary = Color.White,
    primaryContainer = Color(0xFFF3DCEE), onPrimaryContainer = Color(0xFF34102F),
    secondary = Color(0xFF6B2C64), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3DCEE), onSecondaryContainer = Color(0xFF34102F),
    background = Color.White, onBackground = Color(0xFF211820),
    surface = Color.White, onSurface = Color(0xFF211820),
    surfaceVariant = Color(0xFFF4EFF3), onSurfaceVariant = Color(0xFF635660),
    surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFF9F5F8),
    surfaceContainerHigh = Color(0xFFF7F1F6), surfaceContainerHighest = Color(0xFFF1EAEF),
    outline = Color(0xFF85767F), outlineVariant = Color(0xFFE4DAE1),
    error = Color(0xFFB3301A), onError = Color.White,
)
private val dark = darkColorScheme(
    primary = Color(0xFFEDB3E1), onPrimary = Color(0xFF45163F),
    primaryContainer = Color(0xFF5C2856), onPrimaryContainer = Color(0xFFFFD7F5),
    secondary = Color(0xFFEDB3E1), onSecondary = Color(0xFF45163F),
    secondaryContainer = Color(0xFF5C2856), onSecondaryContainer = Color(0xFFFFD7F5),
    background = Color(0xFF171118), onBackground = Color(0xFFECE0E8),
    surface = Color(0xFF171118), onSurface = Color(0xFFECE0E8),
    surfaceVariant = Color(0xFF2B222A), onSurfaceVariant = Color(0xFFCDBFC9),
    surfaceContainerLow = Color(0xFF1E171E), surfaceContainer = Color(0xFF231B23),
    surfaceContainerHigh = Color(0xFF2B222A), surfaceContainerHighest = Color(0xFF362C35),
    outline = Color(0xFF978A93), outlineVariant = Color(0xFF453A43),
    error = Color(0xFFFF9C86), onError = Color(0xFF5A1206),
)

/** Digits of equal width, so amounts line up down a list. */
val TextStyle.figures: TextStyle get() = copy(fontFeatureSettings = "tnum")

@Composable
fun TillmarkTheme(content: @Composable () -> Unit) {
    val isDark = isSystemInDarkTheme()
    val base = Typography()
    CompositionLocalProvider(LocalMoneyColors provides if (isDark) darkMoney else lightMoney) {
        MaterialTheme(
            colorScheme = if (isDark) dark else light,
            shapes = Shapes(
                small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(20.dp),
            ),
            typography = base.copy(
                displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
                titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
                titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            ),
            content = content,
        )
    }
}
