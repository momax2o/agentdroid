package com.mohabfawzy.agentdroid.glass.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.mohabfawzy.agentdroid.glass.R

/** The three bundled Glass families (see FONTS.md). */
@OptIn(ExperimentalTextApi::class)
object GlassFonts {
    /** Dot-matrix display face, variable, pinned to weight 800. */
    val doto: FontFamily = FontFamily(
        Font(
            R.font.doto,
            FontWeight(800),
            variationSettings = FontVariation.Settings(FontVariation.weight(800)),
        ),
    )

    /** Text face: variable font at 400/500/600/700. */
    val hostGrotesk: FontFamily = FontFamily(
        listOf(400, 500, 600, 700).map { w ->
            Font(
                R.font.host_grotesk,
                FontWeight(w),
                variationSettings = FontVariation.Settings(FontVariation.weight(w)),
            )
        },
    )

    /** Arabic-script face: static files; Doto's 800 resolves to Bold. */
    val plexArabic: FontFamily = FontFamily(
        Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
        Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
        Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
        Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
    )
}
