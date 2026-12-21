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
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.R

/*
 * Aagaaru design system. One place for colour, type, shape and spacing; screens use these
 * tokens and never their own colours or sizes.
 *
 * - Colour: onyx and gold come from the "Thick and thin" icon; inside the app teal means good
 *   news, terracotta means money going out or something due, amber means a warning.
 *   Text colours pass the 4.5:1 contrast rule on their backgrounds.
 * - Type: Inter on Apple's text sizes (34 / 28 / 22 / 20 / 17 / 16 / 15 / 13 / 12).
 *   Tamil text (the Kural) uses the bundled Noto Sans Tamil, so it matches on every phone.
 * - Shape: 16 dp grouped cards on an ivory (light) or onyx (dark) ground; rows at least 44 dp.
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
)

private val LightTokens = AagaaruColors(
    good = Color(0xFF0E6B6B),
    outflow = Color(0xFFB5452E),
    warn = Color(0xFF9A6200),
    gold = Color(0xFF9C6B2E),
    separator = Color(0xFFE6E0D4),
    categories = listOf(
        0xFF0E7C7B, 0xFFC8553D, 0xFF4C5FD5, 0xFFD99A1E, 0xFF8E4A9E, 0xFF3E9E5C,
        0xFF2B8CC4, 0xFFC2477A, 0xFF8D5B3A, 0xFF6B7785, 0xFFE8862F, 0xFF1F3A5F,
    ).map { Color(it) },
)
private val DarkTokens = AagaaruColors(
    good = Color(0xFF5CC8C0),
    outflow = Color(0xFFF2A07B),
    warn = Color(0xFFF2C14E),
    gold = Color(0xFFD9AA5E),
    separator = Color(0xFF2C2E33),
    categories = listOf(
        0xFF4FC1BE, 0xFFEE8A72, 0xFF8C9BFF, 0xFFF2C14E, 0xFFC58AD6, 0xFF7BD18F,
        0xFF6EC0F0, 0xFFF08DB5, 0xFFC99572, 0xFFA3B1BF, 0xFFFFAE63, 0xFF8FB3E0,
    ).map { Color(it) },
)

private val Light = lightColorScheme(
    primary = LightTokens.good,
    onPrimary = Color.White,
    secondary = LightTokens.gold,
    error = LightTokens.outflow,
    background = Color(0xFFF6F3EC),
    surface = Color.White,
    onBackground = Color(0xFF15171A),
    onSurface = Color(0xFF15171A),
    onSurfaceVariant = Color(0xFF5E6366),
    outlineVariant = LightTokens.separator,
)
private val Dark = darkColorScheme(
    primary = DarkTokens.good,
    onPrimary = Color(0xFF0F1012),
    secondary = DarkTokens.gold,
    error = DarkTokens.outflow,
    background = Color(0xFF0F1012),
    surface = Color(0xFF1B1C1F),
    onBackground = Color(0xFFF3F1EC),
    onSurface = Color(0xFFF3F1EC),
    onSurfaceVariant = Color(0xFFA3A7AA),
    outlineVariant = DarkTokens.separator,
)

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: Int) = Font(
    R.font.inter,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))

/** Noto Sans Tamil (SIL Open Font License 1.1), bundled because Inter has no Tamil letters. */
val NotoTamil = FontFamily(Font(R.font.noto_sans_tamil, FontWeight.Normal))

// "tnum": every digit the same width, so rupee amounts line up in columns.
private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
    TextStyle(
        fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight,
        letterSpacing = tracking.sp, fontFeatureSettings = "tnum",
    )

/** Apple's text sizes mapped onto Material's names, so every Text() gets them by default. */
private val AppleType = Typography(
    headlineLarge = style(34, 41, FontWeight.Bold, -0.4),   // Large title
    headlineMedium = style(28, 34, FontWeight.Bold, -0.3),  // Title 1
    titleLarge = style(22, 28, FontWeight.Bold, -0.2),      // Title 2
    titleMedium = style(20, 25, FontWeight.SemiBold),       // Title 3
    titleSmall = style(17, 22, FontWeight.SemiBold),        // Headline
    bodyLarge = style(17, 22),                              // Body (Text() default)
    bodyMedium = style(16, 21),                             // Callout
    labelLarge = style(15, 20, FontWeight.Medium),          // Subhead, buttons
    bodySmall = style(13, 18),                              // Footnote
    labelMedium = style(13, 18, FontWeight.Medium),
    labelSmall = style(12, 16, FontWeight.Medium),          // Caption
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

/** The app's own colour tokens (good, outflow, warn, gold, separator). */
val aagaaru: AagaaruColors
    @Composable @ReadOnlyComposable get() = LocalAagaaru.current

/** [theme] is Settings > Theme: "system" follows the phone, or "light" / "dark". */
@Composable
fun FinanceTheme(theme: String = "system", content: @Composable () -> Unit) {
    val dark = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalAagaaru provides if (dark) DarkTokens else LightTokens) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppleType, content = content)
    }
}
