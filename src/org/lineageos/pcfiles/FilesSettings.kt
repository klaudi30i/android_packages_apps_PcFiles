package org.lineageos.pcfiles

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.lineageos.pcfiles.core.Bookmarks
import org.lineageos.pcfiles.core.RecentUses
import org.lineageos.pcfiles.core.SortOrder
import org.lineageos.pcfiles.core.ViewMode
import org.lineageos.pcfiles.core.ZoomLevel

/** How folders are shown; the same in every window. */
data class ViewSettings(
    val showHidden: Boolean = false,
    val viewMode: ViewMode = ViewMode.GRID,
    val listLevel: Int = ViewMode.LIST.defaultLevel,
    val gridLevel: Int = ViewMode.GRID.defaultLevel,
    val sort: SortOrder = SortOrder.DEFAULT,
    val sidebarVisible: Boolean = true,
    val sidebarWidth: Int = DEFAULT_SIDEBAR_WIDTH,
    val searchSubfolders: Boolean = false,
) {
    val zoom: ZoomLevel get() = ZoomLevel.of(viewMode, LEVELS.getValue(viewMode)(this))

    fun withZoom(zoom: ZoomLevel): ViewSettings = ZOOM_SETTERS.getValue(zoom.mode)(this, zoom.level)

    companion object {
        const val DEFAULT_SIDEBAR_WIDTH = 220
        private val LEVELS: Map<ViewMode, (ViewSettings) -> Int> = mapOf(
            ViewMode.LIST to { it.listLevel },
            ViewMode.GRID to { it.gridLevel },
        )
        private val ZOOM_SETTERS: Map<ViewMode, (ViewSettings, Int) -> ViewSettings> = mapOf(
            ViewMode.LIST to { s, level -> s.copy(listLevel = level) },
            ViewMode.GRID to { s, level -> s.copy(gridLevel = level) },
        )
    }
}

/** Settings, bookmarks, files opened from the app and the last window's tabs, in shared preferences. */
class FilesSettings(context: Context) {
    private val prefs = context.getSharedPreferences("files", Context.MODE_PRIVATE)

    private val _view = MutableStateFlow(readView())
    val view: StateFlow<ViewSettings> = _view.asStateFlow()

    private val _bookmarks = MutableStateFlow(Bookmarks.parse(prefs.getString(KEY_BOOKMARKS, "").orEmpty()))
    val bookmarks: StateFlow<Bookmarks> = _bookmarks.asStateFlow()

    private val _uses = MutableStateFlow(RecentUses.parse(prefs.getString(KEY_USES, "").orEmpty()))
    val uses: StateFlow<RecentUses> = _uses.asStateFlow()

    fun updateView(transform: (ViewSettings) -> ViewSettings) {
        _view.update(transform)
        writeView(_view.value)
    }

    fun updateBookmarks(transform: (Bookmarks) -> Bookmarks) {
        _bookmarks.update(transform)
        prefs.edit().putString(KEY_BOOKMARKS, _bookmarks.value.encode()).apply()
    }

    fun recordUse(path: String) {
        _uses.update { it.add(path, System.currentTimeMillis()) }
        prefs.edit().putString(KEY_USES, _uses.value.encode()).apply()
    }

    var session: String?
        get() = prefs.getString(KEY_SESSION, null)
        set(value) = prefs.edit().putString(KEY_SESSION, value).apply()

    private fun readView() = ViewSettings(
        showHidden = prefs.getBoolean(KEY_HIDDEN, false),
        viewMode = ViewMode.entries.firstOrNull { it.name == prefs.getString(KEY_MODE, null) } ?: ViewMode.GRID,
        listLevel = prefs.getInt(KEY_LIST_LEVEL, ViewMode.LIST.defaultLevel),
        gridLevel = prefs.getInt(KEY_GRID_LEVEL, ViewMode.GRID.defaultLevel),
        sort = SortOrder.parse(prefs.getString(KEY_SORT, "").orEmpty()),
        sidebarVisible = prefs.getBoolean(KEY_SIDEBAR, true),
        sidebarWidth = prefs.getInt(KEY_SIDEBAR_WIDTH, ViewSettings.DEFAULT_SIDEBAR_WIDTH),
        searchSubfolders = prefs.getBoolean(KEY_SUBFOLDERS, false),
    )

    private fun writeView(view: ViewSettings) {
        prefs.edit()
            .putBoolean(KEY_HIDDEN, view.showHidden)
            .putString(KEY_MODE, view.viewMode.name)
            .putInt(KEY_LIST_LEVEL, view.listLevel)
            .putInt(KEY_GRID_LEVEL, view.gridLevel)
            .putString(KEY_SORT, view.sort.encode())
            .putBoolean(KEY_SIDEBAR, view.sidebarVisible)
            .putInt(KEY_SIDEBAR_WIDTH, view.sidebarWidth)
            .putBoolean(KEY_SUBFOLDERS, view.searchSubfolders)
            .apply()
    }

    private companion object {
        const val KEY_HIDDEN = "show_hidden"
        const val KEY_MODE = "view_mode"
        const val KEY_LIST_LEVEL = "list_level"
        const val KEY_GRID_LEVEL = "grid_level"
        const val KEY_SORT = "sort"
        const val KEY_SIDEBAR = "sidebar"
        const val KEY_SIDEBAR_WIDTH = "sidebar_width"
        const val KEY_SUBFOLDERS = "search_subfolders"
        const val KEY_BOOKMARKS = "bookmarks"
        const val KEY_USES = "recent_uses"
        const val KEY_SESSION = "session"
    }
}
