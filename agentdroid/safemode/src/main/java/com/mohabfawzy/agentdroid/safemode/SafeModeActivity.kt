package com.mohabfawzy.agentdroid.safemode

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.core.AgentdroidStorage
import com.mohabfawzy.agentdroid.core.SafeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Minimal launcher used after a crash loop. It must not touch Koin or any
 * de.mm20 module: the Application skipped that whole graph to get here.
 */
class SafeModeActivity : ComponentActivity() {

    private val launcherApps: LauncherApps by lazy { getSystemService(LauncherApps::class.java) }

    /** Profile label -> user, filled on the main thread after each load. */
    private var profiles: Map<String, UserHandle> = emptyMap()

    private var refreshKey by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // This screen stands in for the home screen: Back has nowhere to go.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        setContent {
            SafeModeTheme {
                val apps by produceState<List<SafeModeApp>?>(null, refreshKey) {
                    // Loads are driven by onResume, which always bumps the key past 0.
                    if (refreshKey == 0) return@produceState
                    val loaded = withContext(Dispatchers.Default) { loadApps() }
                    profiles = loaded.first
                    value = loaded.second
                }
                SafeModeScreen(
                    apps = apps,
                    onLaunch = ::launch,
                    onRestartNormally = ::restartNormally,
                    onSwitchToStockLauncher = ::switchToStockLauncher,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshKey++
    }

    /**
     * Never throws: a bad profile is skipped and any other failure yields an
     * empty list, so the banner and both buttons always render.
     */
    private fun loadApps(): Pair<Map<String, UserHandle>, List<SafeModeApp>> {
        return try {
            val users = linkedMapOf<String, UserHandle>()
            val sources = loadSafeModeSources(
                profiles = { launcherApps.profiles },
                load = { user ->
                    val label = uniqueLabel(profileLabel(user), users.keys)
                    val apps = launcherApps.getActivityList(null, user)
                        .filter { it.componentName.packageName != packageName }
                        .map { SafeModeApp(it.label.toString(), it.componentName.packageName, label) }
                    users[label] = user
                    SafeModeSource(label, apps)
                },
            )
            users to safeModeApps(sources)
        } catch (e: Exception) {
            emptyMap<String, UserHandle>() to emptyList()
        }
    }

    private fun profileLabel(user: UserHandle): String {
        if (user == Process.myUserHandle()) return getString(R.string.safe_mode_profile_personal)
        if (Build.VERSION.SDK_INT >= 35) {
            val type = runCatching { launcherApps.getLauncherUserInfo(user)?.userType }.getOrNull()
            if (type == UserManager.USER_TYPE_PROFILE_PRIVATE) {
                return getString(R.string.safe_mode_profile_private)
            }
        }
        return getString(R.string.safe_mode_profile_work)
    }

    private fun uniqueLabel(base: String, taken: Set<String>): String {
        if (base !in taken) return base
        var n = 2
        while ("$base $n" in taken) n++
        return "$base $n"
    }

    private fun launch(app: SafeModeApp) {
        try {
            val user = profiles[app.profileLabel] ?: error("Unknown profile")
            val activities = launcherApps.getActivityList(app.packageName, user)
            val target = activities.firstOrNull { it.label.toString() == app.label }
                ?: activities.firstOrNull()
                ?: error("No launchable activity")
            launcherApps.startMainActivity(target.componentName, user, null, null)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.safe_mode_launch_failed, app.label),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun restartNormally() {
        // Works whether the guard file exists, is corrupt, or is gone.
        runCatching {
            CrashLoopGuard(File(filesDir, AgentdroidStorage.CRASH_GUARD_FILE)).clear()
        }
        SafeMode.isActive = false
        val intent = Intent()
            .setClassName(this, LAUNCHER_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        runCatching { startActivity(intent) }
        // A fresh process re-runs Application.onCreate, this time with Koin.
        Runtime.getRuntime().exit(0)
    }

    private fun switchToStockLauncher() {
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    companion object {
        /** Upstream launcher activity, referenced by name to avoid a module dependency. */
        const val LAUNCHER_ACTIVITY = "de.mm20.launcher2.ui.launcher.LauncherActivity"

        /**
         * For Koin-backed activities: call as the first statement of onCreate.
         * In safe mode it opens [SafeModeActivity], finishes [activity] and returns
         * true; the caller must then call `super.onCreate(null)` and return. Since
         * finish() runs inside onCreate, onStart/onResume (and their Koin use) never run.
         */
        fun redirectIfActive(activity: Activity): Boolean {
            if (!SafeMode.isActive) return false
            activity.startActivity(
                Intent(activity, SafeModeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            activity.finish()
            return true
        }
    }
}

@Composable
private fun SafeModeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/**
 * Layout rules (spec section 3): text >= 14sp, touch targets >= 48dp, and
 * every button in the bottom 40% of the screen, so the actions sit below
 * the list and the search field.
 */
@Composable
private fun SafeModeScreen(
    apps: List<SafeModeApp>?,
    onLaunch: (SafeModeApp) -> Unit,
    onRestartNormally: () -> Unit,
    onSwitchToStockLauncher: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val personal = stringResource(R.string.safe_mode_profile_personal)
    val filtered = remember(apps, query) {
        val q = query.trim()
        apps.orEmpty().filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
        ) {
            Text(
                text = stringResource(R.string.safe_mode_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (apps != null && filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.safe_mode_no_apps),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { "${it.profileLabel}/${it.packageName}/${it.label}" }) { app ->
                            AppRow(app = app, showProfile = app.profileLabel != personal, onClick = { onLaunch(app) })
                        }
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                // A placeholder keeps its full size; a floating label shrinks below 14sp.
                placeholder = {
                    Text(stringResource(R.string.safe_mode_search), style = MaterialTheme.typography.bodyLarge)
                },
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.safe_mode_explanation),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(
                        onClick = onRestartNormally,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.safe_mode_restart), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onSwitchToStockLauncher,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.safe_mode_stock_launcher), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: SafeModeApp, showProfile: Boolean, onClick: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
        if (showProfile) {
            Text(
                text = app.profileLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
