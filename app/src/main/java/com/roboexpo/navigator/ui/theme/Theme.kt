package com.roboexpo.navigator.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val DeepNavy = Color(0xFF0A254D)
val SapphireBlue = Color(0xFF1351A3)
val TealGuide = Color(0xFF0F766E)
val DeepTeal = Color(0xFF063B36)
val TealSoft = Color(0xFFD4F3EE)
val SaffronAmber = Color(0xFFB45309)
val DeepAmber = Color(0xFF4A2504)
val AmberSoft = Color(0xFFFEF0D7)
val PorcelainBackground = Color(0xFFF4F7FB)
val SurfaceCool = Color(0xFFEEF3FA)
val Ink = Color(0xFF101E33)
val MutedSlate = Color(0xFF475569)
val BlueSoft = Color(0xFFDCE9FF)
val Line = Color(0xFFCBD5E1)
val LineSoft = Color(0xFFE2E8F0)
val CrimsonError = Color(0xFFB91C1C)
val CrimsonSoft = Color(0xFFFEE2E2)
val DeepCrimson = Color(0xFF7F1D1D)

@Immutable
data class DishaSetuExtendedColors(
    val routeLine: Color,
    val routeHalo: Color,
    val positionMarker: Color,
    val destinationMarker: Color,
    val mapBackdrop: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val goldAccent: Color,
)

@Immutable
data class DishaSetuSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val xxl: Dp = 24.dp,
    val minTouchTarget: Dp = 48.dp,
    val primaryButtonHeight: Dp = 54.dp,
)

@Immutable
data class DishaSetuRadii(
    val sm: Dp = 10.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
)

private val DefaultExtendedColors = DishaSetuExtendedColors(
    routeLine = Color(0xFF1565C0),
    routeHalo = Color.White,
    positionMarker = Color(0xFF0D7A6F),
    destinationMarker = Color(0xFFC6364B),
    mapBackdrop = Color(0xFFF4F7FA),
    success = Color(0xFF0F766E),
    successContainer = Color(0xFFD4F3EE),
    onSuccessContainer = Color(0xFF063B36),
    warning = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF0D7),
    onWarningContainer = Color(0xFF4A2504),
    goldAccent = Color(0xFFF59E0B),
)

private val LocalExtendedColors = staticCompositionLocalOf { DefaultExtendedColors }
private val LocalSpacing = staticCompositionLocalOf { DishaSetuSpacing() }
private val LocalRadii = staticCompositionLocalOf { DishaSetuRadii() }

private val DishaSetuColorScheme = lightColorScheme(
    primary = SapphireBlue,
    onPrimary = Color.White,
    primaryContainer = BlueSoft,
    onPrimaryContainer = DeepNavy,
    secondary = TealGuide,
    onSecondary = Color.White,
    secondaryContainer = TealSoft,
    onSecondaryContainer = DeepTeal,
    tertiary = SaffronAmber,
    onTertiary = Color.White,
    tertiaryContainer = AmberSoft,
    onTertiaryContainer = DeepAmber,
    background = PorcelainBackground,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = SurfaceCool,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFD),
    surfaceContainer = SurfaceCool,
    surfaceContainerHigh = Color(0xFFE5EDF8),
    surfaceContainerHighest = Color(0xFFDCE6F4),
    outline = Line,
    outlineVariant = LineSoft,
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonSoft,
    onErrorContainer = DeepCrimson,
)

private val DishaSetuTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
)

private val DishaSetuShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Convenience accessors for DishaSetu design tokens inside Compose. */
object DishaSetuTokens {
    val colors: DishaSetuExtendedColors
        @Composable get() = LocalExtendedColors.current

    val spacing: DishaSetuSpacing
        @Composable get() = LocalSpacing.current

    val radii: DishaSetuRadii
        @Composable get() = LocalRadii.current
}

/** Root Material 3 theme for DishaSetu. */
@Composable
fun DishaSetuTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalExtendedColors provides DefaultExtendedColors,
        LocalSpacing provides DishaSetuSpacing(),
        LocalRadii provides DishaSetuRadii(),
    ) {
        MaterialTheme(
            colorScheme = DishaSetuColorScheme,
            typography = DishaSetuTypography,
            shapes = DishaSetuShapes,
            content = content,
        )
    }
}
