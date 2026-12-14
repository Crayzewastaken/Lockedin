package com.lockedin.morning.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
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

/** A colour theme: the accent used in dark mode, the deeper accent used in light mode, and a hero gradient. */
data class Accent(val id: String, val name: String, val dark: Color, val light: Color, val heroA: Color, val heroB: Color)

object Themes {
    val ACCENTS = listOf(
        Accent("iris", "Iris", Color(0xFF8B6CFF), Color(0xFF5A3CE8), Color(0xFF7B5CFA), Color(0xFF3A23B8)),
        Accent("ocean", "Ocean", Color(0xFF5B9BFF), Color(0xFF1F5FD6), Color(0xFF3B82F6), Color(0xFF1E3A8A)),
        Accent("forest", "Forest", Color(0xFF3DD68C), Color(0xFF15803D), Color(0xFF22A060), Color(0xFF0B4D2E)),
        Accent("sunset", "Sunset", Color(0xFFFF8F4D), Color(0xFFD9480F), Color(0xFFFF7A3D), Color(0xFFB4235A)),
        Accent("rose", "Rose", Color(0xFFFF6B9A), Color(0xFFD6336C), Color(0xFFF0508A), Color(0xFF8A1C5C)),
        Accent("teal", "Teal", Color(0xFF2DD4BF), Color(0xFF0F766E), Color(0xFF14B8A6), Color(0xFF134E4A)),
        Accent("gold", "Gold", Color(0xFFFFC53D), Color(0xFFB7791F), Color(0xFFF5B82E), Color(0xFF9A4A0B)),
    )
    const val DYNAMIC = "dynamic"
    /** Pro colours. */
    val PRO_ACCENTS = listOf(
        Accent("midnight", "Midnight", Color(0xFF8FA8FF), Color(0xFF2F3F9E), Color(0xFF3B4BB8), Color(0xFF0F1640)),
        Accent("cherry", "Cherry", Color(0xFFFF5C6C), Color(0xFFC0182B), Color(0xFFE5323F), Color(0xFF6E0A1E)),
        Accent("lavender", "Lavender", Color(0xFFC6A8FF), Color(0xFF7C4DDB), Color(0xFFB08CFF), Color(0xFF5B2DB3)),
        Accent("aurora", "Aurora", Color(0xFF5EEAD4), Color(0xFF0E7490), Color(0xFF22D3EE), Color(0xFF7C3AED)),
    )
    val MODES = listOf("system" to "System", "light" to "Light", "dark" to "Dark", "black" to "Pure black")
    fun accent(id: String) = (ACCENTS + PRO_ACCENTS).firstOrNull { it.id == id } ?: ACCENTS[0]
}

/** Gradient for hero cards, matching the current theme. */
val LocalHero = staticCompositionLocalOf { listOf(Color(0xFF7B5CFA), Color(0xFF3A23B8)) }

private fun onColor(c: Color) = if (c.luminance() > 0.5f) Color(0xFF14151B) else Color.White

private fun buildScheme(ctx: android.content.Context, accentId: String, dark: Boolean, black: Boolean): androidx.compose.material3.ColorScheme {
    val base = if (accentId == Themes.DYNAMIC && android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx) else androidx.compose.material3.dynamicLightColorScheme(ctx)
    } else {
        val a = Themes.accent(accentId)
        val p = if (dark) a.dark else a.light
        (if (dark) Dark else Light).copy(
            primary = p, onPrimary = onColor(p),
            primaryContainer = if (dark) p.copy(alpha = 0.22f).compositeOver(Brand.Ink) else p.copy(alpha = 0.14f).compositeOver(Color.White),
            onPrimaryContainer = if (dark) Color(0xFFF2EFFF) else Color(0xFF14151B),
        )
    }
    if (!dark || !black) return base
    return base.copy(
        background = Color.Black, surface = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0B0B0D), surfaceContainer = Color(0xFF101013),
        surfaceContainerHigh = Color(0xFF16161A), surfaceContainerHighest = Color(0xFF1C1C21),
    )
}

/**
 * App theme. Reads the mode (system/light/dark/pure black) and colour theme from Settings.
 * [forceDark] is for the lock screens, which are always dark.
 */
@Composable
fun LockedInTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tick by com.lockedin.morning.App.settings.changes.collectAsState()
    val mode = androidx.compose.runtime.remember(tick) { com.lockedin.morning.App.settings.themeMode }
    val accentId = androidx.compose.runtime.remember(tick) { com.lockedin.morning.App.settings.accent }
    val systemDark = isSystemInDarkTheme()
    val dark = forceDark || when (mode) { "light" -> false; "dark", "black" -> true; else -> systemDark }
    val black = mode == "black"
    val scheme = androidx.compose.runtime.remember(accentId, dark, black) { buildScheme(ctx, accentId, dark, black) }
    val hero = if (accentId == Themes.DYNAMIC) listOf(scheme.primary, scheme.primary.copy(alpha = 0.75f).compositeOver(Color.Black))
        else Themes.accent(accentId).let { listOf(it.heroA, it.heroB) }
    val card = if (dark) (if (black) Color(0xFF111114) else Color(0xFF171922)) else Color.White
    val cardHigh = if (dark) (if (black) Color(0xFF18181D) else Color(0xFF1F2230)) else Color(0xFFF1F0FA)
    val extra = if (dark) Extra(Brand.Mint, Brand.Gold, Brand.Flame, Brand.Gold, Color(0xFF9294A6), card, cardHigh, if (black) Color(0xFF232329) else Color(0xFF2A2D3A))
    else Extra(Color(0xFF13A46A), Color(0xFFB7791F), Color(0xFFE0661A), Color(0xFFB7791F), Color(0xFF6B6D7C), card, cardHigh, Color(0xFFE2E2EC))
    // Status and navigation bar icons follow the app's mode, not the phone's.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = AppType, shapes = AppShapes) {
        // Text drawn outside a Surface takes LocalContentColor. Set it here so no screen
        // falls back to black (that made text unreadable in dark mode).
        androidx.compose.runtime.CompositionLocalProvider(
            LocalExtra provides extra,
            LocalHero provides hero,
            androidx.compose.material3.LocalContentColor provides scheme.onBackground,
        ) { content() }
    }
}

/** Always-dark theme for the lock screens (keeps your colour theme and pure black). */
@Composable
fun LockTheme(content: @Composable () -> Unit) = LockedInTheme(forceDark = true, content = content)
