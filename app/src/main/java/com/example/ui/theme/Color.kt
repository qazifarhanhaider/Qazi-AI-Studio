package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Core Obsidian Dark Cinema Studio Palette
val ObsidianBg = Color(0xFF070711)
val ObsidianSurface = Color(0xFF0F1021)
val ObsidianSurfaceElevated = Color(0xFF171932)
val ObsidianSurfaceHighest = Color(0xFF212445)
val ObsidianOutline = Color(0xFF2D315B)

// Primary & Secondary Brand Accents (Purple + Electric Blue)
val RoyalPurple = Color(0xFF8B5CF6)
val RoyalPurpleDeep = Color(0xFF6D28D9)
val ElectricBlue = Color(0xFF00D2FF)
val ElectricBlueDeep = Color(0xFF2563EB)
val CyanGlow = Color(0xFF38BDF8)
val NeonViolet = Color(0xFFC084FC)

// Semantic Status Colors
val EmeraldSuccess = Color(0xFF10B981)
val AmberWarning = Color(0xFFF59E0B)
val CoralError = Color(0xFFEF4444)

// Text Colors
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFFB4BBD6)
val TextMuted = Color(0xFF7B83A6)

// Reusable Studio Gradients
val StudioPurpleBlueGradient = Brush.linearGradient(
    colors = listOf(RoyalPurple, ElectricBlueDeep, ElectricBlue)
)

val StudioCardBorderGradient = Brush.linearGradient(
    colors = listOf(
        RoyalPurple.copy(alpha = 0.55f),
        ElectricBlue.copy(alpha = 0.35f),
        RoyalPurpleDeep.copy(alpha = 0.20f)
    )
)

val StudioSubtleSurfaceGradient = Brush.verticalGradient(
    colors = listOf(
        ObsidianSurfaceElevated.copy(alpha = 0.92f),
        ObsidianSurface.copy(alpha = 0.96f)
    )
)

val StudioHeroScrim = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        ObsidianBg.copy(alpha = 0.65f),
        ObsidianBg
    )
)
