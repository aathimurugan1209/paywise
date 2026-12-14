package com.mani.envelopex.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.mani.envelopex.domain.model.EnvelopeBalance

// Brand palette — deep evergreen with a warm coral accent on paper-like surfaces.
val Evergreen = Color(0xFF0E7C66)
val EvergreenLight = Color(0xFF5DDBAE)
val Coral = Color(0xFFB4472C)
val CoralLight = Color(0xFFFFB4A0)
val Paper = Color(0xFFFFFBF7)
val Ink = Color(0xFF191C19)
val Night = Color(0xFF101412)

val LightColors = lightColorScheme(
    primary = Evergreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA8F2D8),
    onPrimaryContainer = Color(0xFF002019),
    secondary = Color(0xFF4C635C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFE9DF),
    onSecondaryContainer = Color(0xFF0A1F1A),
    tertiary = Coral,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD1),
    onTertiaryContainer = Color(0xFF3D0700),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFDBE5DF),
    onSurfaceVariant = Color(0xFF3F4945),
    outline = Color(0xFF6F7975),
    outlineVariant = Color(0xFFBFC9C4),
    scrim = Color.Black,
    inverseSurface = Color(0xFF2E312F),
    inverseOnSurface = Color(0xFFEFF1ED),
    inversePrimary = EvergreenLight,
    surfaceDim = Color(0xFFE6DDD5),
    surfaceBright = Color(0xFFFFFBF7),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF4EC),
    surfaceContainer = Color(0xFFF8EEE6),
    surfaceContainerHigh = Color(0xFFF2E8E0),
    surfaceContainerHighest = Color(0xFFEDE3DB),
)

val DarkColors = darkColorScheme(
    primary = EvergreenLight,
    onPrimary = Color(0xFF003829),
    primaryContainer = Color(0xFF00513D),
    onPrimaryContainer = Color(0xFFA8F2D8),
    secondary = Color(0xFFB1CCC2),
    onSecondary = Color(0xFF1D352F),
    secondaryContainer = Color(0xFF334B44),
    onSecondaryContainer = Color(0xFFCFE9DF),
    tertiary = CoralLight,
    onTertiary = Color(0xFF601400),
    tertiaryContainer = Color(0xFF8B2B14),
    onTertiaryContainer = Color(0xFFFFDAD1),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Night,
    onBackground = Color(0xFFE0E4E0),
    surface = Night,
    onSurface = Color(0xFFE0E4E0),
    surfaceVariant = Color(0xFF3F4945),
    onSurfaceVariant = Color(0xFFBFC9C4),
    outline = Color(0xFF89938F),
    outlineVariant = Color(0xFF3F4945),
    scrim = Color.Black,
    inverseSurface = Color(0xFFE0E4E0),
    inverseOnSurface = Color(0xFF2E312F),
    inversePrimary = Evergreen,
    surfaceDim = Color(0xFF101412),
    surfaceBright = Color(0xFF363B38),
    surfaceContainerLowest = Color(0xFF0B0F0D),
    surfaceContainerLow = Color(0xFF191E1B),
    surfaceContainer = Color(0xFF1D2420),
    surfaceContainerHigh = Color(0xFF272E2A),
    surfaceContainerHighest = Color(0xFF323935),
)

@Immutable
data class ExtendedColors(
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val accent: Color,
    val onAccent: Color,
    val chartPalette: List<Color>,
)

val LightExtended = ExtendedColors(
    warning = Color(0xFF9A6300),
    onWarning = Color.White,
    warningContainer = Color(0xFFFFE0AE),
    onWarningContainer = Color(0xFF3D2A00),
    success = Color(0xFF0E7C66),
    successContainer = Color(0xFFA8F2D8),
    onSuccessContainer = Color(0xFF002019),
    accent = Coral,
    onAccent = Color.White,
    chartPalette = listOf(
        Color(0xFF0E7C66),
        Color(0xFFEF6C4D),
        Color(0xFF3F7EA6),
        Color(0xFFE0A32E),
        Color(0xFF7C5CA8),
        Color(0xFF4F9A6A),
        Color(0xFFB05A74),
        Color(0xFF5E7C8A),
    ),
)

val DarkExtended = ExtendedColors(
    warning = Color(0xFFFFC46B),
    onWarning = Color(0xFF3D2A00),
    warningContainer = Color(0xFF5A4200),
    onWarningContainer = Color(0xFFFFE0AE),
    success = Color(0xFF5DDBAE),
    successContainer = Color(0xFF00513D),
    onSuccessContainer = Color(0xFFA8F2D8),
    accent = CoralLight,
    onAccent = Color(0xFF601400),
    chartPalette = listOf(
        Color(0xFF5DDBAE),
        Color(0xFFFF9A7C),
        Color(0xFF8CC7EE),
        Color(0xFFFFD27A),
        Color(0xFFC7A8F0),
        Color(0xFF8ED3A7),
        Color(0xFFF0A1B8),
        Color(0xFFA9C7D4),
    ),
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtended }

/** Colour for a progress bar / label based on usage and negative state. */
@Composable
fun usageColor(balance: EnvelopeBalance): Color {
    val extended = LocalExtendedColors.current
    return when {
        balance.isNegative -> androidx.compose.material3.MaterialTheme.colorScheme.error
        balance.usedPercent >= 70 -> extended.warning
        else -> androidx.compose.material3.MaterialTheme.colorScheme.primary
    }
}

fun parseColorHex(hex: String, fallback: Color = Evergreen): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: Exception) {
    fallback
}

fun Color.toHexString(): String = String.format("#%06X", 0xFFFFFF and toArgb())

val EnvelopeColorChoices: List<String> = listOf(
    "#0E7C66", "#EF6C4D", "#3F7EA6", "#E0A32E",
    "#7C5CA8", "#4F9A6A", "#B05A74", "#5E7C8A",
    "#C05E2C", "#2D8C9E", "#8A6D3B", "#6B7280",
)
