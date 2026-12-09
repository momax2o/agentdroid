package com.mohabfawzy.agentdroid.ui.home.edit

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.DrawerView
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassChip
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.glass.wallpaper.DotFieldWallpaper
import com.mohabfawzy.agentdroid.home.pages.PageRow
import com.mohabfawzy.agentdroid.home.pages.addAppsPage
import com.mohabfawzy.agentdroid.home.pages.movePage
import com.mohabfawzy.agentdroid.home.pages.pageRows
import com.mohabfawzy.agentdroid.home.pages.removeAppsPage
import com.mohabfawzy.agentdroid.home.pages.setHomePage
import com.mohabfawzy.agentdroid.home.pages.setPageHidden
import com.mohabfawzy.agentdroid.home.pages.withoutAppsPage
import de.mm20.launcher2.ui.launcher.sheets.WidgetPickerSheet
import de.mm20.launcher2.widgets.Widget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.mohabfawzy.agentdroid.ai.R as AiR
import com.mohabfawzy.agentdroid.home.R as HomeR
import com.mohabfawzy.agentdroid.ui.ai.AiSettingsActivity
import com.mohabfawzy.agentdroid.ui.importer.HomeImportActivity

/** Test tags of the Pages sheet: `"<prefix><PageRef.key>"`. */
const val PagesUpTag = "pages_up_"
const val PagesDownTag = "pages_down_"
const val PagesHideTag = "pages_hide_"
const val PagesHomeTag = "pages_home_"
const val PagesRemoveTag = "pages_remove_"
const val PagesAddTag = "pages_add"

/** Test tags of the Home settings sheet. */
const val SettingsAiTag = "settings_ai"
const val SettingsClaudeTag = "settings_claude"
const val SettingsImportTag = "settings_import"
const val SettingsKeyboardTag = "settings_keyboard"
const val SettingsAllTag = "settings_all"
const val SettingsDockTagPrefix = "settings_dock_"
const val SettingsDrawerTagPrefix = "settings_drawer_"

/** Test tags of the Wallpaper sheet. */
const val WallpaperDotFieldTag = "wallpaper_dot_field"
const val WallpaperChooseTag = "wallpaper_choose"

/**
 * A Glass bottom sheet in its own window, the host of every edit-mode sheet: a tap on the
 * scrim or on the handle closes it. It is at most 90% of the screen tall (the body should
 * scroll with `weight(1f, fill = false)`). The scrim is a sibling of the sheet, so it has
 * no semantics of its own and never merges the sheet's nodes.
 */
@Composable
internal fun EditSheetWindow(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val dismissed by rememberUpdatedState(onDismiss)
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { dismissed() } })
            GlassSheet(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .navigationBarsPadding()
                    // A tap on the sheet itself must not reach the scrim behind it.
                    .pointerInput(Unit) { detectTapGestures { } },
                onDismissRequest = onDismiss,
                content = content,
            )
        }
    }
}

@Composable
internal fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        style = GlassTheme.typography.title,
        modifier = modifier.semantics { heading() },
    )
}

// Widgets --------------------------------------------------------------------------

/**
 * The Widgets sheet: upstream's picker. What is picked becomes a new stack ([WidgetAdder]);
 * the sheet closes either way.
 */
@Composable
fun WidgetsSheet(expanded: Boolean, onPicked: (Widget) -> Unit, onDismiss: () -> Unit) {
    WidgetPickerSheet(
        expanded = expanded,
        onWidgetSelected = onPicked,
        onDismiss = onDismiss,
    )
}

// Wallpaper ------------------------------------------------------------------------

/**
 * Starts the system wallpaper picker (R29). False when no app answers
 * `Intent.ACTION_SET_WALLPAPER`.
 */
