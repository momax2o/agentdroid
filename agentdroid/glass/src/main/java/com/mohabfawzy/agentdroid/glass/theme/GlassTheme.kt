package com.mohabfawzy.agentdroid.glass.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

private val LocalGlassColors = staticCompositionLocalOf { DefaultGlassColors }
private val LocalGlassTypography = staticCompositionLocalOf { glassTypography(arabic = false) }
private val LocalGlassShapes = staticCompositionLocalOf { DefaultGlassShapes }
private val LocalGlassSpacing = staticCompositionLocalOf { DefaultGlassSpacing }
private val LocalGlassReduceMotion = staticCompositionLocalOf { false }

object GlassTheme {
    val colors: GlassColors @Composable get() = LocalGlassColors.current
    val typography: GlassTypography @Composable get() = LocalGlassTypography.current
    val shapes: GlassShapes @Composable get() = LocalGlassShapes.current
    val spacing: GlassSpacing @Composable get() = LocalGlassSpacing.current
    val reduceMotion: Boolean @Composable get() = LocalGlassReduceMotion.current
}

@Composable
fun GlassTheme(
    reduceMotion: Boolean = rememberSystemReduceMotion(),
    arabic: Boolean = isArabic(LocalConfiguration.current.locales[0]),
    content: @Composable () -> Unit,
) {
    val typography = remember(arabic) { glassTypography(arabic) }
    CompositionLocalProvider(
        LocalGlassColors provides DefaultGlassColors,
        LocalGlassTypography provides typography,
        LocalGlassShapes provides DefaultGlassShapes,
        LocalGlassSpacing provides DefaultGlassSpacing,
        LocalGlassReduceMotion provides reduceMotion,
        content = content,
    )
}

/** True when the system animator duration scale is 0 ("remove animations"). */
@Composable
fun rememberSystemReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val state: State<Boolean> = produceState(initialValue = readReduceMotion(resolver), resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                value = readReduceMotion(resolver)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        // The setting may have changed between the initial read and registering.
        value = readReduceMotion(resolver)
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }
    return state.value
}

private fun readReduceMotion(resolver: ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

private val ArabicScriptLanguages = setOf("ar", "fa", "ur")

fun isArabic(locale: Locale): Boolean = locale.language in ArabicScriptLanguages
