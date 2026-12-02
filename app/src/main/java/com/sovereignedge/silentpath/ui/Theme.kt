package com.sovereignedge.silentpath.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The look borrows the feel of an old desktop at night: near-black panels with thin grey frames, phosphor-green text
// for what matters, amber for "you are here" and red for danger, with monospace titles like a terminal. None of it is
// the game's artwork, logo or lettering; every colour and shape here is original. The names are shared with the other
// guides' code, so they keep their old "sunset" wording.
val SunsetOrange = Color(0xFF8CF2A0)   // light green
val SunsetPink = Color(0xFF4FD077)     // green
val SunsetViolet = Color(0xFF2A7A45)   // dark green
val SunsetTeal = Color(0xFF9FB3A8)     // grey-green

/** Green, light to dark, left to right: titles, progress bars. */
fun sunsetBrush(): Brush = Brush.horizontalGradient(listOf(Color(0xFFB8FFC6), SunsetOrange, SunsetPink))

/** The thin grey line panels are framed with. */
val FrameLine = Color(0xFF2C3530)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5BE584),
    onPrimary = Color(0xFF00210C),
    primaryContainer = Color(0xFF0F3A1E),
    onPrimaryContainer = Color(0xFFB6F7C6),
    secondary = Color(0xFFA7B5AD),
    onSecondary = Color(0xFF121A16),
    secondaryContainer = Color(0xFF1E2823),
    onSecondaryContainer = Color(0xFFD3DED7),
    tertiary = Color(0xFFF2B84B),
    onTertiary = Color(0xFF2A1A00),
    error = Color(0xFFE5534B),
    errorContainer = Color(0xFF3F1210),
    onErrorContainer = Color(0xFFF6D0CC),
    background = Color(0xFF07090A),
    onBackground = Color(0xFFD7E2DB),
    surface = Color(0xFF07090A),
    onSurface = Color(0xFFD7E2DB),
    surfaceVariant = Color(0xFF1A211E),
    onSurfaceVariant = Color(0xFF93A39A),
    surfaceContainerLowest = Color(0xFF040506),
    surfaceContainerLow = Color(0xFF0C1010),
    surfaceContainer = Color(0xFF101614),
    surfaceContainerHigh = Color(0xFF161D1A),
    surfaceContainerHighest = Color(0xFF1D2522),
    outline = Color(0xFF4A5A52),
    outlineVariant = FrameLine,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF16733A),
    secondary = Color(0xFF4D5A53),
    tertiary = Color(0xFF9A6400),
    background = Color(0xFFEFF3F0),
    surface = Color(0xFFEFF3F0),
    outlineVariant = Color(0xFFB9C6BE),
)

private val GuideShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

/** The system's monospace face for titles. A stock Android font, not the game's lettering. */
private val Display = FontFamily.Monospace

private val GuideTypography = Typography().let { base ->
    fun display(style: androidx.compose.ui.text.TextStyle) =
        style.copy(fontFamily = Display, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    base.copy(
        displayLarge = display(base.displayLarge),
        displayMedium = display(base.displayMedium),
        displaySmall = display(base.displaySmall),
        headlineLarge = display(base.headlineLarge),
        headlineMedium = display(base.headlineMedium),
        headlineSmall = display(base.headlineSmall),
        titleLarge = display(base.titleLarge),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
    )
}

/** Whether the app should draw dark for [themeMode] ("system", "light" or "dark"). */
@Composable
fun isDarkTheme(themeMode: String): Boolean = when (themeMode) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun SilentPathTheme(themeMode: String = "dark", content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDarkTheme(themeMode)) DarkColors else LightColors,
        shapes = GuideShapes,
        typography = GuideTypography,
        content = content,
    )
}

/** A progress bar filled with the sunset gradient. */
@Composable
fun SunsetBar(fraction: Float, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val filled = size.width * fraction.coerceIn(0f, 1f)
        if (filled > 0f) drawRoundRect(sunsetBrush(), size = Size(filled.coerceAtLeast(size.height), size.height), cornerRadius = radius)
    }
}
