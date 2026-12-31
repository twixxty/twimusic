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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.vitune.android.R
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.launch

/**
 * Scrollable drag-and-drop list split into an Active section and an optional Disabled section.
 *
 * Items are NOT committed or moved between sections while dragging; instead, sibling rows and the
 * Disabled divider smoothly slide to open a drop slot under the dragged card. Changes only commit
 * after the user releases and the card settles smoothly into place.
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
    horizontalPadding: Dp = 0.dp,
    itemBackgroundColor: Color? = null,
    canDisable: (T) -> Boolean = { true },
    onDisableBlocked: (T) -> Unit = {}
) {
    val (colorPalette, typography) = LocalAppearance.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val currentActive by rememberUpdatedState(activeItems)
    val currentDisabled by rememberUpdatedState(disabledItems)
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val currentCanDisable by rememberUpdatedState(canDisable)
    val currentOnDisableBlocked by rememberUpdatedState(onDisableBlocked)
    val currentShowDisabled by rememberUpdatedState(showDisabledSection)

    val itemSpacing = 6.dp
    val spacingPx = with(density) { itemSpacing.toPx() }
    val autoScrollEdgePx = with(density) { 48.dp.toPx() }
    val autoScrollMaxStepPx = with(density) { 10.dp.toPx() }

    // Un-transformed layout coordinates inside the scrolling Column (key -> topY, height).
    val itemBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    var disabledHeaderTopY by remember { mutableFloatStateOf(0f) }
    var disabledHeaderHeight by remember { mutableFloatStateOf(0f) }
    var emptyActiveTopY by remember { mutableFloatStateOf(0f) }
    var emptyDisabledTopY by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    // Active drag state (lists stay untouched until drop settles).
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragFromDisabled by remember { mutableStateOf(false) }
    var dragFromIndex by remember { mutableIntStateOf(-1) }
    var dragStartTopY by remember { mutableFloatStateOf(0f) }
    var dragStartHeight by remember { mutableFloatStateOf(0f) }
    var dragAccumulatedY by remember { mutableFloatStateOf(0f) }
    var hoverDisabled by remember { mutableStateOf(false) }
    var hoverIndex by remember { mutableIntStateOf(-1) }
    var isSettling by remember { mutableStateOf(false) }
    var dragBlockedNotified by remember { mutableStateOf(false) }
    var blockedOvershootAccum by remember { mutableFloatStateOf(0f) }
    val settleOffsetAnim = remember { Animatable(0f) }

    val cardBg = itemBackgroundColor ?: colorPalette.background1
    val shiftSpring = remember {
        spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
    }
    val slotStride = if (dragStartHeight > 0f) dragStartHeight + spacingPx else 0f

    fun findDraggedItem(key: String): T? =
        if (dragFromDisabled) currentDisabled.firstOrNull { itemKey(it) == key }
        else currentActive.firstOrNull { itemKey(it) == key }

    fun updateHoverTarget() {
        val activeKey = draggingKey ?: return
        if (isSettling) return
        val item = findDraggedItem(activeKey) ?: return
        val desiredTopY = dragStartTopY + dragAccumulatedY
        var dragCenterY = desiredTopY + dragStartHeight / 2f

        val targetDisabled: Boolean
        if (!currentShowDisabled) {
            targetDisabled = false
        } else if (disabledHeaderHeight > 0f) {
            val dividerY = disabledHeaderTopY + disabledHeaderHeight * 0.5f
            if (dragCenterY > dividerY) {
                if (dragFromDisabled || currentCanDisable(item)) {
                    targetDisabled = true
                } else {
                    targetDisabled = false
                    if (!dragBlockedNotified) {
                        dragBlockedNotified = true
                        currentOnDisableBlocked(item)
                    }
                    dragCenterY = disabledHeaderTopY - dragStartHeight / 2f
                }
            } else {
                targetDisabled = false
            }
        } else {
            targetDisabled = dragFromDisabled
        }

        val targetList = if (targetDisabled) currentDisabled else currentActive
        var insertIdx = 0
        for (other in targetList) {
            val otherKey = itemKey(other)
            if (otherKey == activeKey) continue
            val b = itemBounds[otherKey] ?: continue
            if (dragCenterY > b.first + b.second / 2f) {
                insertIdx++
            }
        }

        if (targetDisabled != hoverDisabled || insertIdx != hoverIndex) {
            hoverDisabled = targetDisabled
            hoverIndex = insertIdx
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun computeSettleOffsetY(): Float {
        if (draggingKey == null) return 0f
        if (hoverDisabled == dragFromDisabled) {
            return (hoverIndex - dragFromIndex) * slotStride
        }
        return if (!dragFromDisabled && hoverDisabled) {
            // Active -> Disabled: Disabled header shifts up by -slotStride.
            val targetTopY = when {
                currentDisabled.isEmpty() -> emptyDisabledTopY - slotStride
                hoverIndex < currentDisabled.size -> {
                    val b = itemBounds[itemKey(currentDisabled[hoverIndex])]
                    if (b != null) b.first - slotStride else dragStartTopY
                }
                else -> {
                    val b = itemBounds[itemKey(currentDisabled.last())]
                    if (b != null) b.first + b.second + spacingPx - slotStride else dragStartTopY
                }
            }
            targetTopY - dragStartTopY
        } else {
            // Disabled -> Active: Active opens a slot at hoverIndex.
            val targetTopY = when {
                currentActive.isEmpty() -> emptyActiveTopY
                hoverIndex < currentActive.size -> {
                    val b = itemBounds[itemKey(currentActive[hoverIndex])]
                    b?.first ?: dragStartTopY
                }
                else -> {
                    val b = itemBounds[itemKey(currentActive.last())]
                    if (b != null) b.first + b.second + spacingPx else dragStartTopY
                }
            }
            targetTopY - dragStartTopY
        }
    }

    fun maxDragOffsetForItem(canBeDisabled: Boolean): Float? {
        if (!currentShowDisabled || dragFromDisabled || canBeDisabled || disabledHeaderHeight <= 0f) {
            return null
        }
        return (disabledHeaderTopY - dragStartHeight - spacingPx) - dragStartTopY
    }

    fun resetDragState() {
        draggingKey = null
        dragFromIndex = -1
        hoverIndex = -1
        dragAccumulatedY = 0f
        isSettling = false
        dragBlockedNotified = false
        blockedOvershootAccum = 0f
    }

    fun toggleItem(k: String, fromDisabled: Boolean) {
        if (!currentShowDisabled || draggingKey != null || isSettling) return
        val newActive = currentActive.toMutableList()
        val newDisabled = currentDisabled.toMutableList()
        if (!fromDisabled) {
            val idx = newActive.indexOfFirst { itemKey(it) == k }
            if (idx < 0) return
            val item = newActive[idx]
            if (!currentCanDisable(item)) {
                currentOnDisableBlocked(item)
                return
            }
            newActive.removeAt(idx)
            newDisabled.add(0, item)
        } else {
            val idx = newDisabled.indexOfFirst { itemKey(it) == k }
            if (idx < 0) return
            val item = newDisabled.removeAt(idx)
            newActive.add(item)
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        currentOnUpdate(newActive, newDisabled)
    }

    fun startDrag(k: String) {
        if (isSettling || draggingKey != null) return
        val bounds = itemBounds[k] ?: return
        val activeIdx = currentActive.indexOfFirst { itemKey(it) == k }
        val disabledIdx = currentDisabled.indexOfFirst { itemKey(it) == k }
        val isDisabled: Boolean
        val index: Int
        when {
            activeIdx >= 0 -> {
                isDisabled = false
                index = activeIdx
            }
            disabledIdx >= 0 -> {
                isDisabled = true
                index = disabledIdx
            }
            else -> return
        }
        draggingKey = k
        dragFromDisabled = isDisabled
        dragFromIndex = index
        dragStartTopY = bounds.first
        dragStartHeight = bounds.second
        dragAccumulatedY = 0f
        hoverDisabled = isDisabled
        hoverIndex = index
        dragBlockedNotified = false
        blockedOvershootAccum = 0f
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updateDrag(deltaY: Float) {
        val activeKey = draggingKey ?: return
        if (isSettling) return
        val item = findDraggedItem(activeKey) ?: return
        val maxOffset = maxDragOffsetForItem(currentCanDisable(item))?.coerceAtLeast(0f)
        val next = dragAccumulatedY + deltaY
        if (maxOffset != null && next > maxOffset) {
            blockedOvershootAccum += (next - maxOffset)
            dragAccumulatedY = maxOffset
            if (!dragBlockedNotified && blockedOvershootAccum > dragStartHeight * 0.25f) {
                dragBlockedNotified = true
                currentOnDisableBlocked(item)
            }
        } else {
            blockedOvershootAccum = 0f
            dragBlockedNotified = false
            dragAccumulatedY = next
        }
        updateHoverTarget()
    }

    fun endDrag(commit: Boolean) {
        val activeKey = draggingKey ?: return
        if (isSettling) return
        val fromDisabled = dragFromDisabled
        val fromIdx = dragFromIndex
        val toDisabled = hoverDisabled
        val toIdx = hoverIndex
        val startOffset = dragAccumulatedY
        val targetOffset = if (commit) computeSettleOffsetY() else 0f

        isSettling = true
        scope.launch {
            settleOffsetAnim.snapTo(startOffset)
            settleOffsetAnim.animateTo(
                targetValue = targetOffset,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
            if (commit && (fromDisabled != toDisabled || fromIdx != toIdx)) {
                val newActive = currentActive.toMutableList()
                val newDisabled = currentDisabled.toMutableList()
                val source = if (fromDisabled) newDisabled else newActive
                val realFrom = source.indexOfFirst { itemKey(it) == activeKey }
                if (realFrom >= 0) {
                    val item = source.removeAt(realFrom)
                    val target = if (toDisabled) newDisabled else newActive
                    val clampedTo = toIdx.coerceIn(0, target.size)
                    target.add(clampedTo, item)
                    currentOnUpdate(newActive, newDisabled)
                }
            }
            resetDragState()
        }
    }

    // Smooth auto-scroll while dragging near the top or bottom edge of the list viewport.
    LaunchedEffect(draggingKey, isSettling) {
        val activeKey = draggingKey ?: return@LaunchedEffect
        if (isSettling) return@LaunchedEffect
        while (draggingKey == activeKey && !isSettling) {
            withFrameNanos { }
            val vh = viewportHeightPx.toFloat()
            if (vh > 0f && dragStartHeight > 0f) {
                val currentTopInViewport = (dragStartTopY + dragAccumulatedY) - scrollState.value
                val currentBottomInViewport = currentTopInViewport + dragStartHeight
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
                        updateDrag(consumed)
                    }
                }
            }
        }
    }

    fun targetShiftForItem(isDisabled: Boolean, index: Int): Float {
        if (draggingKey == null || slotStride <= 0f) return 0f
        return when {
            // Same section reorder.
            hoverDisabled == dragFromDisabled && isDisabled == dragFromDisabled -> {
                when {
                    hoverIndex > dragFromIndex && index in (dragFromIndex + 1)..hoverIndex -> -slotStride
                    hoverIndex < dragFromIndex && index in hoverIndex until dragFromIndex -> slotStride
                    else -> 0f
                }
            }
            // Active -> Disabled.
            !dragFromDisabled && hoverDisabled -> {
                if (!isDisabled) {
                    if (index > dragFromIndex) -slotStride else 0f
                } else {
                    // Header itself shifts by -slotStride, so items below insertion stay at 0f.
                    if (index < hoverIndex) -slotStride else 0f
                }
            }
            // Disabled -> Active.
            dragFromDisabled && !hoverDisabled -> {
                if (!isDisabled) {
                    if (index >= hoverIndex) slotStride else 0f
                } else {
                    // Header itself shifts by +slotStride, so items after source stay at 0f.
                    if (index < dragFromIndex) slotStride else 0f
                }
            }
            else -> 0f
        }
    }

    val headerTargetShift = when {
        draggingKey == null || slotStride <= 0f -> 0f
        !dragFromDisabled && hoverDisabled -> -slotStride
        dragFromDisabled && !hoverDisabled -> slotStride
        else -> 0f
    }
    val animatedHeaderShift by animateFloatAsState(
        targetValue = headerTargetShift,
        animationSpec = if (draggingKey != null) shiftSpring else tween(0),
        label = "disabledHeaderShift"
    )

    val hoveringEmptyActive = draggingKey != null && dragFromDisabled && !hoverDisabled && activeItems.isEmpty()
    val hoveringEmptyDisabled = draggingKey != null && !dragFromDisabled && hoverDisabled && disabledItems.isEmpty()

    @Composable
    fun RenderRow(item: T, isDisabled: Boolean, index: Int) {
        val k = itemKey(item)
        val isDragging = draggingKey == k
        val label = itemLabel(item)
        val iconRes = itemIcon?.invoke(item)
        val scale by animateFloatAsState(
            targetValue = if (isDragging && !isSettling) 1.03f else 1f,
            animationSpec = tween(140),
            label = "dragItemScale"
        )
        val siblingShift by animateFloatAsState(
            targetValue = if (isDragging) 0f else targetShiftForItem(isDisabled, index),
            animationSpec = if (draggingKey != null) shiftSpring else tween(0),
            label = "dragSiblingShift"
        )
        val shape = RoundedCornerShape(12.dp)
        val visuallyDisabled = if (isDragging) hoverDisabled else isDisabled

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (draggingKey == null) {
                        itemBounds[k] = coords.positionInParent().y to coords.size.height.toFloat()
                    }
                }
                .zIndex(if (isDragging) 10f else 0f)
                .graphicsLayer {
                    translationY = if (isDragging) {
                        if (isSettling) settleOffsetAnim.value else dragAccumulatedY
                    } else if (draggingKey == null) {
                        0f
                    } else {
                        siblingShift
                    }
                    scaleX = scale
                    scaleY = scale
                    alpha = when {
                        isDragging && !isSettling -> 1f
                        visuallyDisabled -> 0.62f
                        else -> 1f
                    }
                    shadowElevation = if (isDragging && !isSettling) 8.dp.toPx() else 0f
                    this.shape = shape
                    clip = false
                }
                .clip(shape)
                .background(if (isDragging && !isSettling) colorPalette.background2 else cardBg)
                .then(
                    if (isDragging && !isSettling) {
                        Modifier.border(1.dp, colorPalette.accent.copy(alpha = 0.65f), shape)
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    enabled = currentShowDisabled && draggingKey == null && !isSettling,
                    onClick = { toggleItem(k, isDisabled) }
                )
                .pointerInput(k) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startDrag(k) },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            updateDrag(dragAmount.y)
                        },
                        onDragEnd = { endDrag(commit = true) },
                        onDragCancel = { endDrag(commit = false) }
                    )
                }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(getAppIcon(iconRes)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(
                        if (visuallyDisabled) colorPalette.textDisabled else colorPalette.text
                    ),
                    modifier = Modifier.size(20.dp)
                )
            }
            BasicText(
                text = label,
                style = typography.xs.semiBold.copy(
                    color = if (visuallyDisabled) colorPalette.textSecondary else colorPalette.text
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .pointerInput(k) {
                        detectDragGestures(
                            onDragStart = { startDrag(k) },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                updateDrag(dragAmount.y)
                            },
                            onDragEnd = { endDrag(commit = true) },
                            onDragCancel = { endDrag(commit = false) }
                        )
                    }
            ) {
                Image(
                    painter = painterResource(getAppIcon(R.drawable.reorder)),
                    contentDescription = "Drag to reorder",
                    colorFilter = ColorFilter.tint(
                        if (isDragging && !isSettling) colorPalette.accent else colorPalette.textDisabled
                    ),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { viewportHeightPx = it.size.height }
            .verticalScroll(scrollState, enabled = draggingKey == null)
            .padding(horizontal = horizontalPadding, vertical = 6.dp)
    ) {
        if (activeLabel != null) {
            BasicText(
                text = activeLabel,
                style = typography.xs.semiBold.copy(color = colorPalette.textSecondary),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        if (activeItems.isEmpty() && showDisabledSection) {
            val activeDropBorder by animateColorAsState(
                targetValue = if (hoveringEmptyActive) colorPalette.accent else colorPalette.textDisabled.copy(alpha = 0.35f),
                animationSpec = tween(150),
                label = "emptyActiveBorder"
            )
            val activeDropBg by animateColorAsState(
                targetValue = if (hoveringEmptyActive) colorPalette.accent.copy(alpha = 0.12f) else Color.Transparent,
                animationSpec = tween(150),
                label = "emptyActiveBg"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { emptyActiveTopY = it.positionInParent().y }
                    .clip(RoundedCornerShape(12.dp))
                    .background(activeDropBg)
                    .border(1.dp, activeDropBorder, RoundedCornerShape(12.dp))
                    .padding(vertical = 14.dp, horizontal = 12.dp)
            ) {
                BasicText(
                    text = emptyActiveHint,
                    style = typography.xxs.copy(
                        color = if (hoveringEmptyActive) colorPalette.accent else colorPalette.textDisabled
                    )
                )
            }
        } else {
            activeItems.forEachIndexed { index, item ->
                key(itemKey(item)) {
                    RenderRow(item = item, isDisabled = false, index = index)
                }
            }
        }

        if (showDisabledSection) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .onGloballyPositioned { coords ->
                        if (draggingKey == null) {
                            disabledHeaderTopY = coords.positionInParent().y
                            disabledHeaderHeight = coords.size.height.toFloat()
                        }
                    }
                    .graphicsLayer { translationY = if (draggingKey == null) 0f else animatedHeaderShift }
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
                val disabledDropBorder by animateColorAsState(
                    targetValue = if (hoveringEmptyDisabled) colorPalette.accent else colorPalette.textDisabled.copy(alpha = 0.35f),
                    animationSpec = tween(150),
                    label = "emptyDisabledBorder"
                )
                val disabledDropBg by animateColorAsState(
                    targetValue = if (hoveringEmptyDisabled) colorPalette.accent.copy(alpha = 0.12f) else Color.Transparent,
                    animationSpec = tween(150),
                    label = "emptyDisabledBg"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned {
                            if (draggingKey == null) emptyDisabledTopY = it.positionInParent().y
                        }
                        .graphicsLayer { translationY = if (draggingKey == null) 0f else animatedHeaderShift }
                        .clip(RoundedCornerShape(12.dp))
                        .background(disabledDropBg)
                        .border(1.dp, disabledDropBorder, RoundedCornerShape(12.dp))
                        .padding(vertical = 14.dp, horizontal = 12.dp)
                ) {
                    BasicText(
                        text = emptyDisabledHint,
                        style = typography.xxs.copy(
                            color = if (hoveringEmptyDisabled) colorPalette.accent else colorPalette.textDisabled
                        )
                    )
                }
            } else {
                disabledItems.forEachIndexed { index, item ->
                    key(itemKey(item)) {
                        RenderRow(item = item, isDisabled = true, index = index)
                    }
                }
            }
        }
    }
}
