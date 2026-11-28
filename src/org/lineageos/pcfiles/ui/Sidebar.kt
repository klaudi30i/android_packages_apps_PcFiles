package org.lineageos.pcfiles.ui

import android.view.PointerIcon as AndroidPointerIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Eject
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.lineageos.pcfiles.FilesViewModel
import org.lineageos.pcfiles.MenuTarget
import org.lineageos.pcfiles.R
import org.lineageos.pcfiles.core.Location
import org.lineageos.pcfiles.core.Place
import org.lineageos.pcfiles.core.PlaceKind
import org.lineageos.pcfiles.core.Places
import org.lineageos.pcfiles.core.folderPath

private val PLACE_SHAPE = RoundedCornerShape(10.dp)
private const val MIN_SIDEBAR = 160
private const val MAX_SIDEBAR = 420

/** The sidebar's sections: standard places, volumes, bookmarks. */
private val SECTIONS: List<Set<PlaceKind>> = listOf(
    setOf(
        PlaceKind.RECENT, PlaceKind.HOME, PlaceKind.DESKTOP, PlaceKind.DOCUMENTS, PlaceKind.DOWNLOADS,
        PlaceKind.PICTURES, PlaceKind.MUSIC, PlaceKind.VIDEOS, PlaceKind.TRASH,
    ),
    setOf(PlaceKind.VOLUME),
    setOf(PlaceKind.BOOKMARK),
)

@Composable
fun Sidebar(vm: FilesViewModel, width: Int) {
    val roots by vm.services.roots.collectAsState()
    val bookmarks by vm.services.settings.bookmarks.collectAsState()
    val places = remember(roots, bookmarks) { Places.build(roots, bookmarks) }
    val current = vm.currentTab?.location
    Column(
        Modifier.width(width.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainer)
            .verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 12.dp, bottom = 12.dp),
        )
        SECTIONS.map { kinds -> places.filter { it.kind in kinds } }.filter { it.isNotEmpty() }.forEachIndexed { index, section ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            section.forEach { place -> PlaceRow(vm, place, place.location == current) }
        }
    }
}

@Composable
private fun PlaceRow(vm: FilesViewModel, place: Place, isCurrent: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    var isDropHover by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val background = listOf(isCurrent to colors.secondaryContainer, isDropHover to colors.primaryContainer, isHovered to colors.surfaceContainerHighest)
        .firstOrNull { it.first }?.second ?: Color.Transparent
    val folder = place.location.folderPath
    val isTrash = place.location == Location.Trash
    Column(
        Modifier.fillMaxWidth().clip(PLACE_SHAPE).background(background)
            .hoverable(interaction)
            .clickable { vm.openPlace(place) }
            .otherButtons(
                onSecondary = { position -> vm.openMenu(MenuTarget.PlaceItem(place), position) },
                onMiddle = { vm.openPlace(place, newTab = true) },
            )
            .fileDropTarget(enabled = folder != null || isTrash, onHover = { isDropHover = it }) { uris ->
                folder?.let { vm.drop(uris, it) } ?: vm.dropToTrash(uris)
            }
            .padding(start = 12.dp, end = 4.dp),
    ) {
        Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(placeIcon(place), contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Text(
                placeName(place),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            place.root?.takeIf { place.isEjectable }?.let { root ->
                IconButton(onClick = { vm.eject(root) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Eject, contentDescription = stringResource(R.string.action_eject), modifier = Modifier.size(18.dp))
                }
            }
        }
        if (place.kind == PlaceKind.VOLUME) VolumeUsage(vm, place)
    }
}

/** How full a volume is, as a thin bar under its name. */
@Composable
private fun VolumeUsage(vm: FilesViewModel, place: Place) {
    val path = place.location.folderPath ?: return
    val space = remember(path) { vm.services.storage.space(path) } ?: return
    if (space.total <= 0) return
    LinearProgressIndicator(
        progress = { 1f - space.free.toFloat() / space.total },
        modifier = Modifier.fillMaxWidth().padding(start = 34.dp, end = 12.dp, bottom = 8.dp).height(3.dp),
    )
}

/** Dragging the sidebar's edge resizes it; the width is saved when the drag ends. */
@Composable
fun SidebarHandle(vm: FilesViewModel, width: Int, onWidth: (Int) -> Unit) {
    val density = LocalDensity.current
    var dragged by remember { mutableFloatStateOf(width.toFloat()) }
    val state = rememberDraggableState { delta ->
        dragged = (dragged + with(density) { delta.toDp().value }).coerceIn(MIN_SIDEBAR.toFloat(), MAX_SIDEBAR.toFloat())
        onWidth(dragged.toInt())
    }
    Box(
        Modifier.width(6.dp).fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .pointerHoverIcon(PointerIcon(AndroidPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW))
            .draggable(
                state,
                Orientation.Horizontal,
                onDragStarted = { dragged = width.toFloat() },
                onDragStopped = { vm.setSidebarWidth(dragged.toInt()) },
            ),
    )
}
