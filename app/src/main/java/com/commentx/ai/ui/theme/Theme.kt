package com.commentx.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.commentx.ai.domain.model.ThemeMode

object Cx {
    val Indigo = Color(0xFF5B6CFF)
    val Violet = Color(0xFF8B7CF6)
    val VioletSoft = Color(0xFFB39DFF)
    val Success = Color(0xFF3DD68C)
    val SuccessLight = Color(0xFF168A55)

    val accent: Brush get() = Brush.linearGradient(listOf(Indigo, Violet))
}

private val DarkColors = darkColorScheme(
    primary = Cx.Violet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2A2760),
    onPrimaryContainer = Color(0xFFE5E1FF),
    secondary = Cx.Indigo,
    onSecondary = Color.White,
    background = Color(0xFF0E0F13),
    onBackground = Color(0xFFECEDF2),
    surface = Color(0xFF14151B),
    onSurface = Color(0xFFECEDF2),
    surfaceVariant = Color(0xFF1C1E26),
    onSurfaceVariant = Color(0xFFA2A4B3),
    surfaceContainerLowest = Color(0xFF0B0C10),
    surfaceContainerLow = Color(0xFF121318),
    surfaceContainer = Color(0xFF171920),
    surfaceContainerHigh = Color(0xFF1D1F27),
    surfaceContainerHighest = Color(0xFF242630),
    outline = Color(0xFF3A3C49),
    outlineVariant = Color(0xFF262833),
    error = Color(0xFFFF7A87),
    onError = Color(0xFF1A0508),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5646E0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E2FF),
    onPrimaryContainer = Color(0xFF1B1360),
    secondary = Cx.Indigo,
    onSecondary = Color.White,
    background = Color(0xFFF6F6FA),
    onBackground = Color(0xFF14151B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14151B),
    surfaceVariant = Color(0xFFEDEDF4),
    onSurfaceVariant = Color(0xFF5B5E70),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F8FC),
    surfaceContainer = Color(0xFFF1F1F7),
    surfaceContainerHigh = Color(0xFFEBEBF3),
    surfaceContainerHighest = Color(0xFFE4E4EE),
    outline = Color(0xFFBDBFCE),
    outlineVariant = Color(0xFFDEDFEA),
    error = Color(0xFFC62840),
    onError = Color.White,
)

private val CxTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.3.sp),
)

private val CxShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val MaterialTheme.isDark: Boolean
    @Composable get() = colorScheme.background.red < 0.5f

val MaterialTheme.success: Color
    @Composable get() = if (isDark) Cx.Success else Cx.SuccessLight

/** Used by the app and by both overlay windows so they always match. */
@Composable
fun CommentXTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = CxTypography,
        shapes = CxShapes,
        content = content,
    )
}
