package com.mohabfawzy.agentdroid.home.seams

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Plan 5 draws the pinned WhatsApp card on Today. */
interface PinnedChatCard {
    @Composable
    fun Content(modifier: Modifier)
}

/** Draws nothing and takes no space. */
object NoPinnedChatCard : PinnedChatCard {
    @Composable
    override fun Content(modifier: Modifier) = Unit
}
