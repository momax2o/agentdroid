package com.mohabfawzy.agentdroid.safemode

import kotlin.system.exitProcess

/**
 * Process-wide flag. Set by the Application when it starts in safe mode
 * (Koin is not started then), read by the launcher activity to redirect.
 */
object SafeMode {
    @Volatile
    var isActive: Boolean = false
}

object CrashRecorder {
    /**
     * Wraps the current default uncaught-exception handler. On a crash the
     * timestamp is written synchronously first, then the previous handler
     * runs (and normally kills the process).
     */
    fun install(guard: CrashLoopGuard) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                guard.recordCrash()
            } catch (_: Throwable) {
                // Recording is best effort; never block the real handler.
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                exitProcess(10)
            }
        }
    }
}
