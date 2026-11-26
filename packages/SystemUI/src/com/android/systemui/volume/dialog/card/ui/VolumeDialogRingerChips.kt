package com.android.systemui.volume.dialog.card.ui

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ChipIcon = 20.dp
private const val StaggerMillis = 30L
private const val LeadMillis = 50L

@VolumeDialogScope
class VolumeDialogRingerChipsState @Inject constructor() {
    var cardFraction by mutableFloatStateOf(0f)
    var cardTopTravel by mutableFloatStateOf(0f)
    var revealLeft by mutableFloatStateOf(0f)
    var revealRight by mutableFloatStateOf(0f)
    var isLeft = false
    var pillStream by mutableIntStateOf(-1)
    var pillFold by mutableFloatStateOf(0f)
    var pillFoldHeight by mutableFloatStateOf(0f)
    var pillFoldWidth by mutableFloatStateOf(0f)
    var pillChrome by mutableFloatStateOf(1f)
    var isOpen by mutableStateOf(false)
    var pillSlot by mutableStateOf(Rect.Zero)
    var header by mutableStateOf(Rect.Zero)
    var hostOrigin by mutableStateOf(Offset.Zero)
    var captionsFrom by mutableStateOf(Rect.Zero)
    var frame: Rect = Rect.Zero
    var trackAnchors: Map<Int, Rect> = emptyMap()
    var togglesOrigin: Offset = Offset.Zero
    var captionsInToggles: Rect = Rect.Zero
}

private class ChipMotion(isSelected: Boolean) {
    val open: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val corner: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val alpha: Animatable<Float, AnimationVector1D> = Animatable(if (isSelected) 1f else 0f)
}

private class ChipMetrics(
    val size: Float,
    val gap: Float,
    val cardWidth: Float,
    val full: Float,
    val inner: Float,
)

private fun chipBounds(
    state: VolumeDialogRingerChipsState,
    metrics: ChipMetrics,
    index: Int,
    count: Int,
    open: Float,
    toSide: Boolean,
): Rect {
    val mirror = state.isLeft
    val slot = state.pillSlot.mirroredIf(mirror)
    val head = state.header.mirroredIf(mirror)
    val f = state.cardFraction
    val spread = lerp(0f, (count - 1 - index) * (metrics.size + metrics.gap), open)
    val pillTop = if (toSide) slot.top else slot.top - spread
    val pillLeft = if (toSide) slot.left - spread else slot.left
    val openWidth = (head.width - metrics.cardWidth - metrics.gap - metrics.gap * (count - 1)) / count
    val cardLeft =
        lerp(
            head.right - metrics.cardWidth,
            head.left + metrics.cardWidth + metrics.gap + (openWidth + metrics.gap) * index,
            open,
        )
    val width = lerp(metrics.size, lerp(metrics.cardWidth, openWidth, open), f)
    val left = lerp(pillLeft, cardLeft, f)
    val shown = f.coerceIn(0f, 1f)
    val edgeTravel = state.cardTopTravel
    val headerOffset = head.top - pillTop - edgeTravel
    val top = pillTop + edgeTravel * f + headerOffset * shown * shown
    return Rect(left, top, left + width, top + metrics.size).mirroredIf(mirror)
}

private fun Rect.mirroredIf(mirror: Boolean): Rect =
    if (mirror) Rect(-right, top, -left, bottom) else this

