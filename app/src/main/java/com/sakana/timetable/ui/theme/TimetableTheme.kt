package com.sakana.timetable.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.sakana.timetable.data.prefs.ThemeMode

// User's Personal Signature Palette
val MistSeaTeal = Color(0xFF4A777D)        // 雾海青
val MistSeaTealLight = Color(0xFF6B9BA2)
val MistSeaTealDeep = Color(0xFF33575C)
val KoiCoral = Color(0xFFFF7868)           // 锦鲤珊瑚橙
val KoiCoralSoft = Color(0xFFFF9A8E)
val KoiCoralDeep = Color(0xFFE05747)

@Immutable
data class TimetableColors(
    val isDark: Boolean,
    val canvasBackground: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val glassTint: Color,
    val glassTintStrong: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val labelPrimary: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val divider: Color,
    val gridLine: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val auroraTeal: Color,
    val auroraCoral: Color,
    val auroraSky: Color,
)

private val LightTimetableColors = TimetableColors(
    isDark = false,
    canvasBackground = Color(0xFFF3F6F8),
    surfaceCard = Color(0xCCFFFFFF),
    surfaceElevated = Color(0xE8FFFFFF),
    glassTint = Color(0x7AEBEFF5),
    glassTintStrong = Color(0xB8F7F9FC),
    primaryAccent = MistSeaTeal,
    secondaryAccent = KoiCoral,
    labelPrimary = Color(0xFF152026),
    labelSecondary = Color(0xFF546670),
    labelTertiary = Color(0xFF8396A0),
    divider = Color(0x18152026),
    gridLine = Color(0x142A4248),
    success = Color(0xFF2F8E6E),
    warning = Color(0xFFD9822B),
    danger = Color(0xFFD94B4B),
    auroraTeal = Color(0x3D4A777D),
    auroraCoral = Color(0x2EFF7868),
    auroraSky = Color(0x2B7DB5C9),
)

private val DarkTimetableColors = TimetableColors(
    isDark = true,
    canvasBackground = Color(0xFF0A0E11),
    surfaceCard = Color(0x99161D22),
    surfaceElevated = Color(0xCC1C252C),
    glassTint = Color(0x36141A20),
    glassTintStrong = Color(0x6E182027),
    primaryAccent = Color(0xFF6DA3AA),
    secondaryAccent = Color(0xFFFF8677),
    labelPrimary = Color(0xFFF2F6F8),
    labelSecondary = Color(0xFFA0B1BA),
    labelTertiary = Color(0xFF6C7E88),
    divider = Color(0x24FFFFFF),
    gridLine = Color(0x1A90B6BD),
    success = Color(0xFF4CC39A),
    warning = Color(0xFFF2A65A),
    danger = Color(0xFFFF6B6B),
    auroraTeal = Color(0x3B4A777D),
    auroraCoral = Color(0x28FF7868),
    auroraSky = Color(0x223E7890),
)

val LocalTimetableColors = staticCompositionLocalOf { LightTimetableColors }

object TimetableTheme {
    val colors: TimetableColors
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
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val customColors = if (isDark) DarkTimetableColors else LightTimetableColors

    val materialColors = if (isDark) {
        darkColorScheme(
            primary = customColors.primaryAccent,
            secondary = customColors.secondaryAccent,
            background = customColors.canvasBackground,
            surface = customColors.surfaceElevated,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = customColors.labelPrimary,
            onSurface = customColors.labelPrimary,
        )
    } else {
        lightColorScheme(
            primary = customColors.primaryAccent,
            secondary = customColors.secondaryAccent,
            background = customColors.canvasBackground,
            surface = customColors.surfaceElevated,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = customColors.labelPrimary,
            onSurface = customColors.labelPrimary,
        )
    }

    CompositionLocalProvider(LocalTimetableColors provides customColors) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = Typography(),
            content = content,
        )
    }
}
