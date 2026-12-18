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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import com.lockedin.morning.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fixed colours, for places that are always dark (the lock screens, pictures). In the app, use [tone]. */
object Brand {
    val Iris = Color(0xFF8B8CF0)
    val Flame = Color(0xFFFF9152)
    val Mint = Color(0xFF5FD6A2)
    val Gold = Color(0xFFFFC765)
    val Rose = Color(0xFFFF7C82)
    val Sky = Color(0xFF6DBBF5)
    /** The night: behind everything in dark mode. */
    val Ink = Color(0xFF0F192B)
}

/** The same colours, as deep as the mode needs: text in them is easy to read on the page in light and in dark mode. */
@Immutable
data class Tone(val Iris: Color, val Flame: Color, val Mint: Color, val Gold: Color, val Rose: Color, val Sky: Color)

private val NightTone = Tone(Brand.Iris, Brand.Flame, Brand.Mint, Brand.Gold, Brand.Rose, Brand.Sky)
private val DayTone = Tone(Color(0xFF4A4BB5), Color(0xFFB8470E), Color(0xFF0B7A4F), Color(0xFF8A5A00), Color(0xFFC02B3B), Color(0xFF1B6CAF))
val LocalTone = staticCompositionLocalOf { NightTone }
val tone: Tone @Composable get() = LocalTone.current

@Immutable
data class Extra(val success: Color, val warning: Color, val streak: Color, val xp: Color, val muted: Color, val card: Color, val cardHigh: Color, val stroke: Color)

val LocalExtra = staticCompositionLocalOf {
    Extra(Brand.Mint, Brand.Gold, Brand.Flame, Brand.Gold, Color.Gray, Color.DarkGray, Color.DarkGray, Color.Gray)
}

// Dark: the blue of the hour before the sun. Light: a cold, clear morning.
private val Dark = darkColorScheme(
    primary = Brand.Gold, onPrimary = Color(0xFF14213A), primaryContainer = Color(0xFF3A3426), onPrimaryContainer = Color(0xFFFFEBC8),
    secondary = Brand.Sky, onSecondary = Color(0xFF06223A), secondaryContainer = Color(0xFF1D3B5C), onSecondaryContainer = Color(0xFFD5EAFB),
    tertiary = Brand.Mint, onTertiary = Color(0xFF00281A), tertiaryContainer = Color(0xFF17453A), onTertiaryContainer = Color(0xFFC3F3DD),
    background = Brand.Ink, onBackground = Color(0xFFEDF2FA),
    surface = Brand.Ink, onSurface = Color(0xFFEDF2FA),
    surfaceVariant = Color(0xFF22314C), onSurfaceVariant = Color(0xFFA3B1CA),
    surfaceContainerLowest = Color(0xFF0B1322), surfaceContainerLow = Color(0xFF142037), surfaceContainer = Color(0xFF18253C),
    surfaceContainerHigh = Color(0xFF1D2B45), surfaceContainerHighest = Color(0xFF2A3A57),
    outline = Color(0xFF4A5C7C), outlineVariant = Color(0xFF2C3C59), error = Brand.Rose, onError = Color(0xFF3A060B),
)

