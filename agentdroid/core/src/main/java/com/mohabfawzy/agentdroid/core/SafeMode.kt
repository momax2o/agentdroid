package com.mohabfawzy.agentdroid.core

/**
 * Process-wide flag. Set by the Application when it starts in safe mode, in
 * which case Koin is NOT started. Any component the system can start in that
 * process (services, receivers, workers, exported activities) must check this
 * first and return without touching a Koin-injected field.
 *
 * Lives in :agentdroid:core (no Koin, no de.mm20 code) so upstream modules can
 * read it without pulling in the safe-mode UI.
 */
object SafeMode {
    @Volatile
    var isActive: Boolean = false
}
