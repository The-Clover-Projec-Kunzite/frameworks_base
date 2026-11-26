package com.android.systemui.volume.dialog.card.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.haptics.slider.SliderHapticFeedbackFilter
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import com.android.systemui.volume.haptics.ui.VolumeHapticsConfigsProvider
import com.android.systemui.volume.ui.compose.slider.AccessibilityParams
import com.android.systemui.volume.ui.compose.slider.Haptics
import com.android.systemui.volume.ui.compose.slider.Slider
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val RowHeight = 60.dp
private val TrackHeight = 40.dp
private val ThumbWidth = 4.dp
private val ThumbHeight = 52.dp
private val ThumbPressedWidth = 6.dp
private val ThumbPressedHeight = 56.dp
private val ThumbGap = 6.dp
private val OuterCorner = 12.dp
private val InnerCorner = 2.dp
private val IconSize = 20.dp
private val IconInset = 10.dp
private val TextPadding = 12.dp
private val NameMargin = 8.dp
private val ValueSlot = 28.dp
private val ValueInsideMin = 44.dp
private const val DISABLED_ALPHA = 0.45f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VolumeDialogCardSlider(
    viewModel: VolumeDialogSliderViewModel,
    hapticsViewModelFactory: SliderHapticsViewModel.Factory,
    modifier: Modifier = Modifier,
    label: String? = null,
    isMuted: Boolean = false,
    isLocked: Boolean = false,
    unavailableLabel: String? = null,
    onIconClick: (() -> Unit)? = null,
) {
    val collectedState by viewModel.state.collectAsStateWithLifecycle(null)
    val state = collectedState ?: return
    val isDisabled = state.isDisabled || isLocked
    val minLevel = state.valueRange.start
    val maxLevel = state.valueRange.endInclusive
    val minFraction = if (maxLevel > 0f) (minLevel / maxLevel).coerceIn(0f, 1f) else 0f
    val trackWidth = remember { mutableFloatStateOf(0f) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()
    val press =
        animateFloatAsState(
            if (isPressed || isDragged) 1f else 0f,
            VolumeDialogCardMotion.press(),
            label = "rowThumbPress",
        )
    val colorScheme = MaterialTheme.colorScheme
    val colors =
        SliderDefaults.colors(
            thumbColor = colorScheme.primary,
            activeTrackColor = colorScheme.primary,
            inactiveTrackColor = colorScheme.surfaceContainerHighest,
            disabledThumbColor = colorScheme.primary,
            disabledActiveTrackColor = colorScheme.primary,
            disabledInactiveTrackColor = colorScheme.surfaceContainerHighest,
        )

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect {
            when (it) {
                is DragInteraction.Start -> viewModel.onSliderDragStarted()
                is DragInteraction.Cancel -> viewModel.onSliderDragFinished()
                is DragInteraction.Stop -> viewModel.onSliderDragFinished()
            }
        }
    }

    Slider(
        value = state.value,
        valueRange = 0f..maxLevel,
        onValueChanged = {
            viewModel.setStreamVolume(it.coerceAtLeast(minLevel), fromUser = true, makeActive = false)
        },
        onValueChangeFinished = { viewModel.onSliderChangeFinished(it.coerceAtLeast(minLevel)) },
        isEnabled = !isDisabled,
        colors = colors,
        interactionSource = interactionSource,
        animationSpec = VolumeDialogCardMotion.value(),
        haptics =
            Haptics.Enabled(
                hapticsViewModelFactory = hapticsViewModelFactory,
                hapticConfigs =
                    VolumeHapticsConfigsProvider.discreteConfigs(
                        stepSize = 1f / maxLevel,
                        filter = SliderHapticFeedbackFilter(),
                    ),
                orientation = Orientation.Horizontal,
            ),
        hapticsOnExternalChange = false,
        stepDistance = 1f,
        track = { sliderState ->
            CardTrack(
                sliderState = sliderState,
                icon = state.icon,
                name = label ?: state.label,
                isEnabled = !isDisabled,
                streamLabel = state.label,
                isMuted = isMuted,
                minFraction = minFraction,
                trackWidth = trackWidth,
                press = press,
                onIconClick = onIconClick.takeIf { !isDisabled },
                interactionSource = interactionSource,
            )
        },
        thumb = { sliderState, _ ->
            val thumbColor = colorScheme.primary
            Box(
                Modifier.offset {
                        val current = sliderState.coercedValueAsFraction
                        val shift = (max(current, minFraction) - current) * trackWidth.floatValue
                        IntOffset(shift.roundToInt(), 0)
                    }
                    .size(ThumbWidth, ThumbHeight)
                    .graphicsLayer { alpha = if (isDisabled) DISABLED_ALPHA else 1f }
                    .drawBehind {
                        val p = press.value.coerceAtLeast(0f)
                        val width = lerp(ThumbWidth.toPx(), ThumbPressedWidth.toPx(), p)
                        val height = lerp(ThumbHeight.toPx(), ThumbPressedHeight.toPx(), p)
                        drawRoundRect(
                            color = thumbColor,
                            topLeft = Offset((size.width - width) / 2f, (size.height - height) / 2f),
                            size = Size(width, height),
                            cornerRadius = CornerRadius(width / 2f),
                        )
                    }
            )
        },
        accessibilityParams =
            AccessibilityParams(
                contentDescription = listOfNotNull(state.label, unavailableLabel).joinToString(", ")
            ),
        modifier =
            modifier.fillMaxWidth().height(RowHeight).pointerInput(Unit) {
                coroutineScope {
                    val currentContext = currentCoroutineContext()
                    awaitPointerEventScope {
                        while (currentContext.isActive) {
                            viewModel.onTouchEvent(awaitPointerEvent())
                        }
                    }
                }
            },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardTrack(
    sliderState: SliderState,
    icon: Icon,
    name: String,
    isEnabled: Boolean,
    streamLabel: String,
    isMuted: Boolean,
    minFraction: Float,
    trackWidth: MutableFloatState,
    press: State<Float>,
    onIconClick: (() -> Unit)?,
    interactionSource: MutableInteractionSource,
) {
    val colorScheme = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val activePath = remember { Path() }
    val inactivePath = remember { Path() }

    BoxWithConstraints(
        modifier =
            Modifier.fillMaxWidth()
                .height(TrackHeight)
                .alpha(if (isEnabled) 1f else DISABLED_ALPHA)
    ) {
        val width = constraints.maxWidth.toFloat()
        SideEffect { trackWidth.floatValue = width }
        val height = with(density) { TrackHeight.toPx() }
        val nameLayout =
            remember(name, textStyle) { textMeasurer.measure(name, textStyle, maxLines = 1) }
        val nameWidth = nameLayout.size.width.toFloat()
        val nameHalf = nameWidth / 2f
        val metrics =
            with(density) {
                CardTrackMetrics(
                    width = width,
                    minFraction = minFraction,
                    nameWidth = nameWidth,
                    thumbHalf = ThumbWidth.toPx() / 2f,
                    pressedThumbHalf = ThumbPressedWidth.toPx() / 2f,
                    gap = ThumbGap.toPx(),
                    iconSize = IconSize.toPx(),
                    iconInset = IconInset.toPx(),
                    textPadding = TextPadding.toPx(),
                    nameMargin = NameMargin.toPx(),
                    valueSlot = ValueSlot.toPx(),
                    valueInsideMin = ValueInsideMin.toPx(),
                )
            }
        val iconSize = metrics.iconSize
        val currentMetrics by rememberUpdatedState(metrics)
        val geometry =
            remember(sliderState) {
                derivedStateOf {
                    currentMetrics.geometry(sliderState.coercedValueAsFraction, press.value)
                }
            }
        val isIconInset by remember(geometry) { derivedStateOf { geometry.value.isIconInset } }
        val isValueInside by remember(geometry) { derivedStateOf { geometry.value.isValueInside } }
        val valueText by remember(geometry) { derivedStateOf { geometry.value.valueText } }
        val valueLayout =
            remember(valueText, textStyle) {
                textMeasurer.measure(valueText, textStyle, maxLines = 1)
            }
        val iconColor = if (isIconInset) colorScheme.onPrimary else colorScheme.onSurface
        val valueColor = if (isValueInside) colorScheme.onSurface else colorScheme.onPrimary

        val nameCenter = remember {
            Animatable(Snapshot.withoutReadObservation { geometry.value.nameLeft } + nameHalf)
        }
        LaunchedEffect(geometry) {
            snapshotFlow { geometry.value.nameLeft + currentMetrics.nameWidth / 2f }
                .collect { target ->
                    launch { nameCenter.animateTo(target, VolumeDialogCardMotion.spatial()) }
                }
        }

        fun mirror(x: Float, w: Float = 0f): Float = if (isRtl) width - x - w else x

        Canvas(modifier = Modifier.fillMaxSize()) {
            val outer = OuterCorner.toPx()
            val inner = InnerCorner.toPx()
            val activeEnd = geometry.value.activeEnd
            val inactiveStart = geometry.value.inactiveStart
            val valueRight = geometry.value.valueRight
            if (activeEnd > 0f) {
                val start = mirror(0f, activeEnd)
                if (isRtl) {
                    drawSegment(activePath, start, start + activeEnd, inner, outer, colorScheme.primary)
                } else {
                    drawSegment(activePath, start, start + activeEnd, outer, inner, colorScheme.primary)
                }
            }
            if (inactiveStart < width) {
                val segmentWidth = width - inactiveStart
                val start = mirror(inactiveStart, segmentWidth)
                if (isRtl) {
                    drawSegment(
                        inactivePath,
                        start,
                        start + segmentWidth,
                        outer,
                        inner,
                        colorScheme.surfaceContainerHighest,
                    )
                } else {
                    drawSegment(
                        inactivePath,
                        start,
                        start + segmentWidth,
                        inner,
                        outer,
                        colorScheme.surfaceContainerHighest,
                    )
                }
            }
            drawText(
                textLayoutResult = valueLayout,
                color = valueColor,
                topLeft =
                    Offset(
                        mirror(valueRight - valueLayout.size.width, valueLayout.size.width.toFloat()),
                        (height - valueLayout.size.height) / 2f,
                    ),
            )
            val nameTopLeft =
                Offset(
                    mirror(nameCenter.value - nameHalf, nameWidth),
                    (height - nameLayout.size.height) / 2f,
                )
            val activeClip = max(activeEnd, 0f)
            val inactiveClip = min(inactiveStart, width)
            clipRect(
                left = if (isRtl) width - activeClip else 0f,
                right = if (isRtl) width else activeClip,
            ) {
                drawText(nameLayout, color = colorScheme.onPrimary, topLeft = nameTopLeft)
            }
            clipRect(
                left = if (isRtl) 0f else inactiveClip,
                right = if (isRtl) width - inactiveClip else width,
            ) {
                drawText(nameLayout, color = colorScheme.onSurface, topLeft = nameTopLeft)
            }
        }

        val iconTop = ((height - iconSize) / 2f).roundToInt()
        if (onIconClick == null) {
            Icon(
                icon = icon,
                tint = iconColor,
                modifier =
                    Modifier.align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset {
                            IntOffset(mirror(geometry.value.iconX, iconSize).roundToInt(), iconTop)
                        }
                        .size(IconSize),
            )
        } else {
            val hitSize = with(density) { TrackHeight.toPx() }
            val hitLeft = { mirror(geometry.value.iconX, iconSize) - (hitSize - iconSize) / 2f }
            val currentOnClick by rememberUpdatedState(onIconClick)
            val actionLabel =
                stringResource(
                    if (isMuted) R.string.volume_panel_hint_unmute
                    else R.string.volume_panel_hint_mute,
                    streamLabel,
                )
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset { IntOffset(hitLeft().roundToInt(), 0) }
                        .size(TrackHeight)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = actionLabel
                            onClick {
                                currentOnClick()
                                true
                            }
                        }
                        .pointerInput(sliderState, interactionSource, isRtl, width) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                var drag: DragInteraction.Start? = null
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null) {
                                        drag?.let {
                                            interactionSource.tryEmit(DragInteraction.Cancel(it))
                                        }
                                        break
                                    }
                                    if (change.changedToUp()) {
                                        change.consume()
                                        val start = drag
                                        if (start == null) {
                                            currentOnClick()
                                        } else {
                                            interactionSource.tryEmit(DragInteraction.Stop(start))
                                            sliderState.onValueChangeFinished?.invoke()
                                        }
                                        break
                                    }
                                    if (
                                        drag == null &&
                                            (change.position - down.position).getDistance() >
                                                viewConfiguration.touchSlop
                                    ) {
                                        drag =
                                            DragInteraction.Start().also {
                                                interactionSource.tryEmit(it)
                                            }
                                    }
                                    if (drag != null) {
                                        val x = hitLeft() + change.position.x
                                        val raw = (x / width).coerceIn(0f, 1f)
                                        val trackFraction = if (isRtl) 1f - raw else raw
                                        val range = sliderState.valueRange
                                        sliderState.value =
                                            range.start +
                                                (range.endInclusive - range.start) * trackFraction
                                        change.consume()
                                    }
                                }
                            }
                        },
            ) {
                Icon(icon = icon, tint = iconColor, modifier = Modifier.size(IconSize))
            }
        }
    }
}

