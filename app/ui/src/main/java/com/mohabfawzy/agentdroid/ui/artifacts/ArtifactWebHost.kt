package com.mohabfawzy.agentdroid.ui.artifacts

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.mohabfawzy.agentdroid.home.seams.ArtifactLinks
import com.mohabfawzy.agentdroid.home.artifacts.ArtifactUrls
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the artifact page can show right now. */
sealed interface WebState {
    data object Idle : WebState
    data class Loading(val url: String) : WebState
    data class Drawn(val url: String) : WebState
    data object NeedsSignIn : WebState
    data object Gone : WebState
    data object Offline : WebState
    data object Crashed : WebState
}

/**
 * The one WebView behind the Artifacts page. It is created on first use, kept while the page is near,
 * and paused (view and timers) while it is off the page. It is released on renderer death, or on memory
 * pressure while hidden, and the next [view] call builds a fresh one. Navigation is locked to claude.ai
 * in the main frame; every other top-level link goes to the browser.
 */
class ArtifactWebHost(
    private val context: Context,
    private val factory: (Context) -> WebView = ::WebView,
) {
    private val _state = MutableStateFlow<WebState>(WebState.Idle)
    val state: StateFlow<WebState> = _state.asStateFlow()

    private val _generation = MutableStateFlow(0)

    /** Goes up by one each time a new WebView is built, so a surface can re-attach it. */
    val generation: StateFlow<Int> = _generation.asStateFlow()

    private var webView: WebView? = null
    private var requestedUrl: String? = null
    private var loadedUrl: String? = null
    private var visible = false
    private var visualRequest = 0L

    /** The one WebView, built on first call. */
    fun view(): WebView = webView ?: createView().also { webView = it }

    /** Shows [url]. Loads only when it differs from the URL already in the view. */
    fun show(url: String) {
        val openable = ArtifactLinks.openable(url)?.takeIf { it.scheme == "https" }?.toString()
        if (openable == null) {
            requestedUrl = null
            loadedUrl = null
            _state.value = WebState.Gone
            return
        }
        requestedUrl = openable
        if (webView != null && loadedUrl == openable) return
        loadedUrl = openable
        _state.value = WebState.Loading(openable)
        view().loadUrl(openable)
    }

    /** Loads the last requested URL again, in a freshly built view. */
    fun reload() {
        val url = requestedUrl ?: return
        loadedUrl = null
        show(url)
    }

    /** On the page: resume the view and timers. Off it: pause both. The page keeps its place. */
    fun setVisible(visible: Boolean) {
        if (this.visible == visible) return
        this.visible = visible
        applyVisibility()
    }

    /** Destroys the view. The next [view] builds a new one. */
    fun release() {
        val old = webView ?: run {
            _state.value = WebState.Idle
            return
        }
        webView = null
        loadedUrl = null
        _state.value = WebState.Idle
        old.stopLoading()
        old.destroy()
    }

    /** Releases the view under memory pressure, but only while the page is hidden. */
    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && !visible) release()
    }

    /** The renderer died. Releases the view and reports [WebState.Crashed]; returns true so the app keeps running. */
    internal fun onRendererGone(): Boolean {
        release()
        _state.value = WebState.Crashed
        return true
    }

    /** Called when the visual state callback reports [url] is on screen. */
    internal fun markDrawn(url: String) {
        if (loadedUrl != url) return
        if (_state.value == WebState.Loading(url)) _state.value = WebState.Drawn(url)
    }

    private fun createView(): WebView {
        val view = factory(context)
        view.lockDown()
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
        view.setOnTouchListener(SwipeGuard())
        view.webViewClient = policy()
        _generation.value = _generation.value + 1
        applyVisibility(view)
        return view
    }

    private fun applyVisibility(view: WebView? = webView) {
        val target = view ?: return
        if (visible) {
            target.onResume()
            target.resumeTimers()
        } else {
            target.onPause()
            target.pauseTimers()
        }
    }

    private fun WebView.lockDown() {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSafeBrowsingEnabled(true)
    }

    private fun policy() = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // Sub-frames (a challenge inside a page, say) stay where they are.
            if (!request.isForMainFrame) return false
            val uri = request.url
            if (uri.scheme == "https" && ArtifactUrls.isClaudeHost(uri.host.orEmpty())) {
                if (isLoginPath(uri)) return stopForSignIn(view)
                return false
            }
            ArtifactLinks.open(context, uri.toString())
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            val uri = Uri.parse(url)
            if (uri.scheme == "https" && ArtifactUrls.isClaudeHost(uri.host.orEmpty()) && isLoginPath(uri)) {
                stopForSignIn(view)
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (_state.value != WebState.Loading(url)) return
            val id = ++visualRequest
            view.postVisualStateCallback(
                id,
                object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        if (requestId == id) markDrawn(url)
                    }
                },
            )
        }

        override fun onReceivedHttpError(
            view: WebView,
            request: WebResourceRequest,
            errorResponse: WebResourceResponse,
        ) {
            if (!request.isForMainFrame) return
            if (errorResponse.statusCode == 404 || errorResponse.statusCode == 410) {
                view.stopLoading()
                _state.value = WebState.Gone
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            view.stopLoading()
            _state.value = if (isNetworkError(error.errorCode)) WebState.Offline else WebState.Gone
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // A view that was already released is not the current one; its death changes nothing.
            if (view !== webView) return true
            return onRendererGone()
        }
    }

    private fun stopForSignIn(view: WebView): Boolean {
        view.stopLoading()
        _state.value = WebState.NeedsSignIn
        return true
    }

    private fun isLoginPath(uri: Uri): Boolean = uri.path.orEmpty().startsWith("/login")

    private fun isNetworkError(code: Int): Boolean =
        code == WebViewClient.ERROR_HOST_LOOKUP ||
            code == WebViewClient.ERROR_CONNECT ||
            code == WebViewClient.ERROR_TIMEOUT ||
            code == WebViewClient.ERROR_IO
}

/**
 * Lets a horizontal swipe reach the artifact only while the artifact can scroll sideways in that
 * direction. Otherwise the parent (the page's pager) keeps the gesture.
 */
private class SwipeGuard : android.view.View.OnTouchListener {
    private var lastX = 0f

    override fun onTouch(view: android.view.View, event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                lastX = event.x
                if (dx != 0f) {
                    // Finger moving right scrolls the page left (direction -1), and the reverse.
                    val direction = if (dx > 0) -1 else 1
                    view.parent?.requestDisallowInterceptTouchEvent(view.canScrollHorizontally(direction))
                }
            }
        }
        return false
    }
}
