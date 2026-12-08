package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val WkuDarkColorScheme = darkColorScheme(
    primary = HeritageGoldRaw,
    onPrimary = DeepNavyCanvas,
    primaryContainer = HeritageGoldContainerDark,
    onPrimaryContainer = HeritageGoldLight,
    secondary = AuditSapphireRaw,
    onSecondary = DeepNavyCanvas,
    secondaryContainer = AuditSapphireContainerDark,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = ComplianceEmeraldRaw,
    onTertiary = DeepNavyCanvas,
    tertiaryContainer = ComplianceEmeraldContainerDark,
    onTertiaryContainer = Color(0xFFA7F3D0),
    error = AlertCrimson,
    onError = Color.White,
    errorContainer = AlertCrimsonContainerDark,
    onErrorContainer = Color(0xFFFECACA),
    background = DeepNavyCanvas,
    onBackground = TextPrimaryDark,
    surface = ElevatedCardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = ElevatedSurfaceDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = SubtleBorderDark,
    outlineVariant = Color(0xFF283548)
)

private val WkuLightColorScheme = lightColorScheme(
    primary = LightPrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = LightGreenContainer,
    onPrimaryContainer = LightGreenDeep,
    secondary = LightBlackAccent,
    onSecondary = Color.White,
    secondaryContainer = LightBlackContainer,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = LightEmeraldAccent,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = LightGreenDeep,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightCanvas,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFECEFEC),
    surfaceContainerHighest = Color(0xFFE2E6E3),
    outline = LightBorder,
    outlineVariant = LightOutlineVariant
)

val WkuShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun WkuAuditTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WkuDarkColorScheme else WkuLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        val lastAppliedDark = androidx.compose.runtime.remember { booleanArrayOf(false) }
        DisposableEffect(view, darkTheme) {
            if (lastAppliedDark[0] != darkTheme) {
                lastAppliedDark[0] = darkTheme
                val window = (view.context as? Activity)?.window
                val wantLightBars = !darkTheme
                if (window != null) {
                    view.post {
                        val insetsController = WindowCompat.getInsetsController(window, view)
                        insetsController.isAppearanceLightStatusBars = wantLightBars
                        insetsController.isAppearanceLightNavigationBars = wantLightBars
                    }
                }
            }
            onDispose {}
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = WkuTypography,
        shapes = WkuShapes,
        content = content
    )
}
