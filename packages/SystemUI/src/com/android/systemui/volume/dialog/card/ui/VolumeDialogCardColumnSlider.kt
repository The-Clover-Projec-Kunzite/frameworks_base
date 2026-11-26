package com.android.systemui.volume.dialog.card.ui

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

internal val VolumeDialogCardColumnWidth = 72.dp
internal val VolumeDialogCardColumnTrackWidth = 48.dp
internal val VolumeDialogCardColumnLabelSpace = 22.dp
private val LabelWidth = 88.dp
private val LabelGap = 6.dp
private val ThumbBoxWidth = 64.dp
private val ThumbBoxHeight = 8.dp
private val ThumbRestWidth = 60.dp
internal val VolumeDialogCardColumnTrackInset = ThumbBoxHeight / 2
private val ThumbRestHeight = 4.dp
private val ThumbPressedHeight = 7.dp
private val ThumbGap = 6.dp
private val OuterCorner = 12.dp
private val InnerCorner = 2.dp
private val IconSize = 20.dp
private val IconTop = 12.dp
private val IconHitHeight = 44.dp
private val IconOnFill = 30.dp
private val ValueBottom = 10.dp
private val ValueOnFill = 28.dp
private const val DISABLED_ALPHA = 0.45f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VolumeDialogCardColumnSlider(
    viewModel: VolumeDialogSliderViewModel,
    hapticsViewModelFactory: SliderHapticsViewModel.Factory,
    modifier: Modifier = Modifier,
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
    val trackHeight = remember { mutableFloatStateOf(0f) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()
    val press =
        animateFloatAsState(
            if (isPressed || isDragged) 1f else 0f,
            VolumeDialogCardMotion.press(),
            label = "columnThumbPress",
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

    Column(
        modifier = modifier.width(VolumeDialogCardColumnWidth).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Slider(
            value = state.value,
            valueRange = 0f..maxLevel,
            onValueChanged = {
                viewModel.setStreamVolume(
                    it.coerceAtLeast(minLevel),
                    fromUser = true,
                    makeActive = false,
                )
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
                    orientation = Orientation.Vertical,
                ),
            hapticsOnExternalChange = false,
            stepDistance = 1f,
            isVertical = true,
            isReverseDirection = true,
            track = { sliderState ->
                ColumnTrack(
                    sliderState = sliderState,
                    icon = state.icon,
                    isEnabled = !isDisabled,
                    streamLabel = state.label,
                    isMuted = isMuted,
                    minFraction = minFraction,
                    trackHeight = trackHeight,
                    press = press,
                    onIconClick = onIconClick.takeIf { !isDisabled },
                    interactionSource = interactionSource,
                )
            },
            thumb = { sliderState, _ ->
                ColumnThumb(
                    sliderState = sliderState,
                    press = press,
                    isDisabled = isDisabled,
                    minFraction = minFraction,
                    trackHeight = trackHeight,
                )
            },
            accessibilityParams =
                AccessibilityParams(
                    contentDescription =
                        listOfNotNull(state.label, unavailableLabel).joinToString(", ")
                ),
            modifier =
                Modifier.fillMaxWidth().weight(1f).pointerInput(Unit) {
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
        Spacer(Modifier.height(LabelGap))
        Text(
            text = state.label,
            color = colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.requiredWidth(LabelWidth),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnThumb(
    sliderState: SliderState,
    press: State<Float>,
    isDisabled: Boolean,
    minFraction: Float,
    trackHeight: MutableFloatState,
) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        Modifier.offset {
                val current = sliderState.coercedValueAsFraction
                val shift = (max(current, minFraction) - current) * trackHeight.floatValue
                IntOffset(0, -shift.roundToInt())
            }
            .size(ThumbBoxWidth, ThumbBoxHeight)
            .graphicsLayer { alpha = if (isDisabled) DISABLED_ALPHA else 1f }
            .drawBehind {
                val p = press.value.coerceAtLeast(0f)
                val width = lerp(ThumbRestWidth.toPx(), ThumbBoxWidth.toPx(), p)
                val height = lerp(ThumbRestHeight.toPx(), ThumbPressedHeight.toPx(), p)
                drawRoundRect(
                    color = color,
                    topLeft = Offset((size.width - width) / 2f, (size.height - height) / 2f),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(height / 2f),
                )
            }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnTrack(
    sliderState: SliderState,
    icon: Icon,
    isEnabled: Boolean,
    streamLabel: String,
    isMuted: Boolean,
    minFraction: Float,
    trackHeight: MutableFloatState,
    press: State<Float>,
    onIconClick: (() -> Unit)?,
    interactionSource: MutableInteractionSource,
) {
    val colorScheme = MaterialTheme.colorScheme
    val textStyle =
        MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontSize = 13.sp)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val activePath = remember { Path() }
    val inactivePath = remember { Path() }

    BoxWithConstraints(
        modifier =
            Modifier.fillMaxSize().graphicsLayer { alpha = if (isEnabled) 1f else DISABLED_ALPHA }
    ) {
        val height = constraints.maxHeight.toFloat()
        SideEffect { trackHeight.floatValue = height }
        val restHalf = with(density) { ThumbRestHeight.toPx() } / 2f
        val pressedHalf = with(density) { ThumbPressedHeight.toPx() } / 2f
        val inset = with(density) { VolumeDialogCardColumnTrackInset.toPx() }
        val gap = with(density) { ThumbGap.toPx() }
        val iconOnFill = with(density) { IconOnFill.toPx() }
        val valueOnFill = with(density) { ValueOnFill.toPx() }
        val currentHeight by rememberUpdatedState(height)
        val fraction by
            remember(sliderState) {
                derivedStateOf { max(sliderState.coercedValueAsFraction, minFraction) }
            }
        val thumbHalf by remember {
            derivedStateOf { lerp(restHalf, pressedHalf, press.value.coerceAtLeast(0f)) }
        }
        val activeTop by remember {
            derivedStateOf { (1f - fraction) * currentHeight + thumbHalf + gap }
        }
        val isIconOnFill by remember { derivedStateOf { activeTop + inset < iconOnFill } }
        val isValueOnFill by remember {
            derivedStateOf { currentHeight + inset - activeTop > valueOnFill }
        }
        val valueText by remember { derivedStateOf { (fraction * 100).roundToInt().toString() } }
        val valueLayout =
            remember(valueText, textStyle) {
                textMeasurer.measure(valueText, textStyle, maxLines = 1)
            }
        val iconColor = if (isIconOnFill) colorScheme.onPrimary else colorScheme.onSurface
        val valueColor = if (isValueOnFill) colorScheme.onPrimary else colorScheme.onSurface

        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackWidth = VolumeDialogCardColumnTrackWidth.toPx()
            val left = (size.width - trackWidth) / 2f
            val right = left + trackWidth
            val outer = OuterCorner.toPx()
            val inner = InnerCorner.toPx()
            val top = -inset
            val bottom = size.height + inset
            val center = (1f - fraction) * size.height
            val inactiveBottom = center - thumbHalf - gap
            val activeStart = center + thumbHalf + gap
            if (inactiveBottom > top) {
                drawVerticalSegment(
                    inactivePath,
                    left,
                    top,
                    right,
                    inactiveBottom,
                    outer,
                    if (activeStart < bottom) inner else outer,
                    colorScheme.surfaceContainerHighest,
                )
            }
            if (activeStart < bottom) {
                drawVerticalSegment(
                    activePath,
                    left,
                    activeStart,
                    right,
                    bottom,
                    if (inactiveBottom > top) inner else outer,
                    outer,
                    colorScheme.primary,
                )
            }
            drawText(
                textLayoutResult = valueLayout,
                color = valueColor,
                topLeft =
                    Offset(
                        (size.width - valueLayout.size.width) / 2f,
                        bottom - ValueBottom.toPx() - valueLayout.size.height,
                    ),
            )
        }

        if (onIconClick == null) {
            Icon(
                icon = icon,
                tint = iconColor,
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .offset(y = -VolumeDialogCardColumnTrackInset)
                        .padding(top = IconTop)
                        .size(IconSize),
            )
        } else {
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
                    Modifier.align(Alignment.TopCenter)
                        .offset(y = -VolumeDialogCardColumnTrackInset)
                        .size(VolumeDialogCardColumnTrackWidth, IconHitHeight)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = actionLabel
                            onClick {
                                currentOnClick()
                                true
                            }
                        }
                        .pointerInput(sliderState, interactionSource, height) {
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
                                    if (drag != null && height > 0f) {
                                        val raw =
                                            (1f - (change.position.y - inset) / height)
                                                .coerceIn(0f, 1f)
                                        val range = sliderState.valueRange
                                        sliderState.value =
                                            range.start + (range.endInclusive - range.start) * raw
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

private fun DrawScope.drawVerticalSegment(
    path: Path,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    topCorner: Float,
    bottomCorner: Float,
    color: Color,
) {
    val half = (bottom - top) / 2f
    val topRadius = CornerRadius(topCorner.coerceAtMost(half))
    val bottomRadius = CornerRadius(bottomCorner.coerceAtMost(half))
    path.reset()
    path.addRoundRect(
        RoundRect(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            topLeftCornerRadius = topRadius,
            topRightCornerRadius = topRadius,
            bottomRightCornerRadius = bottomRadius,
            bottomLeftCornerRadius = bottomRadius,
        )
    )
    drawPath(path, color)
}
