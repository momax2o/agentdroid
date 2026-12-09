package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Test tag prefix of each menu row: `"stack_menu_<name>"`. */
const val StackMenuTagPrefix = "stack_menu_"

/** What the stack menu offers right now. Left and right are on screen, so they already account for RTL. */
data class StackMenuOptions(
    val canMoveLeft: Boolean,
    val canMoveRight: Boolean,
    /** Move up and Move down are for Today only. */
    val showVertical: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

/** The things the stack menu can do. Each one closes the menu first. */
class StackMenuActions(
    val onAdd: () -> Unit,
    val onMoveLeft: () -> Unit,
    val onMoveRight: () -> Unit,
    val onMoveUp: () -> Unit,
    val onMoveDown: () -> Unit,
    /** Opens the current widget's own settings (size, colours, its configure screen). */
    val onSettings: () -> Unit,
    val onRemoveWidget: () -> Unit,
    val onRemoveStack: () -> Unit,
)

/**
 * The stack menu (R19, R20): add a widget, move the current widget left or
 * right, move the stack up or down on Today, remove the widget, remove the
 * stack. Opened from the edit-mode options button, from a long-press on the
 * dots, or from the "Stack options" accessibility action.
 *
 * The widget's own settings sit just above the removals.
 * A bottom sheet in its own window. Rows are 48dp or taller with 16sp text, and
 * the two removals sit 16dp away from everything else and from each other. Both
 * removals only offer an Undo: the caller defers the actual deletion (R20).
 */
@Composable
fun StackMenu(
    options: StackMenuOptions,
    actions: StackMenuActions,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            GlassSheet(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                onDismissRequest = onDismiss,
            ) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MenuRow(
                        tag = "add",
                        label = stringResource(HomeR.string.home_stack_add),
                        onClick = { onDismiss(); actions.onAdd() },
                    )
                    MenuRow(
                        tag = "move_left",
                        label = stringResource(HomeR.string.home_stack_move_left),
                        enabled = options.canMoveLeft,
                        onClick = { onDismiss(); actions.onMoveLeft() },
                    )
                    MenuRow(
                        tag = "move_right",
                        label = stringResource(HomeR.string.home_stack_move_right),
                        enabled = options.canMoveRight,
                        onClick = { onDismiss(); actions.onMoveRight() },
                    )
                    if (options.showVertical) {
                        MenuRow(
                            tag = "move_up",
                            label = stringResource(HomeR.string.home_stack_move_up),
                            enabled = options.canMoveUp,
                            onClick = { onDismiss(); actions.onMoveUp() },
                        )
                        MenuRow(
                            tag = "move_down",
                            label = stringResource(HomeR.string.home_stack_move_down),
                            enabled = options.canMoveDown,
                            onClick = { onDismiss(); actions.onMoveDown() },
                        )
                    }
                    MenuRow(
                        tag = "settings",
                        label = stringResource(HomeR.string.home_stack_settings),
                        onClick = { onDismiss(); actions.onSettings() },
                    )
                    // Removals: 16dp apart from everything else (the column adds 8dp of its own).
                    Spacer(Modifier.height(8.dp))
                    MenuRow(
                        tag = "remove_widget",
                        label = stringResource(HomeR.string.home_stack_remove_widget),
                        onClick = { onDismiss(); actions.onRemoveWidget() },
                    )
                    Spacer(Modifier.height(8.dp))
                    MenuRow(
                        tag = "remove_stack",
                        label = stringResource(HomeR.string.home_stack_remove),
                        onClick = { onDismiss(); actions.onRemoveStack() },
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuRow(tag: String, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(StackMenuTagPrefix + tag)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = label, style = GlassTheme.typography.body)
    }
}
