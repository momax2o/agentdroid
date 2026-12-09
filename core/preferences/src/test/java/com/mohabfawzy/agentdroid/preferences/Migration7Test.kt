package com.mohabfawzy.agentdroid.preferences

import de.mm20.launcher2.preferences.ColorScheme
import de.mm20.launcher2.preferences.IconShape
import de.mm20.launcher2.preferences.LauncherSettingsData
import de.mm20.launcher2.preferences.SearchBarStyle
import de.mm20.launcher2.preferences.migrations.Migration7
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration7Test {

    private fun assertGlassValues(data: LauncherSettingsData) {
        assertEquals(7, data.schemaVersion)
        assertEquals(ColorScheme.Dark, data.uiColorScheme)
        assertEquals(false, data.wallpaperBlur)
        assertEquals(SearchBarStyle.Solid, data.searchBarStyle)
        assertEquals(true, data.searchBarBottom)
        assertEquals(true, data.iconsThemed)
        assertEquals(true, data.iconsForceThemed)
        assertEquals(IconShape.RoundedSquare, data.iconsShape)
    }

    @Test
    fun upgradesSchema6ToGlassDefaults() = runBlocking {
        val old = LauncherSettingsData(
            schemaVersion = 6,
            wallpaperBlur = true,
            searchBarBottom = false,
            searchBarStyle = SearchBarStyle.Transparent,
            iconsThemed = false,
            iconsForceThemed = false,
            iconsShape = IconShape.Circle,
            uiColorScheme = ColorScheme.Light,
            searchBarKeyboard = false,
        )
        val migration = Migration7()

        assertTrue(migration.shouldMigrate(old))
        val migrated = migration.migrate(old)

        assertGlassValues(migrated)
        // Unrelated choices survive the migration.
        assertEquals(false, migrated.searchBarKeyboard)
    }

    @Test
    fun leavesSchema7Alone() = runBlocking {
        val current = LauncherSettingsData(schemaVersion = 7, searchBarBottom = false)

        assertFalse(Migration7().shouldMigrate(current))
    }

    @Test
    fun freshInstallIsGlass() {
        // Schema 8 (Migration8) since: same Glass values, but native icons for apps
        // with no themed icon.
        assertGlassValues(LauncherSettingsData().copy(schemaVersion = 7, iconsForceThemed = true))
        assertEquals(8, LauncherSettingsData().schemaVersion)
        assertFalse(LauncherSettingsData().iconsForceThemed)
    }
}
