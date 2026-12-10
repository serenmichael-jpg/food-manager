package com.seren.foodmanager.ui.theme

import androidx.compose.ui.graphics.Color

// ── Palette principale: Sage Green + Warm Terracotta ──────────────────────────

// Modern Hearth Palette
val ModernSage    = Color(0xFF32632E) // Primary
val ModernSaffron = Color(0xFFE67E22) // Secondary / Accent
val ModernCream   = Color(0xFFFDF9F0) // Background
val ModernSand    = Color(0xFFF7F3EA) // Surface
val ModernStone   = Color(0xFF1C1C17) // Text
val ModernSuccess = Color(0xFF4A7C44)
val ModernError   = Color(0xFFE74C3C)

// ── Light Color Scheme tokens ─────────────────────────────────────────────────
val LightPrimary           = ModernSage
val LightOnPrimary         = Color.White
val LightPrimaryContainer  = ModernSage.copy(alpha = 0.12f)
val LightOnPrimaryContainer= ModernSage

val LightSecondary         = ModernSaffron
val LightOnSecondary       = Color.White
val LightSecondaryContainer= ModernSaffron.copy(alpha = 0.12f)
val LightOnSecondaryContainer = ModernSaffron

val LightTertiary          = ModernSuccess
val LightOnTertiary        = Color.White
val LightTertiaryContainer  = ModernSuccess.copy(alpha = 0.12f)
val LightOnTertiaryContainer= ModernSuccess

val LightBackground        = ModernCream
val LightOnBackground      = ModernStone
val LightSurface           = ModernSand
val LightOnSurface         = ModernStone
val LightSurfaceVariant    = ModernSand
val LightOnSurfaceVariant  = ModernStone.copy(alpha = 0.7f)
val LightOutline           = ModernStone.copy(alpha = 0.15f)
val LightError             = ModernError
val LightOnError           = Color.White
val LightErrorContainer    = Color(0xFFFFDAD6)
val LightOnErrorContainer  = Color(0xFF410002)

// ── Dark Color Scheme tokens ──────────────────────────────────────────────────
val DarkPrimary            = Color(0xFFB2CDB7)
val DarkOnPrimary          = Color(0xFF1C3D2A)
val DarkPrimaryContainer   = ModernSage
val DarkOnPrimaryContainer = Color(0xFFB2CDB7)

val DarkSecondary          = ModernSaffron
val DarkOnSecondary        = Color(0xFF4A2F12)
val DarkSecondaryContainer = Color(0xFF6E3F10)
val DarkOnSecondaryContainer = Color(0xFFFFDCC0)

val DarkTertiary           = Color(0xFFB1D19C)
val DarkOnTertiary         = Color(0xFF1E370F)
val DarkTertiaryContainer  = Color(0xFF354E25)
val DarkOnTertiaryContainer= Color(0xFFCDEDA4)

val DarkBackground         = Color(0xFF1C1B17) // Dark Stone
val DarkOnBackground       = ModernCream
val DarkSurface            = Color(0xFF262521)
val DarkOnSurface          = ModernCream
val DarkSurfaceVariant     = Color(0xFF32312A)
val DarkOnSurfaceVariant   = ModernSand
val DarkOutline            = Color(0xFF4A4942)
val DarkError              = Color(0xFFFFB4AB)
val DarkOnError            = Color(0xFF690005)
val DarkErrorContainer     = Color(0xFF93000A)
val DarkOnErrorContainer   = Color(0xFFFFDAD6)
