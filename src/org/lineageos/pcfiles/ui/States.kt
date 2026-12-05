package org.lineageos.pcfiles.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pcfiles.FilesViewModel
import org.lineageos.pcfiles.PaneError
import org.lineageos.pcfiles.PaneState
import org.lineageos.pcfiles.R
import org.lineageos.pcfiles.core.Location
import org.lineageos.pcfiles.core.StorageRoots

/** An empty or broken listing: what is wrong, and a button when there is something to do. */
private data class EmptyLook(val icon: ImageVector, val text: Int, val action: Int? = null, val onAction: (FilesViewModel) -> Unit = {})

/** The first rule that applies decides what an empty listing says. */
private val EMPTY_RULES: List<Pair<(PaneState, FilesViewModel) -> Boolean, EmptyLook>> = listOf(
    { pane: PaneState, _: FilesViewModel -> pane.error == PaneError.NOT_FOUND } to
        EmptyLook(Icons.Filled.Error, R.string.empty_not_found, R.string.action_go_home) { vm ->
            StorageRoots.primary(vm.roots)?.let { vm.navigate(Location.Folder(it.path)) }
        },
    { pane: PaneState, vm: FilesViewModel -> pane.error == PaneError.NO_ACCESS && !vm.hasAccess } to
        EmptyLook(Icons.Filled.Lock, R.string.empty_no_access, R.string.action_allow_access) { vm -> vm.openAccessSettings() },
    { pane: PaneState, _: FilesViewModel -> pane.error == PaneError.NO_ACCESS } to
        EmptyLook(Icons.Filled.Lock, R.string.empty_cannot_open),
    { pane: PaneState, _: FilesViewModel -> pane.isSearchActive && !pane.isSearching } to
        EmptyLook(Icons.Filled.Search, R.string.empty_no_results),
    { pane: PaneState, _: FilesViewModel -> pane.location == Location.Trash } to
        EmptyLook(Icons.Filled.Delete, R.string.empty_trash),
    { pane: PaneState, _: FilesViewModel -> pane.location == Location.Recent } to
        EmptyLook(Icons.Filled.History, R.string.empty_recent),
    { pane: PaneState, _: FilesViewModel -> !pane.isSearchActive } to
        EmptyLook(Icons.Filled.FolderOpen, R.string.empty_folder),
)

@Composable
fun EmptyState(vm: FilesViewModel, pane: PaneState) {
    if (pane.isLoading || pane.entries.isNotEmpty()) return
    val look = EMPTY_RULES.firstOrNull { (applies, _) -> applies(pane, vm) }?.second ?: return
    CenteredColumn {
        Icon(look.icon, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(look.text), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        look.action?.let { action ->
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = { look.onAction(vm) }) { Text(stringResource(action)) }
        }
    }
}

/** Under the list: how many items the folder holds, and what is selected with its size. */
@Composable
fun StatusBar(pane: PaneState) {
    if (pane.isLoading || pane.error != null) return
    val context = LocalContext.current
    val selection = statusText(pane)
    Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(formatItems(context, pane.entries.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        selection?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
    }
}

@Composable
private fun statusText(pane: PaneState): String? {
    val context = LocalContext.current
    val locale = currentLocale()
    val selected = pane.selectedEntries
    if (selected.isEmpty()) return stringResource(R.string.status_searching).takeIf { pane.isSearching }
    val single = selected.singleOrNull()
    if (single != null) return stringResource(R.string.status_selected_one, single.name, formatEntrySize(context, single, locale))
    val bytes = selected.filterNot { it.isDirectory }.sumOf { it.size }
    return pluralStringResource(R.plurals.status_selected, selected.size, selected.size, formatSize(context, bytes, locale))
}