internal fun startWallpaperPicker(start: (Intent) -> Unit): Boolean =
    try {
        start(Intent(Intent.ACTION_SET_WALLPAPER))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

/**
 * The Wallpaper sheet (R29): "Dot field" ([applyDotField], Plan 2's renderer) and "Choose a
 * wallpaper…" (the system picker). The full picker is Plan 6. While the dot field renders both
 * buttons are off; a failure leaves the sheet open with a toast, success closes it.
 */
@Composable
fun WallpaperSheet(
    onDismiss: () -> Unit,
    applyDotField: suspend (Context) -> Result<Unit> = { DotFieldWallpaper.apply(it) },
    startPicker: (Context, (Intent) -> Unit) -> Boolean = { _, start -> startWallpaperPicker(start) },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    EditSheetWindow(onDismiss) {
        WallpaperSheetContent(
            busy = busy,
            onDotField = {
                busy = true
                scope.launch {
                    val result = applyDotField(context)
                    busy = false
                    if (result.isSuccess) {
                        onDismiss()
                    } else {
                        Toast.makeText(context, HomeR.string.home_wallpaper_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onChoose = {
                if (startPicker(context) { context.startActivity(it) }) {
                    onDismiss()
                } else {
                    Toast.makeText(context, HomeR.string.home_wallpaper_no_picker, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

@Composable
internal fun WallpaperSheetContent(busy: Boolean, onDotField: () -> Unit, onChoose: () -> Unit) {
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetTitle(stringResource(HomeR.string.home_edit_wallpaper))
        GlassButton(
            text = stringResource(HomeR.string.home_wallpaper_dot_field),
            onClick = onDotField,
            style = GlassButtonStyle.Secondary,
            icon = GlassIcons.Grid,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().testTag(WallpaperDotFieldTag),
        )
        GlassButton(
            text = stringResource(HomeR.string.home_wallpaper_choose),
            onClick = onChoose,
            style = GlassButtonStyle.Secondary,
            icon = GlassIcons.Image,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().testTag(WallpaperChooseTag),
        )
    }
}

// Pages ----------------------------------------------------------------------------

/**
 * The Pages sheet (R28), bound to [prefs]: every page in order with Move up and down,
 * Show or Hide, and Set as Home; "Add an apps page" and, on an empty Your apps page, "Remove
 * this empty page". The rules are `PageEdits`; this only draws them and writes the result.
 *
 * A removal renumbers later Your apps pages in the layout and in the settings. They are two
 * writes (the layout first), so for a moment the pages after the removed one show their
 * neighbour's apps; both are done within one frame or two.
 */
@Composable
fun PagesSheet(prefs: AgentdroidPrefs, onDismiss: () -> Unit) {
    val settings by prefs.settings.collectAsState(initial = null)
    val layout by prefs.layout.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    EditSheetWindow(onDismiss) {
        val s = settings
        val l = layout
        if (s == null || l == null) return@EditSheetWindow
        PagesSheetContent(
            rows = remember(s, l) { pageRows(s, l) },
            appsPages = remember(s) { s.pages.count { it.kind == PageKind.Apps } },
            actions = PagesActions(
                onMove = { page, delta -> scope.launch { prefs.updateSettings { it.movePage(page, delta) } } },
                onSetHidden = { page, hidden -> scope.launch { prefs.updateSettings { it.setPageHidden(page, hidden) } } },
                onSetHome = { page -> scope.launch { prefs.updateSettings { it.setHomePage(page) } } },
                onRemove = { page ->
                    scope.launch {
                        // Re-check against what is stored now: a stale tap removes nothing.
                        if (removeAppsPage(prefs.settings.first(), prefs.layout.first(), page) != null) {
                            prefs.updateLayout { it.withoutAppsPage(page.appsIndex) }
                            prefs.updateSettings { it.withoutAppsPage(page) }
                        }
                    }
                },
                onAdd = { scope.launch { prefs.updateSettings { it.addAppsPage() } } },
            ),
        )
    }
}

/** What the Pages sheet can do. */
class PagesActions(
    val onMove: (PageRef, delta: Int) -> Unit,
    val onSetHidden: (PageRef, hidden: Boolean) -> Unit,
    val onSetHome: (PageRef) -> Unit,
    val onRemove: (PageRef) -> Unit,
    val onAdd: () -> Unit,
)

@Composable
private fun pageName(page: PageRef, appsPages: Int): String = when (page.kind) {
    PageKind.Agents -> stringResource(HomeR.string.home_page_agents)
    PageKind.Today -> stringResource(HomeR.string.home_page_today)
    PageKind.Artifacts -> stringResource(HomeR.string.home_page_artifacts)
    PageKind.Apps ->
        if (appsPages > 1) stringResource(HomeR.string.home_page_apps_n, page.appsIndex + 1)
        else stringResource(HomeR.string.home_page_apps)
}

/** The sheet's content for [rows]; "Add an apps page" is the primary action, at the bottom. */
@Composable
internal fun PagesSheetContent(rows: List<PageRow>, appsPages: Int, actions: PagesActions) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        SheetTitle(stringResource(HomeR.string.home_pages_title))
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            rows.forEach { row -> PageRowItem(row, appsPages, actions) }
        }
        GlassButton(
            text = stringResource(HomeR.string.home_pages_add_apps),
            onClick = actions.onAdd,
            icon = GlassIcons.Plus,
            modifier = Modifier
                .padding(top = 16.dp, bottom = 16.dp)
                .fillMaxWidth()
                .testTag(PagesAddTag),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageRowItem(row: PageRow, appsPages: Int, actions: PagesActions) {
    val name = pageName(row.ref, appsPages)
    val key = row.ref.key
    val hideA11y = stringResource(
        if (row.hidden) HomeR.string.home_pages_show_a11y else HomeR.string.home_pages_hide_a11y,
        name,
    )
    val homeA11y = stringResource(HomeR.string.home_pages_set_home_a11y, name)
    val removeA11y = stringResource(HomeR.string.home_pages_remove_a11y, name)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = name,
                style = GlassTheme.typography.bodyStrong,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (row.isHome) {
                BasicText(
                    text = stringResource(HomeR.string.home_pages_is_home),
                    style = GlassTheme.typography.meta.copy(color = GlassTheme.colors.textPrimary),
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .border(1.dp, GlassTheme.colors.outlineStrong, GlassTheme.shapes.pill)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassIconButton(
                icon = GlassIcons.Up,
                contentDescription = stringResource(HomeR.string.home_pages_move_up_a11y, name),
                onClick = { actions.onMove(row.ref, -1) },
                enabled = row.canMoveUp,
                modifier = Modifier.testTag(PagesUpTag + key),
            )
            GlassIconButton(
                icon = GlassIcons.Up,
                contentDescription = stringResource(HomeR.string.home_pages_move_down_a11y, name),
                onClick = { actions.onMove(row.ref, 1) },
                enabled = row.canMoveDown,
                modifier = Modifier.rotate(180f).testTag(PagesDownTag + key),
            )
            GlassButton(
                text = stringResource(if (row.hidden) HomeR.string.home_pages_show else HomeR.string.home_pages_hide),
                onClick = { actions.onSetHidden(row.ref, !row.hidden) },
                style = GlassButtonStyle.Secondary,
                enabled = row.hidden || row.canHide,
                modifier = Modifier
                    .testTag(PagesHideTag + key)
                    .semantics { contentDescription = hideA11y },
            )
            if (!row.isHome) {
                GlassButton(
                    text = stringResource(HomeR.string.home_pages_set_home),
                    onClick = { actions.onSetHome(row.ref) },
                    style = GlassButtonStyle.Secondary,
                    modifier = Modifier
                        .testTag(PagesHomeTag + key)
                        .semantics { contentDescription = homeA11y },
                )
            }
        }
        if (row.canRemove) {
            // A removal: its own line, 16dp clear of the buttons above and the next row.
            GlassButton(
                text = stringResource(HomeR.string.home_pages_remove_apps),
                onClick = { actions.onRemove(row.ref) },
                style = GlassButtonStyle.Danger,
                modifier = Modifier
                    .padding(top = ActionGap)
                    .testTag(PagesRemoveTag + key)
                    .semantics { contentDescription = removeA11y },
            )
        }
    }
}

// Settings -------------------------------------------------------------------------

/**
 * The Home settings sheet (R27), bound to [prefs]: the Claude features switch (writes
 * `AgentdroidPrefs.setAiEnabled`), the dock size, "open keyboard with the drawer" (upstream's
 * `searchBarKeyboard`, which lives elsewhere: [openKeyboard] and [onOpenKeyboardChange]) and
 * All settings. Full customization is Plan 6.
 */
@Composable
fun HomeSettingsSheet(
    prefs: AgentdroidPrefs,
    openKeyboard: Boolean,
    onOpenKeyboardChange: (Boolean) -> Unit,
    onAllSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val settings by prefs.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    EditSheetWindow(onDismiss) {
        val s = settings ?: return@EditSheetWindow
        HomeSettingsSheetContent(
            settings = s,
            openKeyboard = openKeyboard,
            onAiChange = { scope.launch { prefs.setAiEnabled(it) } },
            onDockSize = { size -> scope.launch { prefs.updateSettings { it.copy(dockSize = size) } } },
            onDrawerView = { view -> scope.launch { prefs.updateSettings { it.copy(drawerView = view) } } },
            onOpenKeyboardChange = onOpenKeyboardChange,
            onAllSettings = onAllSettings,
            onClaudeSettings = { context.startActivity(Intent(context, AiSettingsActivity::class.java)) },
            onImport = { context.startActivity(Intent(context, HomeImportActivity::class.java)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeSettingsSheetContent(
    settings: HomeSettings,
    openKeyboard: Boolean,
    onAiChange: (Boolean) -> Unit,
    onDockSize: (Int) -> Unit,
    onDrawerView: (DrawerView) -> Unit,
    onOpenKeyboardChange: (Boolean) -> Unit,
    onAllSettings: () -> Unit,
    onClaudeSettings: () -> Unit = {},
    onImport: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SheetTitle(stringResource(HomeR.string.home_settings_title))
        SwitchRow(
            label = stringResource(HomeR.string.home_settings_ai),
            summary = stringResource(HomeR.string.home_settings_ai_summary),
            checked = settings.aiEnabled,
            onCheckedChange = onAiChange,
            modifier = Modifier.testTag(SettingsAiTag),
        )
        GlassButton(
            text = stringResource(AiR.string.ai_home_settings_claude),
            onClick = onClaudeSettings,
            style = GlassButtonStyle.Secondary,
            icon = GlassIcons.Spark,
            modifier = Modifier.fillMaxWidth().testTag(SettingsClaudeTag),
        )
        GlassButton(
            text = stringResource(HomeR.string.import_settings_entry),
            onClick = onImport,
            style = GlassButtonStyle.Secondary,
            icon = GlassIcons.Image,
            modifier = Modifier.fillMaxWidth().testTag(SettingsImportTag),
        )
        BasicText(
            text = stringResource(HomeR.string.home_settings_dock),
            style = GlassTheme.typography.body,
            modifier = Modifier.padding(top = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (size in listOf(4, 5)) {
                GlassChip(
                    text = stringResource(HomeR.string.home_settings_dock_n, size),
                    selected = settings.dockSize == size,
                    onClick = { onDockSize(size) },
                    modifier = Modifier.testTag(SettingsDockTagPrefix + size),
                )
            }
        }
        BasicText(
            text = stringResource(HomeR.string.home_settings_drawer_view),
            style = GlassTheme.typography.body,
            modifier = Modifier.padding(top = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (view in DrawerView.entries) {
                GlassChip(
                    text = stringResource(
                        when (view) {
                            DrawerView.Grid -> HomeR.string.home_settings_drawer_view_grid
                            DrawerView.Dense -> HomeR.string.home_settings_drawer_view_dense
                            DrawerView.List -> HomeR.string.home_settings_drawer_view_list
                        },
                    ),
                    selected = settings.drawerView == view,
                    onClick = { onDrawerView(view) },
                    modifier = Modifier.testTag(SettingsDrawerTagPrefix + view.name),
                )
            }
        }
        SwitchRow(
            label = stringResource(HomeR.string.home_settings_keyboard),
            summary = null,
            checked = openKeyboard,
            onCheckedChange = onOpenKeyboardChange,
            modifier = Modifier.testTag(SettingsKeyboardTag),
        )
        GlassButton(
            text = stringResource(HomeR.string.home_settings_all),
            onClick = onAllSettings,
            style = GlassButtonStyle.Secondary,
            icon = GlassIcons.Gear,
            modifier = Modifier.padding(top = 8.dp).fillMaxWidth().testTag(SettingsAllTag),
        )
    }
}

/**
 * A labelled switch: the whole row toggles (at least 56dp tall), and its state is the
 * thumb's side and the track's fill, not a colour alone. No red: this is not a warning.
 */
@Composable
private fun SwitchRow(
    label: String,
    summary: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlassTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(text = label, style = GlassTheme.typography.body)
            if (summary != null) BasicText(text = summary, style = GlassTheme.typography.meta)
        }
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 32.dp)
                .clip(CircleShape)
                .background(if (checked) colors.actionFill else colors.fieldFill)
                .border(1.dp, colors.outlineStrong, CircleShape),
        ) {
            Box(
                modifier = Modifier
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(4.dp)
                    .size(24.dp)
                    .background(if (checked) colors.onActionFill else colors.textSecondary, CircleShape),
            )
        }
    }
}

/** The clear space before a destructive or bottom action: the Glass `dangerGap`, 16dp. */
internal val ActionGap = 16.dp
