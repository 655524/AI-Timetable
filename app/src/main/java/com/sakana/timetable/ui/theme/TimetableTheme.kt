package com.sakana.timetable.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.sakana.timetable.data.prefs.ThemeMode

// User's Personal Signature Colors
val MistSeaTeal = Color(0xFF4A777D)        // 雾海青
val MistSeaTealDark = Color(0xFF6BA6AE)    // 雾海青（深色模式高对比度）
val KoiCoral = Color(0xFFFF7868)           // 锦鲤珊瑚橙
val KoiCoralDark = Color(0xFFFF8879)

@Immutable
data class TimetableExtendedColors(
    val isDark: Boolean,
    val background: Color,
    val secondaryBackground: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val divider: Color,
    val gridLine: Color,
    val labelPrimary: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    /** Primary brand accent (mapped to signature 雾海青 so all Apple Liquid Glass controls adopt it seamlessly) */
    val accentBlue: Color,
    val accentBlueSoftBg: Color,
    val accentBlueSoftText: Color,
    /** Secondary signature highlight (锦鲤珊瑚橙) */
    val accentCoral: Color,
    val accentCoralSoftBg: Color,
    val destructiveRed: Color,
    val successGreen: Color,
    val glassTint: Color,
    val glassTintStrong: Color,
    val glassHighlightTop: Color,
    val glassHighlightBottom: Color,
    val glassActivePill: Color,
    val ringTrack: Color,
)

private val DarkExtendedColors = TimetableExtendedColors(
    isDark = true,
    background = Color(0xFF000000),
    secondaryBackground = Color(0xFF111113),
    cardSurface = Color(0xFF1C1C1E),
    elevatedSurface = Color(0xFF2C2C2E),
    divider = Color(0xFF2C2C2E),
    gridLine = Color(0xFF1F2024),
    labelPrimary = Color(0xFFFFFFFF),
    labelSecondary = Color(0xFF98989F),
    labelTertiary = Color(0xFF636366),
    accentBlue = MistSeaTealDark,
    accentBlueSoftBg = Color(0xFF172C2F),
    accentBlueSoftText = Color(0xFF84BFC7),
    accentCoral = KoiCoralDark,
    accentCoralSoftBg = Color(0xFF361D1B),
    destructiveRed = Color(0xFFFF453A),
    successGreen = Color(0xFF30D158),
    glassTint = Color(0xB81A1A1E),
    glassTintStrong = Color(0xCC1E1E23),
    glassHighlightTop = Color(0x52FFFFFF),
    glassHighlightBottom = Color(0x18FFFFFF),
    glassActivePill = Color(0x26FFFFFF),
    ringTrack = Color(0xFF262629),
)

private val LightExtendedColors = TimetableExtendedColors(
    isDark = false,
    background = Color(0xFFF5F5F7),
    secondaryBackground = Color(0xFFFFFFFF),
    cardSurface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFEBEBF0),
    divider = Color(0xFFE2E2E7),
    gridLine = Color(0xFFECECF0),
    labelPrimary = Color(0xFF111113),
    labelSecondary = Color(0xFF686870),
    labelTertiary = Color(0xFF9A9AA2),
    accentBlue = MistSeaTeal,
    accentBlueSoftBg = Color(0xFFE4F0F2),
    accentBlueSoftText = Color(0xFF396166),
    accentCoral = KoiCoral,
    accentCoralSoftBg = Color(0xFFFFECE9),
    destructiveRed = Color(0xFFFF3B30),
    successGreen = Color(0xFF34C759),
    glassTint = Color(0xAEFFFFFF),
    glassTintStrong = Color(0xC8F8F8FA),
    glassHighlightTop = Color(0xEEFFFFFF),
    glassHighlightBottom = Color(0x30000000),
    glassActivePill = Color(0x18000000),
    ringTrack = Color(0xFFE1E1E6),
)

val LocalTimetableColors = staticCompositionLocalOf { LightExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = MistSeaTealDark,
    onPrimary = Color.White,
    secondary = KoiCoralDark,
    onSecondary = Color.White,
    background = Color(0xFF000000),
    onBackground = Color.White,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFF98989F),
    outline = Color(0xFF38383A),
    error = Color(0xFFFF453A),
)

private val LightColorScheme = lightColorScheme(
    primary = MistSeaTeal,
    onPrimary = Color.White,
    secondary = KoiCoral,
    onSecondary = Color.White,
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF111113),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111113),
    surfaceVariant = Color(0xFFEBEBF0),
    onSurfaceVariant = Color(0xFF686870),
    outline = Color(0xFFD1D1D6),
    error = Color(0xFFFF3B30),
)

private val AppleInspiredTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 54.sp,
        lineHeight = 60.sp,
        letterSpacing = (-1.5).sp
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
)

object TimetableTheme {
    val colors: TimetableExtendedColors
        @Composable get() = LocalTimetableColors.current
}

fun parseHexColor(hex: String, fallback: Color = MistSeaTeal): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

@Composable
fun SakanaTimetableTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val materialScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalTimetableColors provides extendedColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = AppleInspiredTypography,
            content = content,
        )
    }
}
