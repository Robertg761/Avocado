package app.daystride.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import app.daystride.data.DUSK
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.daystride.R
import app.daystride.data.Appearance

val Sun = Color(0xFFFFBD76)
val themes = linkedMapOf(
    DUSK to "Dusk", 0xB13D67 to "Berry", 0x2069B9 to "Tide",
    0xB34C29 to "Ember", 0x23677B to "Fjord", 0x555673 to "Slate",
)

fun rgb(value: Int) = Color(value or 0xFF000000.toInt())

fun contrast(a: Color, b: Color): Float {
    val l1 = a.luminance() + .05f
    val l2 = b.luminance() + .05f
    return maxOf(l1, l2) / minOf(l1, l2)
}

/** Preserve the chosen hue. Adjust only tones that make UI text too faint on the active surfaces. */
private fun readable(seed: Color, surface: Color, dark: Boolean): Color {
    val end = if (dark) Color.White else Color(0xFF12111D)
    for (i in 0..100) {
        val color = lerp(seed, end, i / 100f)
        if (contrast(color, surface) >= 4.8f) return color
    }
    return end
}

@Immutable
data class Palette(val dark: Boolean, val accent: Int = DUSK) {
    private val seed = rgb(accent)
    private val base = if (accent == DUSK) Color(0xFF392A73) else lerp(seed, Color(0xFF151025), .55f)
    val landscape = if (dark) lerp(base, Color(0xFF18142A), .27f) else base
    val glow = if (accent == DUSK) Color(0xFFFFC58F) else lerp(seed, Color.White, .73f)
    val paper = if (dark) lerp(Color(0xFF101015), seed, .057f) else lerp(Color(0xFFFBFAFA), seed, .031f)
    val card = if (dark) lerp(Color(0xFF1C1B22), seed, .081f) else Color.White
    val soft = if (dark) lerp(card, Color.White, .078f) else lerp(Color(0xFFF5F5F6), seed, .05f)
    val ink = if (dark) Color(0xFFF9F7FC) else lerp(Color(0xFF181721), seed, .095f)
    val muted = if (dark) Color(0xFFBBB7C8) else Color(0xFF696777)
    val line = if (dark) lerp(card, Color.White, .139f) else lerp(Color(0xFFEDECEF), seed, .044f)
    val primary = readable(if (dark) lerp(seed, Color.White, .48f) else seed, if (dark) soft else paper, dark)
    val onPrimary = if (dark) Color(0xFF171322) else Color.White
    val blue = if (dark) Color(0xFF8ACFFF) else Color(0xFF267BB5)
    val purple = if (dark) Color(0xFFD3ACFF) else Color(0xFF8D54B2)
    val orange = if (dark) Color(0xFFFFBF87) else Color(0xFFBC5A29)
    val berry = if (dark) Color(0xFFFFA9BF) else Color(0xFFBA466A)
    val danger = if (dark) Color(0xFFFFB5AC) else Color(0xFFAD392F)
    val protein = if (dark) lerp(primary, Color.White, .10f) else lerp(primary, Color.White, .13f)
    val carbs = if (dark) Color(0xFFFFBC83) else Color(0xFFF29A58)
    val fat = if (dark) Color(0xFFF58EAD) else Color(0xFFE76B93)
    fun tint(color: Color) = color.copy(alpha = if (dark) .155f else .095f)
    fun ridge(lightness: Float): Color = lerp(landscape, if (dark) Color(0xFFA7C1ED) else Color(0xFFFFB39B), lightness)
}

private val LocalPalette = staticCompositionLocalOf { Palette(false) }
val colors @Composable get() = LocalPalette.current

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val Jakarta = FontFamily(
    listOf(400, 500, 600, 700, 800).map { value ->
        Font(
            R.font.jakarta,
            weight = FontWeight(value),
            variationSettings = FontVariation.Settings(FontVariation.weight(value)),
        )
    }
)

private fun style(size: Int, line: Int, weight: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = "tnum",
)

val display = style(34, 43, 800, -1.35)
val title = style(22, 30, 800, -.55)
val section = style(18, 25, 750, -.36)
val strong = style(15, 22, 700, -.12)
val body = style(15, 23, 500)
val detail = style(13, 19, 500)
val label = style(13, 19, 700)
val small = style(12, 17, 600)
val caption = style(11, 16, 650)
val huge = style(42, 50, 800, -1.7)

@Composable
fun DaystrideTheme(appearance: Appearance, accent: Int = DUSK, content: @Composable () -> Unit) {
    val dark = when (appearance) {
        Appearance.System -> isSystemInDarkTheme()
        Appearance.Dark -> true
        Appearance.Light -> false
    }
    val palette = remember(dark, accent) { Palette(dark, accent) }
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.let { activity ->
            WindowCompat.getInsetsController(activity.window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = palette.primary, onPrimary = palette.onPrimary,
        secondary = palette.primary, onSecondary = palette.onPrimary,
        primaryContainer = lerp(palette.card, palette.primary, .17f),
        onPrimaryContainer = palette.ink, secondaryContainer = palette.soft, onSecondaryContainer = palette.ink,
        background = palette.paper, onBackground = palette.ink, surface = palette.card,
        surfaceContainer = palette.card, surfaceContainerHigh = palette.card,
        surfaceVariant = palette.soft, surfaceContainerHighest = palette.soft,
        onSurface = palette.ink, onSurfaceVariant = palette.muted,
        surfaceTint = palette.primary,
        inverseSurface = palette.landscape, inverseOnSurface = Color.White, inversePrimary = palette.glow,
        outline = palette.muted, outlineVariant = palette.line, error = palette.danger,
    )
    CompositionLocalProvider(LocalPalette provides palette, LocalContentColor provides palette.ink) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(
                bodyLarge = body, bodyMedium = body, bodySmall = detail, labelLarge = strong, labelSmall = small,
                labelMedium = label, headlineLarge = display, headlineSmall = title, headlineMedium = title,
                titleMedium = section, titleLarge = title, titleSmall = strong,
            ),
            content = content,
        )
    }
}
