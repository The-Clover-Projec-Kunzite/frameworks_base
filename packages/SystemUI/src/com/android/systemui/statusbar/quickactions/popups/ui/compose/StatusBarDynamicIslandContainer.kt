/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.statusbar.quickactions.popups.ui.compose

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipId
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipModel
import kotlinx.coroutines.delay
import kotlin.math.abs

private val DynamicIslandTopPadding: Dp = 4.dp
private val DynamicIslandPillHeight: Dp = 32.dp
private val PageIndicatorTopSpacing: Dp = 4.dp
private const val PageIndicatorVisibleDurationMs = 2500L

/** Phone-only centered dynamic island that pages through active popup chips. */
@Composable
fun StatusBarDynamicIslandContainer(
    chips: List<PopupChipModel.Shown>,
    onMediaControlPopupVisibilityChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cutoutSpec = rememberDynamicIslandCutoutSpec()
    val density = LocalDensity.current
    var selectedChipId by remember { mutableStateOf<PopupChipId?>(null) }
    var popupAnchorChip by remember { mutableStateOf<PopupChipModel.Shown?>(null) }
    var popupVisible by remember { mutableStateOf(false) }
    var knownChipIds by remember { mutableStateOf<List<PopupChipId>>(emptyList()) }
    var indicatorPulseKey by remember { mutableIntStateOf(0) }
    var showPageIndicator by remember { mutableStateOf(false) }

    LaunchedEffect(chips) {
        val currentChipIds = chips.map { it.chipId }
        val newestChipId =
            if (knownChipIds.isEmpty()) {
                null
            } else {
                currentChipIds.lastOrNull { it !in knownChipIds }
            }
        selectedChipId =
            when {
                newestChipId != null -> newestChipId
                chips.any { it.chipId == selectedChipId } -> selectedChipId
                else -> chips.firstOrNull()?.chipId
            }
        if (currentChipIds.size > 1 && currentChipIds != knownChipIds) {
            indicatorPulseKey++
        }
        knownChipIds = currentChipIds
    }

    LaunchedEffect(indicatorPulseKey, chips.size, popupVisible) {
        if (chips.size <= 1 || popupVisible || indicatorPulseKey == 0) {
            showPageIndicator = false
            return@LaunchedEffect
        }
        showPageIndicator = true
        delay(PageIndicatorVisibleDurationMs)
        showPageIndicator = false
    }

    val selectedIndex = chips.indexOfFirst { it.chipId == selectedChipId }.coerceAtLeast(0)
    val selectedChip = chips.getOrNull(selectedIndex)
    val shownChip = chips.firstOrNull { it.isPopupShown }

    LaunchedEffect(shownChip) {
        if (shownChip != null) {
            selectedChipId = shownChip.chipId
            popupAnchorChip = shownChip
            popupVisible = true
        } else if (popupAnchorChip != null) {
            popupVisible = false
            if (chips.size > 1) {
                indicatorPulseKey++
            }
            delay(220)
            popupAnchorChip = null
        }
    }

    LaunchedEffect(chips) {
        onMediaControlPopupVisibilityChanged(
            chips.any { it.chipId == PopupChipId.MediaControl && it.isPopupShown }
        )
    }

    if (selectedChip == null) {
        return
    }

    fun selectRelative(direction: Int) {
        if (chips.size <= 1) return
        val newIndex = (selectedIndex + direction).mod(chips.size)
        val newChip = chips[newIndex]
        selectedChipId = newChip.chipId
        indicatorPulseKey++
        if (popupVisible) {
            newChip.showPopup()
        }
    }

    Box(
        modifier =
            modifier
                .padding(horizontal = 8.dp)
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .padding(top = DynamicIslandTopPadding)
                .offset(x = cutoutSpec.horizontalOffset),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = selectedChip.chipId,
            transitionSpec = {
                if (targetState == initialState) {
                    fadeIn(animationSpec = tween(150)) togetherWith
                        fadeOut(animationSpec = tween(150))
                } else {
                    val slideDirection =
                        if (
                            chips.indexOfFirst { it.chipId == targetState } >
                                chips.indexOfFirst { it.chipId == initialState }
                        ) {
                            1
                        } else {
                            -1
                        }
                    (slideInHorizontally(
                        animationSpec = tween(220),
                        initialOffsetX = { fullWidth -> slideDirection * fullWidth / 2 },
                    ) + fadeIn(animationSpec = tween(180))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(200),
                            targetOffsetX = { fullWidth -> -slideDirection * fullWidth / 3 },
                        ) + fadeOut(animationSpec = tween(140)))
                }
            },
            label = "dynamic_island_chip",
        ) { chipId ->
            val chip = chips.firstOrNull { it.chipId == chipId } ?: return@AnimatedContent
            var horizontalDragPx by remember(chipId, chips.size) { mutableFloatStateOf(0f) }
            val thresholdPx = with(density) { 36.dp.toPx() }

            StatusBarDynamicIslandChip(
                viewModel = chip,
                pageCount = chips.size,
                cutoutSpec = cutoutSpec,
                modifier =
                    Modifier.pointerInput(chips.size, chip.chipId) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                when {
                                    horizontalDragPx <= -thresholdPx -> selectRelative(1)
                                    horizontalDragPx >= thresholdPx -> selectRelative(-1)
                                }
                                horizontalDragPx = 0f
                            },
                            onDragCancel = { horizontalDragPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                horizontalDragPx += dragAmount
                                if (chips.size > 1 && abs(horizontalDragPx) > 8f) {
                                    change.consume()
                                }
                            },
                        )
                    },
                onTap = {
                    if (chips.size > 1) {
                        indicatorPulseKey++
                    }
                    if (chip.isPopupShown) chip.hidePopup() else chip.showPopup()
                },
            )
        }

        if (chips.size > 1) {
            val indicatorOffsetX = with(density) { cutoutSpec.horizontalOffset.roundToPx() }
            val indicatorOffsetY =
                with(density) {
                    (DynamicIslandTopPadding + DynamicIslandPillHeight + PageIndicatorTopSpacing)
                        .roundToPx()
                }
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(x = indicatorOffsetX, y = indicatorOffsetY),
                properties =
                    PopupProperties(
                        focusable = false,
                        dismissOnBackPress = false,
                        dismissOnClickOutside = false,
                        clippingEnabled = false,
                    ),
            ) {
                AnimatedVisibility(
                    visible = showPageIndicator && !popupVisible,
                    enter =
                        fadeIn(animationSpec = tween(160)) +
                            scaleIn(initialScale = 0.85f, animationSpec = tween(160)),
                    exit =
                        fadeOut(animationSpec = tween(240)) +
                            scaleOut(targetScale = 0.85f, animationSpec = tween(240)),
                ) {
                    DynamicIslandPageDots(
                        pageCount = chips.size,
                        selectedIndex = selectedIndex,
                    )
                }
            }
        }

        popupAnchorChip?.let { anchoredChip ->
            StatusBarPopup(
                viewModel = anchoredChip,
                isVisible = popupVisible,
            )
        }
    }
}

@Composable
private fun DynamicIslandPageDots(
    pageCount: Int,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.78f))
                .border(width = 0.75.dp, color = Color.White.copy(alpha = 0.16f), shape = CircleShape)
                .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val isSelected = index == selectedIndex
            val dotWidth by animateDpAsState(
                targetValue = if (isSelected) 9.dp else 4.dp,
                animationSpec = tween(180),
                label = "island_page_dot_width",
            )
            Box(
                modifier =
                    Modifier
                        .height(4.dp)
                        .width(dotWidth)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Color.White else Color.White.copy(alpha = 0.42f)
                        )
            )
        }
    }
}
