package com.mohabfawzy.agentdroid.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PageKind { Agents, Today, Apps, Artifacts }

/**
 * A page of the pager. [appsIndex] only means something for [PageKind.Apps]
 * (which Your apps page); it is 0 for the others.
 */
@Serializable
data class PageRef(val kind: PageKind, val appsIndex: Int = 0) {
    /**
     * A stable, Bundle-saveable identity for this page (pager keys, saved UI
     * state). [PageRef] itself is not Bundle-saveable. Not serialized: it has
     * no backing field.
     */
    val key: String get() = "${kind.name}:$appsIndex"
}

val DefaultPages: List<PageRef> = listOf(
    PageRef(PageKind.Agents),
    PageRef(PageKind.Today),
    PageRef(PageKind.Apps, 0),
    PageRef(PageKind.Artifacts),
)

/**
 * How the app drawer lays out its apps: [Grid] is the A-Z grid with letter sections (today's
 * drawer), [Dense] the same with more, smaller icons per row, [List] one app per row under the
 * same letter sections.
 */
@Serializable
enum class DrawerView { Grid, Dense, List }

@Serializable
data class HomeSettings(
    val aiEnabled: Boolean = true,
    val pages: List<PageRef> = DefaultPages,
    val hiddenPages: Set<PageRef> = emptySet(),
    val homePage: PageRef = PageRef(PageKind.Today),
    val dockSize: Int = 4, // 4 or 5
    val drawerView: DrawerView = DrawerView.Grid,
)

@Serializable
sealed interface HomeItem {
    @Serializable
    @SerialName("app")
    data class App(val key: String) : HomeItem

    @Serializable
    @SerialName("folder")
    data class Folder(val folderId: String) : HomeItem

    @Serializable
    @SerialName("stack")
    data class Stack(val stackId: String) : HomeItem
}

@Serializable
data class GridEntry(
    val id: String,
    val page: Int,
    val x: Int,
    val y: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val item: HomeItem,
)

/** App or Folder only. */
@Serializable
data class DockEntry(val position: Int, val item: HomeItem)

@Serializable
data class FolderEntry(val id: String, val label: String, val keys: List<String>)

@Serializable
data class HomeLayout(
    val dock: List<DockEntry> = emptyList(),
    val grid: List<GridEntry> = emptyList(),
    val folders: List<FolderEntry> = emptyList(),
    /** Stack IDs, top to bottom. */
    val today: List<String> = emptyList(),
    val seeded: Boolean = false,
)

/**
 * What Home looked like just before a home-screen import was confirmed, so Undo can put it back
 * exactly. Written in the same update as the import itself.
 */
@Serializable
data class ImportUndo(val settings: HomeSettings, val layout: HomeLayout)

/** A claude.ai artifact the owner pinned to the Artifacts page. [url] is normalised and https. */
@Serializable
data class PinnedArtifactEntry(
    val id: String,
    val title: String,
    val url: String,
    val pinnedAt: Long,
)

@Serializable
data class AgentdroidData(
    val schemaVersion: Int = 1,
    val settings: HomeSettings = HomeSettings(),
    val layout: HomeLayout = HomeLayout(),
    val ai: AiSettings = AiSettings(),
    val importUndo: ImportUndo? = null,
    /** Pinned artifacts, in pin order. Absent in files written before Plan 5b. */
    val artifacts: List<PinnedArtifactEntry> = emptyList(),
)
