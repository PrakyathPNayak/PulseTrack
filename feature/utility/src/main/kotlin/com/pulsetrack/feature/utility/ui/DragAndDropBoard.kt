package com.pulsetrack.feature.utility.ui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex

/**
 * Lightweight drag-to-reorder state for [androidx.compose.foundation.lazy.LazyColumn].
 * Reads drag offset inside [Modifier.graphicsLayer] to avoid recomposing cards during drags.
 */
@Stable
class BoardDragDropState(
    private val listState: LazyListState,
    private val headerItemCount: Int,
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    private val onDragEnd: () -> Unit,
) {
    var draggingItemId by mutableStateOf<Long?>(null)
        private set

    var draggingDistanceY by mutableFloatStateOf(0f)
        private set

    private var currentBoardIndex: Int = -1

    fun onDragStart(itemId: Long, boardIndex: Int) {
        draggingItemId = itemId
        draggingDistanceY = 0f
        currentBoardIndex = boardIndex
    }

    fun onDragDelta(deltaY: Float, totalBoardItems: Int) {
        if (draggingItemId == null || currentBoardIndex < 0) return
        draggingDistanceY += deltaY

        val currentLazyIndex = currentBoardIndex + headerItemCount
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val currentInfo = visibleItems.firstOrNull { it.index == currentLazyIndex } ?: return
        val currentCenterY = currentInfo.offset + currentInfo.size / 2f + draggingDistanceY

        val targetInfo: LazyListItemInfo? = when {
            draggingDistanceY > 0f && currentBoardIndex < totalBoardItems - 1 -> {
                visibleItems.firstOrNull { info ->
                    info.index == currentLazyIndex + 1 &&
                        currentCenterY > info.offset + info.size * 0.45f
                }
            }

            draggingDistanceY < 0f && currentBoardIndex > 0 -> {
                visibleItems.firstOrNull { info ->
                    info.index == currentLazyIndex - 1 &&
                        currentCenterY < info.offset + info.size * 0.55f
                }
            }

            else -> null
        }

        if (targetInfo != null) {
            val targetBoardIndex = targetInfo.index - headerItemCount
            if (targetBoardIndex in 0 until totalBoardItems && targetBoardIndex != currentBoardIndex) {
                val shift = (targetInfo.offset - currentInfo.offset).toFloat()
                onMove(currentBoardIndex, targetBoardIndex)
                currentBoardIndex = targetBoardIndex
                draggingDistanceY -= shift
            }
        }
    }

    fun onDragFinished() {
        if (draggingItemId != null) {
            draggingItemId = null
            draggingDistanceY = 0f
            currentBoardIndex = -1
            onDragEnd()
        }
    }
}

@Composable
fun rememberBoardDragDropState(
    listState: LazyListState,
    headerItemCount: Int = 0,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onDragEnd: () -> Unit,
): BoardDragDropState = remember(listState, headerItemCount, onMove, onDragEnd) {
    BoardDragDropState(
        listState = listState,
        headerItemCount = headerItemCount,
        onMove = onMove,
        onDragEnd = onDragEnd,
    )
}

fun Modifier.draggableBoardCard(
    dragState: BoardDragDropState,
    itemId: Long,
): Modifier {
    val isDragging = dragState.draggingItemId == itemId
    return this
        .zIndex(if (isDragging) 2f else 0f)
        .graphicsLayer {
            if (isDragging) {
                translationY = dragState.draggingDistanceY
                scaleX = 1.015f
                scaleY = 1.015f
                shadowElevation = 12f
                alpha = 0.96f
            }
        }
}

fun Modifier.boardDragHandle(
    dragState: BoardDragDropState,
    itemId: Long,
    boardIndex: Int,
    totalBoardItems: Int,
): Modifier = this.pointerInput(itemId, boardIndex, totalBoardItems) {
    detectVerticalDragGestures(
        onDragStart = {
            dragState.onDragStart(itemId = itemId, boardIndex = boardIndex)
        },
        onDragEnd = {
            dragState.onDragFinished()
        },
        onDragCancel = {
            dragState.onDragFinished()
        },
        onVerticalDrag = { change, dragAmount ->
            change.consume()
            dragState.onDragDelta(
                deltaY = dragAmount,
                totalBoardItems = totalBoardItems,
            )
        },
    )
}
