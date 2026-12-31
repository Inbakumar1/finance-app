package com.inbakumar.finance.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.R

/*
 * Aagaaru design system (0.17.0, from Don's brand tokens of 23 Dec). One place for colour, type,
 * shape and spacing; screens use these named roles and never their own colours or sizes.
 *
 * - Colour: four themes (Emerald Heritage, the default; Cool Mist; Forest Luxe; Pure Minimal), each
 *   with its own light and dark set. Every theme keeps the same meanings: success for money in and
 *   good news, expense for money out or something due, warning for exceptional spends, info for
 *   budget lines. Text colours pass the 4.5:1 contrast rule; input outlines pass 3:1. In dark mode
 *   buttons carry dark text, since white on the light dark-mode green is only 2.4:1.
 * - Type: Roboto (bundled, so the phone's own font never replaces it) with lined-up figures;
 *   Tamil text uses the bundled Noto Sans Tamil in regular and semibold.
 * - Shape: 16 dp cards; touch targets at least 48 dp.
 */

@Immutable
data class AagaaruColors(
    val good: Color,
    val outflow: Color,
    val warn: Color,
    val gold: Color,
    val separator: Color,
    /** 12 category colours; neighbours differ in lightness too, so colour-blind eyes can tell them apart. */
    val categories: List<Color>,
    /** Budget and reference lines (blue), always drawn dashed and labelled. */
    val info: Color = Color(0xFF245E9B),
    /** Soft panel and chip background. */
    val subtle: Color = Color(0xFFE8F1ED),
)

/** One theme in one mode: the named roles of Don's brand token sheet. */
@Immutable
data class Palette(
    val canvas: Long, val card: Long, val primary: Long, val text: Long, val text2: Long, val border: Long,
    val outline: Long, val subtle: Long, val expense: Long, val warning: Long, val success: Long, val info: Long,
)

/** The four themes, by the key kept in settings. */
enum class AppPalette(val key: String, val label: String, val light: Palette, val dark: Palette) {
    EMERALD(
        "emerald", "Emerald Heritage",
        Palette(0xFFF8F4EA, 0xFFFFFFFF, 0xFF0B6B58, 0xFF1F2A27, 0xFF52615C, 0xFFDED9CE, 0xFF7D8984, 0xFFE8F1ED, 0xFFA9472E, 0xFF815400, 0xFF176B55, 0xFF245E9B),
        Palette(0xFF121A18, 0xFF1C2824, 0xFF39B99A, 0xFFF2F5F2, 0xFFC0CCC6, 0xFF394640, 0xFF76857F, 0xFF26352F, 0xFFF08B72, 0xFFF0C46A, 0xFF70D2A6, 0xFF83B7F5),
    ),
    MIST(
        "mist", "Cool Mist",
        Palette(0xFFF2F5F6, 0xFFFFFFFF, 0xFF145B67, 0xFF17272B, 0xFF52666B, 0xFFD8E1E4, 0xFF7D8984, 0xFFE7F0F3, 0xFFA9472E, 0xFF815400, 0xFF176B55, 0xFF245E9B),
        Palette(0xFF12191C, 0xFF1D292D, 0xFF58B5C1, 0xFFF2F5F2, 0xFFC0CCC6, 0xFF394640, 0xFF76857F, 0xFF26352F, 0xFFF08B72, 0xFFF0C46A, 0xFF70D2A6, 0xFF83B7F5),
    ),
    FOREST(
        "forest", "Forest Luxe",
        Palette(0xFFF1F4EF, 0xFFFFFFFF, 0xFF285B43, 0xFF1D2922, 0xFF53645A, 0xFFD8E0D7, 0xFF7D8984, 0xFFE7EFE8, 0xFFA9472E, 0xFF815400, 0xFF176B55, 0xFF245E9B),
        Palette(0xFF151C17, 0xFF202A22, 0xFF70B68A, 0xFFF2F5F2, 0xFFC0CCC6, 0xFF394640, 0xFF76857F, 0xFF26352F, 0xFFF08B72, 0xFFF0C46A, 0xFF70D2A6, 0xFF83B7F5),
    ),
    MINIMAL(
        "minimal", "Pure Minimal",
        Palette(0xFFF5F6F7, 0xFFFFFFFF, 0xFF176B55, 0xFF202326, 0xFF596168, 0xFFDDE1E4, 0xFF7D8984, 0xFFE9F1ED, 0xFFA9472E, 0xFF815400, 0xFF176B55, 0xFF245E9B),
        Palette(0xFF151719, 0xFF222629, 0xFF57B99A, 0xFFF2F5F2, 0xFFC0CCC6, 0xFF394640, 0xFF76857F, 0xFF26352F, 0xFFF08B72, 0xFFF0C46A, 0xFF70D2A6, 0xFF83B7F5),
    );

