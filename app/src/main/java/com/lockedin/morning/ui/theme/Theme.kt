package com.lockedin.morning.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Brand colors. Iris = learning, Flame = streak, Mint = success, Gold = XP. */
object Brand {
    val Iris = Color(0xFF7C5CFF)
    val IrisDeep = Color(0xFF5A3CE8)
    val Flame = Color(0xFFFF8A3D)
    val Mint = Color(0xFF3DDC97)
    val Gold = Color(0xFFFFC53D)
    val Rose = Color(0xFFFF5A6A)
    val Sky = Color(0xFF4CC3FF)
    val Ink = Color(0xFF0E0F14)
}

@Immutable
data class Extra(val success: Color, val warning: Color, val streak: Color, val xp: Color, val muted: Color, val card: Color, val cardHigh: Color, val stroke: Color)

val LocalExtra = staticCompositionLocalOf {
    Extra(Brand.Mint, Brand.Gold, Brand.Flame, Brand.Gold, Color.Gray, Color.DarkGray, Color.DarkGray, Color.Gray)
}

private val Dark = darkColorScheme(
    primary = Brand.Iris, onPrimary = Color.White, primaryContainer = Color(0xFF2A2163), onPrimaryContainer = Color(0xFFE4DDFF),
    secondary = Brand.Flame, onSecondary = Color(0xFF2B1200), secondaryContainer = Color(0xFF4A2A12), onSecondaryContainer = Color(0xFFFFDCC6),
    tertiary = Brand.Mint, onTertiary = Color(0xFF00281A), tertiaryContainer = Color(0xFF0F3D2C), onTertiaryContainer = Color(0xFFB9F5DA),
    background = Brand.Ink, onBackground = Color(0xFFECECF2),
    surface = Brand.Ink, onSurface = Color(0xFFECECF2),
    surfaceVariant = Color(0xFF20232F), onSurfaceVariant = Color(0xFFA6A8B8),
    surfaceContainerLowest = Color(0xFF0A0B0F), surfaceContainerLow = Color(0xFF14161D), surfaceContainer = Color(0xFF181A22),
    surfaceContainerHigh = Color(0xFF1F222C), surfaceContainerHighest = Color(0xFF272A36),
    outline = Color(0xFF3A3D4C), outlineVariant = Color(0xFF2A2D3A), error = Brand.Rose, onError = Color.White,
)

private val Light = lightColorScheme(
    primary = Brand.IrisDeep, onPrimary = Color.White, primaryContainer = Color(0xFFE6E0FF), onPrimaryContainer = Color(0xFF1C1067),
    secondary = Color(0xFFE0661A), onSecondary = Color.White, secondaryContainer = Color(0xFFFFE3D1), onSecondaryContainer = Color(0xFF3A1A00),
    tertiary = Color(0xFF13A46A), onTertiary = Color.White, tertiaryContainer = Color(0xFFCFF5E2), onTertiaryContainer = Color(0xFF00321F),
    background = Color(0xFFF7F7FB), onBackground = Color(0xFF14151B),
    surface = Color(0xFFF7F7FB), onSurface = Color(0xFF14151B),
    surfaceVariant = Color(0xFFE8E8F0), onSurfaceVariant = Color(0xFF5D5F6E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F1F7), surfaceContainer = Color(0xFFECECF3),
    surfaceContainerHigh = Color(0xFFE6E6EE), surfaceContainerHighest = Color(0xFFE0E0EA),
    outline = Color(0xFFC6C6D3), outlineVariant = Color(0xFFDADAE4), error = Color(0xFFD7263D), onError = Color.White,
)

private val Display = FontFamily.SansSerif

val AppType = Typography(
    displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Display, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Display, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Display, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.6.sp),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LockedInTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val scheme = if (dark) Dark else Light
    val extra = if (dark) Extra(Brand.Mint, Brand.Gold, Brand.Flame, Brand.Gold, Color(0xFF8E90A3), Color(0xFF171922), Color(0xFF1F2230), Color(0xFF2A2D3A))
    else Extra(Color(0xFF13A46A), Color(0xFFB7791F), Color(0xFFE0661A), Color(0xFFB7791F), Color(0xFF6B6D7C), Color.White, Color(0xFFF1F0FA), Color(0xFFE2E2EC))
    androidx.compose.runtime.CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = scheme, typography = AppType, shapes = AppShapes, content = content)
    }
}

/** Always-dark theme for the lock screens. */
@Composable
fun LockTheme(content: @Composable () -> Unit) = LockedInTheme(dark = true, content = content)
