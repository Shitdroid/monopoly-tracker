package com.monopolytracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.monopolytracker.R

val BoardGreen = Color(0xFF1B6B4A)
val BoardGreenDark = Color(0xFF114632)
val BoardPaper = Color(0xFFF4EFE3)
val AccentGold = Color(0xFFE0B93C)

private val LightColors = lightColorScheme(
    primary = BoardGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE9DC),
    onPrimaryContainer = BoardGreenDark,
    secondary = Color(0xFF8A5A2B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF2E1CC),
    onSecondaryContainer = Color(0xFF3A2410),
    tertiary = AccentGold,
    background = BoardPaper,
    onBackground = Color(0xFF1E1C18),
    surface = Color(0xFFFFFBF4),
    onSurface = Color(0xFF1E1C18),
    surfaceVariant = Color(0xFFE9E2D5),
    onSurfaceVariant = Color(0xFF4B463E),
    error = Color(0xFFB3261E),
    onError = Color.White,
    outline = Color(0xFF7C766B)
)

private val BengaliFamily = FontFamily(
    Font(R.font.noto_sans_bengali, weight = FontWeight.Normal),
    Font(R.font.noto_sans_bengali, weight = FontWeight.Medium),
    Font(R.font.noto_sans_bengali, weight = FontWeight.SemiBold),
    Font(R.font.noto_sans_bengali, weight = FontWeight.Bold)
)

private val AppTypography: Typography = Typography().let { base ->
    Typography(
        displayLarge = base.displayLarge.copy(fontFamily = BengaliFamily),
        displayMedium = base.displayMedium.copy(fontFamily = BengaliFamily),
        displaySmall = base.displaySmall.copy(fontFamily = BengaliFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = BengaliFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = BengaliFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = BengaliFamily),
        titleLarge = base.titleLarge.copy(fontFamily = BengaliFamily),
        titleMedium = base.titleMedium.copy(fontFamily = BengaliFamily),
        titleSmall = base.titleSmall.copy(fontFamily = BengaliFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = BengaliFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = BengaliFamily),
        bodySmall = base.bodySmall.copy(fontFamily = BengaliFamily),
        labelLarge = base.labelLarge.copy(fontFamily = BengaliFamily),
        labelMedium = base.labelMedium.copy(fontFamily = BengaliFamily),
        labelSmall = base.labelSmall.copy(fontFamily = BengaliFamily)
    )
}

@Composable
fun MonopolyTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content
    )
}