    companion object {
        fun of(key: String?): AppPalette = entries.firstOrNull { it.key == key } ?: EMERALD
    }
}

private val LightCategories = listOf(
    0xFF0E7C7B, 0xFFC8553D, 0xFF4C5FD5, 0xFFD99A1E, 0xFF8E4A9E, 0xFF3E9E5C,
    0xFF2B8CC4, 0xFFC2477A, 0xFF8D5B3A, 0xFF6B7785, 0xFFE8862F, 0xFF1F3A5F,
).map { Color(it) }
private val DarkCategories = listOf(
    0xFF4FC1BE, 0xFFEE8A72, 0xFF8C9BFF, 0xFFF2C14E, 0xFFC58AD6, 0xFF7BD18F,
    0xFF6EC0F0, 0xFFF08DB5, 0xFFC99572, 0xFFA3B1BF, 0xFFFFAE63, 0xFF8FB3E0,
).map { Color(it) }

/** The app's own roles for one palette and mode. Gold is the logo's accent, darkened enough for text. */
internal fun tokensFor(p: Palette, dark: Boolean) = AagaaruColors(
    good = Color(p.success),
    outflow = Color(p.expense),
    warn = Color(p.warning),
    gold = if (dark) Color(0xFFE0B55A) else Color(0xFF8A6417),
    separator = Color(p.border),
    categories = if (dark) DarkCategories else LightCategories,
    info = Color(p.info),
    subtle = Color(p.subtle),
)

/** Material's colour roles filled from one palette, so every built-in component follows the theme. */
internal fun schemeFor(p: Palette, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = Color(p.primary), onPrimary = Color(p.canvas),
        primaryContainer = Color(p.subtle), onPrimaryContainer = Color(p.text),
        secondary = Color(0xFFE0B55A), onSecondary = Color(p.canvas),
        secondaryContainer = Color(p.subtle), onSecondaryContainer = Color(p.text),
        tertiary = Color(p.info), error = Color(p.expense), onError = Color(p.canvas),
        background = Color(p.canvas), onBackground = Color(p.text),
        surface = Color(p.card), onSurface = Color(p.text),
        surfaceVariant = Color(p.subtle), onSurfaceVariant = Color(p.text2),
        surfaceContainer = Color(p.card), surfaceContainerHigh = Color(p.card), surfaceContainerLow = Color(p.card),
        // R20 (1.1.1): an off switch, a slider track and a chip use these; unset they are the default lavender.
        surfaceContainerHighest = Color(p.subtle), surfaceContainerLowest = Color(p.card),
        outline = Color(p.outline), outlineVariant = Color(p.border),
    )
} else {
    lightColorScheme(
        primary = Color(p.primary), onPrimary = Color.White,
        primaryContainer = Color(p.subtle), onPrimaryContainer = Color(p.text),
        secondary = Color(0xFF8A6417), onSecondary = Color.White,
        secondaryContainer = Color(p.subtle), onSecondaryContainer = Color(p.text),
        tertiary = Color(p.info), error = Color(p.expense), onError = Color.White,
        background = Color(p.canvas), onBackground = Color(p.text),
        surface = Color(p.card), onSurface = Color(p.text),
        surfaceVariant = Color(p.subtle), onSurfaceVariant = Color(p.text2),
        surfaceContainer = Color(p.card), surfaceContainerHigh = Color(p.card), surfaceContainerLow = Color(p.card),
        // R20 (1.1.1): an off switch, a slider track and a chip use these; unset they are the default lavender.
        surfaceContainerHighest = Color(p.subtle), surfaceContainerLowest = Color(p.card),
        outline = Color(p.outline), outlineVariant = Color(p.border),
    )
}

