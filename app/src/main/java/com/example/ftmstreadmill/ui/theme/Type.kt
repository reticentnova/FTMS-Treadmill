package com.example.ftmstreadmill.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.ftmstreadmill.R

/** Barlow is modeled on highway signs: plain, sturdy and readable at a distance. */
val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_semibold, FontWeight.Bold),
)

/** The semi-condensed cut, used for every number so readouts fit and line up. */
val BarlowNumerals = FontFamily(Font(R.font.barlow_semicondensed_semibold, FontWeight.SemiBold))

private val base = Typography()

/** Material's letter spacing is set for Roboto and looks stretched in Barlow, so it goes back to zero. */
private fun TextStyle.barlow(weight: FontWeight? = null) =
    copy(fontFamily = Barlow, fontWeight = weight ?: fontWeight, letterSpacing = 0.sp)

val FtmsTypography = Typography(
    displayLarge = base.displayLarge.barlow(FontWeight.SemiBold),
    displayMedium = base.displayMedium.barlow(FontWeight.SemiBold),
    displaySmall = base.displaySmall.barlow(FontWeight.SemiBold),
    headlineLarge = base.headlineLarge.barlow(FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.barlow(FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.barlow(FontWeight.SemiBold),
    titleLarge = base.titleLarge.barlow(FontWeight.SemiBold),
    titleMedium = base.titleMedium.barlow(FontWeight.SemiBold),
    titleSmall = base.titleSmall.barlow(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.barlow(),
    bodyMedium = base.bodyMedium.barlow(),
    bodySmall = base.bodySmall.barlow(),
    labelLarge = base.labelLarge.barlow(FontWeight.SemiBold),
    labelMedium = base.labelMedium.barlow(FontWeight.Medium),
    labelSmall = base.labelSmall.barlow(FontWeight.Medium),
)

/** Number styles: semi-condensed with tabular figures, so values don't jitter as they change. */
object Numerals {
    private val numeral = TextStyle(
        fontFamily = BarlowNumerals,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
        letterSpacing = (-0.01).em,
    )

    /** The biggest number on any screen: time left in glanceable mode. */
    val hero = numeral.copy(fontSize = 128.sp, lineHeight = 124.sp)

    /** Speed and incline readouts. */
    val display = numeral.copy(fontSize = 96.sp, lineHeight = 92.sp)

    /** The interval countdown inside the ring. */
    val ring = numeral.copy(fontSize = 64.sp, lineHeight = 64.sp)

    /** Target tiles. */
    val headline = numeral.copy(fontSize = 40.sp, lineHeight = 42.sp)

    /** Stepper values and secondary metrics. */
    val title = numeral.copy(fontSize = 26.sp, lineHeight = 30.sp)

    /** Inline numbers in rows and lists. */
    val body = numeral.copy(fontSize = 17.sp, lineHeight = 22.sp)
}
