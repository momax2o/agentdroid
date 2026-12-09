package com.mohabfawzy.agentdroid.ui.artifacts

import android.webkit.CookieManager
import android.webkit.WebStorage

/** claude.ai's origin, the only one whose cookies this screen reads. */
const val ClaudeOrigin = "https://claude.ai"

/** Whether claude.ai has a session on this phone, and signing out of it. Cookie values are never read. */
interface ArtifactSession {
    fun isSignedIn(): Boolean

    suspend fun signOut()
}

/**
 * [cookies] gives the Cookie header for claude.ai (production: `CookieManager.getCookie`). The header is
 * only searched for the session cookie's name; its text is dropped as soon as the check returns.
 */
class CookieArtifactSession(private val cookies: () -> String?) : ArtifactSession {
    override fun isSignedIn(): Boolean {
        val header = cookies() ?: return false
        return header.split(';').any { it.trim().startsWith(SessionCookiePrefix) }
    }

    /** Removes every cookie and all web storage in the artifact web view's store. */
    override suspend fun signOut() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }

    private companion object {
        const val SessionCookiePrefix = "sessionKey="
    }
}
