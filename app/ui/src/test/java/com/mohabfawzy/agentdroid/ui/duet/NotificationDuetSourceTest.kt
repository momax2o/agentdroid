package com.mohabfawzy.agentdroid.ui.duet

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.widget.Toast
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.duet.DuetActions
import com.mohabfawzy.agentdroid.duet.DuetStore
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import de.mm20.launcher2.notifications.NotificationService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class NotificationDuetSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = DuetStore()

    @Before
    fun clearAccess() {
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
    }

    private val source by lazy { NotificationDuetSource(context, store, DuetActions(context, store)) }

    @Test
    fun accessOffWhenListenerDisabled() = runBlocking {
        assertEquals(DuetUiState.AccessOff, source.state.first())
    }

    @Test
    fun refreshAccessFlipsToLive() = runBlocking {
        Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            ComponentName(context.packageName, NotificationService::class.java.name).flattenToString(),
        )
        source.refreshAccess()
        assertTrue(source.state.first() is DuetUiState.Live)
    }

    @Test
    fun disconnectWithAccessRevokedShowsAccessOff() = runBlocking {
        val key = ComponentName(context.packageName, NotificationService::class.java.name).flattenToString()
        source // built before access is granted
        store.onConnected(emptyList())
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", key)
        source.refreshAccess()
        assertTrue(source.state.first() is DuetUiState.Live)
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
        store.onDisconnected()
        assertEquals(DuetUiState.AccessOff, source.state.first())
    }

    @Test
    fun listenerClassNameIsReal() {
        val intent = source.accessSettingsIntent()
        assertEquals(
            ComponentName(context.packageName, NotificationService::class.java.name).flattenToString(),
            intent.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
        )
    }

    @Test
    fun openInClaudeToastsWhenNothingOpens() {
        source.openInClaude("missing")
        assertEquals(context.getString(com.mohabfawzy.agentdroid.home.R.string.duet_open_failed), ShadowToast.getTextOfLatestToast())
        assertEquals(Toast.LENGTH_SHORT, ShadowToast.getLatestToast().duration)
    }
}
