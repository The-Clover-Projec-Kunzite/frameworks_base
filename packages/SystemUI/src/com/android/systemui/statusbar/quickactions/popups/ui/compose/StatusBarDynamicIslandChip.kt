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

import android.view.DisplayCutout
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.observeDynamicIslandFeatureEnabled
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.foundation.Image
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.core.graphics.drawable.toBitmap
import com.android.systemui.common.shared.model.Icon as UiIcon
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.statusbar.quickactions.battery.shared.model.BatteryPopupModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupContentModel

/** Single centered status bar capsule styled like a compact dynamic island. */
@Composable
fun StatusBarDynamicIslandChip(
    viewModel: PopupChipModel.Shown,
    pageCount: Int,
    cutoutSpec: DynamicIslandCutoutSpec,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val isMediaChip = viewModel.popupContent is PopupContentModel.Media
    val chipShape = RoundedCornerShape(50)
    val colors = viewModel.colors
    val chipBackgroundColor =
        colors.chipBackground(
            isPopupShown = viewModel.isPopupShown,
            colorScheme = MaterialTheme.colorScheme,
        )
    val chipContentColor =
        colors.chipContent(
            isPopupShown = viewModel.isPopupShown,
            colorScheme = MaterialTheme.colorScheme,
        )
    val chipOutline =
        colors.chipOutline(
            isPopupShown = viewModel.isPopupShown,
            colorScheme = MaterialTheme.colorScheme,
        )
    val popupContent = viewModel.popupContent
    if (popupContent is PopupContentModel.Battery && viewModel.icons.isNotEmpty()) {
        BatteryStatusIslandChip(
            viewModel = viewModel,
            batteryModel = popupContent.model,
            onTap = onTap,
            cutoutSpec = cutoutSpec,
            modifier = modifier,
        )
        return
    }

    if (viewModel.popupContent.isUtilityStatusContent() && viewModel.icons.isNotEmpty()) {
        UtilityStatusIslandChip(
            viewModel = viewModel,
            onTap = onTap,
            cutoutSpec = cutoutSpec,
            chipBackgroundColor = chipBackgroundColor,
            chipContentColor = chipContentColor,
            chipOutline = chipOutline,
            modifier = modifier,
        )
        return
    }

    val mediaArtworkDrawable =
        ((viewModel.popupContent as? PopupContentModel.Media)?.model?.artworkIcon
                as? UiIcon.Loaded)
            ?.drawable
    val extractedBarColor =
        remember(mediaArtworkDrawable) { mediaArtworkDrawable?.let { extractAccentColor(it) } }
    val artworkBarColor by
        animateColorAsState(targetValue = extractedBarColor ?: chipContentColor, label = "barColor")

    val compactWidth = compactIslandWidthFor(viewModel.popupContent, cutoutSpec)
    val trailingDecorationWidth =
        when (val content = viewModel.popupContent) {
            is PopupContentModel.Media ->
                if (content.model.isPlaying) {
                    14.dp
                } else if (pageCount > 1) {
                    11.dp
                } else {
                    0.dp
                }
            else -> {
                if (pageCount > 1) 11.dp else 0.dp
            }
        }
    val leadingDecorationWidth =
        when {
            viewModel.icons.isEmpty() -> 0.dp
            else -> 18.dp + (8.dp * (viewModel.icons.size - 1))
        }
    val maxTextWidth =
        (CompactIslandMaxWidth - 24.dp - leadingDecorationWidth - trailingDecorationWidth)
            .coerceAtLeast(56.dp)

    Row(
        modifier =
            modifier
                .defaultMinSize(minHeight = 32.dp)
                .widthIn(
                    min = compactWidth ?: 0.dp,
                    max = compactWidth ?: CompactIslandMaxWidth,
                )
                .clip(chipShape)
                .background(chipBackgroundColor)
                .border(width = 1.dp, color = chipOutline, shape = chipShape)
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onTap()
                }
                .padding(horizontal = 12.dp, vertical = 3.dp),
        horizontalArrangement =
            if (isMediaChip) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        viewModel.icons.forEachIndexed { index, chipIcon ->
            val isArtworkLike =
                index == 0 &&
                    (viewModel.popupContent is PopupContentModel.Media ||
                        viewModel.popupContent is PopupContentModel.LiveScore)
            val isMediaArtwork =
                index == 0 && viewModel.popupContent is PopupContentModel.Media
            val loadedIcon = chipIcon.icon as? UiIcon.Loaded

            if (isMediaArtwork && loadedIcon != null) {
                val artwork =
                    remember(loadedIcon.drawable) {
                        val d = loadedIcon.drawable
                        val w = d.intrinsicWidth.coerceAtLeast(1)
                        val h = d.intrinsicHeight.coerceAtLeast(1)
                        val k = 96f / minOf(w, h)
                        d.toBitmap(
                                width = (w * k).toInt().coerceAtLeast(1),
                                height = (h * k).toInt().coerceAtLeast(1),
                            )
                            .asImageBitmap()
                    }
                Image(
                    bitmap = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 18.dp, height = 10.dp).clip(RectangleShape),
                )
            } else {
                Icon(
                    icon = chipIcon.icon,
                    modifier =
                        Modifier.size(if (isArtworkLike) 15.dp else 16.dp)
                            .then(
                                if (isArtworkLike) Modifier.clip(RoundedCornerShape(5.dp))
                                else Modifier
                            ),
                    tint = if (isArtworkLike) Color.Unspecified else chipContentColor,
                )
            }
        }

        viewModel.chipText
            ?.takeIf { !isMediaChip && it.isNotBlank() }
            ?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = chipContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = maxTextWidth),
                )
            }

        when (val content = viewModel.popupContent) {
            is PopupContentModel.Media ->
                if (content.model.isPlaying) {
                    AudioReactiveBars(
                        isPlaying = true,
                        color = artworkBarColor,
                        maxBarHeight = 15.dp,
                        barAlignment = Alignment.Center,
                    )
                }
            else -> Unit
        }
    }
}

