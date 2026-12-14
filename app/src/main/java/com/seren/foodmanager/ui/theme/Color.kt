package com.seren.foodmanager.ui.theme

import androidx.compose.ui.graphics.Color

// ── Palette "Fresco e pulito" (mock-up A, dic 2026) ───────────────────────────
// Bianco luminoso, verde deciso, arancio solo come accento.

val FreshGreen      = Color(0xFF1E7A46) // Primary
val FreshGreenSoft  = Color(0xFFD3EBDA) // Indicatore barra in basso, chip
val FreshOrange     = Color(0xFFE8742C) // Accento
val FreshInk        = Color(0xFF111A14) // Testo
val FreshMuted      = Color(0xFF56625A) // Testo secondario
val FreshCard       = Color(0xFFF2F5F1) // Schede / campi
val FreshLine       = Color(0xFFE6ECE5) // Divisori / contorni

// Tinte pastello per le tessere della spesa (sfondo, testo)
val TileGreen       = Color(0xFFDDEFE2) to Color(0xFF123D22)
val TileBlue        = Color(0xFFDCE8F6) to Color(0xFF12304F)
val TileAmber       = Color(0xFFFBEBD3) to Color(0xFF5A3608)
val TileRose        = Color(0xFFF8E0E0) to Color(0xFF5A1A1A)
val TileLilac       = Color(0xFFE7E2F5) to Color(0xFF2E2352)
val TileSand        = Color(0xFFEFEADF) to Color(0xFF3D3423)

val TileGreenDark   = Color(0xFF1F3A29) to Color(0xFFCDEBD6)
val TileBlueDark    = Color(0xFF1D2F44) to Color(0xFFD3E4F7)
val TileAmberDark   = Color(0xFF433218) to Color(0xFFF8E2C2)
val TileRoseDark    = Color(0xFF452426) to Color(0xFFF6D6D6)
val TileLilacDark   = Color(0xFF2E2944) to Color(0xFFE2DCF7)
val TileSandDark    = Color(0xFF38332A) to Color(0xFFEDE6D8)

// ── Light Color Scheme tokens ─────────────────────────────────────────────────
val LightPrimary           = FreshGreen
val LightOnPrimary         = Color.White
val LightPrimaryContainer  = FreshGreenSoft
val LightOnPrimaryContainer= Color(0xFF0B3D20)

val LightSecondary         = FreshOrange
val LightOnSecondary       = Color.White
val LightSecondaryContainer= Color(0xFFFBE3D2)
val LightOnSecondaryContainer = Color(0xFF5A2A08)

val LightTertiary          = Color(0xFF2F6FB0)
val LightOnTertiary        = Color.White
val LightTertiaryContainer  = Color(0xFFDCE8F6)
val LightOnTertiaryContainer= Color(0xFF12304F)

val LightBackground        = Color.White
val LightOnBackground      = FreshInk
val LightSurface           = Color.White
val LightOnSurface         = FreshInk
val LightSurfaceVariant    = FreshCard
val LightOnSurfaceVariant  = FreshMuted
val LightOutline           = Color(0xFFC9D2CA)
val LightOutlineVariant    = FreshLine
val LightError             = Color(0xFFC62828)
val LightOnError           = Color.White
val LightErrorContainer    = Color(0xFFFFDAD6)
val LightOnErrorContainer  = Color(0xFF410002)

// ── Dark Color Scheme tokens ──────────────────────────────────────────────────
val DarkPrimary            = Color(0xFF7FD39E)
val DarkOnPrimary          = Color(0xFF003919)
val DarkPrimaryContainer   = Color(0xFF1F4A30)
val DarkOnPrimaryContainer = Color(0xFFB6F0C8)

val DarkSecondary          = Color(0xFFFFB68A)
val DarkOnSecondary        = Color(0xFF4F2400)
val DarkSecondaryContainer = Color(0xFF6E3810)
val DarkOnSecondaryContainer = Color(0xFFFFDCC6)

val DarkTertiary           = Color(0xFFA6C8F2)
val DarkOnTertiary         = Color(0xFF0B3152)
val DarkTertiaryContainer  = Color(0xFF1D2F44)
val DarkOnTertiaryContainer= Color(0xFFD3E4F7)

val DarkBackground         = Color(0xFF111412)
val DarkOnBackground       = Color(0xFFE6EBE6)
val DarkSurface            = Color(0xFF111412)
val DarkOnSurface          = Color(0xFFE6EBE6)
val DarkSurfaceVariant     = Color(0xFF1D221E)
val DarkOnSurfaceVariant   = Color(0xFFA9B3AB)
val DarkOutline            = Color(0xFF59625B)
val DarkOutlineVariant     = Color(0xFF2C332E)
val DarkError              = Color(0xFFFFB4AB)
val DarkOnError            = Color(0xFF690005)
val DarkErrorContainer     = Color(0xFF93000A)
val DarkOnErrorContainer   = Color(0xFFFFDAD6)
