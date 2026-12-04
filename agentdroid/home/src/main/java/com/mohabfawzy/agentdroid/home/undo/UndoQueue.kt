package com.mohabfawzy.agentdroid.home.undo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One undoable action at a time. An action is *held*: its effect is shown right away
 * (the removed icon is hidden, [Pending.hiddenKeys]) but only committed when the hold
 * runs out ([expire]). [undo] drops it and the commit never runs.
 *
 * [canCommit] is asked at commit time. When it says no (Home is not resumed, or the
 * phone is locked) the held action behaves exactly as if Undo had been pressed: it is
 * dropped and not committed. This keeps a held send from going out while nobody can
 * see or cancel it.
 */
class UndoQueue(
    private val now: () -> Long,
    private val canCommit: () -> Boolean = { true },
) {
    data class Pending(val id: Long, val label: String, val expiresAtMillis: Long, val hiddenKeys: Set<String>)

    private class Held(val pending: Pending, val commit: suspend () -> Unit)

    private val lock = Any()
    private var held: Held? = null
    private var lastId = 0L
    private val _current = MutableStateFlow<Pending?>(null)

    /** The offer being held, for the Undo bar. */
    val current: StateFlow<Pending?> = _current.asStateFlow()

    /**
     * Holds a new action. Whatever was held before is committed first (the user has
     * moved on). Returns the new offer's ID.
     */
    suspend fun offer(label: String, timeoutMillis: Long, hiddenKeys: Set<String>, commit: suspend () -> Unit): Long {
        val previous: Held?
        val id: Long
        synchronized(lock) {
            previous = held
            id = ++lastId
            val pending = Pending(id, label, now() + timeoutMillis, hiddenKeys)
            held = Held(pending, commit)
            _current.value = pending
        }
        previous?.let { commitIfAllowed(it) }
        return id
    }

    /** The user pressed Undo: drop the offer. Its commit never runs. */
    fun undo(id: Long) {
        claim(id)
    }

    /** The hold ran out: commit the offer if it is still the current one. */
    suspend fun expire(id: Long) {
        claim(id)?.let { commitIfAllowed(it) }
    }

    /** Takes the offer out of the queue if [id] is the current one. */
    private fun claim(id: Long): Held? = synchronized(lock) {
        val h = held?.takeIf { it.pending.id == id } ?: return null
        held = null
        _current.value = null
        h
    }

    private suspend fun commitIfAllowed(h: Held) {
        if (canCommit()) h.commit()
    }
}

/** Undo stays up for the system's recommended time, but never less than 5 seconds. */
fun undoTimeoutMillis(recommended: Int): Long = maxOf(5_000, recommended).toLong()
