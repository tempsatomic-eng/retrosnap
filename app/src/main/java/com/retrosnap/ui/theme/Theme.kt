package com.retrosnap.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object RetroPalette {
    val Ink = Color(0xFF090909)
    val SoftBlack = Color(0xFF151311)
    val Cream = Color(0xFFF2E7D3)
    val Amber = Color(0xFFE7B56D)
    val DateOrange = Color(0xFFFFB84D)
    val Mint = Color(0xFFBFE6D5)
    val MintDeep = Color(0xFF8DD4B7)
    val PolaroidAccent = Color(0xFFE2C399)
    val PolaroidPaper = Color(0xFFF1E7D5)
    val PolaroidPaperDeep = Color(0xFFE5D6BF)
    val PolaroidInk = Color(0xFF5C5243)
    val PlateBrass = Color(0xFFC8B08A)
    val PlateGlass = Color(0xFF14140F)
    val PlateSilver = Color(0xFFB9C0C4)
    val DarkroomRed = Color(0xFF5A1410)
    val TlrChrome = Color(0xFFC9C4B8)
    val TlrRed = Color(0xFFB44A3A)
    val TlrBlack = Color(0xFF0B0C0A)
    val InstantPaper = Color(0xFFF7F3EA)
    val InstantInk = Color(0xFF5C5346)
    val Muted = Color(0xFFBFB3A2)
    val Danger = Color(0xFFD46A5E)

    val CreamAlpha70 = Cream.copy(alpha = 0.70f)
    val CreamAlpha45 = Cream.copy(alpha = 0.45f)
    val CreamAlpha25 = Cream.copy(alpha = 0.25f)
    val CreamAlpha12 = Cream.copy(alpha = 0.12f)
}

private val RetroColors = darkColorScheme(
    primary = RetroPalette.Amber,
    onPrimary = RetroPalette.Ink,
    secondary = RetroPalette.Cream,
    onSecondary = RetroPalette.Ink,
    background = RetroPalette.Ink,
    onBackground = RetroPalette.Cream,
    surface = RetroPalette.SoftBlack,
    onSurface = RetroPalette.Cream,
    surfaceVariant = Color(0xFF24201C),
    onSurfaceVariant = RetroPalette.Muted,
    outline = RetroPalette.CreamAlpha45,
    error = RetroPalette.Danger,
    onError = RetroPalette.Cream
)

private val RetroTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 44.sp,
        letterSpacing = 2.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        letterSpacing = 1.3.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 1.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        letterSpacing = 1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 8.sp,
        letterSpacing = 0.8.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp
    )
)

@Composable
fun RetroSnapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RetroColors,
        typography = RetroTypography,
        content = content
    )
}
