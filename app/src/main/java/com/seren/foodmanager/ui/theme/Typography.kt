package com.seren.foodmanager.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.seren.foodmanager.R

val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

// Look "Fresco e pulito": un solo carattere, Manrope, dal regular all'extra-bold.
private val ManropeGoogle = GoogleFont("Manrope")

val ManropeFamily = FontFamily(
    Font(googleFont = ManropeGoogle, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = ManropeGoogle, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = ManropeGoogle, fontProvider = provider, weight = FontWeight.SemiBold),
    Font(googleFont = ManropeGoogle, fontProvider = provider, weight = FontWeight.Bold),
    Font(googleFont = ManropeGoogle, fontProvider = provider, weight = FontWeight.ExtraBold),
)

private fun style(size: Int, weight: FontWeight, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = ManropeFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em
)

val Typography = Typography(
    displayLarge   = style(40, FontWeight.ExtraBold, 46, -0.02),
    displayMedium  = style(34, FontWeight.ExtraBold, 40, -0.02),
    displaySmall   = style(30, FontWeight.ExtraBold, 36, -0.02),
    headlineLarge  = style(30, FontWeight.ExtraBold, 36, -0.02),
    headlineMedium = style(26, FontWeight.ExtraBold, 32, -0.015),
    headlineSmall  = style(22, FontWeight.Bold, 28, -0.01),
    titleLarge     = style(20, FontWeight.Bold, 26, -0.01),
    titleMedium    = style(16, FontWeight.Bold, 22),
    titleSmall     = style(14, FontWeight.Bold, 20),
    bodyLarge      = style(16, FontWeight.Normal, 24),
    bodyMedium     = style(14, FontWeight.Normal, 20),
    bodySmall      = style(12, FontWeight.Normal, 16),
    labelLarge     = style(14, FontWeight.SemiBold, 20),
    labelMedium    = style(12, FontWeight.SemiBold, 16),
    labelSmall     = style(11, FontWeight.SemiBold, 16, 0.02),
)