@Composable
private fun UtilityStatusIslandChip(
    viewModel: PopupChipModel.Shown,
    onTap: () -> Unit,
    cutoutSpec: DynamicIslandCutoutSpec,
    chipBackgroundColor: Color,
    chipContentColor: Color,
    chipOutline: Color,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val chipShape = RoundedCornerShape(50)
    val segmentWidth = UtilityIslandSegmentWidth
    val sidePadding = UtilityIslandSidePadding
    val islandWidth =
        (sidePadding * 2 + segmentWidth * 2 + cutoutSpec.embeddedGapWidth)
            .coerceAtLeast(CompactUtilityConnectedIslandMinWidth)
    val utilityText = viewModel.chipText.orEmpty()

    Row(
        modifier =
            modifier
                .defaultMinSize(minHeight = 32.dp)
                .width(islandWidth)
                .clip(chipShape)
                .background(chipBackgroundColor)
                .border(width = 1.dp, color = chipOutline, shape = chipShape)
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onTap()
                }
                .padding(horizontal = sidePadding, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(segmentWidth),
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                icon = viewModel.icons.first().icon,
                modifier = Modifier.size(16.dp),
                tint = chipContentColor,
            )
        }

        Spacer(modifier = Modifier.width(cutoutSpec.embeddedGapWidth))

        Box(
            modifier = Modifier.width(segmentWidth),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = utilityText,
                style = MaterialTheme.typography.labelLarge,
                color = chipContentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StatusContent(
    text: String,
    color: Color,
    showSwipeHint: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            maxLines = 1,
        )
        if (showSwipeHint) {
            SwipeHint(color = color.copy(alpha = 0.72f))
        }
    }
}

@Composable
private fun SwipeHint(color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(2) {
            Box(
                modifier =
                    Modifier.size(width = 3.dp, height = 3.dp)
                        .background(color = color, shape = CircleShape)
            )
        }
    }
}

private val CompactIslandMaxWidth = 192.dp
private val MediaIslandSegmentWidth = 26.dp
private val MediaIslandSidePadding = 12.dp
private val CompactUtilityIslandWidth = 74.dp
private val CompactUtilityConnectedIslandMinWidth = 110.dp

private val UtilityIslandSegmentWidth = 34.dp
private val UtilityIslandSidePadding = 6.dp

private val BatteryIslandSegmentWidth = 38.dp
private val BatteryIslandSidePadding = 6.dp

private val DynamicIslandEmbeddedGapFallbackWidth = 38.dp
private val DynamicIslandEmbeddedGapMinWidth = 34.dp
private val DynamicIslandEmbeddedGapMaxWidth = 88.dp

private val DynamicIslandEmbeddedGapSidePadding = 10.dp

data class DynamicIslandCutoutSpec(
    val embeddedGapWidth: Dp,
    val horizontalOffset: Dp,
)

@Composable
fun rememberDynamicIslandCutoutSpec(): DynamicIslandCutoutSpec {
    val density = LocalDensity.current
    val view = LocalView.current
    val displayCutout = view.rootWindowInsets?.displayCutout ?: view.display?.cutout
    val topCutout = displayCutout?.topBoundingRectOrNull()
    val rootWidthPx =
        when {
            view.rootView.width > 0 -> view.rootView.width
            view.width > 0 -> view.width
            else -> view.resources.configuration.windowConfiguration.maxBounds.width()
        }

    return with(density) {
        if (topCutout == null || rootWidthPx <= 0) {
            DynamicIslandCutoutSpec(
                embeddedGapWidth = DynamicIslandEmbeddedGapFallbackWidth,
                horizontalOffset = 0.dp,
            )
        } else {
            val embeddedGapWidthDp =
                (topCutout.width().toDp() + (DynamicIslandEmbeddedGapSidePadding * 2))
                    .coerceIn(
                        DynamicIslandEmbeddedGapMinWidth,
                        DynamicIslandEmbeddedGapMaxWidth,
                    )
            val horizontalOffsetDp = (topCutout.exactCenterX() - (rootWidthPx / 2f)).toDp()
            DynamicIslandCutoutSpec(
                embeddedGapWidth = embeddedGapWidthDp,
                horizontalOffset = horizontalOffsetDp,
            )
        }
    }
}