private val LightTokens = tokensFor(AppPalette.EMERALD.light, false)

/** Roboto (SIL Open Font License 1.1), bundled in four weights. */
val Roboto = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal),
    Font(R.font.roboto_medium, FontWeight.Medium),
    Font(R.font.roboto_semibold, FontWeight.SemiBold),
    Font(R.font.roboto_bold, FontWeight.Bold),
)

/** Noto Sans Tamil (SIL Open Font License 1.1), regular for body text and semibold for headings. */
val NotoTamil = FontFamily(
    Font(R.font.noto_sans_tamil, FontWeight.Normal),
    Font(R.font.noto_sans_tamil_semibold, FontWeight.SemiBold),
    Font(R.font.noto_sans_tamil_semibold, FontWeight.Bold),
)

// "tnum": every digit the same width, so rupee amounts line up in columns.
private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(
        fontFamily = Roboto, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight,
        fontFeatureSettings = "tnum",
    )

/** Don's type scale (brand tokens, 23 Dec) on Material's names, so every Text() gets it by default. */
private val AagaaruType = Typography(
    headlineLarge = style(32, 38, FontWeight.Bold),     // Display, hero amount
    headlineMedium = style(26, 32, FontWeight.Bold),    // Financial figure
    titleLarge = style(24, 30, FontWeight.Bold),        // Screen title
    titleMedium = style(18, 24, FontWeight.SemiBold),   // Section title
    titleSmall = style(16, 22, FontWeight.SemiBold),    // Card title
    bodyLarge = style(16, 24),                          // Body (Text() default)
    bodyMedium = style(14, 20),                         // Body, compact
    labelLarge = style(14, 20, FontWeight.Medium),      // Buttons
    bodySmall = style(12, 16),                          // Caption
    labelMedium = style(12, 16, FontWeight.Medium),     // Navigation labels
    labelSmall = style(12, 16, FontWeight.Medium),      // Chart labels, never below 12 sp
)

/** Spacing and shape steps. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val margin = 16.dp
    val cardCorner = 16.dp
    val minTouch = 48.dp
}

private val LocalAagaaru = staticCompositionLocalOf { LightTokens }

/** Tamil decoration: "subtle" (a small original kolam line) or "minimal" (none). */
val LocalDecoration = staticCompositionLocalOf { DECORATION_SUBTLE }
const val DECORATION_SUBTLE = "subtle"
const val DECORATION_MINIMAL = "minimal"

/** The app's own colour tokens (good, outflow, warn, gold, separator, info, subtle). */
val aagaaru: AagaaruColors
    @Composable @ReadOnlyComposable get() = LocalAagaaru.current

/**
 * [theme] is the appearance ("system" follows the phone, or "light" / "dark"), [palette] one of the
 * four themes, and [decoration] the Tamil decoration level; all three are separate settings.
 */
@Composable
fun FinanceTheme(
    theme: String = "system",
    palette: String = AppPalette.EMERALD.key,
    decoration: String = DECORATION_SUBTLE,
    content: @Composable () -> Unit,
) {
    val dark = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val p = AppPalette.of(palette)
    val set = if (dark) p.dark else p.light
    CompositionLocalProvider(LocalAagaaru provides tokensFor(set, dark), LocalDecoration provides decoration) {
        MaterialTheme(colorScheme = schemeFor(set, dark), typography = AagaaruType, content = content)
    }
}
