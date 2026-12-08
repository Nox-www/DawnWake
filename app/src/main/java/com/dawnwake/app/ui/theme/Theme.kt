package com.dawnwake.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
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
    val sunCore: Color,
    val sunMid: Color,
    val safeSage: Color,
    val safeSageSoft: Color,
    val cautionCoral: Color,
    val cautionCoralSoft: Color,
    val isDark: Boolean
)

// 黑夜模式：深蓝夜空基底（#070D1C），恒定不闪烁
private val NightBluePalette = DawnPalette(
    surfaceBase = Color(0xFF070D1C),
    surfaceElevated = Color(0xFF0E172E),
    surfaceTertiary = Color(0xFF162240),
    textPrimary = Color(0xFFFAF5EC),
    textSecondary = Color(0xFF9AA7C2),
    separator = Color(0x26FAF5EC),
    dawnAmber = Color(0xFFFF9A3C),
    dawnAmberSoft = Color(0x28FF9A3C),
    sunCore = Color(0xFFFFE7C2),
    sunMid = Color(0xFFFF9A3C),
    safeSage = Color(0xFF4ADE80),
    safeSageSoft = Color(0x244ADE80),
    cautionCoral = Color(0xFFFF6B57),
    cautionCoralSoft = Color(0x24FF6B57),
    isDark = true
)

// 白天模式：晨雾浅暖白基底，高对比度深墨蓝字
private val MorningDayPalette = DawnPalette(
    surfaceBase = Color(0xFFF4F1EA),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceTertiary = Color(0xFFEAE5DC),
    textPrimary = Color(0xFF121A2B),
    textSecondary = Color(0xFF566075),
    separator = Color(0x1F121A2B),
    dawnAmber = Color(0xFFD96D18),
    dawnAmberSoft = Color(0x20D96D18),
    sunCore = Color(0xFFFFD8A3),
    sunMid = Color(0xFFF5A352),
    safeSage = Color(0xFF168A4A),
    safeSageSoft = Color(0x1C168A4A),
    cautionCoral = Color(0xFFD14332),
    cautionCoralSoft = Color(0x1CD14332),
    isDark = false
)

val LocalDawnPalette = staticCompositionLocalOf { NightBluePalette }

private val DawnTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 86.sp,
        lineHeight = 92.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-3.0).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun DawnWakeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val target = if (darkTheme) NightBluePalette else MorningDayPalette
    val animSpec = tween<Color>(durationMillis = 650)

    // 仅在黑夜模式与白天模式切换时自然平滑过渡颜色，常态下亮度恒定无波动
    val surfaceBase by animateColorAsState(target.surfaceBase, animSpec, label = "surfaceBase")
    val surfaceElevated by animateColorAsState(target.surfaceElevated, animSpec, label = "surfaceElevated")
    val surfaceTertiary by animateColorAsState(target.surfaceTertiary, animSpec, label = "surfaceTertiary")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "textSecondary")
    val separator by animateColorAsState(target.separator, animSpec, label = "separator")
    val dawnAmber by animateColorAsState(target.dawnAmber, animSpec, label = "dawnAmber")
    val dawnAmberSoft by animateColorAsState(target.dawnAmberSoft, animSpec, label = "dawnAmberSoft")
    val sunCore by animateColorAsState(target.sunCore, animSpec, label = "sunCore")
    val sunMid by animateColorAsState(target.sunMid, animSpec, label = "sunMid")
    val safeSage by animateColorAsState(target.safeSage, animSpec, label = "safeSage")
    val safeSageSoft by animateColorAsState(target.safeSageSoft, animSpec, label = "safeSageSoft")
    val cautionCoral by animateColorAsState(target.cautionCoral, animSpec, label = "cautionCoral")
    val cautionCoralSoft by animateColorAsState(target.cautionCoralSoft, animSpec, label = "cautionCoralSoft")

    val animatedPalette = DawnPalette(
        surfaceBase = surfaceBase,
        surfaceElevated = surfaceElevated,
        surfaceTertiary = surfaceTertiary,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        separator = separator,
        dawnAmber = dawnAmber,
        dawnAmberSoft = dawnAmberSoft,
        sunCore = sunCore,
        sunMid = sunMid,
        safeSage = safeSage,
        safeSageSoft = safeSageSoft,
        cautionCoral = cautionCoral,
        cautionCoralSoft = cautionCoralSoft,
        isDark = darkTheme
    )

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = dawnAmber,
            onPrimary = Color(0xFF140D04),
            background = surfaceBase,
            onBackground = textPrimary,
            surface = surfaceElevated,
            onSurface = textPrimary,
            surfaceVariant = surfaceTertiary,
            onSurfaceVariant = textSecondary,
            outline = separator
        )
    } else {
        lightColorScheme(
            primary = dawnAmber,
            onPrimary = Color.White,
            background = surfaceBase,
            onBackground = textPrimary,
            surface = surfaceElevated,
            onSurface = textPrimary,
            surfaceVariant = surfaceTertiary,
            onSurfaceVariant = textSecondary,
            outline = separator
        )
    }

    CompositionLocalProvider(LocalDawnPalette provides animatedPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DawnTypography,
            content = content
        )
    }
}
