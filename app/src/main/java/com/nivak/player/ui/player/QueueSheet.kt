package com.nivak.player.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.util.FormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class KeyedQueueEntry(
    val key: String,
    val song: Song
)

/**
 * Clean luminous frosted-glass Queue card with rock-solid vertical drag-to-reorder:
 *  - Stable occurrence-based item keys (never tied to index!) so dragging never cancels mid-swap.
 *  - Immediate vertical drag directly on the handle disables list scroll & horizontal swipe
 *    for the duration of the drag, plus smooth edge auto-scroll.
 *  - Zero red background and zero delete button — swipe horizontally to remove.
 */
@Composable
fun QueueBottomSheet(
    queue: List<Song>,
    currentIndex: Int,
    repeatMode: RepeatModeState,
    shuffleEnabled: Boolean = false,
    autoMixEnabled: Boolean = false,
    autoMixHint: String = "",
    onDismiss: () -> Unit,
    onTapSong: (Int) -> Unit,
    onMoveItem: (from: Int, to: Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearQueue: (() -> Unit)? = null,
    onCycleRepeatMode: () -> Unit,
    onSetRepeatMode: ((RepeatModeState) -> Unit)? = null,
    onToggleShuffle: () -> Unit = {},
    onToggleAutoMix: () -> Unit = {},
    onLongPressSong: (Song) -> Unit = {},
    anchorInRoot: Offset? = null
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val itemHeightPx = with(density) { 62.dp.toPx() }

    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)
    val fgMuted = if (tokens.isDark) Color.White.copy(alpha = 0.56f) else Color(0xFF6B7280)

    // Assign stable keys per song instance so swapping never tears down the dragged pointerInput
    val keyedQueue = remember(queue) {
        val counts = HashMap<Long, Int>(queue.size)
        queue.map { song ->
            val occ = counts.getOrDefault(song.id, 0)
            counts[song.id] = occ + 1
            KeyedQueueEntry(key = "${song.id}#$occ", song = song)
        }
    }

    var localOrder by remember { mutableStateOf(keyedQueue) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    // Keep localOrder synced with external queue updates when not actively dragging
    LaunchedEffect(keyedQueue, draggingKey) {
        if (draggingKey == null) {
            localOrder = keyedQueue
        }
    }

    val currentQueueSize by rememberUpdatedState(localOrder.size)
    val currentOnMove by rememberUpdatedState(onMoveItem)

    // Edge auto-scroll while dragging near the top or bottom of the visible list
    LaunchedEffect(draggingKey) {
        val activeKey = draggingKey ?: return@LaunchedEffect
        while (draggingKey == activeKey) {
            val info = listState.layoutInfo
            val idx = localOrder.indexOfFirst { it.key == activeKey }
            val item = info.visibleItemsInfo.firstOrNull { it.index == idx }
            if (item != null) {
                val itemCenter = item.offset + dragDeltaY + item.size * 0.5f
                val topEdge = info.viewportStartOffset + itemHeightPx * 0.9f
                val botEdge = info.viewportEndOffset - itemHeightPx * 0.9f
                val scrollAmt = when {
                    itemCenter < topEdge -> -14f
                    itemCenter > botEdge -> 14f
                    else -> 0f
                }
                if (scrollAmt != 0f) {
                    val scrolled = listState.scrollBy(scrollAmt)
                    if (scrolled != 0f) {
                        dragDeltaY += scrolled
                    }
                }
            }
            delay(16L)
        }
    }

    val queueSubtitle = buildString {
        append("${queue.size} tracks in queue")
        if (autoMixEnabled && autoMixHint.isNotBlank()) {
            append(" • AutoMix: $autoMixHint")
        } else if (autoMixEnabled) {
            append(" • AutoMix ON")
        }
    }

    val canClearQueue = onClearQueue != null && queue.size > 1
    val actionBtnBg = if (tokens.isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.07f)

    GlassOverlayCard(
        title = "Queue",
        subtitle = queueSubtitle,
        centeredHeader = false,
        showCloseButton = true,
        headerExtraAction = if (onClearQueue != null) {
            {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(actionBtnBg.copy(alpha = actionBtnBg.alpha * if (canClearQueue) 1f else 0.45f))
                        .pressableScale(pressedScale = 0.88f)
                        .clickable(enabled = canClearQueue) {
                            haptics.tick()
                            onClearQueue()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear queue except current song",
                        tint = fgPrimary.copy(alpha = if (canClearQueue) 0.92f else 0.35f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        } else null,
        maxHeight = 560.dp,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { _ ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueModePill(
                icon = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                active = shuffleEnabled,
                onClick = { haptics.tick(); onToggleShuffle() },
                modifier = Modifier.weight(1f)
            )
            QueueModePill(
                icon = if (repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = "Loop One",
                active = repeatMode == RepeatModeState.ONE,
                onClick = {
                    haptics.tick()
                    if (onSetRepeatMode != null) {
                        onSetRepeatMode(if (repeatMode == RepeatModeState.ONE) RepeatModeState.OFF else RepeatModeState.ONE)
                    } else {
                        onCycleRepeatMode()
                    }
                },
                modifier = Modifier.weight(1f)
            )
            QueueModePill(
                icon = Icons.Rounded.AllInclusive,
                contentDescription = "Loop All",
                active = repeatMode == RepeatModeState.ALL,
                onClick = {
                    haptics.tick()
                    if (onSetRepeatMode != null) {
                        onSetRepeatMode(if (repeatMode == RepeatModeState.ALL) RepeatModeState.OFF else RepeatModeState.ALL)
                    } else {
                        onCycleRepeatMode()
                    }
                },
                modifier = Modifier.weight(1f)
            )
            QueueModePill(
                icon = Icons.Rounded.AutoAwesome,
                contentDescription = "AutoMix",
                active = autoMixEnabled,
                onClick = { haptics.tick(); onToggleAutoMix() },
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            state = listState,
            userScrollEnabled = draggingKey == null,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 410.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(localOrder, key = { _, entry -> entry.key }) { index, entry ->
                val song = entry.song
                val isCurrent = index == currentIndex && draggingKey == null
                val isDragging = entry.key == draggingKey
                val dismissEnabled = draggingKey == null

                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        if (dismissEnabled && (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd)) {
                            haptics.tick()
                            onRemoveItem(index)
                            true
                        } else false
                    }
                )

                val bgColor by animateColorAsState(
                    targetValue = when {
                        isDragging -> Color.White.copy(alpha = if (tokens.isDark) 0.28f else 0.92f)
                        isCurrent -> Color.White.copy(alpha = if (tokens.isDark) 0.16f else 0.65f)
                        else -> Color.Transparent
                    },
                    label = "queue_item_bg"
                )

                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = dismissEnabled,
                    enableDismissFromEndToStart = dismissEnabled,
                    backgroundContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (tokens.isDark) Color.White.copy(alpha = 0.05f)
                                    else Color.Black.copy(alpha = 0.04f)
                                )
                        )
                    },
                    modifier = Modifier
                        .zIndex(if (isDragging) 10f else 0f)
                        .graphicsLayer {
                            if (isDragging) {
                                translationY = dragDeltaY
                                scaleX = 1.03f
                                scaleY = 1.03f
                                shadowElevation = 18f
                            }
                        }
                ) {
                    @OptIn(ExperimentalFoundationApi::class)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                            .combinedClickable(
                                enabled = draggingKey == null,
                                onClick = {
                                    haptics.click()
                                    onTapSong(index)
                                },
                                onLongClick = {
                                    haptics.longPress()
                                    onLongPressSong(song)
                                },
                            )
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Generous immediate vertical drag handle (stable key = never interrupted!)
                        Box(
                            modifier = Modifier
                                .size(width = 38.dp, height = 52.dp)
                                .pointerInput(entry.key) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            haptics.tick()
                                            draggingKey = entry.key
                                            dragDeltaY = 0f
                                        },
                                        onDragEnd = {
                                            draggingKey = null
                                            dragDeltaY = 0f
                                        },
                                        onDragCancel = {
                                            draggingKey = null
                                            dragDeltaY = 0f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragDeltaY += dragAmount
                                            val fromIdx = localOrder.indexOfFirst { it.key == entry.key }
                                            if (fromIdx < 0) return@detectVerticalDragGestures

                                            if (dragDeltaY >= itemHeightPx * 0.55f && fromIdx < currentQueueSize - 1) {
                                                val toIdx = fromIdx + 1
                                                val mutable = localOrder.toMutableList()
                                                val moved = mutable.removeAt(fromIdx)
                                                mutable.add(toIdx, moved)
                                                localOrder = mutable
                                                dragDeltaY -= itemHeightPx
                                                haptics.tick()
                                                scope.launch { currentOnMove(fromIdx, toIdx) }
                                            } else if (dragDeltaY <= -itemHeightPx * 0.55f && fromIdx > 0) {
                                                val toIdx = fromIdx - 1
                                                val mutable = localOrder.toMutableList()
                                                val moved = mutable.removeAt(fromIdx)
                                                mutable.add(toIdx, moved)
                                                localOrder = mutable
                                                dragDeltaY += itemHeightPx
                                                haptics.tick()
                                                scope.launch { currentOnMove(fromIdx, toIdx) }
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = if (isDragging) fgPrimary else fgMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        AlbumArt(
                            artworkUri = song.artworkUri,
                            seed = "${song.title}-${song.artist}",
                            shape = RoundedCornerShape(9.dp),
                            iconSize = 18.dp,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = fgPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${song.artist} • ${FormatUtils.formatDuration(song.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = fgSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueModePill(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val bg by animateColorAsState(
        targetValue = when {
            active && tokens.isDark -> Color(0xFFE8E8EA)
            active -> Color(0xFF14161B)
            tokens.isDark -> Color.White.copy(alpha = 0.14f)
            else -> Color.Black.copy(alpha = 0.08f)
        },
        label = "queue_pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            active && tokens.isDark -> Color(0xFF14161B)
            active -> Color.White
            tokens.isDark -> Color.White
            else -> Color(0xFF14161B)
        },
        label = "queue_pill_fg"
    )

    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .pressableScale(pressedScale = 0.92f)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(20.dp)
        )
    }
}
