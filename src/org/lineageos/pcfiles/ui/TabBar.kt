package org.lineageos.pcfiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import org.lineageos.pcfiles.FilesViewModel
import org.lineageos.pcfiles.MenuTarget
import org.lineageos.pcfiles.R
import org.lineageos.pcfiles.core.FilesCommand
import org.lineageos.pcfiles.core.FolderTab
import org.lineageos.pcfiles.core.Location
import org.lineageos.pcfiles.core.folderPath

private val TAB_SHAPE = RoundedCornerShape(12.dp)

private val TAB_MAX_WIDTH = 220.dp

/** Dragged this far off the bar (up or down) and let go, a tab leaves for a window of its own. */
private val DETACH_DISTANCE = 56.dp

/** What letting go of a tab does, by (dragged off the bar, moved over other tabs). */
private val TAB_DROPS: Map<Pair<Boolean, Boolean>, (FilesViewModel, Long, Int) -> Unit> = mapOf(
    (true to true) to { vm, id, _ -> vm.detachTab(id) },
    (true to false) to { vm, id, _ -> vm.detachTab(id) },
    (false to true) to { vm, id, to -> vm.moveTab(id, to) },
    (false to false) to { _, _, _ -> },
)

private val TAB_ICONS: Map<Location, ImageVector> = mapOf(Location.Recent to Icons.Filled.History, Location.Trash to Icons.Filled.Delete)

/** The tab strip, always on top like a browser's, with the "+" after the last tab. Drag a tab off the bar to move it to a new window. */
@Composable
fun TabBar(vm: FilesViewModel) {
    val tabs = vm.tabs.tabs
    if (tabs.isEmpty()) return
    Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 8.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        tabs.forEachIndexed { index, tab ->
            TabChip(vm, tab, index, tab.id == vm.tabs.selectedId, Modifier.weight(1f, fill = false).widthIn(max = TAB_MAX_WIDTH))
            Spacer(Modifier.width(4.dp))
        }
        IconButton(onClick = { vm.run(FilesCommand.NEW_TAB) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_new_tab), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun TabChip(vm: FilesViewModel, tab: FolderTab, index: Int, isSelected: Boolean, modifier: Modifier) {
    val roots by vm.services.roots.collectAsState()
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    var isDropHover by remember { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val detachDistance = with(LocalDensity.current) { DETACH_DISTANCE.toPx() }
    var width by remember { mutableIntStateOf(1) }
    val androidView = LocalView.current
    val colors = MaterialTheme.colorScheme
    val background = listOf(isSelected to colors.surfaceContainerHighest, isDropHover to colors.primaryContainer, isHovered to colors.surfaceContainerHigh)
        .firstOrNull { it.first }?.second ?: Color.Transparent
    val title = locationTitle(tab.location, roots)
    val folder = tab.location.folderPath
    Row(
        modifier.height(36.dp).widthIn(min = 96.dp)
            .zIndex(if (offset != 0f || offsetY != 0f) 1f else 0f)
            .graphicsLayer { translationX = offset; translationY = offsetY }
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .clip(TAB_SHAPE).background(background)
            .hoverable(interaction)
            .clickable { vm.selectTab(tab.id) }
            .otherButtons(
                onSecondary = { position -> vm.openMenu(MenuTarget.Tab(tab.id), position) },
                onMiddle = { vm.closeTab(tab.id) },
            )
            .pointerInput(tab.id, index, detachDistance) {
                detectDragGestures(
                    onDragStart = { vm.selectTab(tab.id) },
                    onDrag = { change, amount ->
                        change.consume()
                        offset += amount.x
                        offsetY += amount.y
                        if (abs(offsetY) > detachDistance) {
                            offset = 0f
                            offsetY = 0f
                            vm.startTabDrag(tab.id)
                            startTabDrag(androidView, tab.location, title, DragColors(colors.primaryContainer.toArgb(), colors.onPrimaryContainer.toArgb()), vm)
                        }
                    },
                    onDragEnd = {
                        val steps = (offset / width).roundToInt()
                        val isOffBar = abs(offsetY) > detachDistance
                        offset = 0f
                        offsetY = 0f
                        TAB_DROPS.getValue(isOffBar to (steps != 0))(vm, tab.id, index + steps)
                    },
                    onDragCancel = {
                        offset = 0f
                        offsetY = 0f
                    },
                )
            }
            .fileDropTarget(enabled = folder != null, onHover = { isDropHover = it }, onLongHover = { vm.selectTab(tab.id) }) { uris ->
                folder?.let { vm.drop(uris, it) }
            }
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            TAB_ICONS[tab.location] ?: Icons.Filled.Folder,
            contentDescription = null,
            tint = if (isSelected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.alpha(if (isHovered || isSelected) 1f else 0f)) {
            IconButton(onClick = { vm.closeTab(tab.id) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close_tab), modifier = Modifier.size(14.dp))
            }
        }
    }
}
