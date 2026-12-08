package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Dark Mode Brand & Orthodox Heritage Palette
val DeepNavyCanvas = Color(0xFF0B0F19)
val ElevatedCardDark = Color(0xFF111827)
val ElevatedSurfaceDark = Color(0xFF172033)
val SubtleBorderDark = Color(0xFF1F2937)

val HeritageGoldRaw = Color(0xFFF59E0B)
val HeritageGoldLight = Color(0xFFFBBF24)
val HeritageGoldDark = Color(0xFFB45309)
val HeritageGoldContainerDark = Color(0xFF3A2809)

val ComplianceEmeraldRaw = Color(0xFF10B981)
val ComplianceEmeraldContainerDark = Color(0xFF063527)

val AlertCrimson = Color(0xFFEF4444)
val AlertCrimsonContainerDark = Color(0xFF3E1216)

val AuditSapphireRaw = Color(0xFF38BDF8)
val AuditSapphireContainerDark = Color(0xFF0C2D42)

val TextPrimaryDark = Color(0xFFF8FAFC)
val TextSecondaryDark = Color(0xFF94A3B8)

// Light Mode Palette — Crisp Black, White & Green
val LightCanvas = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF4F6F4)
val LightBorder = Color(0xFFD4D8D5)
val LightOutlineVariant = Color(0xFFE6EAE7)
val LightPrimaryGreen = Color(0xFF15803D)
val LightEmeraldAccent = Color(0xFF16A34A)
val LightGreenContainer = Color(0xFFDCFCE7)
val LightGreenDeep = Color(0xFF052E16)
val LightBlackAccent = Color(0xFF111111)
val LightBlackContainer = Color(0xFFEDEDED)
val TextPrimaryLight = Color(0xFF0A0A0A)
val TextSecondaryLight = Color(0xFF3F3F46)

// Theme-adaptive semantic accents:
// - Dark Mode: Gold / Emerald / Sapphire
// - Light Mode: Crisp Green / Vibrant Emerald / Rich Black
val HeritageGold: Color
    @Composable get() = MaterialTheme.colorScheme.primary

val ComplianceEmerald: Color
    @Composable get() = MaterialTheme.colorScheme.tertiary

val AuditSapphire: Color
    @Composable get() = MaterialTheme.colorScheme.secondary

// Minimal Luminous Login Screen Tokens (Black, White & Green)
val LoginCanvasLight = Color(0xFFFFFFFF)
val LoginCardSurface = Color(0xFFFFFFFF)
val LoginCardBorder = Color(0xFFE4E7E4)
val LoginIndigoGlow = Color(0xFF15803D)
val LoginIndigoGlowSoft = Color(0xFF4ADE80)
val LoginBrandIndigo = Color(0xFF15803D)
val LoginTextPrimary = Color(0xFF0A0A0A)
val LoginTextMuted = Color(0xFF404040)
val LoginPlaceholder = Color(0xFF737373)
val LoginInputBorder = Color(0xFFD4D8D5)
val LoginDivider = Color(0xFFE6EAE7)
val LoginButtonGradientTop = Color(0xFF1F1F1F)
val LoginButtonGradientBottom = Color(0xFF000000)
val GoogleBrandBlue = Color(0xFF4285F4)
val GoogleBrandRed = Color(0xFFEA4335)
val GoogleBrandYellow = Color(0xFFFBBC05)
val GoogleBrandGreen = Color(0xFF34A853)

// Opening Intro Full-Screen Gradient Palette
val IntroGradientDarkTop = Color(0xFF061322)
val IntroGradientDarkMid = Color(0xFF0B2C3D)
val IntroGradientDarkBottom = Color(0xFF0A4736)
val IntroGlowDark = Color(0xFFF59E0B)

val IntroGradientLightTop = Color(0xFF063D29)
val IntroGradientLightMid = Color(0xFF106A3E)
val IntroGradientLightBottom = Color(0xFF071F17)
val IntroGlowLight = Color(0xFF4ADE80)
val IntroTextOnGradient = Color(0xFFFFFFFF)
val IntroSubtleOnGradient = Color(0xFFD1FAE5)
val IntroBadgeBg = Color(0x2EFFFFFF)
val IntroBadgeBorder = Color(0x52FFFFFF)
val AiComposerSendBlue = Color(0xFF1A73E8)


