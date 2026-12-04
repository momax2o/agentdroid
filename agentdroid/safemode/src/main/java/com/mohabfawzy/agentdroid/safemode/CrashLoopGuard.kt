package com.mohabfawzy.agentdroid.safemode

import java.io.File

/**
 * Detects a crash loop: [CRASH_LIMIT] crashes within [WINDOW_MS].
 *
 * The file is a newline-separated list of epoch milliseconds. Lines that do
 * not parse are ignored, so a corrupt file reads as empty.
 *
 * Safe mode is sticky: once the last [CRASH_LIMIT] timestamps fit in the
 * window, further crashes leave the file untouched until [clear] is called.
 *
 * Everything here is plain blocking file I/O on purpose: [recordCrash] runs
 * inside the uncaught-exception handler, right before the process dies.
 */
class CrashLoopGuard(
    private val file: File,
    private val now: () -> Long = System::currentTimeMillis,
) {

    @Synchronized
    fun recordCrash() {
        val timestamps = readTimestamps()
        if (isLoop(timestamps)) return
        val updated = (timestamps + now()).takeLast(CRASH_LIMIT)
        file.writeText(updated.joinToString(separator = "\n", postfix = "\n"))
    }

    @Synchronized
    fun isInSafeMode(): Boolean = isLoop(readTimestamps())

    @Synchronized
    fun clear() {
        file.delete()
    }

    private fun isLoop(timestamps: List<Long>): Boolean {
        val last = timestamps.takeLast(CRASH_LIMIT)
        if (last.size < CRASH_LIMIT) return false
        return last.max() - last.min() <= WINDOW_MS
    }

    private fun readTimestamps(): List<Long> {
        return try {
            if (!file.isFile) return emptyList()
            file.readLines().mapNotNull { it.trim().toLongOrNull() }
        } catch (e: Exception) {
            // Any failure reads as "no crashes": a guard fault must never crash startup.
            emptyList()
        }
    }

    companion object {
        const val CRASH_LIMIT = 3
        const val WINDOW_MS = 60_000L
    }
}
