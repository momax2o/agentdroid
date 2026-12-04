package de.mm20.launcher2.ui.launcher.search.filters

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassChip
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.preferences.KeyboardFilterBarItem
import de.mm20.launcher2.search.SearchFilters
import de.mm20.launcher2.ui.modifier.consumeAllScrolling

/**
 * The filter chips above the keyboard: Glass chips on the sheet's dark base.
 * The bar grows with the chips when the font scale does.
 */
@Composable
fun KeyboardFilterBar(
    filters: SearchFilters,
    onFiltersChange: (SearchFilters) -> Unit,
    items: List<KeyboardFilterBarItem>,
) {
    val context = LocalContext.current
    val glass = GlassTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(glass.sheetBottom)
            .navigationBarsPadding()
            .imePadding()
            .heightIn(min = 50.dp)
    ) {
        HorizontalDivider(color = glass.hairline)
        Row(
            modifier = Modifier
                .consumeAllScrolling()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in items.indices) {
                val item = items[i]
                val prevItem = items.getOrNull(i - 1)
                if (prevItem != null && prevItem.isCategory != item.isCategory) {
                    VerticalDivider(
                        modifier = Modifier
                            .height(36.dp)
                            .padding(end = 8.dp),
                        color = glass.hairline,
                    )
                }
                GlassChip(
                    modifier = Modifier.padding(end = if (i == items.lastIndex) 0.dp else 8.dp),
                    text = item.getLabel(context),
                    selected = filters.isSelected(item),
                    onClick = {
                        onFiltersChange(filters.toggle(item))
                    },
                    icon = item.iconSmall,
                )
            }
        }
        HorizontalDivider(color = glass.hairline)
    }
}
