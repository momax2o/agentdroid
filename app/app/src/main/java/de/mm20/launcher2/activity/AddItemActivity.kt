package de.mm20.launcher2.activity

import android.app.Activity
import android.os.Bundle
import android.util.Log
import com.mohabfawzy.agentdroid.core.SafeMode
import de.mm20.launcher2.appshortcuts.AppShortcut
import de.mm20.launcher2.services.favorites.FavoritesService
import org.koin.android.ext.android.inject

class AddItemActivity : Activity() {

    private val favoritesService: FavoritesService by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Safe mode: Koin is not started, so the pin request is declined.
        if (SafeMode.isActive) {
            Log.w("MM20", "Safe mode: shortcut pin request ignored")
            finish()
            return
        }
        val shortcut = AppShortcut(this, intent)
        if (shortcut != null) {
            favoritesService.pinItem(shortcut)
        } else {
            Log.w("MM20", "Shortcut could not be added")
        }
        finish()
    }
}
