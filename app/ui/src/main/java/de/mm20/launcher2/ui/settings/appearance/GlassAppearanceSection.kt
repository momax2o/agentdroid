package de.mm20.launcher2.ui.settings.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.mohabfawzy.agentdroid.glass.R as GlassR
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import kotlinx.coroutines.launch

/** The Glass block at the top of Appearance settings. */
@Composable
fun GlassAppearanceSection(onApplyDotField: suspend () -> Result<Unit>) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Result<Unit>?>(null) }
    PreferenceCategory(stringResource(GlassR.string.glass_settings_section)) {
        Preference(
            title = stringResource(GlassR.string.glass_theme_info_title),
            summary = stringResource(GlassR.string.glass_theme_info_summary),
        )
        Preference(
            title = stringResource(GlassR.string.glass_dot_field_title),
            summary = stringResource(
                when {
                    result == null -> GlassR.string.glass_dot_field_summary
                    result!!.isSuccess -> GlassR.string.glass_dot_field_applied
                    else -> GlassR.string.glass_dot_field_failed
                }
            ),
            onClick = { scope.launch { result = onApplyDotField() } },
        )
    }
}
