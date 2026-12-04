package com.mohabfawzy.agentdroid.ui.home

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import com.mohabfawzy.agentdroid.ui.home.edit.RemovalActions
import com.mohabfawzy.agentdroid.home.undo.undoTimeoutMillis

/** The edit-mode controller of the Home on screen. */
val LocalEditMode: ProvidableCompositionLocal<EditModeController> =
    staticCompositionLocalOf { error("No EditModeController provided: compose inside HomeComponent") }

/** The Home view model. */
val LocalHomeVM: ProvidableCompositionLocal<HomeVM> =
    staticCompositionLocalOf { error("No HomeVM provided: compose inside HomeComponent") }

/** One undo queue per [HomeComponent]. */
val LocalUndoQueue: ProvidableCompositionLocal<UndoQueue> =
    staticCompositionLocalOf { error("No UndoQueue provided: compose inside HomeComponent") }

/** Every removal on Home, as one held action on [LocalUndoQueue]. */
val LocalRemovalActions: ProvidableCompositionLocal<RemovalActions> =
    staticCompositionLocalOf { error("No RemovalActions provided: compose inside HomeComponent") }

/**
 * What the held undo offer hides right now (`UndoQueue.current.hiddenKeys`):
 * entry IDs, widget IDs and `"dock:<position>"`.
 */
val LocalHiddenKeys: ProvidableCompositionLocal<Set<String>> = compositionLocalOf { emptySet() }

/** How long an undo offer is held, from the accessibility timeout. */
val LocalUndoTimeoutMillis: ProvidableCompositionLocal<Long> = staticCompositionLocalOf { 5_000L }

/**
 * The tap alternatives to Home's gestures (R6), for the search bar menu (Task 6)
 * and anything else composed outside [HomeComponent]. Provided by
 * `SharedLauncherActivity` in launcher mode only; null everywhere else.
 */
interface HomeMenuActions {
    /** Closes the drawer if it is open, then enters edit mode. */
    fun editHome()

    /** Pulls down the notification shade. */
    fun openNotifications()

    /** Locks the phone, or explains the missing permission. */
    fun lockScreen()
}

val LocalHomeMenuActions: ProvidableCompositionLocal<HomeMenuActions?> = staticCompositionLocalOf { null }

/**
 * The undo hold: the platform's recommended timeout for content with text and
 * controls (API 29+), never below 5 s.
 */
fun homeUndoTimeoutMillis(context: Context): Long {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 5_000L
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return 5_000L
    val recommended = manager.getRecommendedTimeoutMillis(
        5_000,
        AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
    )
    return undoTimeoutMillis(recommended)
}
