package com.mohabfawzy.agentdroid.home.undo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One undoable action at a time. An action is *held*: its effect is shown right away
 * (the removed icon is hidden, [Pending.hiddenKeys]) but only committed when the hold
 * runs out ([expire]) or a newer offer displaces it ([offer]). [undo] drops it and the
 * commit never runs.
 *
 * **Undo semantics.**
 * - **Hidden until it lands.** An offer's keys are in [hiddenKeys] from the moment it is
 *   offered until its commit has *returned*, whether the commit was started by [expire]
 *   or by a displacing [offer]. Callers draw from [hiddenKeys], never from [current]
 *   alone, so a removed item never flashes back while its write is still in flight.
 * - **Undo, or a dropped offer,** takes its keys out at once: nothing was written, so
 *   the item simply comes back.
 * - **Leaving Home.** [canCommit] says whether Home is in front (resumed, and the phone
 *   unlocked). Each offer says what happens when it is not, at commit time ([OnLeave]):
 *   - [OnLeave.Drop] (the default): the offer is dropped exactly as if Undo had been
 *     pressed. This keeps a held send from going out while nobody can see or cancel it
 *     (Plan 5a's held sends, and the Agents page's Allow and Deny).
 *   - [OnLeave.Commit]: the offer commits anyway. Home's layout removals use this: the
 *     owner removed the item on purpose, and leaving Home within the window must not
 *     bring it back.
 * - **Process death** drops whatever is held (R20): nothing here is persisted.
 */
class UndoQueue(
    private val now: () -> Long,
    private val canCommit: () -> Boolean = { true },
) {
    /** What a held offer does if Home has been left (paused, or the phone locked) when it would commit. */
    enum class OnLeave {
        /** Commit anyway: a Home layout removal. */
        Commit,

        /** Drop it, as if Undo were pressed: a held send. */
        Drop,
    }

    data class Pending(val id: Long, val label: String, val expiresAtMillis: Long, val hiddenKeys: Set<String>)

    private class Held(val pending: Pending, val onLeave: OnLeave, val onUndo: () -> Unit, val commit: suspend () -> Unit)

    private val lock = Any()
    private var held: Held? = null
    private var lastId = 0L

    /** The keys of offers whose commit is running, one set per commit (guarded by [lock]). */
    private val committing = ArrayList<Set<String>>(2)
    private val _current = MutableStateFlow<Pending?>(null)
    private val _hiddenKeys = MutableStateFlow<Set<String>>(emptySet())

    /** The offer being held, for the Undo bar. */
    val current: StateFlow<Pending?> = _current.asStateFlow()

    /**
     * Everything that must not be drawn right now: the held offer's keys, plus the keys
     * of every offer whose commit has started but not yet returned.
     */
    val hiddenKeys: StateFlow<Set<String>> = _hiddenKeys.asStateFlow()

    /**
     * Holds a new action. Whatever was held before is committed first (the user has
     * moved on); its keys stay hidden until that commit returns. Returns the new offer's ID.
     */
    suspend fun offer(
        label: String,
        timeoutMillis: Long,
        hiddenKeys: Set<String>,
        onLeave: OnLeave = OnLeave.Drop,
        onUndo: () -> Unit = {},
        commit: suspend () -> Unit,
    ): Long {
        val previous: Held?
        var refused: Held? = null
        val id: Long
        synchronized(lock) {
            val displaced = held
            previous = displaced?.takeIf { startCommitLocked(it) }
            if (displaced != null && previous == null) refused = displaced
            id = ++lastId
            val pending = Pending(id, label, now() + timeoutMillis, hiddenKeys)
            held = Held(pending, onLeave, onUndo, commit)
            _current.value = pending
            publishHiddenLocked()
        }
        refused?.onUndo?.invoke()
        previous?.let { runCommit(it) }
        return id
    }

    /**
     * The user pressed Undo: drop the offer. Its commit never runs, and its `onUndo` runs once
     * (outside the lock). So does an offer dropped on leave (see [OnLeave.Drop]); a committed offer never does.
     */
    fun undo(id: Long) {
        val dropped: Held
        synchronized(lock) {
            dropped = held?.takeIf { it.pending.id == id } ?: return
            held = null
            _current.value = null
            publishHiddenLocked()
        }
        dropped.onUndo()
    }

    /** The hold ran out: commit the offer if it is still the current one. */
    suspend fun expire(id: Long) {
        val claimed: Held?
        var refused: Held? = null
        synchronized(lock) {
            val h = held?.takeIf { it.pending.id == id } ?: return
            held = null
            _current.value = null
            claimed = h.takeIf { startCommitLocked(it) }
            if (claimed == null) refused = h
            publishHiddenLocked()
        }
        // A dropped offer is undone exactly as if Undo were pressed, so its owner can restore the draft.
        refused?.onUndo?.invoke()
        claimed?.let { runCommit(it) }
    }

    /**
     * Decides whether [h] commits now and, if it does, keeps its keys hidden until
     * [runCommit] has finished. A refused offer is dropped: its keys go at once.
     */
    private fun startCommitLocked(h: Held): Boolean {
        val allowed = h.onLeave == OnLeave.Commit || canCommit()
        if (allowed) committing += h.pending.hiddenKeys
        return allowed
    }

    private suspend fun runCommit(h: Held) {
        try {
            h.commit()
        } finally {
            synchronized(lock) {
                committing.remove(h.pending.hiddenKeys)
                publishHiddenLocked()
            }
        }
    }

    private fun publishHiddenLocked() {
        val heldKeys = held?.pending?.hiddenKeys
        _hiddenKeys.value = when {
            committing.isEmpty() -> heldKeys ?: emptySet()
            heldKeys == null && committing.size == 1 -> committing[0]
            else -> buildSet {
                heldKeys?.let(::addAll)
                committing.forEach(::addAll)
            }
        }
    }
}

/** Undo stays up for the system's recommended time, but never less than 5 seconds. */
fun undoTimeoutMillis(recommended: Int): Long = maxOf(5_000, recommended).toLong()
