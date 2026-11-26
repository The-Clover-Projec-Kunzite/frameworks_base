package com.android.systemui.volume.dialog.card.ui

import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.res.R
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HeaderIcon = 20.dp
private val LockIcon = 12.dp
private val IconTextGap = 8.dp
private val ChipPadding = 16.dp
private val TitlePadding = 12.dp
private val LandscapeRingerGap = 12.dp
private const val OutFadeReturnMillis = 120L
private const val IconId = "icon"
private const val NameId = "name"
private const val TitleId = "title"
private const val LockId = "lock"

data class VolumeDialogCardRingerButton(
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
    val key: Int,
)

data class VolumeDialogCardRingerModel(
    val buttons: List<VolumeDialogCardRingerButton>,
    val selectedIndex: Int,
)

@Composable
fun VolumeDialogCardHeader(
    isPage: Boolean,
    isExpanded: Boolean,
    isLocked: Boolean,
    isLandscape: Boolean,
    deviceName: String,
    deviceIcon: Drawable?,
    ringer: VolumeDialogCardRingerModel?,
    isRingerOpen: Boolean,
    state: VolumeDialogRingerChipsState,
    onCloseRinger: () -> Unit,
    onOutputClick: () -> Unit,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    LaunchedEffect(isPage, isExpanded, ringer == null) {
        if (isPage || !isExpanded || ringer == null) onCloseRinger()
    }
    val page = rememberVolumeDialogCardPage(isPage)
    val isOpen = isRingerOpen && !isPage
    val ringerOpen = remember { Animatable(if (isOpen) 1f else 0f) }
    val outFade = remember { Animatable(if (isOpen) 1f else 0f) }
    LaunchedEffect(isOpen) {
        val target = if (isOpen) 1f else 0f
        launch { ringerOpen.animateTo(target, VolumeDialogCardMotion.spatial()) }
        if (!isOpen) delay(OutFadeReturnMillis)
        outFade.animateTo(target, VolumeDialogCardMotion.fade())
    }
    val colorScheme = MaterialTheme.colorScheme
    val headerHeight = dimensionResource(R.dimen.volume_dialog_card_header_height)
    val smallWidth = dimensionResource(R.dimen.volume_dialog_card_action_width)
    val gap = dimensionResource(R.dimen.volume_dialog_card_actions_gap)
    val outer = dimensionResource(R.dimen.volume_dialog_card_actions_corner_radius)
    val inner = dimensionResource(R.dimen.volume_dialog_card_actions_inner_radius)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val width = maxWidth
        val hasRinger = ringer != null
        val ringerReserve =
            when {
                !hasRinger -> 0.dp
                isLandscape -> smallWidth + LandscapeRingerGap
                else -> smallWidth + gap
            }
        val gearReserve = if (isLandscape) smallWidth + gap else 0.dp
        val outWidth = width - ringerReserve - gearReserve
        val pageWidth = if (isLandscape) outWidth - smallWidth - gap else width - smallWidth - gap
        val spatial = VolumeDialogCardMotion.spatial<Dp>()
        val outX by animateDpAsState(if (isPage) smallWidth + gap else 0.dp, spatial, label = "outX")
        val outW by
            animateDpAsState(
                when {
                    isPage -> pageWidth
                    isOpen -> smallWidth
                    else -> outWidth
                },
                spatial,
                label = "outWidth",
            )
        val joinedEnd = hasRinger || isLandscape
        val isBackShown by remember { derivedStateOf { page.fade.value > 0.001f } }
        val isGearShown by remember {
            derivedStateOf { (1f - outFade.value.coerceIn(0f, 1f)) * page.outAlpha > 0.001f }
        }

        if (isPage || isBackShown) HeaderChip(
            x = 0.dp,
            width = smallWidth,
            height = headerHeight,
            rowWidth = width,
            state = state,
            enabled = isPage,
            label = stringResource(R.string.volume_dialog_card_back),
            onClick = onBackClick,
            corners = { outer.toPx() to inner.toPx() },
            container = { colorScheme.secondaryContainer },
            layer = {
                alpha *= page.inAlpha
                val scale = lerp(0.7f, 1f, page.progress.value.coerceIn(0f, 1.2f))
                scaleX = scale
                scaleY = scale
            },
        ) {
            Icon(
                icon = Icon.Resource(R.drawable.ic_arrow_back, null),
                tint = colorScheme.onSecondaryContainer,
                modifier = Modifier.size(HeaderIcon),
            )
        }

        if (isLandscape && isGearShown) {
            HeaderChip(
                x = outWidth + gap,
                width = smallWidth,
                height = headerHeight,
                rowWidth = width,
                state = state,
                enabled = !isPage && !isOpen,
                label = stringResource(R.string.accessibility_volume_settings),
                onClick = onSettingsClick,
                corners = { inner.toPx() to outer.toPx() },
                container = { colorScheme.secondaryContainer },
                layer = { alpha *= (1f - outFade.value.coerceIn(0f, 1f)) * page.outAlpha },
            ) {
                Icon(
                    icon = Icon.Resource(R.drawable.ic_settings_24dp, null),
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(HeaderIcon),
                )
                if (isLocked) {
                    Icon(
                        icon = Icon.Resource(R.drawable.ic_volume_card_lock, null),
                        tint = colorScheme.onSecondaryContainer,
                        modifier =
                            Modifier.align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 7.dp)
                                .size(LockIcon),
                    )
                }
            }
        }

        val outLabel =
            when {
                isPage -> stringResource(R.string.volume_dialog_card_audio_output)
                isLocked -> stringResource(R.string.volume_dialog_card_output_locked)
                else -> stringResource(R.string.volume_dialog_card_output_description, deviceName)
            }
        HeaderChip(
            x = outX,
            width = outW,
            height = headerHeight,
            rowWidth = width,
            state = state,
            enabled = !isPage,
            label = outLabel,
            isHeading = isPage,
            onClick = {
                if (isRingerOpen) {
                    onCloseRinger()
                } else {
                    onOutputClick()
                }
            },
            corners = {
                val progress = page.clamped
                val start = lerp(outer.toPx(), inner.toPx(), progress)
                val endBase = if (joinedEnd) inner.toPx() else outer.toPx()
                start to lerp(endBase, outer.toPx(), max(ringerOpen.value.coerceIn(0f, 1f), progress))
            },
            container = {
                lerpColor(
                    colorScheme.secondaryContainer,
                    colorScheme.surface,
                    page.fade.value.coerceIn(0f, 1f),
                )
            },
            layer = {},
        ) {
            OutContent(
                deviceName = deviceName,
                deviceIcon = deviceIcon,
                isLocked = isLocked,
                fullWidth = outWidth,
                page = page,
                ringerOpen = { ringerOpen.value.coerceIn(0f, 1f) },
                nameAlpha = { (1f - outFade.value.coerceIn(0f, 1f)) * page.outAlpha },
                color = colorScheme.onSecondaryContainer,
                titleColor = colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun OutContent(
    deviceName: String,
    deviceIcon: Drawable?,
    isLocked: Boolean,
    fullWidth: Dp,
    page: VolumeDialogCardPage,
    ringerOpen: () -> Float,
    nameAlpha: () -> Float,
    color: Color,
    titleColor: Color,
) {
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            if (deviceIcon != null) {
                Icon(
                    icon = Icon.Loaded(deviceIcon, null),
                    tint = color,
                    modifier =
                        Modifier.layoutId(IconId).size(HeaderIcon).graphicsLayer {
                            alpha = page.outAlpha
                        },
                )
            }
            Text(
                text = deviceName,
                color = color,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.layoutId(NameId).graphicsLayer { alpha = nameAlpha() },
            )
            Text(
                text = stringResource(R.string.volume_dialog_card_audio_output),
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.layoutId(TitleId).graphicsLayer { alpha = page.inAlpha },
            )
            if (isLocked) {
                Icon(
                    icon = Icon.Resource(R.drawable.ic_volume_card_lock, null),
                    tint = color,
                    modifier =
                        Modifier.layoutId(LockId).size(LockIcon).graphicsLayer {
                            alpha = page.outAlpha
                        },
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val padding = ChipPadding.roundToPx()
        val iconPlaceable =
            measurables.firstOrNull { it.layoutId == IconId }?.measure(Constraints())
        val iconWidth = iconPlaceable?.width ?: 0
        val iconGap = if (iconPlaceable != null) IconTextGap.roundToPx() else 0
        val nameMax = (fullWidth.roundToPx() - padding * 2 - iconWidth - iconGap).coerceAtLeast(0)
        val namePlaceable =
            measurables.first { it.layoutId == NameId }.measure(Constraints(maxWidth = nameMax))
        val titlePadding = TitlePadding.roundToPx()
        val titlePlaceable =
            measurables
                .first { it.layoutId == TitleId }
                .measure(Constraints(maxWidth = (width - titlePadding * 2).coerceAtLeast(0)))
        val lockPlaceable =
            measurables.firstOrNull { it.layoutId == LockId }?.measure(Constraints())
        layout(width, height) {
            val group = iconWidth + iconGap + namePlaceable.width
            val iconLeft = lerp((width - group) / 2f, (width - iconWidth) / 2f, ringerOpen())
            if (iconPlaceable != null) {
                iconPlaceable.place(iconLeft.roundToInt(), (height - iconPlaceable.height) / 2)
            }
            namePlaceable.place(
                (iconLeft + iconWidth + iconGap).roundToInt(),
                (height - namePlaceable.height) / 2,
            )
            titlePlaceable.place(titlePadding, (height - titlePlaceable.height) / 2)
            if (lockPlaceable != null) {
                lockPlaceable.place(
                    width - 7.dp.roundToPx() - lockPlaceable.width,
                    5.dp.roundToPx(),
                )
            }
        }
    }
}

@Composable
private fun HeaderChip(
    x: Dp,
    width: Dp,
    height: Dp,
    rowWidth: Dp,
    state: VolumeDialogRingerChipsState,
    enabled: Boolean,
    label: String?,
    onClick: () -> Unit,
    corners: GraphicsLayerScope.() -> Pair<Float, Float>,
    container: () -> Color,
    layer: GraphicsLayerScope.() -> Unit,
    isHeading: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val left = if (state.isLeft) rowWidth - x - width else x
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.offset { IntOffset(left.roundToPx(), 0) }
                .size(width.coerceAtLeast(0.dp), height)
                .graphicsLayer {
                    alpha = state.revealAlpha(left.toPx(), width.toPx())
                    layer()
                    val (logicalStart, logicalEnd) = corners()
                    val start = if (state.isLeft) logicalEnd else logicalStart
                    val end = if (state.isLeft) logicalStart else logicalEnd
                    shape =
                        RoundedCornerShape(
                            topStart = start.coerceAtLeast(0f),
                            topEnd = end.coerceAtLeast(0f),
                            bottomEnd = end.coerceAtLeast(0f),
                            bottomStart = start.coerceAtLeast(0f),
                        )
                    clip = true
                }
                .drawBehind { drawRect(container()) }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    label?.let { contentDescription = it }
                    if (isHeading) heading()
                },
    ) {
        content()
    }
}
