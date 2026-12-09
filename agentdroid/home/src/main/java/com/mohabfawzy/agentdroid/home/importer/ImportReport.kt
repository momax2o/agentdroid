package com.mohabfawzy.agentdroid.home.importer

import com.mohabfawzy.agentdroid.data.DetectedKind
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings

/** An installed app, by key and name, as the matcher sees it. */
data class InstalledApp(val key: String, val label: String)

enum class UnmatchedReason {
    /** Nothing installed has that name, even roughly. */
    NotInstalled,

    /** Two installed apps have that name (for example a work-profile copy), so neither was chosen. */
    Ambiguous,

    /** The dock holds five at most. */
    NoRoom,
}

/** Where something was seen: a 1-based screenshot page, the dock, or inside a named folder. */
data class Place(val page: Int? = null, val dock: Boolean = false, val folder: String? = null)

/** A name that was read but not placed. */
data class Unmatched(val label: String, val reason: UnmatchedReason, val place: Place)

/** A name that was read and matched. [approximate] means the spelling was not exact: a guess to check. */
data class MatchedApp(val read: String, val appLabel: String, val key: String, val approximate: Boolean)

/** Something the import could not read. Pages are 1-based; rows and columns 0-based. */
sealed interface Unreadable {
    data class Icon(val page: Int, val row: Int?, val col: Int?) : Unreadable
    data class DockIcon(val position: Int) : Unreadable
    data class Folder(val name: String, val page: Int?) : Unreadable

    /** A folder was shown open but no folder with that name was on a page or the dock. */
    data class FolderNotOnAPage(val name: String) : Unreadable
    data object Dock : Unreadable
}

/** Something Agentdroid has no place for. */
data class Unsupported(val label: String?, val kind: DetectedKind, val page: Int?)

/** Pages are 1-based; rows and columns 0-based. */
sealed interface ImportChange {
    data class Moved(
        val label: String,
        val fromPage: Int,
        val fromRow: Int,
        val fromCol: Int,
        val toPage: Int,
        val toRow: Int,
        val toCol: Int,
    ) : ImportChange

    data class PositionNotRead(val label: String, val page: Int) : ImportChange

    /** A source page held more than a page can; its overflow went onto one more page after it. */
    data class ExtraPage(val afterPage: Int) : ImportChange
    data class DockSize(val from: Int, val to: Int) : ImportChange
    data class WidgetNotAdded(val label: String?, val page: Int, val spanX: Int, val spanY: Int) : ImportChange
    data class KeptStacks(val count: Int) : ImportChange
}

data class ImportedCounts(val pages: Int, val apps: Int, val dockItems: Int, val folders: Int)

/**
 * What the import found and what it will do, in the terms the report screen shows (spec 8.10).
 * Nothing in here is applied: it describes a plan.
 */
data class ImportReport(
    /** How many screenshots were sent to Claude. */
    val imageCount: Int,
    /** False when no dock was visible; the current dock then stays. */
    val dockRead: Boolean,
    val imported: ImportedCounts,
    val matched: List<MatchedApp>,
    val changes: List<ImportChange>,
    val unreadable: List<Unreadable>,
    val unmatched: List<Unmatched>,
    val unsupported: List<Unsupported>,
)

/** The home that Confirm would write, and the report that explains it. */
data class ImportPlan(
    val settings: HomeSettings,
    val layout: HomeLayout,
    val report: ImportReport,
    /** False when nothing usable was read; there is then nothing to confirm. */
    val hasChanges: Boolean,
)
