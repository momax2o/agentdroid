package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Where a widget stack sits: on Today (full width) or in a Your apps grid. */
enum class StackPlacement { Today, Grid }

/** Plan 3 Task 5 replaces this stub with the widget stack [stackId]. */
@Composable
fun WidgetStackSlot(stackId: String, editMode: Boolean, placement: StackPlacement, modifier: Modifier) {
    Box(modifier)
}
