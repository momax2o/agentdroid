package com.mohabfawzy.agentdroid.core

/**
 * Canonical storage names for every piece of Agentdroid data. All of these are
 * excluded from cloud backup and device transfer (see backup rules in :app:app).
 */
object AgentdroidStorage {
    const val DATABASE_NAME = "agentdroid.db"
    const val DATASTORE_NAME = "agentdroid_settings"
    const val SECRETS_PREFS = "agentdroid_secrets"
    const val CRASH_GUARD_FILE = "crash_guard"
}
