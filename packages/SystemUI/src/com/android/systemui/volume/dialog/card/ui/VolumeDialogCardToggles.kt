package com.android.systemui.volume.dialog.card.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.res.R
import kotlin.math.roundToInt

private val ChipGap = 3.dp
private val OuterCorner = 24.dp
private val InnerCorner = 8.dp
private val SingleOffCorner = 12.dp
private val ToggleIconSize = 20.dp
private val PillIconSize = 24.dp
private val ChipPadding = 8.dp
private val ContentGap = 8.dp

typealias VolumeDialogCardTogglesLayer = GraphicsLayerScope.(rowWidth: Float) -> Unit

private class ChipWidth {
    var value = 0
}

data class VolumeDialogCardToggleModel(
    val key: String,
    val icon: Icon,
    val label: String,
    val contentDescription: String,
    val isOn: Boolean,
    val isEnabled: Boolean,
    val isSwitch: Boolean,
    val stateDescription: String?,
    val onClick: () -> Unit,
)

const val VolumeDialogCardCaptionsKey = "captions"

@Composable
fun VolumeDialogCardToggles(
    toggles: List<VolumeDialogCardToggleModel>,
    modifier: Modifier = Modifier,
    morph: VolumeDialogRingerChipsState? = null,
    itemLayer: VolumeDialogCardTogglesLayer = {},
    onCaptionsPlaced: (Rect) -> Unit = {},
) {
    var rowWidth by remember { mutableIntStateOf(0) }
    Row(
        modifier = modifier.fillMaxSize().onSizeChanged { rowWidth = it.width },
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
    ) {
        toggles.forEachIndexed { index, toggle ->
            key(toggle.key) {
                ToggleChip(
                    toggle = toggle,
                    isFirst = index == 0,
                    isLast = index == toggles.lastIndex,
                    morph = morph.takeIf { toggle.key == VolumeDialogCardCaptionsKey },
                    itemLayer = { this.itemLayer(rowWidth.toFloat()) },
                    modifier =
                        Modifier.weight(1f).fillMaxHeight().then(
                            if (toggle.key == VolumeDialogCardCaptionsKey) {
                                Modifier.onPlaced { coordinates ->
                                    onCaptionsPlaced(
                                        Rect(
                                            coordinates.positionInParent(),
                                            coordinates.size.toSize(),
                                        )
                                    )
                                }
                            } else {
                                Modifier
                            }
                        ),
                )
            }
        }
    }
}

