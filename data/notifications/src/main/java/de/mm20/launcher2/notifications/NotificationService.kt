package de.mm20.launcher2.notifications

import android.app.Service
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.mohabfawzy.agentdroid.core.NotificationTap
import com.mohabfawzy.agentdroid.core.SafeMode
import de.mm20.launcher2.permissions.PermissionsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.android.ext.android.getKoin
import org.koin.android.ext.android.inject
import java.lang.ref.WeakReference

class NotificationService : NotificationListenerService() {

    private val scope = CoroutineScope(Job() + Dispatchers.Default)

    private val notificationRepository: NotificationRepository by inject()

    private val permissionsManager: PermissionsManager by inject()

    // Optional: a build without a binding never crashes the listener.
    private val tap: NotificationTap? by lazy { getKoin().getOrNull<NotificationTap>() }

    // The tap reads other apps' notifications; whatever it throws must not take the
    // listener down, and nothing is logged because a message could carry notification text.
    private inline fun forwardToTap(block: (NotificationTap) -> Unit) {
        try {
            tap?.let(block)
        } catch (_: Throwable) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return Service.START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Safe mode: Koin is not started, so the injected fields must not be touched.
        // Stay bound (no requestUnbind) so the user's notification-access grant is kept.
        if (SafeMode.isActive) return
        Log.d("MM20", "Notification listener connected")
        permissionsManager.reportNotificationListenerState(true)
        instance = WeakReference(this)

        scope.launch {
            val statusBarNotifications = getNotifications().sortedBy { it.postTime }
            val ranking = Ranking()
            val rankingMap = currentRanking

            val notifications = statusBarNotifications.map {
                rankingMap.getRanking(it.key, ranking)
                Notification(it, ranking)
            }

            notificationRepository.setNotifications(notifications)
            forwardToTap { it.onConnected(statusBarNotifications.toList()) }
        }
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) {
        super.onNotificationRankingUpdate(rankingMap)
        if (SafeMode.isActive) return
        scope.launch {
            val notifications = notificationRepository.getNotifications()

            val ranking = Ranking()
            val updatedNotifications = notifications.map {
                rankingMap?.getRanking(it.key, ranking)
                Notification(it, ranking)
            }

            notificationRepository.setNotifications(updatedNotifications)
        }
    }

    private fun getNotifications(): Array<StatusBarNotification> {
        return try {
            activeNotifications
        } catch (e: SecurityException) {
            emptyArray()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        super.onNotificationRemoved(sbn)
        if (SafeMode.isActive) return
        notificationRepository.onNotificationRemoved(sbn.key)
        forwardToTap { it.onRemoved(sbn) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        super.onNotificationPosted(sbn, rankingMap)
        if (SafeMode.isActive) return

        val ranking = Ranking()
        rankingMap.getRanking(sbn.key, ranking)
        val notification = Notification(sbn, ranking)

        notificationRepository.onNotificationPosted(notification)
        forwardToTap { it.onPosted(sbn) }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (SafeMode.isActive) return
        permissionsManager.reportNotificationListenerState(false)
        notificationRepository.setNotifications(emptyList())
        forwardToTap { it.onDisconnected() }
        Log.d("MM20", "Notification listener disconnected")
    }

    companion object {
        private var instance: WeakReference<NotificationService>? = null
        internal fun getInstance(): NotificationService? {
            return instance?.get()
        }
    }
}