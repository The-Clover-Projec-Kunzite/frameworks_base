package com.android.systemui.volume.dialog.card.ui

import android.animation.ValueAnimator
import android.graphics.Outline
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageButton
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.android.app.tracing.coroutines.launchInTraced
import com.android.app.tracing.coroutines.launchTraced
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCardInteractor
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.sliders.domain.interactor.VolumeDialogSlidersInteractor
import com.android.systemui.volume.dialog.ui.binder.ViewBinder
import com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel
import com.android.systemui.volume.dialog.utils.isVolumeDialogOnLeft
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

private const val MIN_VISIBLE_CHANGE = 0.002f
private const val SHOWN_THRESHOLD = 0.001f
private const val GEAR_DELAY_MILLIS = 60L

@VolumeDialogScope
class VolumeDialogCardViewBinder
@Inject
constructor(
    private val cardInteractor: VolumeDialogCardInteractor,
    private val dialogViewModel: VolumeDialogViewModel,
    private val chipsState: VolumeDialogRingerChipsState,
    private val slidersInteractor: VolumeDialogSlidersInteractor,
) : ViewBinder {

    override fun CoroutineScope.bind(view: View) {
        val card: View = view.findViewById(R.id.volume_dialog_card) ?: return
        val views = CardViews(view, card, chipsState) { cardInteractor.isPill.value }
        var fraction = 0f
        val spring =
            SpringAnimation(FloatValueHolder(0f))
                .setSpring(
                    SpringForce()
                        .setStiffness(VolumeDialogCardMotion.SPATIAL_STIFFNESS)
                        .setDampingRatio(VolumeDialogCardMotion.SPATIAL_DAMPING)
                )
                .setMinimumVisibleChange(MIN_VISIBLE_CHANGE)
                .addUpdateListener { _, value, _ ->
                    fraction = value
                    views.apply(value)
                }
                .addEndListener { _, canceled, value, _ ->
                    if (!canceled) views.settle(value)
                }
        val gearSpring =
            SpringAnimation(FloatValueHolder(0f))
                .setSpring(
                    SpringForce()
                        .setStiffness(VolumeDialogCardMotion.SPATIAL_STIFFNESS)
                        .setDampingRatio(VolumeDialogCardMotion.SPATIAL_DAMPING)
                )
                .setMinimumVisibleChange(MIN_VISIBLE_CHANGE)
                .addUpdateListener { _, value, _ -> views.applyGear(value) }
        views.apply(0f)
        views.settle(0f)
        views.applyGear(0f)

        val dialog = view.findViewTreeOnBackPressedDispatcherOwner() as? ComponentDialog
        val backCallback =
            object : OnBackPressedCallback(false) {
                override fun handleOnBackPressed() {
                    if (cardInteractor.isOutputPage.value) {
                        cardInteractor.setOutputPage(false)
                    } else {
                        cardInteractor.setExpanded(false)
                    }
                }
            }
        dialog?.onBackPressedDispatcher?.addCallback(backCallback)

        slidersInteractor.compactSliders
            .map { it.slider.audioStream }
            .distinctUntilChanged()
            .onEach { chipsState.pillStream = it }
            .launchInTraced("VDCVB#pillStream", this)

        var touchJob: Job? = null
        var gearJob: Job? = null
        cardInteractor.isExpanded
            .onEach { expanded ->
                touchJob?.cancel()
                touchJob = null
                gearJob?.cancel()
                gearJob = null
                backCallback.isEnabled = expanded
                if (expanded) {
                    dialog?.window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
                } else {
                    dialog?.window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
                }
                val target = if (expanded) 1f else 0f
                if (expanded) {
                    views.showAll()
                    touchJob =
                        launchTraced("VDCVB#addTouchableBounds") {
                            dialogViewModel.addTouchableBounds(views.card, views.actions)
                        }
                }
                val snap =
                    (!ValueAnimator.areAnimatorsEnabled() && view.alpha != 0f) ||
                        (!expanded && view.alpha == 0f)
                if (snap) {
                    if (!expanded && view.alpha != 0f) views.showAll()
                    spring.cancel()
                    spring.setStartValue(target)
                    fraction = target
                    views.apply(target)
                    views.settle(target)
                    gearSpring.cancel()
                    gearSpring.setStartValue(target)
                    views.applyGear(target)
                } else if (expanded) {
                    spring.animateToFinalPosition(1f)
                    gearJob =
                        launchTraced("VDCVB#gear") {
                            delay(GEAR_DELAY_MILLIS)
                            gearSpring.animateToFinalPosition(1f)
                        }
                } else {
                    views.showAll()
                    spring.animateToFinalPosition(0f)
                    gearSpring.animateToFinalPosition(0f)
                }
            }
            .launchInTraced("VDCVB#isExpanded", this)

        dialogViewModel.isLandscape
            .onEach { views.applyOrientation(it) }
            .launchInTraced("VDCVB#orientation", this)

        val layoutListener =
            View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                if (fraction > SHOWN_THRESHOLD) views.apply(fraction)
            }
        card.addOnLayoutChangeListener(layoutListener)

        launchTraced("VDCVB#spring") {
            try {
                awaitCancellation()
            } finally {
                card.removeOnLayoutChangeListener(layoutListener)
                spring.cancel()
                gearSpring.cancel()
                backCallback.remove()
            }
        }
    }

    private class CardViews(
        private val root: View,
        val card: View,
        private val chipsState: VolumeDialogRingerChipsState,
        private val isPill: () -> Boolean,
    ) {
        val actions: View = root.requireViewById(R.id.volume_dialog_card_actions)
        private val header: View = root.requireViewById(R.id.volume_dialog_card_header)
        private val body: View = root.requireViewById(R.id.volume_dialog_card_body)
        private val background: VolumeDialogCardBackgroundView =
            root.requireViewById(R.id.volume_dialog_card_background)
        private val pillBackground: View = root.requireViewById(R.id.volume_dialog_background)
        private val mainSlider: View = root.requireViewById(R.id.volume_dialog_main_slider_container)
        private val mainSliderContent: ViewGroup? =
            mainSlider.findViewById(R.id.volume_dialog_slider)
        private val floatingSliders: View =
            root.requireViewById(R.id.volume_dialog_floating_sliders_container)
        private val captions: View? = root.findViewById(R.id.odi_captions_icon)
        private val button: ImageButton = root.requireViewById(R.id.volume_dialog_settings)
        private val slot: View = root.requireViewById(R.id.volume_dialog_card_collapse)
        private val gear: View =
            root.requireViewById<View>(R.id.volume_dialog_card_settings).parent as View
        private val glyph =
            VolumeDialogCardGlyphDrawable(
                root.context.getDrawable(R.drawable.ic_volume_unfold_more)!!.mutate(),
                root.context.getDrawable(R.drawable.ic_volume_unfold_less)!!.mutate(),
            )

        private val isOnLeft = root.context.isVolumeDialogOnLeft()
        private var isLandscape = false
        private val from = RectF()
        private val to = RectF()
        private val shape = RectF()
        private val reveal = RectF()
        private val part = RectF()
        private val origin = RectF()
        private val cornerRadius =
            root.resources.getDimension(R.dimen.volume_dialog_background_corner_radius)
        private var cardRadius = root.resources.getDimension(R.dimen.volume_dialog_card_corner_radius)
        private var revealRadius = cornerRadius
        private val buttonInset =
            root.resources.getDimension(R.dimen.volume_dialog_pill_button_inset)
        private val actionInner =
            root.resources.getDimension(R.dimen.volume_dialog_card_actions_inner_radius)
        private val actionCorner =
            root.resources.getDimension(R.dimen.volume_dialog_card_actions_corner_radius)
        private val pillButtonColor =
            root.context.getColor(com.android.internal.R.color.materialColorSurface)
        private var slotColor = pillButtonColor
        private val captionBounds = RectF()
        private val buttonRadii = FloatArray(8)

        init {
            root.requireViewById<View>(R.id.volume_dialog_bottom_section_container).translationZ =
                1f
            if (isOnLeft) {
                root
                    .requireViewById<View>(R.id.volume_dialog_card_settings)
                    .setBackgroundResource(R.drawable.volume_dialog_card_action_end_background)
            }
            actions.alpha = 1f
            card.outlineProvider =
                object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(
                            reveal.left.roundToInt(),
                            reveal.top.roundToInt(),
                            reveal.right.roundToInt(),
                            reveal.bottom.roundToInt(),
                            revealRadius,
                        )
                    }
                }
        }

        fun applyOrientation(isLandscape: Boolean) {
            this.isLandscape = isLandscape
            val res = root.resources
            cardRadius = res.getDimension(R.dimen.volume_dialog_card_corner_radius)
            val padding = res.getDimensionPixelSize(R.dimen.volume_dialog_card_padding)
            card.layoutParams =
                (card.layoutParams as ConstraintLayout.LayoutParams).apply {
                    bottomMargin = res.getDimensionPixelSize(R.dimen.volume_dialog_card_bottom_margin)
                    horizontalBias =
                        when {
                            !isLandscape -> 0.5f
                            isOnLeft -> 0f
                            else -> 1f
                        }
                    verticalBias = if (isLandscape) 1f else 0.5f
                }
            actions.layoutParams =
                (actions.layoutParams as ConstraintLayout.LayoutParams).apply {
                    if (isLandscape) {
                        topToBottom = ConstraintLayout.LayoutParams.UNSET
                        bottomToBottom = card.id
                        topMargin = 0
                        bottomMargin = padding
                        marginEnd = padding
                    } else {
                        bottomToBottom = ConstraintLayout.LayoutParams.UNSET
                        topToBottom = card.id
                        topMargin = res.getDimensionPixelSize(R.dimen.volume_dialog_card_actions_margin)
                        bottomMargin = 0
                        marginEnd = 0
                    }
                }
            gear.visibility = if (isLandscape) View.GONE else View.VISIBLE
            slot.layoutParams =
                slot.layoutParams.apply {
                    height =
                        res.getDimensionPixelSize(
                            if (isLandscape) {
                                R.dimen.volume_dialog_card_toggles_height
                            } else {
                                R.dimen.volume_dialog_card_action_height
                            }
                        )
                }
            slot.setBackgroundResource(
                when {
                    isLandscape -> R.drawable.volume_dialog_card_action_round_background
                    isOnLeft -> R.drawable.volume_dialog_card_action_start_background
                    else -> R.drawable.volume_dialog_card_action_end_background
                }
            )
            slotColor =
                root.context.getColor(
                    if (isLandscape) {
                        com.android.internal.R.color.materialColorSurfaceContainer
                    } else {
                        com.android.internal.R.color.materialColorSurface
                    }
                )
            header.layoutParams =
                (header.layoutParams as ViewGroup.MarginLayoutParams).apply {
                    marginEnd = res.getDimensionPixelSize(R.dimen.volume_dialog_card_header_end_margin)
                }
        }

        fun showAll() {
            card.visibility = View.VISIBLE
            actions.visibility = View.VISIBLE
            showPillSliders()
        }

        private fun showPillSliders() {
            if (!isPill()) return
            mainSlider.visibility = View.VISIBLE
            floatingSliders.visibility = View.VISIBLE
        }

        fun apply(fraction: Float) {
            val shown = fraction.coerceIn(0f, 1f)

            pillBackground.boundsInRoot(from)
            card.boundsInRoot(to)
            shape.set(
                lerp(from.left, to.left, fraction),
                lerp(from.top, to.top, fraction),
                lerp(from.right, to.right, fraction),
                lerp(from.bottom, to.bottom, fraction),
            )
            val originX = background.left.toFloat()
            val originY = background.top.toFloat()
            revealRadius =
                minOf(
                    shape.width() / 2f,
                    shape.height() / 2f,
                    lerp(cornerRadius, cardRadius, shown),
                ).coerceAtLeast(0f)
            background.setShapeBounds(
                shape.left - originX,
                shape.top - originY,
                shape.right - originX,
                shape.bottom - originY,
                revealRadius,
            )
            val isMorphing = fraction > SHOWN_THRESHOLD
            val shift =
                when {
                    !isMorphing -> 0f
                    isOnLeft -> shape.left - to.left
                    else -> shape.right - to.right
                }
            card.translationX = shift
            reveal.set(
                shape.left - to.left - shift,
                shape.top - to.top,
                shape.right - to.left - shift,
                shape.bottom - to.top,
            )
            card.clipToOutline = isMorphing && shown < 1f
            card.invalidateOutline()
            val clipContent = !isMorphing || fraction == 1f
            (card as? ViewGroup)?.clipToPadding = clipContent
            (body as? ViewGroup)?.clipChildren = clipContent
            background.visibility = if (isMorphing) View.VISIBLE else View.INVISIBLE
            background.alpha = 1f
            pillBackground.alpha = if (isMorphing) 0f else 1f
            val cardTopTravel = to.top - from.top
            val contentLeft = to.left + shift + card.paddingLeft
            val revealLeft = shape.left - contentLeft
            val revealRight = shape.right - contentLeft
            body.boundsInRoot(origin)
            val foldChanged = foldPillSlider(fraction)
            val captionsChanged = moveCaptions(fraction)
            if (
                foldChanged ||
                    captionsChanged ||
                    chipsState.cardFraction != fraction ||
                    chipsState.cardTopTravel != cardTopTravel ||
                    chipsState.revealLeft != revealLeft ||
                    chipsState.revealRight != revealRight
            ) {
                chipsState.cardFraction = fraction
                chipsState.cardTopTravel = cardTopTravel
                chipsState.revealLeft = revealLeft
                chipsState.revealRight = revealRight
                Snapshot.sendApplyNotifications()
            }

            floatingSliders.alpha = 1f - ramp(shown, 0f, 0.3f)

            button.boundsInRoot(from)
            slot.boundsInRoot(to)
            button.translationX = (to.centerX() - from.centerX()) * fraction
            button.translationY = (to.centerY() - from.centerY()) * fraction
            button.rotation = 0f
            if (button.drawable !== glyph) button.setImageDrawable(glyph)
            glyph.progress = shown
            val isCard = fraction == 1f
            button.alpha = if (isCard) 0f else 1f
            slot.alpha = if (isCard) 1f else 0f
            morphButton(fraction, isMorphing && !isCard, originX, originY)

            card.alpha = if (isMorphing) 1f else 0f
        }

        private fun morphButton(fraction: Float, isActive: Boolean, originX: Float, originY: Float) {
            button.background?.alpha = if (isActive) 0 else 255
            if (!isActive) {
                background.clearButtonShape()
                return
            }
            from.inset(buttonInset, buttonInset)
            val pill = minOf(from.width(), from.height()) / 2f
            if (isLandscape) {
                val round = minOf(cornerRadius, minOf(to.width(), to.height()) / 2f)
                buttonRadii.fill(round)
            } else {
                val left = if (isOnLeft) actionCorner else actionInner
                val right = if (isOnLeft) actionInner else actionCorner
                buttonRadii[0] = left
                buttonRadii[1] = left
                buttonRadii[2] = right
                buttonRadii[3] = right
                buttonRadii[4] = right
                buttonRadii[5] = right
                buttonRadii[6] = left
                buttonRadii[7] = left
            }
            for (i in buttonRadii.indices) {
                buttonRadii[i] = lerp(pill, buttonRadii[i], fraction).coerceAtLeast(0f)
            }
            background.setButtonShape(
                lerp(from.left, to.left, fraction) - originX,
                lerp(from.top, to.top, fraction) - originY,
                lerp(from.right, to.right, fraction) - originX,
                lerp(from.bottom, to.bottom, fraction) - originY,
                buttonRadii,
                ColorUtils.blendARGB(pillButtonColor, slotColor, fraction.coerceIn(0f, 1f)),
            )
        }

        private fun foldPillSlider(fraction: Float): Boolean {
            mainSlider.alpha =
                if (isLandscape) {
                    1f - ramp(fraction, 0.6f, 0.95f)
                } else {
                    1f - ramp(fraction, 0.15f, 0.55f)
                }
            val chrome = if (isLandscape) 1f else 1f - ramp(fraction, 0f, 0.3f)
            val clip = !isLandscape || fraction == 0f
            (mainSlider as? ViewGroup)?.clipChildren = clip
            mainSliderContent?.clipChildren = clip
            val anchor = chipsState.trackAnchors[chipsState.pillStream]
            mainSlider.boundsInRoot(from)
            if (anchor == null || from.width() <= 0f || from.height() <= 0f) {
                mainSlider.translationX = 0f
                mainSlider.translationY = 0f
                return publishFold(0f, 0f, 0f, chrome)
            }
            val left =
                when {
                    isLandscape || isOnLeft -> anchor.left
                    else -> anchor.right - anchor.height
                }
            val right =
                when {
                    isLandscape || !isOnLeft -> anchor.right
                    else -> anchor.left + anchor.height
                }
            val shift = card.translationX
            part.set(
                origin.left + shift + left,
                origin.top + anchor.top,
                origin.left + shift + right,
                origin.top + anchor.bottom,
            )
            val move = if (isLandscape) ramp(fraction, 0f, 0.6f) else fraction
            mainSlider.translationX = (part.centerX() - from.centerX()) * move
            mainSlider.translationY = (part.centerY() - from.centerY()) * move
            val width = if (isLandscape) part.width() else 0f
            return publishFold(move, part.height(), width, chrome)
        }

        private fun publishFold(fold: Float, height: Float, width: Float, chrome: Float): Boolean {
            if (
                chipsState.pillFold == fold &&
                    chipsState.pillFoldHeight == height &&
                    chipsState.pillFoldWidth == width &&
                    chipsState.pillChrome == chrome
            ) {
                return false
            }
            chipsState.pillFold = fold
            chipsState.pillFoldHeight = height
            chipsState.pillFoldWidth = width
            chipsState.pillChrome = chrome
            return true
        }

        private fun moveCaptions(fraction: Float): Boolean {
            val view = captions ?: return publishCaptions(Rect.Zero)
            val chip = chipsState.captionsInToggles
            if (chip.isEmpty) {
                view.translationX = 0f
                view.translationY = 0f
                view.alpha = 1f - ramp(fraction, 0.35f, 0.6f)
                return publishCaptions(Rect.Zero)
            }
            val toggles = chipsState.togglesOrigin
            val left = origin.left + card.translationX + toggles.x + chip.left
            val top = origin.top + toggles.y + chip.top
            view.boundsInRoot(captionBounds)
            view.translationX = (left + chip.width / 2f - captionBounds.centerX()) * fraction
            view.translationY = (top + chip.height / 2f - captionBounds.centerY()) * fraction
            if (view.visibility != View.VISIBLE || view.width == 0) {
                view.alpha = 1f - ramp(fraction, 0.35f, 0.6f)
                return publishCaptions(Rect.Zero)
            }
            view.alpha = if (fraction > SHOWN_THRESHOLD) 0f else 1f
            captionBounds.inset(buttonInset, buttonInset)
            return publishCaptions(
                Rect(
                    captionBounds.left - left,
                    captionBounds.top - top,
                    captionBounds.right - left,
                    captionBounds.bottom - top,
                )
            )
        }

        private fun publishCaptions(from: Rect): Boolean {
            if (chipsState.captionsFrom == from) return false
            chipsState.captionsFrom = from
            return true
        }

        fun applyGear(fraction: Float) {
            gear.translationX = (slot.left - gear.left) * (1f - fraction)
            gear.alpha = ramp(fraction, 0.05f, 0.6f)
        }

        fun settle(fraction: Float) {
            if (fraction <= SHOWN_THRESHOLD) {
                card.visibility = View.INVISIBLE
                actions.visibility = View.INVISIBLE
                showPillSliders()
            } else {
                mainSlider.visibility = View.INVISIBLE
                floatingSliders.visibility = View.INVISIBLE
            }
        }

        private fun View.boundsInRoot(out: RectF) {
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
    }
}
