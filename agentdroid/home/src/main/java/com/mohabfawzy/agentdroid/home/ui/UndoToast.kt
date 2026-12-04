package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R

/** Test tag of the toast's container. */
const val UndoToastTag = "undo_toast"

/** R20: the toast is #F2F2F2 with black text, so it reads against any wallpaper. */
private val ToastFill = Color(0xFFF2F2F2)
private val ToastText = Color.Black

private val ToastShape = RoundedCornerShape(24.dp)

/**
 * The Undo bar: a message ("Weather removed") and an Undo button, #F2F2F2 with
 * black text (R20). The message wraps at large font sizes and the toast grows
 * with it; Undo keeps a 48dp target. It is a polite live region, so TalkBack
 * announces it without stealing focus. The text never changes while it shows:
 * a hold that counts down ("Sending in 5 s") says its time once (F5).
 */
@Composable
fun UndoToast(text: String, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val typography = GlassTheme.typography
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag(UndoToastTag)
            .clip(ToastShape)
            .background(ToastFill)
            .heightIn(min = 48.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = typography.body.copy(color = ToastText),
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
        )
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clip(ToastShape)
                .clickable(role = Role.Button, onClick = onUndo)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.home_undo),
                style = typography.bodyStrong.copy(color = ToastText),
            )
        }
    }
}
