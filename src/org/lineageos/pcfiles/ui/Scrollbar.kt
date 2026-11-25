package org.lineageos.pcfiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Where a scrolled list is: the share before the first visible item and the share on screen (0..1). */
data class ScrollPosition(val start: Float, val visible: Float)

/** What the scrollbar needs from a lazy list or grid. */
interface Scrollable {
    fun position(): ScrollPosition?

    suspend fun scrollTo(fraction: Float)
}

fun LazyListState.asScrollable(): Scrollable = object : Scrollable {
    override fun position(): ScrollPosition? {
        val info = layoutInfo
        val total = info.totalItemsCount
        val first = info.visibleItemsInfo.firstOrNull() ?: return null
        if (total == 0) return null
        val partial = firstVisibleItemScrollOffset.toFloat() / first.size.coerceAtLeast(1)
        return ScrollPosition((firstVisibleItemIndex + partial) / total, info.visibleItemsInfo.size.toFloat() / total)
    }

    override suspend fun scrollTo(fraction: Float) = scrollToItem((fraction * layoutInfo.totalItemsCount).toInt())
}

fun LazyGridState.asScrollable(): Scrollable = object : Scrollable {
    override fun position(): ScrollPosition? {
        val info = layoutInfo
        val total = info.totalItemsCount
        if (total == 0 || info.visibleItemsInfo.isEmpty()) return null
        return ScrollPosition(firstVisibleItemIndex.toFloat() / total, info.visibleItemsInfo.size.toFloat() / total)
    }

    override suspend fun scrollTo(fraction: Float) = scrollToItem((fraction * layoutInfo.totalItemsCount).toInt())
}

private const val MIN_THUMB_DP = 32

/** A thin bar at the right edge; dragging the thumb scrolls. Hidden when everything fits. */
@Composable
fun VerticalScrollbar(scrollable: Scrollable, modifier: Modifier = Modifier) {
    val position = scrollable.position() ?: return
    if (position.visible >= 1f) return
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isDragged by interaction.collectIsDraggedAsState()
    val isActive = isHovered || isDragged
    BoxWithConstraints(modifier.fillMaxHeight().width(12.dp).padding(vertical = 4.dp).hoverable(interaction)) {
        val track = constraints.maxHeight.toFloat()
        val minThumb = with(density) { MIN_THUMB_DP.dp.toPx() }
        val thumb = (position.visible * track).coerceIn(minThumb, track)
        val room = (track - thumb).coerceAtLeast(1f)
        val top = (position.start / (1f - position.visible).coerceAtLeast(0.0001f) * room).coerceIn(0f, room)
        val drag = rememberDraggableState { delta ->
            val fraction = ((top + delta) / room).coerceIn(0f, 1f) * (1f - position.visible)
            scope.launch { scrollable.scrollTo(fraction) }
        }
        Box(
            Modifier
                .offset { IntOffset(0, top.roundToInt()) }
                .fillMaxWidth()
                .height(with(density) { thumb.toDp() })
                .padding(horizontal = if (isActive) 2.dp else 4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (isActive) 0.45f else 0.25f))
                .draggable(drag, Orientation.Vertical, interactionSource = interaction),
        )
    }
}
