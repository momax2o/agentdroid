package de.mm20.launcher2.preferences.migrations

import androidx.datastore.core.DataMigration
import de.mm20.launcher2.preferences.LauncherSettingsData

/**
 * Agentdroid, owner's call (2026-12-09): an app with no themed (monochrome) icon shows
 * its own icon instead of a forced one-colour silhouette. Turns force-themed icons off
 * once; the owner can turn it back on in Icons settings.
 */
class Migration8 : DataMigration<LauncherSettingsData> {
    override suspend fun cleanUp() {
    }

    override suspend fun shouldMigrate(currentData: LauncherSettingsData): Boolean {
        return currentData.schemaVersion < 8
    }

    override suspend fun migrate(currentData: LauncherSettingsData): LauncherSettingsData {
        return currentData.copy(schemaVersion = 8, iconsForceThemed = false)
    }
}
