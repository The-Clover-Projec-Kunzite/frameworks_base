package com.android.systemui.volume.dialog.card.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.systemui.res.R
import kotlin.math.max
import kotlin.math.roundToInt

private val PlayerCorner = 16.dp
private val RowShift = 18.dp
private val PageRowShift = 10.dp
private val PlayerShift = 8.dp
private val DevicesShift = 14.dp
private val ColumnPageShift = 24.dp
private val PanelShift = 16.dp
private val PanelGap = 8.dp
private val ActionGap = 9.dp
private val TrackHeight = 40.dp
private val ColumnsMaxHeight = 212.dp
private val ColumnsMinHeight = 120.dp
private const val TogglesId = "toggles"
private const val PlayerId = "player"
private const val DevicesId = "devices"
private const val PanelId = "panel"

private fun rowIn(fraction: Float, index: Int): Float =
    ramp(fraction, 0.12f + 0.06f * index, 0.55f + 0.06f * index)

@Composable
fun VolumeDialogCardBody(
    isPage: Boolean,
    streams: List<Int>,
    sharedStream: Int,
    hasToggles: Boolean,
    viewportHeight: Dp,
    state: VolumeDialogRingerChipsState,
    row: @Composable (stream: Int) -> Unit,
    column: @Composable (stream: Int) -> Unit,
    toggles: @Composable (itemLayer: VolumeDialogCardTogglesLayer) -> Unit,
    player: @Composable () -> Unit,
    devices: @Composable () -> Unit,
) {
    val page = rememberVolumeDialogCardPage(isPage)
    val isPageShown by remember {
        derivedStateOf { page.progress.value > 0.001f || page.fade.value > 0.001f }
    }
    val showPage = isPage || isPageShown
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val usableHeight =
        if (viewportHeight == Dp.Infinity) {
            val windowHeight = configuration.screenHeightDp.dp
            val headerHeight = dimensionResource(R.dimen.volume_dialog_card_header_height)
            val padding = dimensionResource(R.dimen.volume_dialog_card_padding)
            val bottomMargin = dimensionResource(R.dimen.volume_dialog_card_bottom_margin)
            (windowHeight - headerHeight - padding * 2 - bottomMargin).coerceAtLeast(0.dp)
        } else {
            viewportHeight
        }
    val allStreams = if (sharedStream in streams) streams else streams + sharedStream
    val playerBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    if (isLandscape) {
        LandscapeBody(
            page = page,
            showPage = showPage,
            streams = streams,
            allStreams = allStreams,
            sharedStream = sharedStream,
            hasToggles = hasToggles,
            usableHeight = usableHeight,
            state = state,
            playerBackground = playerBackground,
            column = column,
            toggles = toggles,
            player = player,
            devices = devices,
        )
    } else {
        PortraitBody(
            page = page,
            isPage = isPage,
            showPage = showPage,
            streams = streams,
            allStreams = allStreams,
            sharedStream = sharedStream,
            hasToggles = hasToggles,
            usableHeight = usableHeight,
            state = state,
            playerBackground = playerBackground,
            row = row,
            toggles = toggles,
            player = player,
            devices = devices,
        )
    }
}

