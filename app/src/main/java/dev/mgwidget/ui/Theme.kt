package dev.mgwidget.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.mgwidget.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * The palette starts from the car: blue paint and orange brake calipers, which sit
 * opposite each other on the colour wheel. Two quieter colours complete it, and each has one job:
 *
 * - Paint blue: the normal state, and whatever is selected.
 * - Caliper orange: needs attention or acts on the car (unlocked, something open, lock and send buttons).
 * - Glass teal, next to the blue: good news (closed, charging, efficiency).
 * - Sand, next to the orange: warmth (seat and wheel heating) and mild warnings.
 *
 * The greys are ink: the black of the roof and trim with a little of the paint's blue in it.
 */
object CarColors {
    val Paint = Color(0xFF8CBDEB)
    val PaintMid = Color(0xFF5687AB)
    val PaintDeep = Color(0xFF23608F)
    val Caliper = Color(0xFFFF7A2F)
    val CaliperDeep = Color(0xFFB94708)
    val Glass = Color(0xFF6FD0C0)
    val GlassDeep = Color(0xFF12705F)
    val Sand = Color(0xFFF0CB8E)
    val SandDeep = Color(0xFF85590F)
    val Ink = Color(0xFF0A0F15)
}

private val Dark = darkColorScheme(
    primary = CarColors.Paint,
    onPrimary = Color(0xFF08203A),
    primaryContainer = Color(0xFF1D4A70),
    onPrimaryContainer = Color(0xFFD6E9FB),
    secondary = CarColors.PaintMid,
    onSecondary = Color(0xFF08203A),
    secondaryContainer = Color(0xFF1F3347),
    onSecondaryContainer = Color(0xFFD0E2F3),
    tertiary = CarColors.Caliper,
    onTertiary = Color(0xFF2B1000),
    tertiaryContainer = Color(0xFF5C2A0C),
    onTertiaryContainer = Color(0xFFFFDBC8),
    background = CarColors.Ink,
    onBackground = Color(0xFFE8EDF3),
    surface = Color(0xFF10161E),
    onSurface = Color(0xFFE8EDF3),
    surfaceVariant = Color(0xFF25303C),
    onSurfaceVariant = Color(0xFFA3B0BE),
    surfaceContainerLowest = CarColors.Ink,
    surfaceContainerLow = Color(0xFF10161E),
    surfaceContainer = Color(0xFF141C25),
    surfaceContainerHigh = Color(0xFF1C2631),
    surfaceContainerHighest = Color(0xFF27333F),
    outline = Color(0xFF55636F),
    outlineVariant = Color(0xFF2B3743),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val Light = lightColorScheme(
    primary = CarColors.PaintDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE4F8),
    onPrimaryContainer = Color(0xFF082B47),
    secondary = CarColors.PaintMid,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE9F5),
    onSecondaryContainer = Color(0xFF123049),
    tertiary = CarColors.CaliperDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBC8),
    onTertiaryContainer = Color(0xFF341100),
    background = Color(0xFFEDF2F7),
    onBackground = Color(0xFF111A23),
    surface = Color(0xFFF7FAFC),
    onSurface = Color(0xFF111A23),
    surfaceVariant = Color(0xFFDCE4EC),
    onSurfaceVariant = Color(0xFF475563),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7FAFC),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFE1E9F1),
    surfaceContainerHighest = Color(0xFFDCE4EC),
    outline = Color(0xFF6D7B88),
    outlineVariant = Color(0xFFC3CED8),
)

/** Poppins (SIL Open Font License, licenses/Poppins-OFL.txt). */
val Poppins = FontFamily(
    Font(R.font.poppins_light, FontWeight.Light),
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) =
    TextStyle(fontFamily = Poppins, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp)

/** Large light figures, firm short headings, quiet body text. */
private val Type = Typography(
    displayLarge = style(68, 76, FontWeight.Light, -2.0),
    displayMedium = style(48, 56, FontWeight.Light, -1.5),
    headlineMedium = style(25, 32, FontWeight.Medium),
    headlineSmall = style(26, 32, FontWeight.Normal),
    titleLarge = style(18, 24, FontWeight.Medium),
    titleMedium = style(16, 22, FontWeight.Medium),
    bodyLarge = style(15, 22, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 17, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
)

private val Rounded = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun CarTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, shapes = Rounded, content = content)
}

val ColorScheme.isLight: Boolean get() = background.luminance() > 0.5f
/** Good news: closed, charging, efficiency. */
val ColorScheme.ok: Color get() = if (isLight) CarColors.GlassDeep else CarColors.Glass

/** Sand as a filled background (heating that is on), with [OnWarmFill] on top. The same in both themes. */
val WarmFill = CarColors.Sand
val OnWarmFill = CarColors.Ink

/** Sand for icons and text: warmth and mild warnings. */
val ColorScheme.warm: Color get() = if (isLight) CarColors.SandDeep else CarColors.Sand
