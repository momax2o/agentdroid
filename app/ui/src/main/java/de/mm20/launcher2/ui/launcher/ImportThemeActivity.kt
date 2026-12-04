package de.mm20.launcher2.ui.launcher

import com.mohabfawzy.agentdroid.safemode.SafeModeActivity
import android.os.Bundle
import androidx.activity.compose.setContent
import de.mm20.launcher2.ui.base.BaseActivity
import de.mm20.launcher2.ui.base.ProvideSettings
import de.mm20.launcher2.ui.overlays.OverlayHost
import de.mm20.launcher2.ui.settings.appearance.ImportThemeSettingsScreen
import de.mm20.launcher2.ui.theme.LauncherTheme

class ImportThemeActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Exported entry point: in safe mode (Koin not started) show safe mode instead.
        if (SafeModeActivity.redirectIfActive(this)) {
            super.onCreate(null)
            return
        }
        super.onCreate(savedInstanceState)

        val uri = intent.data ?: return finish()

        setContent {
            LauncherTheme {
                ProvideSettings {
                    OverlayHost {
                        ImportThemeSettingsScreen(uri)
                    }
                }
            }
        }
    }
}