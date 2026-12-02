package com.systekna.zion.clientes.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.systekna.zion.clientes.R

/**
 * Nunito Sans (variável, OFL) embarcada em res/font. Cada peso é uma instância da fonte variável
 * (API 26+ suporta variationSettings), para que 800 e 900 saiam de verdade.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun nunito(peso: Int) = Font(
    resId = R.font.nunito_sans,
    weight = FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso)),
)

val NunitoSans = FontFamily(
    nunito(400), nunito(600), nunito(700), nunito(800), nunito(900),
)

// Escala do design-tokens.md: h1 30/900, h2 23/900, h3 20/900, lg 19, md 18, base 16, sm 15.5, xs 13-14.5, 2xs 11-12.
val ZionTypography = Typography(
    displayLarge = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Black, fontSize = 38.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Black, fontSize = 23.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Normal, fontSize = 19.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 24.sp),
    labelMedium = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, lineHeight = 16.sp),
)
