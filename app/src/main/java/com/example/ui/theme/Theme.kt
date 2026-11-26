package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val OrbitronFontFamily = FontFamily(
    Font(R.font.orbitron, FontWeight.SemiBold),
    Font(R.font.orbitron, FontWeight.Bold),
    Font(R.font.orbitron, FontWeight.ExtraBold)
)

val RajdhaniFontFamily = FontFamily(
    Font(R.font.rajdhani, FontWeight.Medium),
    Font(R.font.rajdhani, FontWeight.SemiBold),
    Font(R.font.rajdhani, FontWeight.Bold)
)

val VazirmatnFontFamily = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn, FontWeight.Medium),
    Font(R.font.vazirmatn, FontWeight.Bold),
    Font(R.font.vazirmatn, FontWeight.Black)
)

object StrikeZoneColors {
    val BgDark = Color(0xFF0A0E14)
    val PanelDark = Color(0xE60D131E)
    val PanelBorder = Color(0x33FFFFFF)
    val Gold = Color(0xFFF5B82E)
    val GoldOrange = Color(0xFFFF8800)
    val Cyan = Color(0xFF38BDF8)
    val TeamBlue = Color(0xFF38BDF8)
    val TeamRed = Color(0xFFEF4444)
    val MythicPurple = Color(0xFFD946EF)
    val MythicCyan = Color(0xFF22D3EE)
    val HealGreen = Color(0xFF22C55E)
    val TextPrimary = Color(0xFFF3F6FA)
    val TextSecondary = Color(0xFFA4B5C9)
}

private val StrikeZoneDarkScheme = darkColorScheme(
    primary = StrikeZoneColors.Gold,
    onPrimary = Color(0xFF090D14),
    secondary = StrikeZoneColors.Cyan,
    onSecondary = Color(0xFF061322),
    tertiary = StrikeZoneColors.MythicPurple,
    background = StrikeZoneColors.BgDark,
    onBackground = StrikeZoneColors.TextPrimary,
    surface = Color(0xFF0F1622),
    onSurface = StrikeZoneColors.TextPrimary,
    surfaceVariant = Color(0xFF172133),
    onSurfaceVariant = StrikeZoneColors.TextSecondary,
    error = StrikeZoneColors.TeamRed
)

private val StrikeZoneTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = OrbitronFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp
    ),
    titleLarge = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp
    ),
    titleMedium = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp
    ),
    labelLarge = TextStyle(
        fontFamily = RajdhaniFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = RajdhaniFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp
    )
)

@Composable
fun StrikeZoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StrikeZoneDarkScheme,
        typography = StrikeZoneTypography,
        content = content
    )
}
