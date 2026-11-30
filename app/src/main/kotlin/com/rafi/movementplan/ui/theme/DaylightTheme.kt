package com.rafi.movementplan.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rafi.movementplan.R

val Cream = Color(0xFFF4F1EB)
val Ink = Color(0xFF1C1917)

/** Readable muted text on a white card. */
val TextOnCard = Color(0xFF78716C)

/** Readable muted text on the cream background. Darker, because cream is not white. */
val TextOnCream = Color(0xFF57534E)

/** Chevrons, idle icons, and a zero-streak flame. Not for words. */
val Tertiary = Color(0xFFA8A29E)

val Secondary = TextOnCard
val Teal = Color(0xFF0F766E)
val TealTint = Color(0xFFE6F1EF)
val Amber = Color(0xFFD97706)
val AmberText = Color(0xFFB45309)
val AmberTint = Color(0xFFFCEFD9)
val RingTrack = Color(0xFFE7E2D9)
val Dashed = Color(0xFFD6D0C6)
val WarningBg = Color(0xFFFFF8EC)
val Divider = Color(0xFFF0ECE5)
val UpNeutral = TextOnCream
val Pill = Color(0xFFDDEEEB)
val Inactive = Color(0xFF8A837C)
val MannequinBody = Color(0xFFD6D0C6)
val SegmentTrack = Color(0xFFE7E2D9)

private fun variable(res: Int, weight: FontWeight) = Font(
    res,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val FigtreeFamily = FontFamily(
    variable(R.font.figtree, FontWeight.Normal),
    variable(R.font.figtree, FontWeight.Medium),
    variable(R.font.figtree, FontWeight.SemiBold),
    variable(R.font.figtree, FontWeight.Bold),
)

val FrauncesFamily = FontFamily(
    variable(R.font.fraunces, FontWeight.Bold),
)

val AppTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Ink),
    headlineMedium = TextStyle(fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Ink),
    titleLarge = TextStyle(fontFamily = FrauncesFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Ink),
    titleMedium = TextStyle(fontFamily = FigtreeFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink),
    bodyLarge = TextStyle(fontFamily = FigtreeFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, color = Ink),
    bodyMedium = TextStyle(fontFamily = FigtreeFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, color = Ink),
    bodySmall = TextStyle(fontFamily = FigtreeFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, color = Secondary),
    labelLarge = TextStyle(fontFamily = FigtreeFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ink),
    labelMedium = TextStyle(fontFamily = FigtreeFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Ink),
)

private val Scheme = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    secondary = Amber,
    onSecondary = Color.White,
    background = Cream,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = TealTint,
    outline = Divider,
)

@Composable
fun DaylightTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = AppTypography, content = content)
}
