package com.mohabfawzy.agentdroid.core

/**
 * Canonical storage names for every piece of Agentdroid data. All of these are
 * excluded from cloud backup and device transfer (see backup rules in :app:app).
 *
 * Rule for new storage: every new file needs its own exclude in the three
 * backup rule files and an entry here (BackupRulesTest builds its expectations
 * from these lists), or it must live outside the three included locations
 * (`files/datastore/`, `databases/`, `shared_prefs/`).
 */
object AgentdroidStorage {
    const val DATABASE_NAME = "agentdroid.db"
    const val DATASTORE_NAME = "agentdroid_settings"
    const val SECRETS_PREFS = "agentdroid_secrets"
    const val CRASH_GUARD_FILE = "crash_guard"

    /**
     * Lives in `noBackupFilesDir`, outside the three backed-up locations, so it needs no
     * backup-rule entry (spec 10).
     */
    const val CHAT_FILE = "agentdroid_chat.json"

    /** Directory under `files/` where DataStore keeps its files. */
    const val DATASTORE_DIR = "datastore"

    /** The Room database and the companions SQLite creates next to it. */
    val DATABASE_FILES: List<String> = listOf("", "-journal", "-wal", "-shm")
        .map { DATABASE_NAME + it }

    /**
     * Every file shape a DataStore named [DATASTORE_NAME] can use, plus the
     * `.tmp` file DataStore writes before an atomic rename: preferences
     * (`.preferences_pb`), typed JSON (`.json`, as upstream's settings use)
     * and typed protobuf (`.pb`). Also `.json.bak`, the copy AgentdroidPrefs
     * keeps of an unreadable settings file. Paths are relative to `files/`.
     */
    val DATASTORE_FILES: List<String> = (
        listOf(".preferences_pb", ".json", ".pb").flatMap { listOf(it, "$it.tmp") } + ".json.bak"
        ).map { "$DATASTORE_DIR/$DATASTORE_NAME$it" }

    /** The secrets SharedPreferences file and its `.bak` backup copy. */
    val SECRETS_FILES: List<String> = listOf("$SECRETS_PREFS.xml", "$SECRETS_PREFS.xml.bak")
}
