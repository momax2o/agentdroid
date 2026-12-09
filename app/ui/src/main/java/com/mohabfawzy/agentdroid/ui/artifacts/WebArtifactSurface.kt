package com.mohabfawzy.agentdroid.ui.artifacts

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.drawToBitmap
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.seams.ArtifactSurface
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Test tag of the picture shown before, or instead of, the live page. */
const val ArtifactSnapshotTag = "artifact_snapshot"

/** Test tag of the live web view. */
const val ArtifactLiveViewTag = "artifact_live_view"

/**
 * The live artifact surface. The last picture shows at once; the live page takes over when it has drawn.
 * Off the page, the picture is saved and the view is paused. Offline, the picture stays with its time.
 * Without a session the page offers Sign in; a gone link and a crashed page each say so and offer their
 * own action. Agentdroid never fills, reads or stores the sign-in form.
 */
class WebArtifactSurface(
    private val host: ArtifactWebHost,
    private val snapshots: ArtifactSnapshots,
    private val session: ArtifactSession,
    private val online: () -> Boolean,
) : ArtifactSurface {

    @Composable
    override fun Content(artifact: PinnedArtifact, pageVisible: Boolean, modifier: Modifier) {
        val context = LocalContext.current
        val state by host.state.collectAsState()
        val snapshot by produceState<Snapshot?>(null, artifact.id, pageVisible) {
            value = withContext(Dispatchers.IO) { snapshots.load(artifact.id) }
        }

        // Coming back from the sign-in screen (or any other app) retries a stuck page.
        var resumes by remember { mutableIntStateOf(0) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumes++ }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        LaunchedEffect(artifact.url, pageVisible, resumes) {
            if (pageVisible) {
                host.setVisible(true)
                if (online()) host.show(artifact.url)
            } else {
                if ((host.state.value as? WebState.Drawn)?.url == artifact.url) {
                    captureSnapshot(snapshots, host.view(), artifact.id, System.currentTimeMillis())
                }
                host.setVisible(false)
            }
        }

        val drawn = (state as? WebState.Drawn)?.url == artifact.url
        val loading = (state as? WebState.Loading)?.url == artifact.url
        val offline = state == WebState.Offline || (!drawn && !online())

        Box(modifier) {
            when {
                state == WebState.NeedsSignIn -> SignInPanel(session, context, resumes)
                state == WebState.Gone -> PanelText(
                    title = stringResource(R.string.artifacts_gone),
                    body = stringResource(R.string.artifacts_gone_hint),
                )
                state == WebState.Crashed -> PanelText(
                    title = stringResource(R.string.artifacts_crashed),
                    action = stringResource(R.string.artifacts_reload),
                    onAction = { host.reload() },
                )
                else -> {
                    if ((drawn || loading) && !offline) {
                        AndroidView(
                            factory = { host.view() },
                            modifier = Modifier.fillMaxSize().testTag(ArtifactLiveViewTag),
                        )
                    }
                    if (!drawn) {
                        snapshot?.let {
                            Image(
                                bitmap = it.bitmap,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize().testTag(ArtifactSnapshotTag),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                    if (offline) OfflineLine(snapshot)
                }
            }
        }
    }

}

/**
 * Saves a picture of [view] under [id], taken at [at]. Called as the owner leaves the page. Skipped when
 * the view has not been laid out, since there is nothing to draw yet.
 */
internal suspend fun captureSnapshot(snapshots: ArtifactSnapshots, view: View, id: String, at: Long) {
    if (!view.isLaidOut || view.width == 0 || view.height == 0) return
    val picture = view.drawToBitmap()
    withContext(Dispatchers.IO) { snapshots.save(id, picture, at) }
}

@Composable
private fun SignInPanel(session: ArtifactSession, context: Context, resumes: Int) {
    val signedIn = remember(resumes) { session.isSignedIn() }
    PanelText(
        title = stringResource(R.string.artifacts_sign_in),
        action = stringResource(
            if (signedIn) R.string.artifacts_sign_in_again else R.string.artifacts_sign_in_button,
        ),
        onAction = { startSignIn(context) },
    )
}

@Composable
private fun PanelText(
    title: String,
    body: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(text = title, style = GlassTheme.typography.title)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            BasicText(text = body, style = GlassTheme.typography.meta)
        }
        if (action != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            GlassButton(text = action, onClick = onAction, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Offline: with a picture, its time along the bottom; without one, a plain line. Never a spinner. */
@Composable
private fun OfflineLine(snapshot: Snapshot?) {
    if (snapshot == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            BasicText(text = stringResource(R.string.artifacts_offline_plain), style = GlassTheme.typography.meta)
        }
    } else {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
            BasicText(
                text = stringResource(R.string.artifacts_offline, formatTime(snapshot.at)),
                style = GlassTheme.typography.meta,
            )
        }
    }
}

private fun startSignIn(context: Context) {
    val intent = ArtifactSignInActivity.intent(context)
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private fun formatTime(at: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))

/** True when the phone reports an active network with internet access. Only the capability is read. */
fun activeNetworkOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
