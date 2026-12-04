package de.mm20.launcher2.ui.component

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassMotion
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.layout.BottomReversed
import de.mm20.launcher2.ui.theme.transparency.transparency

/**
 * The search bar: a glass pill, at least 56dp tall. Action icons passed in
 * [menu] and [actions] bring their own 48dp targets.
 */
@Composable
fun SearchBar(
    modifier: Modifier = Modifier,
    style: SearchBarStyle,
    level: SearchBarLevel,
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocus: () -> Unit = {},
    onUnfocus: () -> Unit = {},
    reverse: Boolean = false,
    darkColors: Boolean = false,
    readOnly: Boolean = false,
    menu: @Composable RowScope.() -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit = {},
    onKeyboardActionGo: (KeyboardActionScope.() -> Unit)? = null
) {

    val transition = updateTransition(level, label = "Searchbar")
    val context = LocalContext.current
    val glass = GlassTheme.colors
    val reduceMotion = GlassTheme.reduceMotion
    val surfaceOpacity = MaterialTheme.transparency.surface

    fun opacityFor(level: SearchBarLevel): Float = when {
        level == SearchBarLevel.Active -> surfaceOpacity
        style != SearchBarStyle.Transparent -> 1f
        level == SearchBarLevel.Resting -> 0f
        else -> 1f
    }

    // Read while drawing (see LauncherCard): the fade repaints the pill and
    // rebuilds nothing.
    val backgroundOpacity = transition.animateFloat(
        label = "backgroundOpacity",
        transitionSpec = { GlassMotion.fade(reduceMotion) },
    ) { opacityFor(it) }

    val contentColor by transition.animateColor(
        label = "textColor",
        transitionSpec = { GlassMotion.fade(reduceMotion) },
    ) {
        when {
            style != SearchBarStyle.Transparent -> MaterialTheme.colorScheme.onSurface
            it == SearchBarLevel.Resting -> if (darkColors) Color(0, 0, 0, 180) else Color.White
            else -> MaterialTheme.colorScheme.onSurface
        }
    }

    val opacity = transition.animateFloat(
        label = "opacity",
        transitionSpec = { GlassMotion.fade(reduceMotion) },
    ) {
        if (style == SearchBarStyle.Hidden && it == SearchBarLevel.Resting) 0f
        else 1f
    }

    // Over the wallpaper (no glass behind it) the placeholder follows the content colour.
    val placeholderColor =
        if (style == SearchBarStyle.Transparent && level == SearchBarLevel.Resting) contentColor
        else glass.textSecondary

    LauncherCard(
        modifier = modifier.graphicsLayer { alpha = opacity.value },
        backgroundOpacity = { backgroundOpacity.value },
        shadow = opacityFor(level) == 1f,
        // A full pill at the 56dp resting height; 28dp corners when actions grow the card.
        shape = RoundedCornerShape(28.dp),
        overlay = true,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor
        ) {
            Column(
                verticalArrangement = if (reverse) Arrangement.BottomReversed else Arrangement.Top
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        modifier = Modifier.padding(start = 16.dp, end = 12.dp),
                        painter = painterResource(R.drawable.search_24px),
                        contentDescription = null,
                        tint = placeholderColor
                    )
                    BasicTextField(
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged {
                                if (it.hasFocus) onFocus()
                            }
                            .focusRequester(focusRequester)
                            .semantics {
                                contentDescription = context.getString(R.string.search_bar_placeholder)
                            },
                        textStyle = GlassTheme.typography.body.copy(
                            color = contentColor
                        ),
                        singleLine = true,
                        value = value,
                        onValueChange = onValueChange,
                        cursorBrush = SolidColor(glass.textPrimary),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Go,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.None,
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = onKeyboardActionGo,
                        ),
                        readOnly = readOnly,
                        // The field itself is a 48dp target; the placeholder shares its box.
                        decorationBox = { innerTextField ->
                            Box(
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (value.isEmpty()) {
                                    Text(
                                        modifier = Modifier.fillMaxWidth(),
                                        text = stringResource(R.string.search_bar_placeholder),
                                        style = GlassTheme.typography.body,
                                        color = placeholderColor
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        menu()
                    }
                }
                this.actions()
            }
        }
    }
}

enum class SearchBarLevel: Comparable<SearchBarLevel> {
    /**
     * The default, "hidden" state, when the launcher is in its initial state (scroll position is 0
     * and search is closed)
     */
    Resting,

    /**
     * When the search is open but there is no content behind the search bar (scroll position is 0)
     */
    Active,

    /**
     * When there is content below the search bar which requires the search bar to be raised above
     * this content (scroll position is not 0)
     */
    Raised
}
