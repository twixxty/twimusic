/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.ui.components.themed

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.vitune.android.R
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance

/**
 * Scrollable drag-and-drop list split into an Active section and a Disabled section.
 * Users can drag items up/down to reorder within either section, or drag across the
 * Disabled header to disable/enable items without arrow buttons or toggle switches.
 */
@Composable
fun <T> DragSectionReorderList(
    activeItems: List<T>,
    disabledItems: List<T>,
    itemKey: (T) -> String,
    itemLabel: @Composable (T) -> String,
    onUpdate: (active: List<T>, disabled: List<T>) -> Unit,
    modifier: Modifier = Modifier,
    itemIcon: ((T) -> Int?)? = null,
    activeLabel: String? = "Active",
    disabledLabel: String = "Disabled",
    emptyActiveHint: String = "Drag items here to enable",
    emptyDisabledHint: String = "Drag items here to disable",
    showDisabledSection: Boolean = true,
    itemBackgroundColor: Color? = null,
    canDisable: (T) -> Boolean = { true },
    onDisableBlocked: (T) -> Unit = {}
) {
    val (colorPalette, typography) = LocalAppearance.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()

    val currentActive by rememberUpdatedState(activeItems)
    val currentDisabled by rememberUpdatedState(disabledItems)
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val currentCanDisable by rememberUpdatedState(canDisable)
    val currentOnDisableBlocked by rememberUpdatedState(onDisableBlocked)
    val currentShowDisabled by rememberUpdatedState(showDisabledSection)

    // Un-transformed layout coordinates inside the scrolling Column (key -> topY, height).
    val itemBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    var disabledHeaderTopY by remember { mutableFloatStateOf(0f) }
    var disabledHeaderHeight by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragStartTopY by remember { mutableFloatStateOf(0f) }
    var dragAccumulatedY by remember { mutableFloatStateOf(0f) }
    var dragBlockedNotified by remember { mutableStateOf(false) }

    val cardBg = itemBackgroundColor ?: colorPalette.background1
    val autoScrollEdgePx = with(density) { 48.dp.toPx() }
    val autoScrollMaxStepPx = with(density) { 10.dp.toPx() }

    fun performSwapOrMove() {
        val activeKey = draggingKey ?: return
        val bounds = itemBounds[activeKey] ?: return
        val itemHeight = bounds.second
        val desiredTopY = dragStartTopY + dragAccumulatedY
        var dragCenterY = desiredTopY + itemHeight / 2f

        val activeList = currentActive
        val disabledList = currentDisabled
        val activeIdx = activeList.indexOfFirst { itemKey(it) == activeKey }
        val disabledIdx = disabledList.indexOfFirst { itemKey(it) == activeKey }

        if (activeIdx >= 0) {
            val item = activeList[activeIdx]
            val itemCanDisable = currentShowDisabled && currentCanDisable(item)
            // Check crossing into Disabled section.
            if (currentShowDisabled && disabledHeaderHeight > 0f && dragCenterY > disabledHeaderTopY + disabledHeaderHeight * 0.4f) {
                if (itemCanDisable) {
                    val newActive = activeList.toMutableList().also { it.removeAt(activeIdx) }
                    val newDisabled = disabledList.toMutableList().also { it.add(0, item) }
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnUpdate(newActive, newDisabled)
                    return
                } else {
                    if (!dragBlockedNotified) {
                        dragBlockedNotified = true
                        currentOnDisableBlocked(item)
                    }
                    // Clamp to the bottom of Active so non-disableable items can still reorder
                    // to the last Active position without ever entering Disabled.
                    dragCenterY = disabledHeaderTopY - itemHeight / 2f
                }
            } else if (dragCenterY < disabledHeaderTopY) {
                dragBlockedNotified = false
            }

            // Reorder within Active section.
            if (activeIdx > 0) {
                val prevKey = itemKey(activeList[activeIdx - 1])
                val prevBounds = itemBounds[prevKey]
                if (prevBounds != null) {
                    val prevCenterY = prevBounds.first + prevBounds.second / 2f
                    if (dragCenterY < prevCenterY) {
                        val newActive = activeList.toMutableList()
                        val moved = newActive.removeAt(activeIdx)
                        newActive.add(activeIdx - 1, moved)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnUpdate(newActive, disabledList)
                        return
                    }
                }
            }
            if (activeIdx < activeList.lastIndex) {
                val nextKey = itemKey(activeList[activeIdx + 1])
                val nextBounds = itemBounds[nextKey]
                if (nextBounds != null) {
                    val nextCenterY = nextBounds.first + nextBounds.second / 2f
                    if (dragCenterY > nextCenterY) {
                        val newActive = activeList.toMutableList()
                        val moved = newActive.removeAt(activeIdx)
                        newActive.add(activeIdx + 1, moved)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnUpdate(newActive, disabledList)
                        return
                    }
                }
            }
        } else if (disabledIdx >= 0) {
            val item = disabledList[disabledIdx]
            // Check crossing back up into Active section.
            if (disabledHeaderHeight > 0f && dragCenterY < disabledHeaderTopY + disabledHeaderHeight * 0.2f) {
                val newDisabled = disabledList.toMutableList().also { it.removeAt(disabledIdx) }
                val newActive = activeList.toMutableList().also { it.add(item) }
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnUpdate(newActive, newDisabled)
                return
            }

            // Reorder within Disabled section.
            if (disabledIdx > 0) {
                val prevKey = itemKey(disabledList[disabledIdx - 1])
                val prevBounds = itemBounds[prevKey]
                if (prevBounds != null) {
                    val prevCenterY = prevBounds.first + prevBounds.second / 2f
                    if (dragCenterY < prevCenterY) {
                        val newDisabled = disabledList.toMutableList()
                        val moved = newDisabled.removeAt(disabledIdx)
                        newDisabled.add(disabledIdx - 1, moved)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnUpdate(activeList, newDisabled)
                        return
                    }
                }
            }
            if (disabledIdx < disabledList.lastIndex) {
                val nextKey = itemKey(disabledList[disabledIdx + 1])
                val nextBounds = itemBounds[nextKey]
                if (nextBounds != null) {
                    val nextCenterY = nextBounds.first + nextBounds.second / 2f
                    if (dragCenterY > nextCenterY) {
                        val newDisabled = disabledList.toMutableList()
                        val moved = newDisabled.removeAt(disabledIdx)
                        newDisabled.add(disabledIdx + 1, moved)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnUpdate(activeList, newDisabled)
                        return
                    }
                }
            }
        }
    }

    // Smooth auto-scroll while dragging near the top or bottom edge of the list viewport.
    LaunchedEffect(draggingKey) {
        val activeKey = draggingKey ?: return@LaunchedEffect
        while (draggingKey == activeKey) {
            withFrameNanos { }
            val vh = viewportHeightPx.toFloat()
            val bounds = itemBounds[activeKey]
            if (vh > 0f && bounds != null) {
                val currentTopInViewport = (dragStartTopY + dragAccumulatedY) - scrollState.value
                val currentBottomInViewport = currentTopInViewport + bounds.second
                val scrollDelta = when {
                    currentTopInViewport < autoScrollEdgePx && scrollState.canScrollBackward -> {
                        val strength = ((autoScrollEdgePx - currentTopInViewport) / autoScrollEdgePx).coerceIn(0f, 1f)
                        -autoScrollMaxStepPx * strength
                    }
                    currentBottomInViewport > vh - autoScrollEdgePx && scrollState.canScrollForward -> {
                        val strength = ((currentBottomInViewport - (vh - autoScrollEdgePx)) / autoScrollEdgePx).coerceIn(0f, 1f)
                        autoScrollMaxStepPx * strength
                    }
                    else -> 0f
                }
                if (scrollDelta != 0f) {
                    val consumed = scrollState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        dragAccumulatedY += consumed
                        performSwapOrMove()
                    }
                }
            }
        }
    }

    fun startDrag(k: String) {
        val bounds = itemBounds[k] ?: return
        draggingKey = k
        dragStartTopY = bounds.first
        dragAccumulatedY = 0f
        dragBlockedNotified = false
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updateDrag(deltaY: Float) {
        dragAccumulatedY += deltaY
        performSwapOrMove()
    }

    fun endDrag() {
        draggingKey = null
        dragAccumulatedY = 0f
        dragBlockedNotified = false
    }

    @Composable
    fun RenderRow(item: T, isDisabled: Boolean) {
        val k = itemKey(item)
        val isDragging = draggingKey == k
        val canBeDisabled = currentCanDisable(item)
        val label = itemLabel(item)
        val iconRes = itemIcon?.invoke(item)
        val scale by animateFloatAsState(
            targetValue = if (isDragging) 1.03f else 1f,
            animationSpec = tween(140),
            label = "dragItemScale"
        )
        val shape = RoundedCornerShape(12.dp)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    itemBounds[k] = coords.positionInParent().y to coords.size.height.toFloat()
                }
                .zIndex(if (isDragging) 10f else 0f)
                .graphicsLayer {
                    val layoutTopY = itemBounds[k]?.first ?: dragStartTopY
                    val rawOffset = if (isDragging) (dragStartTopY + dragAccumulatedY) - layoutTopY else 0f
                    translationY = if (currentShowDisabled && isDragging && !isDisabled && !canBeDisabled && disabledHeaderHeight > 0f) {
                        val maxY = (disabledHeaderTopY - (itemBounds[k]?.second ?: 0f)) - layoutTopY
                        rawOffset.coerceAtMost(maxY.coerceAtLeast(rawOffset.coerceAtMost(0f)))
                    } else {
                        rawOffset
                    }
                    scaleX = scale
                    scaleY = scale
                    alpha = when {
                        isDragging -> 0.96f
                        isDisabled -> 0.62f
                        else -> 1f
                    }
                }
                .shadow(
                    elevation = if (isDragging) 8.dp else 0.dp,
                    shape = shape,
                    clip = false
                )
                .clip(shape)
                .background(if (isDragging) colorPalette.background2 else cardBg)
                .then(
                    if (isDragging) {
                        Modifier.border(1.dp, colorPalette.accent.copy(alpha = 0.65f), shape)
                    } else {
                        Modifier
                    }
                )
                .pointerInput(k) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startDrag(k) },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            updateDrag(dragAmount.y)
                        },
                        onDragEnd = { endDrag() },
                        onDragCancel = { endDrag() }
                    )
                }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(getAppIcon(iconRes)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(
                        if (isDisabled) colorPalette.textDisabled else colorPalette.text
                    ),
                    modifier = Modifier.size(20.dp)
                )
            }
            BasicText(
                text = label,
                style = typography.xs.semiBold.copy(
                    color = if (isDisabled) colorPalette.textSecondary else colorPalette.text
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .pointerInput(k) {
                        detectDragGestures(
                            onDragStart = { startDrag(k) },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                updateDrag(dragAmount.y)
                            },
                            onDragEnd = { endDrag() },
                            onDragCancel = { endDrag() }
                        )
                    }
            ) {
                Image(
                    painter = painterResource(getAppIcon(R.drawable.reorder)),
                    contentDescription = "Drag to reorder",
                    colorFilter = ColorFilter.tint(
                        if (isDragging) colorPalette.accent else colorPalette.textDisabled
                    ),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { viewportHeightPx = it.size.height }
            .verticalScroll(scrollState, enabled = draggingKey == null)
    ) {
        if (activeLabel != null) {
            BasicText(
                text = activeLabel,
                style = typography.xs.semiBold.copy(color = colorPalette.textSecondary),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        if (activeItems.isEmpty() && showDisabledSection) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, colorPalette.textDisabled.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(vertical = 14.dp, horizontal = 12.dp)
            ) {
                BasicText(
                    text = emptyActiveHint,
                    style = typography.xxs.copy(color = colorPalette.textDisabled)
                )
            }
        } else {
            activeItems.forEach { item ->
                key(itemKey(item)) {
                    RenderRow(item = item, isDisabled = false)
                }
            }
        }

        if (showDisabledSection) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .onGloballyPositioned { coords ->
                        disabledHeaderTopY = coords.positionInParent().y
                        disabledHeaderHeight = coords.size.height.toFloat()
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colorPalette.textDisabled.copy(alpha = 0.2f))
                )
                Spacer(Modifier.height(10.dp))
                BasicText(
                    text = disabledLabel,
                    style = typography.xs.semiBold.copy(color = colorPalette.textSecondary),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            if (disabledItems.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, colorPalette.textDisabled.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(vertical = 14.dp, horizontal = 12.dp)
                ) {
                    BasicText(
                        text = emptyDisabledHint,
                        style = typography.xxs.copy(color = colorPalette.textDisabled)
                    )
                }
            } else {
                disabledItems.forEach { item ->
                    key(itemKey(item)) {
                        RenderRow(item = item, isDisabled = true)
                    }
                }
            }
        }
    }
}