@Composable
private fun ToggleChip(
    toggle: VolumeDialogCardToggleModel,
    isFirst: Boolean,
    isLast: Boolean,
    morph: VolumeDialogRingerChipsState?,
    itemLayer: GraphicsLayerScope.() -> Unit,
    modifier: Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val pillCorner =
        dimensionResource(
            if (toggle.isOn) {
                R.dimen.volume_dialog_ringer_selected_button_background_radius
            } else {
                R.dimen.volume_dialog_background_square_corner_radius
            }
        )
    val pillContent = if (toggle.isOn) colorScheme.onPrimary else colorScheme.onSurface
    val chipWidth = remember { ChipWidth() }
    val cornerSpec = VolumeDialogCardMotion.corner<Dp>()
    val isSingle = isFirst && isLast
    val start by
        animateDpAsState(
            when {
                toggle.isOn -> OuterCorner
                isSingle -> SingleOffCorner
                isFirst -> OuterCorner
                else -> InnerCorner
            },
            cornerSpec,
            label = "toggleStartCorner",
        )
    val end by
        animateDpAsState(
            when {
                toggle.isOn -> OuterCorner
                isSingle -> SingleOffCorner
                isLast -> OuterCorner
                else -> InnerCorner
            },
            cornerSpec,
            label = "toggleEndCorner",
        )
    val container by
        animateColorAsState(
            if (toggle.isOn) colorScheme.primary else colorScheme.surfaceContainerHighest,
            VolumeDialogCardMotion.fade(),
            label = "toggleContainer",
        )
    val content by
        animateColorAsState(
            if (toggle.isOn) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
            VolumeDialogCardMotion.fade(),
            label = "toggleContent",
        )
    val action =
        if (toggle.isSwitch) {
            Modifier.toggleable(
                value = toggle.isOn,
                enabled = toggle.isEnabled,
                role = Role.Switch,
                onValueChange = { toggle.onClick() },
            )
        } else {
            Modifier.clickable(
                enabled = toggle.isEnabled,
                role = Role.Button,
                onClick = toggle.onClick,
            )
        }

    Layout(
        content = {
            ChipIcon(icon = toggle.icon, tint = content, pillTint = pillContent, morph = morph)
            Text(
                text = toggle.label,
                color = content,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.01.em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier =
            modifier
                .then(if (morph != null) Modifier.captionsMorph(morph, chipWidth) else Modifier)
                .graphicsLayer {
                    val fraction = morph?.captionsFraction()
                    if (fraction == null) itemLayer()
                    val from = pillCorner.toPx()
                    val startPx = start.toPx()
                    val endPx = end.toPx()
                    val s = if (fraction == null) startPx else lerp(from, startPx, fraction)
                    val e = if (fraction == null) endPx else lerp(from, endPx, fraction)
                    shape =
                        RoundedCornerShape(
                            s.coerceAtLeast(0f),
                            e.coerceAtLeast(0f),
                            e.coerceAtLeast(0f),
                            s.coerceAtLeast(0f),
                        )
                    clip = true
                }
                .background(container)
                .then(action)
                .semantics {
                    contentDescription = toggle.contentDescription
                    toggle.stateDescription?.let { stateDescription = it }
                }
                .padding(horizontal = ChipPadding),
    ) { measurables, constraints ->
        val fraction = morph?.captionsFraction()
        val inner = constraints.maxWidth
        val height = constraints.maxHeight
        val gap = ContentGap.roundToPx()
        val finalIcon = ToggleIconSize.roundToPx()
        val finalInner =
            if (fraction == null) inner else (chipWidth.value - ChipPadding.roundToPx() * 2)
        val iconSize =
            if (fraction == null) {
                finalIcon
            } else {
                lerp(PillIconSize.toPx(), ToggleIconSize.toPx(), fraction)
                    .roundToInt()
                    .coerceAtLeast(0)
            }
        val icon = measurables[0].measure(Constraints.fixed(iconSize, iconSize))
        val label =
            measurables[1].measure(
                Constraints(maxWidth = (finalInner - finalIcon - gap).coerceAtLeast(0))
            )
        val finalLeft = ((finalInner - finalIcon - gap - label.width) / 2).coerceAtLeast(0)
        val iconLeft =
            if (fraction == null) {
                finalLeft
            } else {
                lerp((inner - iconSize) / 2f, finalLeft.toFloat(), fraction).roundToInt()
            }
        layout(inner, height) {
            icon.place(iconLeft, (height - icon.height) / 2)
            val labelLeft = iconLeft + icon.width + gap
            val labelTop = (height - label.height) / 2
            if (fraction == null) {
                label.place(labelLeft, labelTop)
            } else {
                label.placeWithLayer(labelLeft, labelTop) { alpha = ramp(fraction, 0.45f, 1f) }
            }
        }
    }
}

@Composable
private fun ChipIcon(
    icon: Icon,
    tint: Color,
    pillTint: Color,
    morph: VolumeDialogRingerChipsState?,
) {
    if (morph == null) {
        Icon(icon = icon, tint = tint)
        return
    }
    Icon(
        icon = icon,
        tint = {
            val fraction = morph.captionsFraction()
            if (fraction == null) tint else lerpColor(pillTint, tint, fraction.coerceIn(0f, 1f))
        },
    )
}

private fun VolumeDialogRingerChipsState.captionsFraction(): Float? =
    cardFraction.takeIf { it != 1f && !captionsFrom.isEmpty }

private fun Modifier.captionsMorph(state: VolumeDialogRingerChipsState, width: ChipWidth): Modifier =
    layout { measurable, constraints ->
        width.value = constraints.maxWidth
        val fraction = state.captionsFraction()
        if (fraction == null || !constraints.hasFixedWidth || !constraints.hasFixedHeight) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val from = state.captionsFrom
        val full = constraints.maxWidth
        val fullHeight = constraints.maxHeight
        val w = lerp(from.width, full.toFloat(), fraction).roundToInt().coerceAtLeast(0)
        val h = lerp(from.height, fullHeight.toFloat(), fraction).roundToInt().coerceAtLeast(0)
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(full, fullHeight) {
            placeable.place(
                lerp(from.left, 0f, fraction).roundToInt(),
                lerp(from.top, 0f, fraction).roundToInt(),
            )
        }
    }
