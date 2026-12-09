package com.mohabfawzy.agentdroid.ui.artifacts

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val Artifact = "https://claude.ai/public/artifacts/abc"
private const val OtherArtifact = "https://claude.ai/public/artifacts/def"
private const val LoginRedirect = "https://claude.ai/login?next=%2Fpublic%2Fartifacts%2Fabc"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtifactWebHostTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val views = mutableListOf<CountingWebView>()
    private val host = newHost()

    private fun newHost(): ArtifactWebHost =
        ArtifactWebHost(context) { ctx -> CountingWebView(ctx).also { views += it } }

    @Test
    fun createsTheWebViewOnceAcrossShows() {
        host.show(Artifact)
        host.show(OtherArtifact)
        host.view()
        assertEquals(1, views.size)
    }

    @Test
    fun switchingTabsReusesTheSameViewAndLoadsTheNewUrl() {
        host.show(Artifact)
        val first = host.view()
        host.show(OtherArtifact)
        assertSame(first, host.view())
        assertEquals(1, views.size)
        assertEquals(listOf(Artifact, OtherArtifact), views.single().loadedUrls)
    }

    @Test
    fun showingTheSameUrlAgainDoesNotReload() {
        host.show(Artifact)
        host.show(Artifact)
        assertEquals(listOf(Artifact), views.single().loadedUrls)
    }

    @Test
    fun offPagePausesAndOnPageResumesWithoutReload() {
        host.setVisible(true)
        host.show(Artifact)
        val view = views.single()
        val resumesAfterCreate = view.resumes
        val timerResumesAfterCreate = view.timerResumes

        host.setVisible(false)
        assertEquals(1, view.pauses)
        assertEquals(1, view.timerPauses)

        host.setVisible(true)
        assertEquals(resumesAfterCreate + 1, view.resumes)
        assertEquals(timerResumesAfterCreate + 1, view.timerResumes)
        assertEquals(listOf(Artifact), view.loadedUrls)
    }

    @Test
    fun renderProcessGoneReleasesTheViewSetsCrashedAndReturnsTrue() {
        host.show(Artifact)
        val first = views.single()
        assertTrue(host.onRendererGone())
        assertEquals(WebState.Crashed, host.state.value)
        assertTrue(first.destroyed)
        host.view()
        assertEquals(2, views.size)
    }

    @Test
    fun reloadAfterACrashRebuildsTheViewAndLoadsAgain() {
        host.show(Artifact)
        host.onRendererGone()
        host.reload()
        assertEquals(2, views.size)
        assertEquals(listOf(Artifact), views[1].loadedUrls)
        assertEquals(WebState.Loading(Artifact), host.state.value)
    }

    @Test
    fun trimMemoryReleasesOnlyWhileHidden() {
        host.setVisible(true)
        host.show(Artifact)
        val first = host.view()

        host.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertSame(first, host.view())

        host.setVisible(false)
        host.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertTrue(views[0].destroyed)
        assertNotSame(first, host.view())
    }

    @Test
    fun mainFrameRedirectToClaudeLoginSetsNeedsSignInAndStopsLoading() {
        host.show(Artifact)
        val view = views.single()
        val handled = view.webViewClient.shouldOverrideUrlLoading(view, FakeRequest(LoginRedirect))
        assertTrue(handled)
        assertEquals(WebState.NeedsSignIn, host.state.value)
        assertEquals(1, view.stops)
    }

    @Test
    fun showingAgainAfterNeedsSignInLoadsTheUrlAgain() {
        host.show(Artifact)
        val view = views.single()
        view.webViewClient.shouldOverrideUrlLoading(view, FakeRequest(LoginRedirect))
        host.show(Artifact)
        assertEquals(listOf(Artifact, Artifact), view.loadedUrls)
        assertEquals(WebState.Loading(Artifact), host.state.value)
    }

    @Test
    fun showingAgainAfterGoneOrOfflineLoadsTheUrlAgain() {
        host.show(Artifact)
        val view = views.single()
        view.webViewClient.onReceivedHttpError(view, FakeRequest(Artifact), WebResourceResponse("text/html", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0))))
        assertEquals(WebState.Gone, host.state.value)
        host.show(Artifact)
        assertEquals(2, view.loadedUrls.size)
    }

    @Test
    fun mainFrame404SetsGone() {
        assertEquals(WebState.Gone, gonePageState(404))
    }

    @Test
    fun mainFrame410SetsGone() {
        assertEquals(WebState.Gone, gonePageState(410))
    }

    @Test
    fun topLevelNavigationToNonClaudeHostOpensBrowserAndIsBlocked() {
        host.show(Artifact)
        val view = views.single()
        val handled = view.webViewClient.shouldOverrideUrlLoading(view, FakeRequest("https://example.com/page"))
        assertTrue(handled)
        val started = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("example.com", started.data?.host)
    }

    @Test
    fun visualStateCallbackSetsDrawn() {
        host.show(Artifact)
        assertEquals(WebState.Loading(Artifact), host.state.value)
        host.markDrawn(Artifact)
        assertEquals(WebState.Drawn(Artifact), host.state.value)
    }

    @Test
    fun aDrawnCallbackForAnOlderUrlIsIgnored() {
        host.show(Artifact)
        host.show(OtherArtifact)
        host.markDrawn(Artifact)
        assertEquals(WebState.Loading(OtherArtifact), host.state.value)
    }

    @Test
    fun aLinkThatIsNotHttpsIsGone() {
        host.show("http://claude.ai/public/artifacts/abc")
        assertEquals(WebState.Gone, host.state.value)
        assertTrue(views.isEmpty())
    }

    @Test
    fun settingsAreLockedDown() {
        val settings: WebSettings = host.view().settings
        assertTrue(settings.javaScriptEnabled)
        assertTrue(settings.domStorageEnabled)
        assertFalse(settings.allowFileAccess)
        assertFalse(settings.allowContentAccess)
        assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.mixedContentMode)
        // Safe Browsing is switched on in lockDown(); Robolectric does not keep that flag, so it is not read back here.
    }

    private fun gonePageState(code: Int): WebState {
        val host = newHost()
        host.show(Artifact)
        val view = host.view() as CountingWebView
        view.webViewClient.onReceivedHttpError(
            view,
            FakeRequest(Artifact),
            WebResourceResponse("text/html", "utf-8", code, "Gone", emptyMap(), ByteArrayInputStream(ByteArray(0))),
        )
        return host.state.value
    }
}

private class FakeRequest(private val uri: String) : WebResourceRequest {
    override fun getUrl(): Uri = Uri.parse(uri)
    override fun isForMainFrame(): Boolean = true
    override fun isRedirect(): Boolean = false
    override fun hasGesture(): Boolean = false
    override fun getMethod(): String = "GET"
    override fun getRequestHeaders(): Map<String, String> = emptyMap()
}

private class CountingWebView(context: Context) : WebView(context) {
    val loadedUrls = mutableListOf<String>()
    var pauses = 0
    var resumes = 0
    var timerPauses = 0
    var timerResumes = 0
    var stops = 0
    var destroyed = false

    override fun loadUrl(url: String) {
        loadedUrls += url
        super.loadUrl(url)
    }

    override fun onPause() {
        pauses++
        super.onPause()
    }

    override fun onResume() {
        resumes++
        super.onResume()
    }

    override fun pauseTimers() {
        timerPauses++
        super.pauseTimers()
    }

    override fun resumeTimers() {
        timerResumes++
        super.resumeTimers()
    }

    override fun stopLoading() {
        stops++
        super.stopLoading()
    }

    override fun destroy() {
        destroyed = true
        super.destroy()
    }
}
