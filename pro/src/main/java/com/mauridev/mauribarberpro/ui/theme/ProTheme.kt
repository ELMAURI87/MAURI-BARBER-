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

// MAURI BARBER PRO — tonos extraídos de la imagen PRO, con contraste AA
val ProObsidian = Color(0xFF111827)
val ProSurfaceDark = Color(0xFF18243A)
val ProSurfaceElevated = Color(0xFF243654)
val ProOutlineSubtle = Color(0xFF4A6590)
val ProGold = Color(0xFF2563EB)
val ProGoldContainer = Color(0xFF1646A1)
val ProCopper = Color(0xFF69A0FF)
val ProEmerald = Color(0xFFB8F43E)
val ProEmeraldDark = Color(0xFF3E5C16)
val ProAmber = Color(0xFFF59E0B)
val ProCrimson = Color(0xFFEF4444)
val ProTextPrimary = Color(0xFFFFFFFF)
val ProTextSecondary = Color(0xFFB6C3D6)

private val ProColorScheme = darkColorScheme(
    primary = ProGold,
    onPrimary = Color.White,
    primaryContainer = ProGoldContainer,
    onPrimaryContainer = ProGold,
    secondary = ProCopper,
    onSecondary = Color(0xFF102400),
    secondaryContainer = Color(0xFF2D1D14),
    onSecondaryContainer = Color(0xFFFFD8BD),
    tertiary = ProEmerald,
    onTertiary = Color(0xFF102400),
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
