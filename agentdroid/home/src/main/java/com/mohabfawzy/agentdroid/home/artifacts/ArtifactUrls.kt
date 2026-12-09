package com.mohabfawzy.agentdroid.home.artifacts

/**
 * Pure string handling for pinned artifact links: no android.net.Uri, so it runs on the plain JVM.
 * Only https links with a plain host survive [normalize]; everything else is refused.
 */
object ArtifactUrls {
    /** Longest title the pin sheet accepts. */
    const val MaxTitleLength = 80

    private val HttpsLink = Regex("""https://([^/?#]*)([^?#]*)(\?[^#]*)?(?:#.*)?""", RegexOption.IGNORE_CASE)
    private val Authority = Regex("""([A-Za-z0-9.-]+|\[[0-9A-Fa-f:.]+])(:[0-9]{1,5})?""")
    private val Candidate = Regex("""https://\S+""", RegexOption.IGNORE_CASE)
    private const val TrailingPunctuation = ".,;:!?)]}'\"<>"
    private val ClaudeDomains = listOf("claude.ai", "claude.site", "claudeusercontent.com", "anthropic.com")

    /**
     * The canonical form of [url], or null when it is not a plain https link. The host is lower-cased,
     * the fragment and trailing slashes are dropped, and credentials, backslashes, whitespace and
     * control characters are refused, since a parser could read them differently from a browser.
     */
    fun normalize(url: String): String? {
        val raw = url.trim()
        if (raw.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
        val parts = HttpsLink.matchEntire(raw) ?: return null
        val authority = Authority.matchEntire(parts.groupValues[1]) ?: return null
        val host = authority.groupValues[1].lowercase()
        val port = authority.groupValues[2]
        val path = parts.groupValues[2].trimEnd('/')
        val query = parts.groupValues[3].takeIf { it.length > 1 }.orEmpty()
        return "https://$host$port$path$query"
    }

    /** The first https link in [text] that normalises, trailing punctuation removed; null if there is none. */
    fun firstHttpsLink(text: String): String? {
        for (match in Candidate.findAll(text)) {
            val cleaned = match.value.trimEnd { it in TrailingPunctuation }
            normalize(cleaned)?.let { return it }
        }
        return null
    }

    /**
     * The pin sheet's pre-filled title: the shared subject, else the words before the link, else the
     * host. The full URL is never used as a title.
     */
    fun titleFrom(subject: String?, text: String, url: String): String {
        val fromSubject = subject?.trim().orEmpty()
        if (fromSubject.isNotEmpty()) return fromSubject.take(MaxTitleLength)
        val before = Candidate.find(text)?.let { text.substring(0, it.range.first) }.orEmpty()
        val leading = before.trim().trimEnd(':', '-', '–', '—', '(', ' ').trim()
        if (leading.isNotEmpty()) return leading.take(MaxTitleLength)
        return hostOf(url).orEmpty()
    }

    /** The host of an https link, without the port; null when [url] is not a plain https link. */
    fun hostOf(url: String): String? {
        val normalized = normalize(url) ?: return null
        val authority = HttpsLink.matchEntire(normalized)?.groupValues?.get(1) ?: return null
        return Authority.matchEntire(authority)?.groupValues?.get(1)
    }

    /** True for claude.ai and its subdomains, plus the other hosts Claude's own pages are served from. */
    fun isClaudeHost(host: String): Boolean {
        val lower = host.lowercase().trimEnd('.')
        return ClaudeDomains.any { lower == it || lower.endsWith(".$it") }
    }
}
