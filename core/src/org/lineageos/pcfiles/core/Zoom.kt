package org.lineageos.pcfiles.core

/** List or grid; [iconSizes] are the icon sizes (dp) of each zoom level, smallest first. */
enum class ViewMode(val iconSizes: List<Int>, val defaultLevel: Int) {
    LIST(listOf(24, 32, 48, 64), 1),
    GRID(listOf(48, 64, 96, 128, 192), 2),
}

data class ZoomLevel(val mode: ViewMode, val level: Int) {
    val iconSize: Int get() = mode.iconSizes[level]

    fun zoomIn(): ZoomLevel = of(mode, level + 1)

    fun zoomOut(): ZoomLevel = of(mode, level - 1)

    fun reset(): ZoomLevel = of(mode, mode.defaultLevel)

    companion object {
        fun of(mode: ViewMode, level: Int) = ZoomLevel(mode, level.coerceIn(0, mode.iconSizes.lastIndex))
    }
}
