package com.pico.theelectricfactory.vibelab.theme

import android.content.res.Resources
import android.graphics.Typeface as AndroidTypeface
import android.graphics.fonts.Font as AndroidFont
import android.graphics.fonts.FontFamily as AndroidFontFamily
import android.graphics.fonts.FontStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.pico.theelectricfactory.vibelab.R

/**
 * Onest, with the bundled Chinese font behind it for every glyph Onest does not have.
 *
 * One family in two fonts rather than a family per language: Latin text — a note written in English,
 * the "English" in the language choice — keeps Onest in either language, and Chinese text gets the
 * same Chinese font whichever language the interface is in. Both are variable fonts, entered here
 * once per weight (100–900) so a text style's weight picks the matching instance in each — headings
 * stay as heavy in Chinese as in English. Anything neither covers falls back to the system's
 * sans-serif.
 *
 * `noto_sans_sc.ttf` is Noto Sans SC (SIL OFL 1.1, licence in `assets/licenses/`), cut down with
 * fontTools' `pyftsubset` to the 3,755 common hanzi of GB 2312 level 1, CJK and full-width
 * punctuation, and every character in `values-zh/strings.xml`, with the weight axis kept — about
 * 2 MB instead of 17. A rarer character typed into a note is drawn by the system's font instead.
 */
private fun onestWithChineseFallback(resources: Resources): FontFamily {
    val onest = variableFamily(resources, R.font.onest)
    val chinese = variableFamily(resources, R.font.noto_sans_sc)
    val typeface =
        AndroidTypeface.CustomFallbackBuilder(onest)
            .addCustomFallback(chinese)
            .setSystemFallback("sans-serif")
            .setStyle(FontStyle(FontStyle.FONT_WEIGHT_NORMAL, FontStyle.FONT_SLANT_UPRIGHT))
            .build()
    return FontFamily(Typeface(typeface))
}

private fun variableFamily(resources: Resources, resId: Int): AndroidFontFamily {
    fun instance(weight: Int) =
        AndroidFont.Builder(resources, resId)
            .setWeight(weight)
            .setFontVariationSettings("'wght' $weight")
            .build()
    val builder = AndroidFontFamily.Builder(instance(WEIGHTS.first()))
    WEIGHTS.drop(1).forEach { builder.addFont(instance(it)) }
    return builder.build()
}

private val WEIGHTS = (100..900 step 100).toList()

/** The panels' text colour: a warm near-black, the sticky notes' ink a shade deeper. */
private val LABEL_INK = Color(0xFF2A2321)

@Composable
fun VibeLabTheme(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    val fontFamily = remember(resources) { onestWithChineseFallback(resources) }
    // Dark ink on the glass. The system material is a light, frosted white — in a bright room it
    // all but whitens out, and white labels on it cannot be read.
    // Dark text holds about 15:1 on that white and about 7:1 on the grey it turns in a dim room.
    PicoTheme(
        colorScheme =
            PicoTheme.colorScheme.copy(
                labelPrimary = LABEL_INK,
                labelSecondary = LABEL_INK.copy(alpha = 0.78f),
            ),
        typography = PicoTheme.typography.withFontFamily(fontFamily),
        content = content,
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyLargeMultiline = bodyLargeMultiline.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodyMediumMultiline = bodyMediumMultiline.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        bodyTiny = bodyTiny.copy(fontFamily = fontFamily),
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
    )
