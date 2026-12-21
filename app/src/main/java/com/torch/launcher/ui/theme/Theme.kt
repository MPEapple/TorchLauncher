package com.torch.launcher.ui.theme

import com.torch.launcher.ui.theme.TorchPalette

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private val Dark = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF0A305F),
    primaryContainer = Color(0xFF284777),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFF9FCBDA),
    onSecondary = Color(0xFF06222C),
    secondaryContainer = Color(0xFF1F3745),
    onSecondaryContainer = Color(0xFFC8E6F5),
    tertiary = Color(0xFFDDBBDE),
    onTertiary = Color(0xFF3F2842),
    tertiaryContainer = Color(0xFF573E5A),
    onTertiaryContainer = Color(0xFFFAD7FA),
    background = Color(0xFF101418),
    onBackground = Color(0xFFE1E2E8),
    surface = Color(0xFF101418),
    onSurface = Color(0xFFE1E2E8),
    surfaceVariant = Color(0xFF42474E),
    onSurfaceVariant = Color(0xFFC2C7CF),
    surfaceContainerLowest = Color(0xFF0B0E11),
    surfaceContainerLow = Color(0xFF181C20),
    surfaceContainer = Color(0xFF1C2024),
    surfaceContainerHigh = Color(0xFF262A2F),
    surfaceContainerHighest = Color(0xFF31353A),
    outline = Color(0xFF8C9199),
    outlineVariant = Color(0xFF42474E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val Light = lightColorScheme(
    primary = Color(0xFF4E8F2E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8EFC2),
    onPrimaryContainer = Color(0xFF122A05),
    secondary = Color(0xFF8A6A3C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E0C2),
    onSecondaryContainer = Color(0xFF2C1E07),
    tertiary = Color(0xFF4A6B3A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCEBCE),
    onTertiaryContainer = Color(0xFF0F2007),
    background = TorchPalette.Paper,
    onBackground = TorchPalette.Ink,
    surface = Color(0xFFFFFDF6),
    onSurface = TorchPalette.Ink,
    surfaceVariant = Color(0xFFE8DCC0),
    onSurfaceVariant = Color(0xFF6B5B45),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF5E4),
    surfaceContainer = Color(0xFFF7F0DC),
    surfaceContainerHigh = Color(0xFFF1E8D0),
    surfaceContainerHighest = Color(0xFFEBE0C4),
    outline = Color(0xFFA08B6A),
    outlineVariant = Color(0xFFD9CBA9),
    error = Color(0xFFB3261E),
    onError = Color.White,
)
private val SfTypography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

@Composable
fun SfTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
    }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = SfTypography,
        content = content,
    )
}
