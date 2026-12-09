package com.mohabfawzy.agentdroid.ui.artifacts

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.text.InputType
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.artifacts.ArtifactUrls
import com.mohabfawzy.agentdroid.home.seams.ArtifactLinks

/** claude.ai's own sign-in page. The owner types their email and code there; this screen never fills them. */
const val ClaudeSignInUrl = "https://claude.ai/login"

/** Test tag of the sign-in screen's Done control. */
const val ArtifactSignInDoneTag = "artifact_sign_in_done"

/**
 * Full-screen claude.ai sign-in, opened from Claude settings → Artifacts. Only claude.ai hosts load in
 * here; any other top-level link opens in the browser. The web view is locked down: no file or content
 * access, no mixed content, Safe Browsing on, and no JavaScript bridge.
 */
class ArtifactSignInActivity : ComponentActivity() {
    private var webView: WebView? = null

    companion object {
        fun intent(context: Context): Intent = Intent(context, ArtifactSignInActivity::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = WebView(this).apply { lockDown() }
        webView = view
        setContent {
            GlassMaterialTheme {
                SignInScreen(
                    view = view,
                    onDone = ::finish,
                    onLongPressDone = { if (isDebuggable()) askForDebugUrl() },
                )
            }
        }
        view.loadUrl(ClaudeSignInUrl)
    }

    override fun onResume() {
        super.onResume()
        // The artifact page pauses JavaScript timers process-wide while it is off screen. Undo that here,
        // so the sign-in page is never frozen by it.
        webView?.resumeTimers()
    }

    override fun onPause() {
        super.onPause()
        // Make sure the session cookie is on disk before the screen goes away.
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    private fun WebView.lockDown() {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSafeBrowsingEnabled(true)
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                // Sub-frames (for example a challenge inside the sign-in page) stay where they are.
                if (!request.isForMainFrame) return false
                val uri = request.url
                if (uri.scheme == "https" && ArtifactUrls.isClaudeHost(uri.host.orEmpty())) return false
                ArtifactLinks.open(this@ArtifactSignInActivity, uri.toString())
                return true
            }
        }
    }

    private fun isDebuggable(): Boolean =
        applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Debug builds only: a long press on Done opens a typed https link, to check a private artifact. */
    private fun askForDebugUrl() {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            hint = "https://"
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.artifacts_debug_open_title)
            .setView(field)
            .setPositiveButton(R.string.artifacts_debug_open) { _, _ ->
                val url = ArtifactUrls.normalize(field.text.toString()) ?: return@setPositiveButton
                webView?.loadUrl(url)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SignInScreen(view: WebView, onDone: () -> Unit, onLongPressDone: () -> Unit) {
    Column(Modifier.fillMaxSize().background(GlassTheme.colors.wallpaperBase)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                text = stringResource(R.string.artifacts_sign_in_title),
                style = GlassTheme.typography.title,
                modifier = Modifier.semantics { heading() },
            )
            BasicText(
                text = stringResource(R.string.artifacts_sign_in_done),
                style = GlassTheme.typography.body,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = onDone,
                        onLongClick = onLongPressDone,
                    )
                    .testTag(ArtifactSignInDoneTag),
            )
        }
        AndroidView(
            factory = { view },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }
}
