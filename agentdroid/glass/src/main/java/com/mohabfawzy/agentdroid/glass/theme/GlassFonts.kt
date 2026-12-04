package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.ui.text.font.FontFamily

/**
 * The three Glass families.
 *
 * TODO(Task 1b: fonts pending owner OK): this is the one place the real bundled
 * fonts plug in. Replace the three bodies below with:
 *  - doto: `FontFamily(Font(R.font.doto, FontWeight(800), variationSettings =
 *    FontVariation.Settings(FontVariation.weight(800))))`
 *  - hostGrotesk: the variable `R.font.host_grotesk` at weights 400/500/600/700,
 *    each with `FontVariation.Settings(FontVariation.weight(w))`
 *  - plexArabic: the four static `R.font.ibm_plex_sans_arabic_*` files, mapped to
 *    400/500/600/700 (Doto's 800 resolves to the Bold file)
 *
 * Until then each family is a different system family, so code that swaps a
 * style from one to another (the Arabic swap) is still genuinely tested.
 */
object GlassFonts {
    /** Dot-matrix display face. Stand-in: monospace. */
    val doto: FontFamily = FontFamily.Monospace

    /** Text face. Stand-in: sans-serif. */
    val hostGrotesk: FontFamily = FontFamily.SansSerif

    /** Arabic-script face. Stand-in: the platform default. */
    val plexArabic: FontFamily = FontFamily.Default
}