@Composable
fun VolumeDialogRingerChips(
    state: VolumeDialogRingerChipsState,
    ringer: VolumeDialogCardRingerModel?,
    isPage: Boolean,
    onFrame: (Rect, Float) -> Unit,
    onSelect: (Int) -> Unit,
) {
    if (ringer == null) {
        LaunchedEffect(Unit) { onFrame(Rect.Zero, 0f) }
        return
    }
    val colorScheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val chipSize = dimensionResource(R.dimen.volume_dialog_card_action_height)
    val chipGap = dimensionResource(R.dimen.volume_dialog_card_actions_gap)
    val cardChipWidth = dimensionResource(R.dimen.volume_dialog_card_action_width)
    val fullCorner = dimensionResource(R.dimen.volume_dialog_card_actions_corner_radius)
    val innerCorner = dimensionResource(R.dimen.volume_dialog_card_actions_inner_radius)
    val metrics =
        with(density) {
            ChipMetrics(
                chipSize.toPx(),
                chipGap.toPx(),
                cardChipWidth.toPx(),
                fullCorner.toPx(),
                innerCorner.toPx(),
            )
        }
    val toSide = booleanResource(R.bool.volume_dialog_ringer_drawer_should_open_to_the_side)
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val ringerLabel = stringResource(R.string.volume_dialog_card_ringer)
    val count = ringer.buttons.size
    val isOpen = state.isOpen
    val motions = remember { mutableMapOf<Int, ChipMotion>() }

    Box(
        modifier =
            Modifier.fillMaxSize().layout { measurable, constraints ->
                var frame: Rect? = null
                var spread = 0f
                ringer.buttons.forEachIndexed { index, button ->
                    val motion = motions[button.key] ?: return@forEachIndexed
                    if (motion.alpha.value <= 0.01f && motion.alpha.targetValue <= 0f) {
                        return@forEachIndexed
                    }
                    if (!toSide) {
                        val chipSpread =
                            (count - 1 - index) * (metrics.size + metrics.gap) * motion.open.value
                        spread = max(spread, chipSpread)
                    }
                    val bounds = chipBounds(state, metrics, index, count, motion.open.value, toSide)
                    frame =
                        frame?.let {
                            Rect(
                                min(it.left, bounds.left),
                                min(it.top, bounds.top),
                                max(it.right, bounds.right),
                                max(it.bottom, bounds.bottom),
                            )
                        } ?: bounds
                }
                onFrame(frame ?: Rect.Zero, spread * (1f - state.cardFraction).coerceIn(0f, 1f))
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
    ) {
        ringer.buttons.forEachIndexed { index, button ->
            key(button.key) {
                val isSelected = index == ringer.selectedIndex
                val isLast = index == count - 1
                val motion = motions.getOrPut(button.key) { ChipMotion(isSelected) }
                val alphaTarget = if (!isPage && (isOpen || isSelected)) 1f else 0f
                val openDelay = {
                    val lead = if (!isSelected && state.cardFraction > 0.5f) LeadMillis else 0L
                    lead + index * StaggerMillis
                }
                LaunchedEffect(isOpen) {
                    if (isOpen) delay(openDelay())
                    val target = if (isOpen) 1f else 0f
                    launch {
                        motion.corner.animateTo(target, VolumeDialogCardMotion.corner())
                    }
                    motion.open.animateTo(target, VolumeDialogCardMotion.spatial())
                }
                LaunchedEffect(alphaTarget, isOpen) {
                    if (isOpen && alphaTarget == 1f) delay(openDelay())
                    motion.alpha.animateTo(alphaTarget, VolumeDialogCardMotion.fade())
                }
                val container by
                    animateColorAsState(
                        if (isOpen && isSelected) colorScheme.primary
                        else colorScheme.secondaryContainer,
                        VolumeDialogCardMotion.fade(),
                        label = "ringerChipContainer",
                    )
                val content by
                    animateColorAsState(
                        if (isOpen && isSelected) colorScheme.onPrimary
                        else colorScheme.onSecondaryContainer,
                        VolumeDialogCardMotion.fade(),
                        label = "ringerChipContent",
                    )
                val buttonLabel = stringResource(button.label)

                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier.layout { measurable, constraints ->
                                val bounds =
                                    chipBounds(
                                        state,
                                        metrics,
                                        index,
                                        count,
                                        motion.open.value,
                                        toSide,
                                    )
                                val origin = state.hostOrigin
                                val placeable =
                                    measurable.measure(
                                        Constraints.fixed(
                                            bounds.width.roundToInt().coerceAtLeast(0),
                                            bounds.height.roundToInt().coerceAtLeast(0),
                                        )
                                    )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(
                                        (bounds.left - origin.x).roundToInt(),
                                        (bounds.top - origin.y).roundToInt(),
                                    )
                                }
                            }
                            .graphicsLayer {
                                val f = state.cardFraction
                                val c = motion.corner.value
                                val pillFirst =
                                    lerp(
                                        metrics.full,
                                        if (isSelected || index == 0) metrics.full else metrics.inner,
                                        c,
                                    )
                                val pillLast =
                                    lerp(
                                        metrics.full,
                                        if (isSelected || isLast) metrics.full else metrics.inner,
                                        c,
                                    )
                                val cardStart =
                                    lerp(
                                        if (isLandscape) metrics.full else metrics.inner,
                                        if (isSelected) metrics.full else metrics.inner,
                                        c,
                                    )
                                val pillTopEnd = if (toSide) pillLast else pillFirst
                                val pillBottomStart = if (toSide) pillFirst else pillLast
                                this.alpha = motion.alpha.value.coerceIn(0f, 1f)
                                val ts = lerp(pillFirst, cardStart, f).coerceAtLeast(0f)
                                val te = lerp(pillTopEnd, pillLast, f).coerceAtLeast(0f)
                                val be = pillLast.coerceAtLeast(0f)
                                val bs = lerp(pillBottomStart, cardStart, f).coerceAtLeast(0f)
                                shape =
                                    if (state.isLeft) {
                                        ChipShape(te, ts, bs, be)
                                    } else {
                                        ChipShape(ts, te, be, bs)
                                    }
                                clip = true
                            }
                            .background(container)
                            .then(
                                if (alphaTarget == 1f) {
                                    Modifier.clickable(
                                        role = Role.Button,
                                        onClick = {
                                            if (isOpen) {
                                                if (!isSelected) onSelect(index)
                                                state.isOpen = false
                                            } else {
                                                state.isOpen = true
                                            }
                                        },
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .semantics(mergeDescendants = true) {
                                contentDescription =
                                    if (isOpen) buttonLabel else "$ringerLabel, $buttonLabel"
                                if (isOpen && isSelected) selected = true
                            },
                ) {
                    Icon(
                        icon = Icon.Resource(button.icon, null),
                        tint = content,
                        modifier = Modifier.size(ChipIcon),
                    )
                }
            }
        }
    }
}

private data class ChipShape(
    val topStart: Float,
    val topEnd: Float,
    val bottomEnd: Float,
    val bottomStart: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        var ts = topStart
        var te = topEnd
        var be = bottomEnd
        var bs = bottomStart
        val minDimension = size.minDimension
        if (ts + bs > minDimension) {
            val scale = minDimension / (ts + bs)
            ts *= scale
            bs *= scale
        }
        if (te + be > minDimension) {
            val scale = minDimension / (te + be)
            te *= scale
            be *= scale
        }
        val isLtr = layoutDirection == LayoutDirection.Ltr
        return Outline.Rounded(
            RoundRect(
                rect = size.toRect(),
                topLeft = CornerRadius(if (isLtr) ts else te),
                topRight = CornerRadius(if (isLtr) te else ts),
                bottomRight = CornerRadius(if (isLtr) be else bs),
                bottomLeft = CornerRadius(if (isLtr) bs else be),
            )
        )
    }
}
