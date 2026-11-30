package com.example.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.ThemeMode

@Immutable
data class LedgerSemanticColors(
    val udhaarText: Color,
    val udhaarContainer: Color,
    val udhaarButtonBg: Color,
    val jamaText: Color,
    val jamaContainer: Color,
    val jamaButtonBg: Color,
    val navyHeroStart: Color,
    val navyHeroEnd: Color,
    val goldAccent: Color,
    val goldSoft: Color
)

private val LightLedgerColors = LedgerSemanticColors(
    udhaarText = UdhaarRed,
    udhaarContainer = UdhaarRedLight,
    udhaarButtonBg = Color(0xFFC62828),
    jamaText = JamaGreen,
    jamaContainer = JamaGreenLight,
    jamaButtonBg = Color(0xFF16794B),
    navyHeroStart = DeepNavy,
    navyHeroEnd = DeepNavyElevated,
    goldAccent = Color(0xFFB57800),
    goldSoft = WarmGoldSoft
)

private val DarkLedgerColors = LedgerSemanticColors(
    udhaarText = UdhaarRedDarkText,
    udhaarContainer = UdhaarRedDarkBg,
    udhaarButtonBg = Color(0xFFC62828),
    jamaText = JamaGreenDarkText,
    jamaContainer = JamaGreenDarkBg,
    jamaButtonBg = Color(0xFF16794B),
    navyHeroStart = Color(0xFF15293E),
    navyHeroEnd = Color(0xFF1E3C5C),
    goldAccent = Color(0xFFFFC145),
    goldSoft = Color(0xFF3A2D10)
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

private val LightColorScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = Color.White,
    primaryContainer = SaffronContainerLight,
    onPrimaryContainer = Color(0xFF471500),
    inversePrimary = SaffronDarkAccent,
    secondary = DeepNavy,
    onSecondary = Color.White,
    secondaryContainer = PeacockContainerLight,
    onSecondaryContainer = DeepNavy,
    tertiary = JamaGreen,
    onTertiary = Color.White,
    tertiaryContainer = JamaGreenLight,
    onTertiaryContainer = Color(0xFF0A3D24),
    background = PaperBackgroundLight,
    onBackground = InkPrimaryLight,
    surface = PureCardLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = SandSurfaceVariantLight,
    onSurfaceVariant = InkSecondaryLight,
    surfaceTint = SaffronPrimary,
    inverseSurface = Color(0xFF1F2630),
    inverseOnSurface = Color(0xFFF3F5F8),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE7DFD3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF6F0),
    surfaceContainer = Color(0xFFF4EDE3),
    surfaceContainerHigh = Color(0xFFEDE4D7),
    surfaceContainerHighest = Color(0xFFE6DBC9),
    outline = WarmOutlineLight,
    outlineVariant = Color(0xFFD8CCBC),
    scrim = Color(0xFF000000),
    error = UdhaarRed,
    onError = Color.White,
    errorContainer = UdhaarRedLight,
    onErrorContainer = Color(0xFF6E0E0E)
)

private val DarkColorScheme = darkColorScheme(
    primary = SaffronDarkAccent,
    onPrimary = Color(0xFF3E1300),
    primaryContainer = SaffronContainerDark,
    onPrimaryContainer = Color(0xFFFFDBD0),
    inversePrimary = SaffronPrimary,
    secondary = PeacockLight,
    onSecondary = Color(0xFF0A2640),
    secondaryContainer = PeacockContainerDark,
    onSecondaryContainer = Color(0xFFD5E9FA),
    tertiary = JamaGreenDarkText,
    onTertiary = Color(0xFF05381F),
    tertiaryContainer = JamaGreenDarkBg,
    onTertiaryContainer = Color(0xFFB5F5D4),
    background = SlateBackgroundDark,
    onBackground = InkPrimaryDark,
    surface = SlateCardDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = SlateVariantDark,
    onSurfaceVariant = InkSecondaryDark,
    surfaceTint = SaffronDarkAccent,
    inverseSurface = Color(0xFFF0F2F6),
    inverseOnSurface = Color(0xFF181C22),
    surfaceBright = Color(0xFF2B3645),
    surfaceDim = Color(0xFF0D1117),
    surfaceContainerLowest = Color(0xFF0B0F14),
    surfaceContainerLow = Color(0xFF141B23),
    surfaceContainer = Color(0xFF19212B),
    surfaceContainerHigh = Color(0xFF212B37),
    surfaceContainerHighest = Color(0xFF2A3646),
    outline = SlateOutlineDark,
    outlineVariant = Color(0xFF283342),
    scrim = Color(0xFF000000),
    error = UdhaarRedDarkText,
    onError = Color(0xFF540D0D),
    errorContainer = UdhaarRedDarkBg,
    onErrorContainer = Color(0xFFFFDAD6)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VaniLedgerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val ledgerColors = if (isDark) DarkLedgerColors else LightLedgerColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(isDark) {
            val componentActivity = view.context as? ComponentActivity
            componentActivity?.enableEdgeToEdge(
                statusBarStyle = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                },
                navigationBarStyle = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
            )
            onDispose {}
        }
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes
    ) {
        CompositionLocalProvider(
            LocalLedgerColors provides ledgerColors,
            LocalContentColor provides colorScheme.onBackground
        ) {
            Surface(
                color = colorScheme.background,
                contentColor = colorScheme.onBackground
            ) {
                content()
            }
        }
    }
}
