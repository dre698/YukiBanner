@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.dre698.yuki.banner

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*

private fun flex(weight: FontWeight) = Font(
    resId = R.font.gflex_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
        FontVariation.Setting("ROND", 100f),
    ),
)

private val rounded = FontFamily(
    flex(FontWeight.Normal), flex(FontWeight.Medium), flex(FontWeight.SemiBold), flex(FontWeight.Bold),
)

fun roundedTypography(base: Typography = Typography()): Typography {
    fun TextStyle.r() = copy(fontFamily = rounded)
    return base.copy(
        headlineMedium = base.headlineMedium.r(),
        titleMedium = base.titleMedium.r(),
        bodyLarge = base.bodyLarge.r(),
        bodyMedium = base.bodyMedium.r(),
        bodySmall = base.bodySmall.r(),
        labelLarge = base.labelLarge.r(),
    )
}
