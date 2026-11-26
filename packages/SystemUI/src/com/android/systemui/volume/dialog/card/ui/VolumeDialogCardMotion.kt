package com.android.systemui.volume.dialog.card.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

object VolumeDialogCardMotion {
    const val SPATIAL_STIFFNESS = 380f
    const val SPATIAL_DAMPING = 0.8f
    const val VALUE_STIFFNESS = 500f
    const val VALUE_DAMPING = 1f

    fun <T> spatial(): SpringSpec<T> =
        spring(dampingRatio = SPATIAL_DAMPING, stiffness = SPATIAL_STIFFNESS)

    fun <T> corner(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = 800f)

    fun <T> fade(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)

    fun <T> pageFade(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 700f)

    fun <T> press(): SpringSpec<T> = spring(dampingRatio = 0.7f, stiffness = 900f)

    fun <T> value(): SpringSpec<T> =
        spring(dampingRatio = VALUE_DAMPING, stiffness = VALUE_STIFFNESS)
}

internal fun Modifier.volumeDialogPillFold(state: VolumeDialogRingerChipsState): Modifier =
    layout { measurable, constraints ->
        val fold = state.pillFold
        val target = state.pillFoldHeight
        if (fold == 0f || target <= 0f || !constraints.hasBoundedHeight) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val full = constraints.maxHeight
        val height = lerp(full.toFloat(), target, fold).roundToInt().coerceIn(0, full)
        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(placeable.width, full) { placeable.place(0, (full - height) / 2) }
    }

internal fun Modifier.volumeDialogPillWiden(
    state: VolumeDialogRingerChipsState,
    rest: Dp,
    extra: Dp,
): Modifier = layout { measurable, constraints ->
    val fold = state.pillFold
    val target = state.pillFoldWidth
    if (fold == 0f || target <= 0f) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val width =
        lerp(rest.toPx(), target + extra.toPx(), fold)
            .roundToInt()
            .coerceIn(0, constraints.maxHeight)
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

internal fun ramp(x: Float, start: Float, end: Float): Float =
    ((x - start) / (end - start)).coerceIn(0f, 1f)

internal fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun VolumeDialogRingerChipsState.revealAlpha(left: Float, width: Float): Float {
    if (width <= 0f) return 0f
    val part =
        if (isLeft) {
            ramp(revealRight - left, 0f, width)
        } else {
            ramp(left + width - revealLeft, 0f, width)
        }
    return part.pow(1.6f) * ramp(cardFraction, 0.02f, 0.2f)
}

class VolumeDialogCardPage(isPage: Boolean) {
    val progress: Animatable<Float, AnimationVector1D> = Animatable(if (isPage) 1f else 0f)
    val fade: Animatable<Float, AnimationVector1D> = Animatable(if (isPage) 1f else 0f)

    val clamped: Float
        get() = progress.value.coerceIn(0f, 1f)

    val outAlpha: Float
        get() = 1f - ramp(fade.value, 0f, 0.45f)

    val inAlpha: Float
        get() = ramp(fade.value, 0.45f, 1f)
}

@Composable
fun rememberVolumeDialogCardPage(isPage: Boolean): VolumeDialogCardPage {
    val page = remember { VolumeDialogCardPage(isPage) }
    LaunchedEffect(isPage) {
        val target = if (isPage) 1f else 0f
        launch { page.fade.animateTo(target, VolumeDialogCardMotion.pageFade()) }
        page.progress.animateTo(target, VolumeDialogCardMotion.spatial())
    }
    return page
}
