package com.mohabfawzy.agentdroid.duet

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DuetAccessTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val listener = "com.example.SomeListener"

    @Test
    @Config(sdk = [36])
    fun settingsIntentNamesOurListener() {
        val intent = DuetAccess.settingsIntent(app, listener)
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, intent.action)
        assertEquals(
            ComponentName(app.packageName, listener).flattenToString(),
            intent.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME)
        )
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    @Config(sdk = [29])
    fun oldAndroidGetsGenericSettings() {
        val intent = DuetAccess.settingsIntent(app, listener)
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, intent.action)
        assertNull(intent.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME))
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    fun isEnabledReadsEnabledListeners() {
        val resolver = app.contentResolver
        Settings.Secure.putString(resolver, "enabled_notification_listeners", "")
        assertFalse(DuetAccess.isEnabled(app))
        Settings.Secure.putString(
            resolver, "enabled_notification_listeners",
            ComponentName(app.packageName, listener).flattenToString()
        )
        assertTrue(DuetAccess.isEnabled(app))
        Settings.Secure.putString(
            resolver, "enabled_notification_listeners", "com.other/com.other.Listener"
        )
        assertFalse(DuetAccess.isEnabled(app))
    }
}
