package com.android.systemui.volume.dialog.card.ui

import android.animation.ValueAnimator
import android.graphics.Outline
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.android.app.tracing.coroutines.launchInTraced
import com.android.app.tracing.coroutines.launchTraced
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCardInteractor
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogVisibilityInteractor
import com.android.systemui.volume.dialog.sliders.dagger.VolumeDialogSliderComponentCache
import com.android.systemui.volume.dialog.sliders.domain.interactor.VolumeDialogSlidersInteractor
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderStateModel
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import com.android.systemui.volume.dialog.ui.binder.ViewBinder
import com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel
import com.android.systemui.volume.dialog.utils.isVolumeDialogOnLeft
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

private const val MIN_VISIBLE_CHANGE = 0.002f

@OptIn(ExperimentalCoroutinesApi::class)
@VolumeDialogScope
class VolumeDialogThinBarViewBinder
@Inject
constructor(
    private val cardInteractor: VolumeDialogCardInteractor,
    private val slidersInteractor: VolumeDialogSlidersInteractor,
    private val visibilityInteractor: VolumeDialogVisibilityInteractor,
    private val dialogViewModel: VolumeDialogViewModel,
    private val sliderComponentCache: VolumeDialogSliderComponentCache,
    private val chipsState: VolumeDialogRingerChipsState,
) : ViewBinder {

    override fun CoroutineScope.bind(view: View) {
        val bar: VolumeDialogThinBarView = view.findViewById(R.id.volume_dialog_thin_bar) ?: return
        val pillBackground: View = view.requireViewById(R.id.volume_dialog_background)
        val mainSlider: View = view.requireViewById(R.id.volume_dialog_main_slider_container)
        val topSection: View = view.requireViewById(R.id.volume_dialog_top_section_container)
        val chips: View = view.requireViewById(R.id.volume_dialog_ringer_chips)
        val bottomSection: View =
            view.requireViewById(R.id.volume_dialog_bottom_section_container)
        val floatingSliders: View =
            view.requireViewById(R.id.volume_dialog_floating_sliders_container)
        val above: List<View> = listOf(topSection, chips)
        val details: List<View> = above + bottomSection + floatingSliders
        val content: List<View> = details + mainSlider
        val parts: List<View> = content + pillBackground
        val res = view.resources
        val isOnLeft = view.context.isVolumeDialogOnLeft()
        val trackWidth = res.getDimension(R.dimen.volume_dialog_thin_bar_track_width)
        val surfaceInsetX = res.getDimension(R.dimen.volume_dialog_thin_bar_surface_inset_horizontal)
        val surfaceInsetY = res.getDimension(R.dimen.volume_dialog_thin_bar_surface_inset_vertical)
        val surfaceRadius = res.getDimension(R.dimen.volume_dialog_background_corner_radius)
        val barBounds = RectF()
        val trackBounds = RectF()
        val currentBounds = RectF()
        val thinBounds = RectF()
        val pillBounds = RectF()
        val surface = RectF()
        var surfaceCorner = surfaceRadius
        var surfaceFraction = 0f

        fun View.boundsIn(root: View, out: RectF) {
            var x = left.toFloat()
            var y = top.toFloat()
            var parentView = parent as? View
            while (parentView != null && parentView !== root) {
                x += parentView.left
                y += parentView.top
                parentView = parentView.parent as? View
            }
            out.set(x, y, x + width, y + height)
        }

        pillBackground.outlineProvider =
            object : ViewOutlineProvider() {
                override fun getOutline(target: View, outline: Outline) {
                    outline.setRoundRect(
                        surface.left.roundToInt(),
                        surface.top.roundToInt(),
                        surface.right.roundToInt(),
                        surface.bottom.roundToInt(),
                        surfaceCorner,
                    )
                }
            }
        pillBackground.clipToOutline = true

        fun updateSurface(fraction: Float) {
            surfaceFraction = fraction
            bar.thinAt(thinBounds)
            bar.boundsIn(view, barBounds)
            pillBackground.boundsIn(view, pillBounds)
            val dx = barBounds.left - pillBounds.left
            val dy = barBounds.top - pillBounds.top
            surface.set(
                lerp(thinBounds.left + dx - surfaceInsetX, 0f, fraction),
                lerp(thinBounds.top + dy - surfaceInsetY, 0f, fraction),
                lerp(thinBounds.right + dx + surfaceInsetX, pillBounds.width(), fraction),
                lerp(thinBounds.bottom + dy + surfaceInsetY, pillBounds.height(), fraction),
            )
            surfaceCorner =
                minOf(surface.width() / 2f, surface.height() / 2f, surfaceRadius)
                    .coerceAtLeast(0f)
            pillBackground.invalidateOutline()
        }

        fun apply(fraction: Float) {
            bar.boundsIn(view, barBounds)
            mainSlider.boundsIn(view, trackBounds)
            val inset = ((trackBounds.width() - trackWidth) / 2f).coerceAtLeast(0f)
            trackBounds.inset(inset, 0f)
            trackBounds.offset(-barBounds.left, -barBounds.top)
            bar.setTarget(trackBounds)
            bar.progress = fraction
            bar.trackAt(currentBounds)
            val shown = fraction.coerceIn(0f, 1f)
            val grow = lerp(0.5f, 1f, shown)
            val detailAlpha = ramp(shown, 0.35f, 1f)
            above.forEach {
                if (it === chips) {
                    val frame = chipsState.frame
                    it.pivotX = frame.center.x - chipsState.hostOrigin.x
                    it.pivotY = frame.bottom - chipsState.hostOrigin.y
                } else {
                    it.pivotX = it.width / 2f
                    it.pivotY = it.height.toFloat()
                }
                it.scaleX = grow
                it.scaleY = grow
                it.translationY = currentBounds.top - trackBounds.top
                it.alpha = detailAlpha
            }
            bottomSection.pivotX = bottomSection.width / 2f
            bottomSection.pivotY = 0f
            bottomSection.scaleX = grow
            bottomSection.scaleY = grow
            bottomSection.translationY = currentBounds.bottom - trackBounds.bottom
            bottomSection.alpha = detailAlpha
            floatingSliders.translationX =
                if (isOnLeft) {
                    currentBounds.right - trackBounds.right
                } else {
                    currentBounds.left - trackBounds.left
                }
            floatingSliders.alpha = detailAlpha
            mainSlider.alpha = ((bar.morphAt() - 0.85f) / 0.15f).coerceIn(0f, 1f)
            updateSurface(fraction)
            pillBackground.alpha = ramp(shown, 0.05f, 0.45f)
        }

        fun settle(fraction: Float) {
            val isPill = fraction >= 0.5f
            apply(if (isPill) 1f else 0f)
            details.forEach {
                it.scaleX = 1f
                it.scaleY = 1f
                it.translationX = 0f
                it.translationY = 0f
            }
            bar.visibility = if (isPill) View.INVISIBLE else View.VISIBLE
            parts.forEach { it.visibility = if (isPill) View.VISIBLE else View.INVISIBLE }
        }

        val spring =
            SpringAnimation(FloatValueHolder(0f))
                .setSpring(
                    SpringForce()
                        .setStiffness(VolumeDialogCardMotion.SPATIAL_STIFFNESS)
                        .setDampingRatio(VolumeDialogCardMotion.SPATIAL_DAMPING)
                )
                .setMinimumVisibleChange(MIN_VISIBLE_CHANGE)
                .addUpdateListener { _, value, _ -> apply(value) }
                .addEndListener { _, canceled, value, _ -> if (!canceled) settle(value) }

        bar.setOnClickListener {
            visibilityInteractor.resetDismissTimeout()
            cardInteractor.setPill(true)
        }
        val levelSpring =
            SpringAnimation(FloatValueHolder(0f))
                .setSpring(
                    SpringForce()
                        .setStiffness(VolumeDialogCardMotion.VALUE_STIFFNESS)
                        .setDampingRatio(VolumeDialogCardMotion.VALUE_DAMPING)
                )
                .setMinimumVisibleChange(MIN_VISIBLE_CHANGE)
                .addUpdateListener { _, value, _ -> bar.level = value }
        var sliderViewModel: VolumeDialogSliderViewModel? = null
        var sliderState: VolumeDialogSliderStateModel? = null
        slidersInteractor.compactSliders
            .map { it.slider }
            .distinctUntilChanged()
            .flatMapLatest { type ->
                val viewModel = sliderComponentCache.get(type).sliderViewModel()
                sliderViewModel = viewModel
                viewModel.state
            }
            .onEach { state ->
                sliderState = state
                val range = state.valueRange
                val span = range.endInclusive - range.start
                val level = if (span > 0f) (state.value - range.start) / span else 0f
                if (view.alpha == 0f || !ValueAnimator.areAnimatorsEnabled()) {
                    levelSpring.cancel()
                    levelSpring.setStartValue(level)
                    bar.level = level
                } else {
                    levelSpring.animateToFinalPosition(level)
                }
            }
            .launchInTraced("VDTBVB#sliderState", this)
        val touchSlop = ViewConfiguration.get(view.context).scaledTouchSlop
        var downY = 0f
        var startY = 0f
        var startValue = 0f
        var isDragging = false
        bar.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    isDragging = false
                    visibilityInteractor.resetDismissTimeout()
                }
                MotionEvent.ACTION_MOVE -> {
                    val state = sliderState
                    if (!isDragging && state != null && !state.isDisabled &&
                        abs(event.rawY - downY) > touchSlop
                    ) {
                        isDragging = true
                        startY = event.rawY
                        startValue = state.value
                        touched.parent?.requestDisallowInterceptTouchEvent(true)
                        cardInteractor.setPill(true)
                    }
                    if (isDragging && state != null) {
                        val range = state.valueRange
                        val track = mainSlider.height.toFloat().coerceAtLeast(1f)
                        val span = range.endInclusive - range.start
                        val value =
                            (startValue + (startY - event.rawY) / track * span)
                                .coerceIn(range.start, range.endInclusive)
                        sliderViewModel?.setStreamVolume(value, true)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) touched.performClick()
                    isDragging = false
                }
                MotionEvent.ACTION_CANCEL -> isDragging = false
            }
            true
        }
        launchTraced("VDTBVB#addTouchableBounds") { dialogViewModel.addTouchableBounds(bar) }

        cardInteractor.isPill
            .onEach { isPill ->
                val target = if (isPill) 1f else 0f
                if (view.alpha == 0f || !ValueAnimator.areAnimatorsEnabled()) {
                    spring.cancel()
                    spring.setStartValue(target)
                    settle(target)
                } else {
                    bar.visibility = View.VISIBLE
                    parts.forEach { it.visibility = View.VISIBLE }
                    spring.animateToFinalPosition(target)
                }
            }
            .launchInTraced("VDTBVB#isPill", this)

        val surfaceListener =
            View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                updateSurface(surfaceFraction)
            }
        pillBackground.addOnLayoutChangeListener(surfaceListener)
        bar.addOnLayoutChangeListener(surfaceListener)

        launchTraced("VDTBVB#spring") {
            try {
                awaitCancellation()
            } finally {
                pillBackground.removeOnLayoutChangeListener(surfaceListener)
                bar.removeOnLayoutChangeListener(surfaceListener)
                spring.cancel()
                levelSpring.cancel()
            }
        }
    }
}