private fun DisplayCutout.topBoundingRectOrNull() =
    getBoundingRectTop().takeUnless { it.isEmpty }

private fun PopupContentModel.isUtilityStatusContent(): Boolean {
    return this is PopupContentModel.Flashlight || this is PopupContentModel.Battery || this is PopupContentModel.Bluetooth || this is PopupContentModel.Vpn || this is PopupContentModel.Hotspot || this is PopupContentModel.Download
}

private fun compactIslandWidthFor(
    content: PopupContentModel,
    cutoutSpec: DynamicIslandCutoutSpec,
): Dp? {
    return when (content) {
        is PopupContentModel.Media ->
            (MediaIslandSidePadding + MediaIslandSegmentWidth) * 2 + cutoutSpec.embeddedGapWidth
        is PopupContentModel.Flashlight -> CompactUtilityIslandWidth
        is PopupContentModel.Battery -> CompactUtilityIslandWidth
        is PopupContentModel.Bluetooth -> CompactUtilityIslandWidth
        is PopupContentModel.Vpn -> CompactUtilityIslandWidth
        is PopupContentModel.Hotspot -> CompactUtilityIslandWidth
        is PopupContentModel.Download -> CompactUtilityIslandWidth
        else -> null
    }
}

@Composable
private fun BatteryStatusIslandChip(
    viewModel: PopupChipModel.Shown,
    batteryModel: BatteryPopupModel,
    onTap: () -> Unit,
    cutoutSpec: DynamicIslandCutoutSpec,
    modifier: Modifier = Modifier,
) {
    val accentColor = if (batteryModel.isCharging) Color(0xFF34D399) else Color(0xFFFF5A5F)
    val chipShape = RoundedCornerShape(50)
    val segmentWidth = BatteryIslandSegmentWidth
    val sidePadding = BatteryIslandSidePadding

    Row(
        modifier =
            modifier
                .defaultMinSize(minHeight = 32.dp)
                .width(sidePadding * 2 + segmentWidth * 2 + cutoutSpec.embeddedGapWidth)
                .clip(chipShape)
                .background(Color.Black)
                .clickable(onClick = onTap)
                .padding(horizontal = sidePadding, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(segmentWidth),
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                icon = viewModel.icons.first().icon,
                modifier = Modifier.size(15.dp),
                tint = accentColor,
            )
        }

        Spacer(modifier = Modifier.width(cutoutSpec.embeddedGapWidth))

        Row(
            modifier = Modifier.width(segmentWidth),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${batteryModel.level}%",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(3.dp))
            CircularProgressIndicator(
                progress = { (batteryModel.level / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.size(11.dp),
                color = accentColor,
                trackColor = Color.White.copy(alpha = 0.2f),
                strokeWidth = 1.8.dp,
            )
        }
    }
}


/**
 * Picks a vivid accent color from [drawable]: ignores dark, gray and transparent pixels, groups the
 * rest by hue and returns the strongest group, brightened so it stays visible on a black pill.
 * Returns null for black-and-white artwork.
 */
private fun extractAccentColor(drawable: Drawable): Color? {
    val bitmap = runCatching { drawable.toBitmap(width = 32, height = 32) }.getOrNull() ?: return null
    val buckets = 18
    val weights = FloatArray(buckets)
    val reds = FloatArray(buckets)
    val greens = FloatArray(buckets)
    val blues = FloatArray(buckets)
    val hsv = FloatArray(3)
    for (y in 0 until bitmap.height) {
        for (x in 0 until bitmap.width) {
            val px = bitmap.getPixel(x, y)
            if (android.graphics.Color.alpha(px) < 200) continue
            android.graphics.Color.colorToHSV(px, hsv)
            if (hsv[2] < 0.2f || hsv[1] < 0.15f) continue
            val bucket = ((hsv[0] / 360f) * buckets).toInt().coerceIn(0, buckets - 1)
            val weight = hsv[1] * hsv[2]
            weights[bucket] += weight
            reds[bucket] += android.graphics.Color.red(px) * weight
            greens[bucket] += android.graphics.Color.green(px) * weight
            blues[bucket] += android.graphics.Color.blue(px) * weight
        }
    }
    var best = -1
    for (i in 0 until buckets) {
        if (best == -1 || weights[i] > weights[best]) best = i
    }
    if (best == -1 || weights[best] < 1f) return null
    val avg =
        android.graphics.Color.rgb(
            (reds[best] / weights[best]).toInt().coerceIn(0, 255),
            (greens[best] / weights[best]).toInt().coerceIn(0, 255),
            (blues[best] / weights[best]).toInt().coerceIn(0, 255),
        )
    android.graphics.Color.colorToHSV(avg, hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.45f)
    hsv[2] = hsv[2].coerceAtLeast(0.85f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}