@Composable
private fun PortraitBody(
    page: VolumeDialogCardPage,
    isPage: Boolean,
    showPage: Boolean,
    streams: List<Int>,
    allStreams: List<Int>,
    sharedStream: Int,
    hasToggles: Boolean,
    usableHeight: Dp,
    state: VolumeDialogRingerChipsState,
    playerBackground: Color,
    row: @Composable (stream: Int) -> Unit,
    toggles: @Composable (itemLayer: VolumeDialogCardTogglesLayer) -> Unit,
    player: @Composable () -> Unit,
    devices: @Composable () -> Unit,
) {
    val pageScroll = rememberScrollState()
    LaunchedEffect(showPage) {
        if (!showPage) pageScroll.scrollTo(0)
    }
    val spacing = dimensionResource(R.dimen.volume_dialog_card_section_spacing)
    val slidersHeight = dimensionResource(R.dimen.volume_dialog_card_sliders_height)
    val togglesHeight = dimensionResource(R.dimen.volume_dialog_card_toggles_height)
    val side = if (state.isLeft) -1f else 1f

    Layout(
        modifier =
            if (showPage) {
                Modifier.heightIn(max = usableHeight).verticalScroll(pageScroll, enabled = isPage)
            } else {
                Modifier
            },
        content = {
            allStreams.forEach { stream ->
                key(stream) { Box(Modifier.layoutId(stream)) { row(stream) } }
            }
            if (hasToggles) {
                val togglesIndex = streams.size
                Box(Modifier.layoutId(TogglesId)) {
                    toggles { rowWidth ->
                        val enter = rowIn(state.cardFraction, togglesIndex)
                        alpha = state.revealAlpha(0f, rowWidth) * enter
                        translationX = side * RowShift.toPx() * (1f - enter)
                    }
                }
            }
            if (showPage) {
                Box(
                    Modifier.layoutId(PlayerId)
                        .clip(RoundedCornerShape(PlayerCorner))
                        .background(playerBackground)
                ) {
                    player()
                }
                Box(Modifier.layoutId(DevicesId)) { devices() }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = spacing.roundToPx()
        val free = Constraints.fixedWidth(width)
        val rows = allStreams.associateWith { stream ->
            measurables.first { it.layoutId == stream }.measure(free)
        }
        val togglesPlaceable =
            measurables
                .firstOrNull { it.layoutId == TogglesId }
                ?.measure(Constraints.fixed(width, togglesHeight.roundToPx()))
        val playerPlaceable = measurables.firstOrNull { it.layoutId == PlayerId }?.measure(free)

        val mainTops = HashMap<Int, Int>()
        var y = gap
        streams.forEach { stream ->
            mainTops[stream] = y
            y += rows.getValue(stream).height
        }
        val slidersBottom = gap + slidersHeight.roundToPx()
        val sharedHeight = rows[sharedStream]?.height ?: 0
        val playerHeight = playerPlaceable?.height ?: 0
        val pageSliderTop = gap + playerHeight + gap
        val devicesTop = pageSliderTop + sharedHeight + gap
        val devicesPlaceable =
            measurables
                .firstOrNull { it.layoutId == DevicesId }
                ?.measure(
                    free.copy(
                        maxHeight =
                            (slidersBottom - devicesTop).coerceAtLeast(
                                VolumeDialogOutputDeviceMinRowHeight.roundToPx()
                            )
                    )
                )
        val pageBottom =
            if (playerPlaceable == null) {
                slidersBottom
            } else {
                max(slidersBottom, devicesTop + (devicesPlaceable?.height ?: 0))
            }
        val progress = page.progress.value
        val contentBottom = lerp(slidersBottom.toFloat(), pageBottom.toFloat(), progress).roundToInt()
        val togglesTop = contentBottom + gap
        val height =
            if (togglesPlaceable != null) togglesTop + togglesPlaceable.height else contentBottom

        layout(width, height.coerceAtLeast(0)) {
            val clamped = page.clamped
            val inAlpha = page.inAlpha
            val restAlpha = page.outAlpha * (1f - ramp(progress, 0f, 0.3f))
            val rowShift = side * RowShift.toPx()
            val restShift = PageRowShift.toPx() * clamped
            val fullWidth = width.toFloat()
            val track = TrackHeight.toPx()
            val sharedTop = mainTops[sharedStream] ?: gap

            state.trackAnchors =
                streams.associateWith { stream ->
                    val top = mainTops.getValue(stream) + (rows.getValue(stream).height - track) / 2f
                    Rect(0f, top, fullWidth, top + track)
                }
            state.togglesOrigin = Offset(0f, togglesTop.toFloat())

            if (playerPlaceable != null && inAlpha > 0.001f) {
                playerPlaceable.placeWithLayer(0, gap) {
                    alpha =
                        inAlpha * ramp(progress, 0.75f, 1f) * state.revealAlpha(0f, fullWidth)
                    translationY = -PlayerShift.toPx() * (1f - clamped)
                }
            }
            if (devicesPlaceable != null && inAlpha > 0.001f) {
                devicesPlaceable.placeWithLayer(0, devicesTop) {
                    alpha = inAlpha * state.revealAlpha(0f, fullWidth)
                    translationY = DevicesShift.toPx() * (1f - clamped)
                }
            }
            togglesPlaceable?.place(0, togglesTop)
            streams.forEachIndexed { index, stream ->
                if (stream == sharedStream || restAlpha <= 0.001f) return@forEachIndexed
                rows.getValue(stream).placeWithLayer(0, mainTops.getValue(stream)) {
                    val enter = rowIn(state.cardFraction, index)
                    alpha = state.revealAlpha(0f, fullWidth) * enter * restAlpha
                    translationX = rowShift * (1f - enter)
                    translationY = restShift
                }
            }
            rows[sharedStream]?.let { shared ->
                val index = streams.indexOf(sharedStream)
                if (index < 0 && inAlpha <= 0.001f) return@let
                val top = lerp(sharedTop.toFloat(), pageSliderTop.toFloat(), progress)
                shared.placeWithLayer(0, top.roundToInt()) {
                    val reveal = state.revealAlpha(0f, fullWidth)
                    if (index < 0) {
                        alpha = reveal * inAlpha
                    } else {
                        val enter = rowIn(state.cardFraction, index)
                        alpha = reveal * enter
                        translationX = rowShift * (1f - enter)
                    }
                }
            }
        }
    }
}

@Composable
private fun LandscapeBody(
    page: VolumeDialogCardPage,
    showPage: Boolean,
    streams: List<Int>,
    allStreams: List<Int>,
    sharedStream: Int,
    hasToggles: Boolean,
    usableHeight: Dp,
    state: VolumeDialogRingerChipsState,
    playerBackground: Color,
    column: @Composable (stream: Int) -> Unit,
    toggles: @Composable (itemLayer: VolumeDialogCardTogglesLayer) -> Unit,
    player: @Composable () -> Unit,
    devices: @Composable () -> Unit,
) {
    val spacing = dimensionResource(R.dimen.volume_dialog_card_section_spacing)
    val togglesHeight = dimensionResource(R.dimen.volume_dialog_card_toggles_height)
    val actionWidth = dimensionResource(R.dimen.volume_dialog_card_action_width)
    val isLeft = state.isLeft
    val side = if (isLeft) -1f else 1f

    Layout(
        content = {
            allStreams.forEach { stream ->
                key(stream) { Box(Modifier.layoutId(stream)) { column(stream) } }
            }
            if (hasToggles) {
                Box(Modifier.layoutId(TogglesId)) {
                    toggles { rowWidth ->
                        val togglesLeft =
                            if (isLeft) actionWidth.roundToPx() + ActionGap.roundToPx() else 0
                        alpha = state.revealAlpha(togglesLeft.toFloat(), rowWidth)
                    }
                }
            }
            if (showPage) {
                Box(Modifier.layoutId(PanelId)) {
                    OutputPanel(playerBackground = playerBackground, player = player, devices = devices)
                }
            }
        }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = spacing.roundToPx()
        val columnWidth = VolumeDialogCardColumnWidth.roundToPx()
        val togglesH = if (hasToggles) togglesHeight.roundToPx() else 0
        val columnsHeight =
            (usableHeight.roundToPx() - gap * 2 - togglesH).coerceIn(
                ColumnsMinHeight.roundToPx(),
                ColumnsMaxHeight.roundToPx(),
            )
        val columns = allStreams.associateWith { stream ->
            measurables
                .first { it.layoutId == stream }
                .measure(Constraints.fixed(columnWidth, columnsHeight))
        }
        val togglesWidth =
            (width - actionWidth.roundToPx() - ActionGap.roundToPx()).coerceAtLeast(0)
        val togglesPlaceable =
            measurables
                .firstOrNull { it.layoutId == TogglesId }
                ?.measure(Constraints.fixed(togglesWidth, togglesHeight.roundToPx()))
        val panelWidth = (width - columnWidth - PanelGap.roundToPx()).coerceAtLeast(0)
        val panelPlaceable =
            measurables
                .firstOrNull { it.layoutId == PanelId }
                ?.measure(Constraints.fixed(panelWidth, columnsHeight))
        val height = gap + columnsHeight + gap + togglesH

        layout(width, height) {
            val progress = page.progress.value
            val clamped = page.clamped
            val outAlpha = page.outAlpha
            val inAlpha = page.inAlpha
            val togglesTop = gap + columnsHeight + gap
            val trackWidth = VolumeDialogCardColumnTrackWidth.toPx()
            val labelSpace = VolumeDialogCardColumnLabelSpace.toPx()

            val anchors = HashMap<Int, Rect>()
            allStreams.forEachIndexed { index, stream ->
                val x = if (isLeft) index * columnWidth else width - (index + 1) * columnWidth
                val left = x + (columnWidth - trackWidth) / 2f
                anchors[stream] =
                    Rect(left, gap.toFloat(), left + trackWidth, gap + columnsHeight - labelSpace)
                val isShared = stream == sharedStream
                val isListed = stream in streams
                if (!isShared && outAlpha <= 0.001f) return@forEachIndexed
                if (!isListed && inAlpha <= 0.001f) return@forEachIndexed
                columns.getValue(stream).placeWithLayer(x, gap) {
                    val fraction = state.cardFraction
                    val shown =
                        if (stream == state.pillStream) {
                            ramp(fraction, 0.55f, 0.9f)
                        } else {
                            state.revealAlpha(x.toFloat(), columnWidth.toFloat())
                        }
                    when {
                        !isListed -> alpha = shown * inAlpha
                        isShared -> alpha = shown
                        else -> {
                            alpha = shown * outAlpha
                            translationX = -side * ColumnPageShift.toPx() * progress
                        }
                    }
                }
            }
            val togglesX = if (isLeft) width - togglesWidth else 0
            state.trackAnchors = anchors
            state.togglesOrigin = Offset(togglesX.toFloat(), togglesTop.toFloat())

            if (panelPlaceable != null && inAlpha > 0.001f) {
                val panelX = if (isLeft) width - panelWidth else 0
                panelPlaceable.placeWithLayer(panelX, gap) {
                    alpha = inAlpha * state.revealAlpha(panelX.toFloat(), panelWidth.toFloat())
                    translationX = side * PanelShift.toPx() * (1f - clamped)
                }
            }
            togglesPlaceable?.place(togglesX, togglesTop)
        }
    }
}

@Composable
private fun OutputPanel(
    playerBackground: Color,
    player: @Composable () -> Unit,
    devices: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box(
                Modifier.layoutId(PlayerId)
                    .clip(RoundedCornerShape(PlayerCorner))
                    .background(playerBackground)
            ) {
                player()
            }
            Box(Modifier.layoutId(DevicesId)) { devices() }
        }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val gap = PanelGap.roundToPx()
        val playerPlaceable =
            measurables
                .first { it.layoutId == PlayerId }
                .measure(Constraints(minWidth = width, maxWidth = width, maxHeight = height))
        val devicesTop = playerPlaceable.height + gap
        val devicesPlaceable =
            measurables
                .first { it.layoutId == DevicesId }
                .measure(
                    Constraints(
                        minWidth = width,
                        maxWidth = width,
                        maxHeight = (height - devicesTop).coerceAtLeast(0),
                    )
                )
        layout(width, height) {
            playerPlaceable.place(0, 0)
            devicesPlaceable.place(0, devicesTop)
        }
    }
}
