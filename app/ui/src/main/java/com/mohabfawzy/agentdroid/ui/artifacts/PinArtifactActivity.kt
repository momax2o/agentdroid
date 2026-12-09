package com.mohabfawzy.agentdroid.ui.artifacts

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassTextField
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.artifacts.ArtifactUrls
import com.mohabfawzy.agentdroid.home.artifacts.PinResult
import com.mohabfawzy.agentdroid.home.artifacts.PrefsArtifactSource
import com.mohabfawzy.agentdroid.safemode.SafeModeActivity
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** Test tags of the pin sheet. */
const val PinTitleTag = "pin_artifact_title"
const val PinButtonTag = "pin_artifact_button"

/**
 * The share target: "Pin to Artifacts" from Android's share sheet. It takes the first https link in
 * the shared text, pre-fills a title and asks the owner to confirm. Nothing about the link or the
 * title is logged.
 */
class PinArtifactActivity : ComponentActivity(), KoinComponent {
    private var link: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        if (SafeModeActivity.redirectIfActive(this)) {
            super.onCreate(null)
            finish()
            return
        }
        super.onCreate(savedInstanceState)
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val found = ArtifactUrls.firstHttpsLink(shared)
        link = found
        val host = found?.let { ArtifactUrls.hostOf(it) }
        val initialTitle = found?.let { ArtifactUrls.titleFrom(subject, shared, it) }.orEmpty()
        setContent {
            GlassMaterialTheme {
                PinArtifactSheet(
                    host = host,
                    initialTitle = initialTitle,
                    onPin = ::pin,
                    onCancel = ::finish,
                )
            }
        }
    }

    /** Runs only from the sheet's Pin button. Finishes on success, and keeps the sheet open on a refusal. */
    internal fun pin(title: String) {
        val url = link ?: return
        lifecycleScope.launch {
            when (get<PrefsArtifactSource>().pin(title, url)) {
                is PinResult.Pinned -> {
                    toast(R.string.artifacts_pinned)
                    finish()
                }
                is PinResult.Updated -> {
                    toast(R.string.artifacts_updated)
                    finish()
                }
                PinResult.Refused -> toast(R.string.artifacts_pin_refused)
            }
        }
    }

    private fun toast(@StringRes res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
}

/**
 * The pin sheet. It only ever receives the host, never the full link, so the URL cannot be drawn.
 * With no host (nothing shareable was an https link) it says so and Pin stays disabled.
 */
@Composable
fun PinArtifactSheet(
    host: String?,
    initialTitle: String,
    onPin: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    val trimmed = title.trim()
    val canPin = host != null && trimmed.isNotEmpty() && trimmed.length <= ArtifactUrls.MaxTitleLength
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        GlassSheet(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                BasicText(
                    text = stringResource(R.string.artifacts_pin_heading),
                    style = GlassTheme.typography.title,
                )
                Spacer(Modifier.height(12.dp))
                if (host == null) {
                    BasicText(
                        text = stringResource(R.string.artifacts_pin_no_link),
                        style = GlassTheme.typography.body,
                    )
                } else {
                    BasicText(text = host, style = GlassTheme.typography.meta)
                    Spacer(Modifier.height(12.dp))
                    GlassTextField(
                        value = title,
                        onValueChange = { title = it.take(ArtifactUrls.MaxTitleLength) },
                        placeholder = stringResource(R.string.artifacts_pin_title_hint),
                        imeAction = ImeAction.Done,
                        modifier = Modifier.fillMaxWidth().testTag(PinTitleTag),
                    )
                }
                Spacer(Modifier.height(16.dp))
                GlassButton(
                    text = stringResource(R.string.artifacts_pin_button),
                    onClick = { onPin(trimmed) },
                    enabled = canPin,
                    modifier = Modifier.fillMaxWidth().testTag(PinButtonTag),
                )
                Spacer(Modifier.height(8.dp))
                GlassButton(
                    text = stringResource(R.string.artifacts_pin_cancel),
                    onClick = onCancel,
                    style = GlassButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
