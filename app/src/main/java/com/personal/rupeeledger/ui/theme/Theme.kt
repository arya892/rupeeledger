package com.personal.rupeeledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.rupeeledger.domain.model.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = MutedOlive,
    onPrimary = WarmIvory,
    primaryContainer = SageGreen,
    onPrimaryContainer = EarthyCharcoal,
    secondary = MutedOliveDeep,
    onSecondary = WarmIvory,
    secondaryContainer = SoftBeige,
    onSecondaryContainer = EarthyCharcoal,
    tertiary = MothersSavingsTint,
    tertiaryContainer = SoftBeige,
    onTertiaryContainer = EarthyCharcoal,
    error = ExpenseRed,
    errorContainer = ExpenseContainerLight,
    background = WarmCream,
    onBackground = EarthyCharcoal,
    surface = WarmIvory,
    onSurface = EarthyCharcoal,
    surfaceVariant = WarmLinenCard,
    onSurfaceVariant = WarmStone,
    outline = LinenBorder,
    outlineVariant = LinenBorder
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkOliveAccent,
    onPrimary = EmeraldOnPrimaryDark,
    primaryContainer = DarkSageCard,
    onPrimaryContainer = DarkCharcoalText,
    secondary = DarkOliveAccent,
    onSecondary = EmeraldOnPrimaryDark,
    secondaryContainer = DarkBeigeCard,
    onSecondaryContainer = DarkCharcoalText,
    tertiary = MothersSavingsTintDark,
    tertiaryContainer = DarkBeigeCard,
    onTertiaryContainer = DarkCharcoalText,
    error = ExpenseRedDark,
    errorContainer = ExpenseContainerDark,
    background = DarkCreamBg,
    onBackground = DarkCharcoalText,
    surface = DarkCard,
    onSurface = DarkCharcoalText,
    surfaceVariant = DarkLinenInset,
    onSurfaceVariant = DarkMutedText,
    outline = DarkBorder,
    outlineVariant = DarkBorder
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp, lineHeight = 42.sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun RupeeLedgerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
