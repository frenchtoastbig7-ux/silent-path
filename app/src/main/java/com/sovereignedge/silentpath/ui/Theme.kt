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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The look is a desktop computer at night, in the spirit of the game's fake operating system: a blue wallpaper behind
// the network, near-black windows with thin light titles, a black taskbar, green for addresses and what you have
// found, terminal yellow for "you are here" and red for danger. None of it is the game's artwork, logo, icons or
// wallpaper; every colour and shape here is drawn for this app. The "sunset" names are shared with the other guides'
// code, so they keep their old wording.
val SunsetOrange = Color(0xFF8CF2A0)   // light green
val SunsetPink = Color(0xFF4FD077)     // green
val SunsetViolet = Color(0xFF2A7A45)   // dark green
val SunsetTeal = Color(0xFF9FB0C4)     // blue-grey

/** Green, light to dark, left to right: progress bars. */
fun sunsetBrush(): Brush = Brush.horizontalGradient(listOf(Color(0xFFB8FFC6), SunsetOrange, SunsetPink))

/** The thin line windows are framed with. */
val FrameLine = Color(0xFF1B2940)

/** The parts of the desktop that are not Material roles. */
object Desktop {
    /** A window's body. Opaque, so links on the network never show through a box. */
    val Window = Color(0xFF070B12)
    val TitleBar = Color(0xFF0A1629)
    val Taskbar = Color(0xFF020305)
    /** The prompt colour of the terminal. */
    val Prompt = Color(0xFFF2D24B)
    val WindowEdge = Color(0x33FFFFFF)
}

/** The wallpaper behind the network: a plain blue sweep with one lighter band, dark or light. */
@Composable
fun Wallpaper(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Canvas(modifier) {
        val sweep = if (dark) listOf(Color(0xFF061D3A), Color(0xFF0B3F78), Color(0xFF0E5596), Color(0xFF082C57))
        else listOf(Color(0xFF9CC4EC), Color(0xFFC4DDF5), Color(0xFFDDEBFA), Color(0xFFA9CDF0))
        drawRect(Brush.linearGradient(sweep, start = Offset(0f, 0f), end = Offset(size.width, size.height)))
        // A soft glow low on the right, like light across a screen.
        drawRect(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = if (dark) 0.10f else 0.35f), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.7f), radius = size.maxDimension * 0.6f,
            ),
        )
    }
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5BE584),
    onPrimary = Color(0xFF00210C),
    primaryContainer = Color(0xFF0F3A1E),
    onPrimaryContainer = Color(0xFFB6F7C6),
    secondary = Color(0xFFA9B8CC),
    onSecondary = Color(0xFF0E1622),
    secondaryContainer = Color(0xFF173459),
    onSecondaryContainer = Color(0xFFDCE8F8),
    tertiary = Desktop.Prompt,
    onTertiary = Color(0xFF2A2000),
    error = Color(0xFFE5534B),
    errorContainer = Color(0xFF3F1210),
    onErrorContainer = Color(0xFFF6D0CC),
    background = Color(0xFF06090F),
    onBackground = Color(0xFFE4EAF2),
    surface = Color(0xFF06090F),
    onSurface = Color(0xFFE4EAF2),
    surfaceVariant = Color(0xFF131C2A),
    onSurfaceVariant = Color(0xFF97A5B8),
    surfaceContainerLowest = Color(0xFF030508),
    surfaceContainerLow = Color(0xFF0A1019),
    surfaceContainer = Color(0xFF0D1520),
    surfaceContainerHigh = Color(0xFF121C2A),
    surfaceContainerHighest = Color(0xFF182436),
    outline = Color(0xFF41516A),
    outlineVariant = FrameLine,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF16733A),
    secondary = Color(0xFF475569),
    secondaryContainer = Color(0xFFD3E3F5),
    tertiary = Color(0xFF8A6A00),
    background = Color(0xFFF1F4F8),
    surface = Color(0xFFF1F4F8),
    outlineVariant = Color(0xFFB7C3D3),
)

// Windows have square corners.
private val GuideShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(1.dp),
    medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(2.dp),
    extraLarge = RoundedCornerShape(3.dp),
)

/** Window titles are thin and light, in the system's own sans face. A stock Android font, not the game's lettering. */
private val Display = FontFamily.SansSerif

private val GuideTypography = Typography().let { base ->
    fun display(style: androidx.compose.ui.text.TextStyle) =
        style.copy(fontFamily = Display, fontWeight = FontWeight.Light, letterSpacing = 0.sp)
    base.copy(
        displayLarge = display(base.displayLarge),
        displayMedium = display(base.displayMedium),
        displaySmall = display(base.displaySmall),
        headlineLarge = display(base.headlineLarge),
        headlineMedium = display(base.headlineMedium),
        headlineSmall = display(base.headlineSmall),
        titleLarge = display(base.titleLarge),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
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
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val radius = CornerRadius(0f)
        drawRoundRect(track, cornerRadius = radius)
        val filled = size.width * fraction.coerceIn(0f, 1f)
        if (filled > 0f) drawRoundRect(sunsetBrush(), size = Size(filled.coerceAtLeast(size.height), size.height), cornerRadius = radius)
    }
}