private val Light = lightColorScheme(
    primary = Color(0xFF1F4E96), onPrimary = Color.White, primaryContainer = Color(0xFFD9E6F8), onPrimaryContainer = Color(0xFF0C2850),
    secondary = Color(0xFFB8470E), onSecondary = Color.White, secondaryContainer = Color(0xFFFFE2CF), onSecondaryContainer = Color(0xFF3A1A00),
    tertiary = Color(0xFF0B7A4F), onTertiary = Color.White, tertiaryContainer = Color(0xFFCDEFDF), onTertiaryContainer = Color(0xFF00321F),
    background = Color(0xFFEFF4FA), onBackground = Color(0xFF14213A),
    surface = Color(0xFFEFF4FA), onSurface = Color(0xFF14213A),
    surfaceVariant = Color(0xFFE0E8F3), onSurfaceVariant = Color(0xFF53627B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8FAFD), surfaceContainer = Color(0xFFE9EFF8),
    surfaceContainerHigh = Color(0xFFE3EBF6), surfaceContainerHighest = Color(0xFFD9E3F1),
    outline = Color(0xFFAEBCD1), outlineVariant = Color(0xFFD3DDEB), error = Color(0xFFC02B3B), onError = Color.White,
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun family(res: Int, vararg weights: Int) = FontFamily(weights.map {
    Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

/** Text: Albert Sans. Titles, numbers and timers: Alumni Sans, tall like the numbers on a school shirt. Both have the open font licence (OFL). */
val Sans = family(R.font.albert_sans, 400, 500, 600, 700, 800)
val Tall = family(R.font.alumni_sans, 500, 600, 700, 800)

private fun tall(size: Int, line: Int, weight: Int = 700) = TextStyle(fontFamily = Tall, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp)
private fun sans(size: Int, line: Int, weight: Int = 400) = TextStyle(fontFamily = Sans, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp)

val AppType = Typography(
    displayLarge = tall(104, 100), displayMedium = tall(76, 76), displaySmall = tall(54, 54),
    headlineLarge = tall(44, 46), headlineMedium = tall(36, 38), headlineSmall = tall(29, 32),
    titleLarge = sans(20, 26, 700), titleMedium = sans(16, 22, 600), titleSmall = sans(14, 20, 600),
    bodyLarge = sans(16, 24), bodyMedium = sans(14, 21), bodySmall = sans(13, 18),
    labelLarge = sans(15, 20, 600), labelMedium = sans(12, 16, 600), labelSmall = sans(11, 14, 600),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp),
)

/** A colour theme: the accent used in dark mode, the deeper accent used in light mode, and a hero gradient. */
data class Accent(val id: String, val name: String, val dark: Color, val light: Color, val heroA: Color, val heroB: Color)

object Themes {
    val ACCENTS = listOf(
        Accent("dawn", "First light", Brand.Gold, Color(0xFF1F4E96), Color(0xFFF3A65E), Color(0xFF2F66B3)),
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

/** True while the sky of the Today page is behind the status bar: its icons are then white. */
val SkyBar = androidx.compose.runtime.mutableStateOf(false)

/** Gradient for hero cards, matching the current theme. */
val LocalHero = staticCompositionLocalOf { listOf(Color(0xFF2F66B3), Color(0xFF17315F)) }

/** Text on a filled colour. */
fun onColor(c: Color) = if (c.luminance() > 0.3f) Color(0xFF14213A) else Color.White

private fun buildScheme(ctx: android.content.Context, accentId: String, dark: Boolean, black: Boolean): androidx.compose.material3.ColorScheme {
    val base = if (accentId == Themes.DYNAMIC && android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx) else androidx.compose.material3.dynamicLightColorScheme(ctx)
    } else {
        val a = Themes.accent(accentId)
        val p = if (dark) a.dark else a.light
        (if (dark) Dark else Light).copy(
            primary = p, onPrimary = onColor(p),
            primaryContainer = if (dark) p.copy(alpha = 0.22f).compositeOver(Brand.Ink) else p.copy(alpha = 0.14f).compositeOver(Color.White),
            onPrimaryContainer = if (dark) Color(0xFFEDF2FA) else Color(0xFF14213A),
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
    val card = if (dark) (if (black) Color(0xFF101319) else Color(0xFF18253C)) else Color.White
    val cardHigh = if (dark) (if (black) Color(0xFF191D26) else Color(0xFF23324D)) else Color(0xFFE4ECF7)
    val extra = if (dark) Extra(Brand.Mint, Brand.Gold, Brand.Flame, Brand.Gold, Color(0xFF9DACC7), card, cardHigh, if (black) Color(0xFF262B36) else Color(0xFF2E3E5C))
    else Extra(DayTone.Mint, DayTone.Gold, DayTone.Flame, DayTone.Gold, Color(0xFF53627B), card, cardHigh, Color(0xFFD3DDEB))
    val sky = SkyBar.value
    // Status and navigation bar icons follow the app's mode, not the phone's.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark && (forceDark || !sky)
            isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = AppType, shapes = AppShapes) {
        // Text drawn outside a Surface takes LocalContentColor. Set it here so no screen
        // falls back to black (that made text unreadable in dark mode).
        androidx.compose.runtime.CompositionLocalProvider(
            LocalExtra provides extra,
            LocalHero provides hero,
            LocalTone provides if (dark) NightTone else DayTone,
            androidx.compose.material3.LocalTextStyle provides AppType.bodyLarge,
            androidx.compose.material3.LocalContentColor provides scheme.onBackground,
        ) { content() }
    }
}

/** Always-dark theme for the lock screens (keeps your colour theme and pure black). */
@Composable
fun LockTheme(content: @Composable () -> Unit) = LockedInTheme(forceDark = true, content = content)
