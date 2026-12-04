package com.mohabfawzy.agentdroid.home.undo

import android.content.res.Resources
import com.mohabfawzy.agentdroid.home.R

/**
 * The Undo bar's text for a removal: "<label> removed", or "Item removed" when [label]
 * is null or blank (an app that no longer resolves, a widget with no name), so the bar
 * never reads " removed".
 */
fun Resources.undoRemovedLabel(label: String?): String =
    if (label.isNullOrBlank()) getString(R.string.home_undo_removed_item)
    else getString(R.string.home_undo_removed, label)