private data class CardTrackGeometry(
    val activeEnd: Float,
    val inactiveStart: Float,
    val iconX: Float,
    val isIconInset: Boolean,
    val valueRight: Float,
    val isValueInside: Boolean,
    val valueText: String,
    val nameLeft: Float,
)

private data class CardTrackMetrics(
    val width: Float,
    val minFraction: Float,
    val nameWidth: Float,
    val thumbHalf: Float,
    val pressedThumbHalf: Float,
    val gap: Float,
    val iconSize: Float,
    val iconInset: Float,
    val textPadding: Float,
    val nameMargin: Float,
    val valueSlot: Float,
    val valueInsideMin: Float,
) {
    fun geometry(rawFraction: Float, press: Float): CardTrackGeometry {
        val fraction = max(rawFraction, minFraction)
        val half = lerp(thumbHalf, pressedThumbHalf, press.coerceAtLeast(0f))
        val center = width * fraction
        val activeEnd = center - half - gap
        val inactiveStart = center + half + gap
        val activeWidth = max(activeEnd, 0f)
        val inactiveWidth = max(width - inactiveStart, 0f)
        val isIconInset = activeWidth >= textPadding + iconSize + nameMargin
        val iconX = if (isIconInset) iconInset else inactiveStart + iconInset
        val isValueInside = inactiveWidth >= valueInsideMin
        val valueRight = if (isValueInside) width - textPadding else activeEnd - textPadding
        val columnLeft = iconInset + iconSize + nameMargin
        val leftHigh =
            if (isValueInside) {
                activeEnd - nameMargin
            } else {
                activeEnd - textPadding - valueSlot - nameMargin
            }
        val rightLow = if (isIconInset) inactiveStart + nameMargin else iconX + iconSize + nameMargin
        val rightHigh =
            if (isValueInside) {
                width - textPadding - valueSlot - nameMargin
            } else {
                width - textPadding
            }
        val leftRoom = leftHigh - columnLeft
        val rightRoom = rightHigh - rightLow
        val nameLeft =
            if (isIconInset && (leftRoom >= nameWidth || leftRoom >= rightRoom)) {
                columnLeft
            } else {
                rightLow
            }
        return CardTrackGeometry(
            activeEnd = activeEnd,
            inactiveStart = inactiveStart,
            iconX = iconX,
            isIconInset = isIconInset,
            valueRight = valueRight,
            isValueInside = isValueInside,
            valueText = (fraction * 100).roundToInt().toString(),
            nameLeft = nameLeft,
        )
    }
}

private fun DrawScope.drawSegment(
    path: Path,
    start: Float,
    end: Float,
    startCorner: Float,
    endCorner: Float,
    color: Color,
) {
    path.reset()
    path.addRoundRect(
        RoundRect(
            left = start,
            top = 0f,
            right = end,
            bottom = size.height,
            topLeftCornerRadius = CornerRadius(startCorner),
            topRightCornerRadius = CornerRadius(endCorner),
            bottomRightCornerRadius = CornerRadius(endCorner),
            bottomLeftCornerRadius = CornerRadius(startCorner),
        )
    )
    drawPath(path, color)
}
