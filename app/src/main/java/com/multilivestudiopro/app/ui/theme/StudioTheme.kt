package com.multilivestudiopro.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * International broadcast production palette inspired by professional switchers
 * (matte obsidian surfaces, restrained hairlines, crisp tally green/red semantics).
 */
object StudioColors {
    val Canvas = Color(0xFF07090D)
    val Surface = Color(0xFF10141B)
    val SurfaceElevated = Color(0xFF171D26)
    val SurfaceHighlight = Color(0xFF202836)
    val Hairline = Color(0xFF252D3B)
    val HairlineStrong = Color(0xFF344054)

    val TextPrimary = Color(0xFFF3F6FA)
    val TextSecondary = Color(0xFF98A4B6)
    val TextMuted = Color(0xFF667387)

    val OnAirGreen = Color(0xFF16A34A)
    val OnAirGreenBright = Color(0xFF4ADE80)
    val OnAirGreenTint = Color(0xFF0D2818)

    val LiveRed = Color(0xFFDC2626)
    val LiveRedBright = Color(0xFFF87171)
    val LiveRedTint = Color(0xFF2D1214)

    val ActionBlue = Color(0xFF2563EB)
    val ActionBlueBright = Color(0xFF60A5FA)

    val WarnAmber = Color(0xFFD97706)
    val WarnAmberBright = Color(0xFFFBBF24)

    val FacebookBlue = Color(0xFF1877F2)
    val YouTubeRed = Color(0xFFFF0033)
    val TikTokTeal = Color(0xFF25F4EE)
}

private val StudioColorScheme = darkColorScheme(
    background = StudioColors.Canvas,
    surface = StudioColors.Surface,
    surfaceVariant = StudioColors.SurfaceElevated,
    primary = StudioColors.ActionBlue,
    secondary = StudioColors.OnAirGreen,
    tertiary = StudioColors.WarnAmber,
    error = StudioColors.LiveRed,
    onBackground = StudioColors.TextPrimary,
    onSurface = StudioColors.TextPrimary,
    onSurfaceVariant = StudioColors.TextSecondary,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onError = Color.White,
    outline = StudioColors.Hairline,
    outlineVariant = StudioColors.HairlineStrong
)

private val StudioTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        letterSpacing = (-0.2).sp,
        color = StudioColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = StudioColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = StudioColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = StudioColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.3.sp,
        color = StudioColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        color = StudioColors.TextSecondary
    )
)

@Composable
fun MultiLiveStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = StudioTypography,
        content = content
    )
}
