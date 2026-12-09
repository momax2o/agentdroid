package com.mohabfawzy.agentdroid.core

import android.service.notification.StatusBarNotification

/**
 * A read-only tap on the launcher's existing notification listener. The listener
 * forwards every event here after its safe-mode guard, so an implementation may
 * rely on Koin being started. Implementations must be quick and must never log
 * notification text, titles or keys. The listener swallows anything they throw.
 */
interface NotificationTap {
    fun onConnected(active: List<StatusBarNotification>)
    fun onPosted(sbn: StatusBarNotification)
    fun onRemoved(sbn: StatusBarNotification)
    fun onDisconnected()
}
