package com.samyukt.replyghost.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object GhostColors {
    val Obsidian = Color(0xFF0D0F14)
    val Slate = Color(0xFF161A23)
    val Steel = Color(0xFF1F2533)
    val NightEdge = Color(0xFF2A3142)
    val Violet = Color(0xFF8B5CF6)
    val Lavender = Color(0xFFC4B5FD)
    val Mint = Color(0xFF34D399)
    val Coral = Color(0xFFFB7185)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)

    // ReplyGhost 4 tone pill accents
    val ToneShort = Color(0xFF38BDF8)
    val ToneFunny = Color(0xFFFBBF24)
    val ToneProfessional = Color(0xFF8B5CF6)
    val ToneDecline = Color(0xFFFB7185)
}

private val MidnightGhostScheme = darkColorScheme(
    primary = GhostColors.Violet,
    onPrimary = Color.White,
    secondary = GhostColors.Mint,
    onSecondary = GhostColors.Obsidian,
    tertiary = GhostColors.Lavender,
    background = GhostColors.Obsidian,
    onBackground = GhostColors.TextPrimary,
    surface = GhostColors.Slate,
    onSurface = GhostColors.TextPrimary,
    surfaceVariant = GhostColors.Steel,
    onSurfaceVariant = GhostColors.TextSecondary,
    outline = GhostColors.NightEdge,
    error = GhostColors.Coral
)

private val GhostTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        color = GhostColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = GhostColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        color = GhostColors.TextPrimary
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        color = GhostColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = GhostColors.TextPrimary
    )
)

@Composable
fun ReplyGhostTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MidnightGhostScheme,
        typography = GhostTypography,
        content = content
    )
}
