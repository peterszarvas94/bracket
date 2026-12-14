package demo.hypermedia

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val BandcashOrange = Color(0xFFFFB86A)

// Material Color Utilities 0.2.6, Tonal Spot from #FFB86A at standard contrast.
private fun ColorScheme.withFixedColors() = copy(
    primaryFixed = Color(0xFFFFDCBC),
    primaryFixedDim = BandcashOrange,
    onPrimaryFixed = Color(0xFF2C1700),
    onPrimaryFixedVariant = Color(0xFF683D00),
    secondaryFixed = Color(0xFFFEDDBE),
    secondaryFixedDim = Color(0xFFE0C1A3),
    onSecondaryFixed = Color(0xFF291805),
    onSecondaryFixedVariant = Color(0xFF58432C),
    tertiaryFixed = Color(0xFFDAE9B6),
    tertiaryFixedDim = Color(0xFFBECC9B),
    onTertiaryFixed = Color(0xFF151F01),
    onTertiaryFixedVariant = Color(0xFF3F4B25),
)

val BandcashLight = lightColorScheme(
    primary = Color(0xFFAC3C0B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E6E6),
    onPrimaryContainer = Color(0xFF171717),
    inversePrimary = Color(0xFFFBBA73),
    secondary = Color(0xFF555555),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E6E6),
    onSecondaryContainer = Color(0xFF171717),
    tertiary = Color(0xFF147443),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDAE9B6),
    onTertiaryContainer = Color(0xFF3F4B25),
    background = Color(0xFFF9F9F9),
    onBackground = Color(0xFF171717),
    surface = Color(0xFFF9F9F9),
    onSurface = Color(0xFF171717),
    surfaceTint = Color(0xFF555555),
    surfaceDim = Color(0xFFDDDDDD),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF2F2F2),
    surfaceContainerHigh = Color(0xFFEEEEEE),
    surfaceContainerHighest = Color(0xFFECECEC),
    surfaceVariant = Color(0xFFE6E6E6),
    onSurfaceVariant = Color(0xFF555555),
    inverseSurface = Color(0xFF282828),
    inverseOnSurface = Color(0xFFF5F5F5),
    outline = Color(0xFF757575),
    outlineVariant = Color(0xFFDBDBDB),
).withFixedColors()

// Keep elevation neutral in dark mode. Orange is an accent, not a surface tint.
val BandcashDark = darkColorScheme(
    primary = BandcashOrange,
    onPrimary = Color(0xFF201407),
    primaryContainer = Color(0xFF242528),
    onPrimaryContainer = Color(0xFFF4F4F5),
    inversePrimary = Color(0xFF845416),
    secondary = Color(0xFFCDCDD2),
    onSecondary = Color(0xFF202124),
    secondaryContainer = Color(0xFF37383D),
    onSecondaryContainer = Color(0xFFF4F4F5),
    tertiary = Color(0xFF83DDB1),
    onTertiary = Color(0xFF003823),
    tertiaryContainer = Color(0xFF185139),
    onTertiaryContainer = Color(0xFFA0F4C8),
    background = Color(0xFF101113),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF101113),
    onSurface = Color(0xFFF4F4F5),
    surfaceTint = Color(0xFFCDCDD2),
    surfaceDim = Color(0xFF101113),
    surfaceBright = Color(0xFF3A3B40),
    surfaceContainerLowest = Color(0xFF0B0C0D),
    surfaceContainerLow = Color(0xFF191A1D),
    surfaceContainer = Color(0xFF1E1F22),
    surfaceContainerHigh = Color(0xFF28292D),
    surfaceContainerHighest = Color(0xFF333439),
    surfaceVariant = Color(0xFF44454B),
    onSurfaceVariant = Color(0xFFBFC0C6),
    inverseSurface = Color(0xFFE6E6E9),
    inverseOnSurface = Color(0xFF242528),
    outline = Color(0xFF94959C),
    outlineVariant = Color(0xFF46474D),
).withFixedColors()
