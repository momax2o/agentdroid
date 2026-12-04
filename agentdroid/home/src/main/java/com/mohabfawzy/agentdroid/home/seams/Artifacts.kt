package com.mohabfawzy.agentdroid.home.seams

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

data class PinnedArtifact(val id: String, val title: String, val url: String)

/** Plan 5 implements this. */
interface ArtifactSource {
    val pinned: Flow<List<PinnedArtifact>>
    val canPin: Boolean
    suspend fun unpin(id: String)
}

/** Nothing pinned, and nothing can be. */
object NoArtifactSource : ArtifactSource {
    override val pinned: Flow<List<PinnedArtifact>> = flowOf(emptyList())
    override val canPin: Boolean = false
    override suspend fun unpin(id: String) = Unit
}

/** Plan 5 draws the live web view. */
interface ArtifactSurface {
    @Composable
    fun Content(artifact: PinnedArtifact, pageVisible: Boolean, modifier: Modifier)
}

/** Test tag of the browser surface's "Open in browser" button. */
const val OpenInBrowserTag = "artifact_open_in_browser"

/**
 * What a pinned artifact's URL may do. Only http and https ever leave the launcher: a pinned
 * link comes from outside, so javascript:, intent:, file:, content: and every other scheme is
 * refused here and nothing is launched for it.
 */
internal object ArtifactLinks {
    private val HostChars = Regex("[A-Za-z0-9.-]+")
    private val Ipv6Literal = Regex("""\[[0-9A-Fa-f:.]+]""")
    private val EncodedTricks = Regex("%5c|%09|%0a|%0d", RegexOption.IGNORE_CASE)

    /**
     * The URL as a [Uri] when it is http or https (scheme compared case-insensitively) with a plain
     * host. Anything a parser could read differently from a browser is refused: a backslash,
     * whitespace, control characters or encoded \, tab, CR and LF in the authority (android.net.Uri
     * and browsers disagree on where the host is), any userinfo, and a host outside
     * letters, digits, dot, hyphen or a bracketed IPv6 literal.
     */
    fun openable(url: String): Uri? {
        val raw = url.trim()
        val uri = Uri.parse(raw)
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        // The raw text between "//" and the first path, query or fragment mark.
        val afterScheme = raw.substring(scheme.length + 1)
        if (!afterScheme.startsWith("//")) return null
        val authority = afterScheme.substring(2).takeWhile { it != '/' && it != '?' && it != '#' }
        if (authority.any { it == '\\' || it == '@' || it.isWhitespace() || it.isISOControl() }) return null
        if (EncodedTricks.containsMatchIn(authority)) return null
        if (uri.userInfo != null) return null
        val host = uri.host
        if (host.isNullOrEmpty()) return null
        if (!HostChars.matches(host) && !Ipv6Literal.matches(host)) return null
        // Normalised, so "HTTPS://" still resolves to a browser.
        return uri.buildUpon().scheme(scheme).build()
    }

    /** The host only (never the path, the query or any credentials), or null when [url] is not openable. */
    fun host(url: String): String? = openable(url)?.host

    /** ACTION_VIEW, BROWSABLE, for an openable URL; null for anything else. */
    fun browserIntent(url: String): Intent? {
        val uri = openable(url) ?: return null
        return Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
    }

    /** Starts [url] in a browser. False when it is not openable or no app can show it. */
    fun open(context: Context, url: String): Boolean {
        val intent = browserIntent(url) ?: return false
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}

/**
 * The default surface: the title, the URL's host and "Open in browser" (ACTION_VIEW). The full URL
 * is never shown. For a link that is not http or https the button is disabled and says why.
 */
object BrowserArtifactSurface : ArtifactSurface {
    @Composable
    override fun Content(artifact: PinnedArtifact, pageVisible: Boolean, modifier: Modifier) {
        val context = LocalContext.current
        val host = remember(artifact.url) { ArtifactLinks.host(artifact.url) }
        var noBrowser by remember(artifact.id, artifact.url) { mutableStateOf(false) }
        Box(modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            GlassCard(Modifier.fillMaxWidth()) {
                BasicText(text = artifact.title, style = GlassTheme.typography.title)
                BasicText(
                    text = host ?: stringResource(R.string.artifacts_open_unavailable),
                    style = GlassTheme.typography.meta,
                )
                Spacer(Modifier.height(16.dp))
                GlassButton(
                    text = stringResource(R.string.artifacts_open_browser),
                    onClick = { noBrowser = !ArtifactLinks.open(context, artifact.url) },
                    enabled = host != null,
                    modifier = Modifier.fillMaxWidth().testTag(OpenInBrowserTag),
                )
                if (noBrowser) {
                    Spacer(Modifier.height(8.dp))
                    BasicText(
                        text = stringResource(R.string.artifacts_no_browser),
                        style = GlassTheme.typography.meta,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
    }
}
