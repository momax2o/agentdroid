package de.mm20.launcher2.notifications

import android.app.Notification as PlatformNotification
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.core.NotificationTap
import com.mohabfawzy.agentdroid.core.SafeMode
import de.mm20.launcher2.permissions.PermissionsManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowNotificationListenerService
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.lang.reflect.Proxy
import java.util.Collections

@RunWith(RobolectricTestRunner::class)
class NotificationServiceTapTest {

    private class FakeTap : NotificationTap {
        val events: MutableList<String> = Collections.synchronizedList(mutableListOf())
        override fun onConnected(active: List<StatusBarNotification>) {
            events += "connected:${active.size}"
        }

        override fun onPosted(sbn: StatusBarNotification) {
            events += "posted:${sbn.key}"
        }

        override fun onRemoved(sbn: StatusBarNotification) {
            events += "removed:${sbn.key}"
        }

        override fun onDisconnected() {
            events += "disconnected"
        }
    }

    private class ThrowingTap : NotificationTap {
        override fun onConnected(active: List<StatusBarNotification>) = throw IllegalStateException("x")
        override fun onPosted(sbn: StatusBarNotification) = throw IllegalStateException("x")
        override fun onRemoved(sbn: StatusBarNotification) = throw IllegalStateException("x")
        override fun onDisconnected() = throw IllegalStateException("x")
    }

    /** PermissionsManager is an interface; every call is a no-op (reports `false` for Boolean returns). */
    private fun permissionsManager(): PermissionsManager =
        Proxy.newProxyInstance(
            PermissionsManager::class.java.classLoader,
            arrayOf(PermissionsManager::class.java),
        ) { _, method, _ ->
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                else -> null
            }
        } as PermissionsManager

    private fun sbn(pkg: String = "com.anthropic.aibo", id: Int = 1): StatusBarNotification {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val notification = PlatformNotification.Builder(context, "test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentText("hello")
            .build()
        return StatusBarNotification(
            pkg, pkg, id, null, 0, 0, 0, notification, Process.myUserHandle(), 1_000L
        )
    }

    private fun emptyRankingMap(): NotificationListenerService.RankingMap =
        ReflectionHelpers.callConstructor(
            NotificationListenerService.RankingMap::class.java,
            ClassParameter.from(
                Array<NotificationListenerService.Ranking>::class.java,
                arrayOf<NotificationListenerService.Ranking>()
            )
        )

    private fun service(): NotificationService =
        Robolectric.setupService(NotificationService::class.java)

    @After
    fun tearDown() {
        SafeMode.isActive = false
        stopKoin()
        ShadowNotificationListenerService.reset()
    }

    @Test
    fun safeModeNeverTouchesTap() {
        SafeMode.isActive = true // Koin is not started: touching an injected field would throw
        val service = service()
        val sbn = sbn()
        service.onListenerConnected()
        service.onNotificationPosted(sbn, emptyRankingMap())
        service.onNotificationRemoved(sbn)
        service.onListenerDisconnected()
    }

    @Test
    fun safeModeWithKoinStartedStillSkipsTheTap() {
        val fakeTap = FakeTap()
        val repository = NotificationRepository()
        startKoin {
            modules(module {
                single { repository }
                single { permissionsManager() }
                single<NotificationTap> { fakeTap }
            })
        }
        SafeMode.isActive = true
        val service = service()
        val sbn = sbn()
        service.onListenerConnected()
        service.onNotificationPosted(sbn, emptyRankingMap())
        service.onNotificationRemoved(sbn)
        service.onListenerDisconnected()
        Thread.sleep(200) // onConnected would run on a background dispatcher
        assertTrue(fakeTap.events.isEmpty())
    }

    @Test
    fun postedAndRemovedReachTheTap() {
        val fakeTap = FakeTap()
        startKoin {
            modules(module {
                single { NotificationRepository() }
                single<NotificationTap> { fakeTap }
            })
        }
        val service = service()
        val sbn = sbn()
        service.onNotificationPosted(sbn, emptyRankingMap())
        service.onNotificationRemoved(sbn)
        assertEquals(listOf("posted:${sbn.key}", "removed:${sbn.key}"), fakeTap.events.toList())
    }

    @Test
    fun missingTapIsHarmless() {
        val repository = NotificationRepository()
        startKoin { modules(module { single { repository } }) }
        val service = service()
        val sbn = sbn()
        service.onNotificationPosted(sbn, emptyRankingMap())
        assertEquals(listOf(sbn.key), repository.getNotifications().map { it.key })
        service.onNotificationRemoved(sbn)
        assertTrue(repository.getNotifications().isEmpty())
    }

    @Test
    fun throwingTapDoesNotBreakTheListener() {
        val repository = NotificationRepository()
        startKoin {
            modules(module {
                single { repository }
                single { permissionsManager() }
                single<NotificationTap> { ThrowingTap() }
            })
        }
        val service = service()
        val sbn = sbn()
        service.onNotificationPosted(sbn, emptyRankingMap())
        assertEquals(listOf(sbn.key), repository.getNotifications().map { it.key })
        service.onNotificationRemoved(sbn)
        assertTrue(repository.getNotifications().isEmpty())
        service.onListenerDisconnected()
    }

    @Test
    fun disconnectReachesTheTap() {
        val fakeTap = FakeTap()
        startKoin {
            modules(module {
                single { NotificationRepository() }
                single { permissionsManager() }
                single<NotificationTap> { fakeTap }
            })
        }
        service().onListenerDisconnected()
        assertEquals(listOf("disconnected"), fakeTap.events.toList())
    }

    @Test
    fun connectedReachesTheTapWithTheActiveNotifications() {
        val fakeTap = FakeTap()
        val repository = NotificationRepository()
        startKoin {
            modules(module {
                single { repository }
                single { permissionsManager() }
                single<NotificationTap> { fakeTap }
            })
        }
        val service = service()
        val shadow = Shadow.extract<ShadowNotificationListenerService>(service)
        shadow.addActiveNotification(sbn(id = 1))
        shadow.addActiveNotification(sbn(id = 2))
        service.onListenerConnected()
        // The forward runs on a background dispatcher: wait for it, never sleep a fixed time.
        val deadline = System.currentTimeMillis() + 5_000
        while (fakeTap.events.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(listOf("connected:2"), fakeTap.events.toList())
    }
}
