package com.mohabfawzy.agentdroid.home.layout

/**
 * App keys look like `app://<package>:<activity class>` for the main profile and
 * get a `:<userSerial>` suffix for any other profile (work, Private Space, clone).
 */
object AppKeys {
    private const val SCHEME_SEPARATOR = "://"

    /** True when exactly one `:` follows `://`: no user serial suffix. */
    fun isMainProfile(key: String): Boolean {
        val at = key.indexOf(SCHEME_SEPARATOR)
        if (at < 0) return false
        return key.substring(at + SCHEME_SEPARATOR.length).count { it == ':' } == 1
    }

    /** The package of an `app://` key, or null for any other kind of key. */
    fun packageName(key: String): String? {
        val prefix = "app$SCHEME_SEPARATOR"
        if (!key.startsWith(prefix)) return null
        return key.removePrefix(prefix).substringBefore(':').takeIf { it.isNotEmpty() }
    }
}
