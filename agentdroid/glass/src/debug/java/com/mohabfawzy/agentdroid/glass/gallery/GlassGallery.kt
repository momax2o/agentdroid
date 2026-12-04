package com.mohabfawzy.agentdroid.glass.gallery

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.GlassChip
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.controls.GlassTextField
import com.mohabfawzy.agentdroid.glass.controls.NeedsYouBadge
import com.mohabfawzy.agentdroid.glass.controls.NeedsYouDot
import com.mohabfawzy.agentdroid.glass.controls.PageDots
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.glass.orb.DotOrb
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.orb.OrbSize
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.surface.GlassSheet
import com.mohabfawzy.agentdroid.glass.surface.IconTile
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.glass.wallpaper.DotField
import kotlin.math.roundToInt

/** Every Glass component on one scrolling screen, over the Dot field. */
@Composable
fun GlassGallery() {
    GlassTheme {
        val density = LocalDensity.current.density
        val configuration = LocalConfiguration.current
        val wallpaper = remember(configuration.screenWidthDp, configuration.screenHeightDp, density) {
            val width = (configuration.screenWidthDp * density).roundToInt().coerceAtLeast(1)
            val height = (configuration.screenHeightDp * density).roundToInt().coerceAtLeast(1)
            Bitmap.createBitmap(
                DotField.renderPixels(width, height, density),
                width,
                height,
                Bitmap.Config.ARGB_8888,
            ).asImageBitmap()
        }
        Box(Modifier.fillMaxSize()) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                TypeSection()
                SurfaceSection()
                ControlSection()
                OrbSection()
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(title.uppercase(), style = GlassTheme.typography.label)
        content()
    }
}

@Composable
private fun TypeSection() {
    val type = GlassTheme.typography
    Section("Type") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText("Doto", style = type.clock)
            BasicText("128", style = type.bigNumber)
            BasicText("Page title", style = type.pageTitle)
            BasicText("Good morning", style = type.greeting)
            BasicText("Title", style = type.title)
            BasicText("Host Grotesk", style = type.body)
            BasicText("Body strong", style = type.bodyStrong)
            BasicText("Meta line", style = type.meta)
        }
    }
}

@Composable
private fun SurfaceSection() {
    val type = GlassTheme.typography
    Section("Surfaces") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                BasicText("Card title", style = type.title)
                BasicText("Card meta line", style = type.meta)
            }
            GlassSheet(modifier = Modifier.fillMaxWidth(), onDismissRequest = {}) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    for (icon in listOf(GlassIcons.Phone, GlassIcons.Mail, GlassIcons.Camera, GlassIcons.Spark)) {
                        IconTile {
                            Image(painter = painterResource(icon), contentDescription = null, modifier = Modifier.padding(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlSection() {
    val colors = GlassTheme.colors
    var text by remember { mutableStateOf("") }
    var chip by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf(1) }
    Section("Controls") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Primary", onClick = {})
                GlassButton("Secondary", onClick = {}, style = GlassButtonStyle.Secondary)
                GlassButton("Danger", onClick = {}, style = GlassButtonStyle.Danger)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassChip("Selected", selected = chip, onClick = { chip = !chip })
                GlassChip("Plain", selected = false, onClick = {})
                NeedsYouBadge(count = 3, contentDescription = "3 waiting")
                NeedsYouDot(contentDescription = "Needs you", ringColor = colors.wallpaperBase)
                GlassIconButton(icon = GlassIcons.Gear, contentDescription = "Settings", onClick = {})
            }
            GlassTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = "Search",
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = GlassIcons.Search,
            )
            PageDots(
                pageCount = 3,
                currentPage = page,
                pageLabels = listOf("Agents", "Home", "Apps"),
                onSelectPage = { page = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun OrbSection() {
    Section("Orb") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                DotOrb("Orb", size = OrbSize.Dock, mode = OrbMode.Idle)
                DotOrb("Orb", size = OrbSize.Dock, mode = OrbMode.Idle, needsYou = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                DotOrb("Orb", size = OrbSize.Large, diameter = 120.dp, mode = OrbMode.Idle)
                DotOrb("Orb", size = OrbSize.Large, diameter = 120.dp, mode = OrbMode.Idle, needsYou = true)
            }
        }
    }
}
