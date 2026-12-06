package com.mauridev.mauribarberpro.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mauridev.mauribarberpro.R

val ProObsidian = Color(0xFF090B10)
val ProSurfaceDark = Color(0xFF121620)
val ProSurfaceElevated = Color(0xFF1A202E)
val ProOutlineSubtle = Color(0xFF283144)
val ProGold = Color(0xFFD4AF37)
val ProGoldContainer = Color(0xFF2E2610)
val ProCopper = Color(0xFFC87D4B)
val ProEmerald = Color(0xFF22C55E)
val ProEmeraldDark = Color(0xFF0E2B19)
val ProAmber = Color(0xFFF59E0B)
val ProCrimson = Color(0xFFEF4444)
val ProTextPrimary = Color(0xFFF8FAFC)
val ProTextSecondary = Color(0xFF94A3B8)

private val ProColorScheme = darkColorScheme(
    primary = ProGold,
    onPrimary = ProObsidian,
    primaryContainer = ProGoldContainer,
    onPrimaryContainer = ProGold,
    secondary = ProCopper,
    onSecondary = ProObsidian,
    secondaryContainer = Color(0xFF2D1D14),
    onSecondaryContainer = Color(0xFFFFD8BD),
    tertiary = ProEmerald,
    onTertiary = ProObsidian,
    tertiaryContainer = ProEmeraldDark,
    onTertiaryContainer = Color(0xFF86EFAC),
    background = ProObsidian,
    onBackground = ProTextPrimary,
    surface = ProSurfaceDark,
    onSurface = ProTextPrimary,
    surfaceVariant = ProSurfaceElevated,
    onSurfaceVariant = ProTextSecondary,
    outline = ProOutlineSubtle,
    error = ProCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF3B1219),
    onErrorContainer = Color(0xFFFCA5A5)
)

val ProDisplayFont = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold)
)

val ProBodyFont = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val ProTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = ProDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = ProDisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = ProDisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = ProDisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = ProBodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = ProBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = ProBodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = ProBodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = ProBodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    )
)

val ProShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MauriBarberProTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ProColorScheme,
        typography = ProTypography,
        shapes = ProShapes,
        content = content
    )
}
