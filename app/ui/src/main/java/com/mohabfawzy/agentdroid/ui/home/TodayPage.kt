package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Plan 3 Task 3 replaces this stub with the Today page (greeting, waiting,
 * timeline, stacks). The stub already attaches [scroll], so Home reads its
 * edges from a real (here: unscrollable) page.
 */
@Composable
fun TodayPage(scroll: ScrollState, editMode: Boolean, modifier: Modifier) {
    Box(modifier.verticalScroll(scroll))
}
