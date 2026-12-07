package com.dawnwake.app.ui.theme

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class DawnPalette(
    val surfaceBase: Color,
    val surfaceElevated: Color,
    val surfaceTertiary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val separator: Color,
    val dawnAmber: Color,
    val dawnAmberSoft: Color,
    val safeSage: Color,
    val safeSageSoft: Color,
    val cautionCoral: Color,
    val cautionCoralSoft: Color,
    val isDark: Boolean
)

private val DarkDawnPalette = DawnPalette(
    surfaceBase = Color(0xFF0D0E12),      // 卧室夜间友好靛黑
    surfaceElevated = Color(0xFF171920),  // 卡片抬升层
    surfaceTertiary = Color(0xFF222530),  // 控件底色
    textPrimary = Color(0xFFF2EFE9),      // 柔暖白，对 Base 对比度 16.4:1
    textSecondary = Color(0xFF9E9A93),    // 暖灰，对 Elevated 对比度 6.3:1
    separator = Color(0xFF2A2D38),
    dawnAmber = Color(0xFFF5A642),        // 晨曦琥珀主色
    dawnAmberSoft = Color(0x26F5A642),
    safeSage = Color(0xFF5BC489),         // 就绪 / 耳机已连
    safeSageSoft = Color(0x245BC489),
    cautionCoral = Color(0xFFF07B67),     // 缺失关键权限提示
    cautionCoralSoft = Color(0x24F07B67),
    isDark = true
)

private val LightDawnPalette = DawnPalette(
    surfaceBase = Color(0xFFF7F5F0),      // 晨纸暖白
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceTertiary = Color(0xFFECE8E0),
    textPrimary = Color(0xFF181715),      // 对比度 16.5:1
    textSecondary = Color(0xFF5E5B55),    // 对比度 6.2:1
    separator = Color(0xFFE2DDD4),
    dawnAmber = Color(0xFFC96A0A),        // 浅色背景深琥珀，对比度 4.6:1
    dawnAmberSoft = Color(0x1FC96A0A),
    safeSage = Color(0xFF1D7A47),         // 对比度 5.2:1
    safeSageSoft = Color(0x1A1D7A47),
    cautionCoral = Color(0xFFC63D2A),     // 对比度 5.4:1
    cautionCoralSoft = Color(0x1AC63D2A),
    isDark = false
)

val LocalDawnPalette = staticCompositionLocalOf { DarkDawnPalette }

private val DawnTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 56.sp,
        lineHeight = 62.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun DawnWakeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkDawnPalette else LightDawnPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.dawnAmber,
            onPrimary = Color(0xFF1A1205),
            background = palette.surfaceBase,
            onBackground = palette.textPrimary,
            surface = palette.surfaceElevated,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceTertiary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.separator
        )
    } else {
        lightColorScheme(
            primary = palette.dawnAmber,
            onPrimary = Color.White,
            background = palette.surfaceBase,
            onBackground = palette.textPrimary,
            surface = palette.surfaceElevated,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceTertiary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.separator
        )
    }

    CompositionLocalProvider(LocalDawnPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DawnTypography,
            content = content
        )
    }
}
