package com.mohabfawzy.agentdroid.preferences

import de.mm20.launcher2.preferences.LauncherSettingsData
import de.mm20.launcher2.preferences.migrations.Migration7
import de.mm20.launcher2.preferences.migrations.Migration8
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration8Test {
    @Test
    fun turnsForceThemedIconsOffOnce() = runBlocking {
        val old = LauncherSettingsData(schemaVersion = 7, iconsForceThemed = true, iconsThemed = true)
        val migration = Migration8()
        assertTrue(migration.shouldMigrate(old))
        val migrated = migration.migrate(old)
        assertEquals(8, migrated.schemaVersion)
        assertFalse(migrated.iconsForceThemed)
        assertTrue("themed icons stay on for apps that ship one", migrated.iconsThemed)
        assertFalse("the owner's later choice is kept", migration.shouldMigrate(migrated.copy(iconsForceThemed = true)))
    }

    @Test
    fun aSchema6InstallEndsWithNativeFallback() = runBlocking {
        var data = LauncherSettingsData(schemaVersion = 6)
        for (m in listOf(Migration7(), Migration8())) if (m.shouldMigrate(data)) data = m.migrate(data)
        assertEquals(8, data.schemaVersion)
        assertFalse(data.iconsForceThemed)
    }

    @Test
    fun freshInstallDefaultsToNativeFallback() {
        assertFalse(LauncherSettingsData().iconsForceThemed)
        assertEquals(8, LauncherSettingsData().schemaVersion)
    }
}
