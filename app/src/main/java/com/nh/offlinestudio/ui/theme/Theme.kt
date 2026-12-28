package com.nh.offlinestudio.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

@Immutable
data class StudioPalette(
    val isDark: Boolean,
    val bgPrimary: Color,
    val bgCard: Color,
    val bgSurface: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val primaryButtonBg: Color,
    val primaryButtonFg: Color,
    val statusGreen: Color,
    val statusGreenBg: Color,
    val errorRed: Color,
    val errorRedBg: Color,
)

val LightStudioPalette = StudioPalette(
    isDark = false,
    bgPrimary = Color(0xFFFAFAFA),
    bgCard = Color(0xFFFFFFFF),
    bgSurface = Color(0xFFEBEBEB),
    borderSubtle = Color(0xFFE4E4E4),
    textPrimary = Color(0xFF111111),
    textSecondary = Color(0xFF6B6B6B),
    primaryButtonBg = Color(0xFF111111),
    primaryButtonFg = Color(0xFFFFFFFF),
    statusGreen = Color(0xFF15803D),
    statusGreenBg = Color(0xFFE8F7EE),
    errorRed = Color(0xFFC5221F),
    errorRedBg = Color(0xFFFCE8E6),
)

val DarkStudioPalette = StudioPalette(
    isDark = true,
    bgPrimary = Color(0xFF0A0A0A),
    bgCard = Color(0xFF141414),
    bgSurface = Color(0xFF1F1F1F),
    borderSubtle = Color(0xFF2B2B2B),
    textPrimary = Color(0xFFFAFAFA),
    textSecondary = Color(0xFF9E9E9E),
    primaryButtonBg = Color(0xFFFFFFFF),
    primaryButtonFg = Color(0xFF111111),
    statusGreen = Color(0xFF4ADE80),
    statusGreenBg = Color(0xFF132A1C),
    errorRed = Color(0xFFEF9A9A),
    errorRedBg = Color(0xFF3A1A1A),
)

val LocalStudioPalette = staticCompositionLocalOf { LightStudioPalette }

private val StudioTypography = Typography(
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun NHOfflineStudioTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkStudioPalette else LightStudioPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.primaryButtonBg,
            onPrimary = palette.primaryButtonFg,
            background = palette.bgPrimary,
            onBackground = palette.textPrimary,
            surface = palette.bgCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgSurface,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle,
        )
    } else {
        lightColorScheme(
            primary = palette.primaryButtonBg,
            onPrimary = palette.primaryButtonFg,
            background = palette.bgPrimary,
            onBackground = palette.textPrimary,
            surface = palette.bgCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgSurface,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = palette.bgPrimary.toArgb()
                window.navigationBarColor = palette.bgPrimary.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalStudioPalette provides palette) {
        MaterialTheme(colorScheme = colorScheme, typography = StudioTypography, content = content)
    }
}
