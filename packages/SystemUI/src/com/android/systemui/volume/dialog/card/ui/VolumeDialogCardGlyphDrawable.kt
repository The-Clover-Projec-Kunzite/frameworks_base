package com.android.systemui.volume.dialog.card.ui

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.Drawable

class VolumeDialogCardGlyphDrawable(private val open: Drawable, private val close: Drawable) :
    Drawable() {

    var progress: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidateSelf()
            }
        }

    override fun draw(canvas: Canvas) {
        val shown = progress.coerceIn(0f, 1f)
        drawGlyph(canvas, open, 1f - ramp(shown, 0.1f, 0.45f))
        drawGlyph(canvas, close, ramp(shown, 0.5f, 0.85f))
    }

    private fun drawGlyph(canvas: Canvas, glyph: Drawable, amount: Float) {
        if (amount <= 0f) return
        val scale = lerp(0.6f, 1f, amount)
        val save = canvas.save()
        canvas.scale(scale, scale, bounds.exactCenterX(), bounds.exactCenterY())
        glyph.alpha = (amount * 255).toInt()
        glyph.draw(canvas)
        canvas.restoreToCount(save)
    }

    override fun onBoundsChange(bounds: Rect) {
        open.bounds = bounds
        close.bounds = bounds
    }

    override fun getIntrinsicWidth(): Int = open.intrinsicWidth

    override fun getIntrinsicHeight(): Int = open.intrinsicHeight

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {
        open.colorFilter = colorFilter
        close.colorFilter = colorFilter
    }

    override fun setTintList(tint: ColorStateList?) {
        open.setTintList(tint)
        close.setTintList(tint)
    }

    override fun setTintMode(tintMode: PorterDuff.Mode?) {
        open.setTintMode(tintMode)
        close.setTintMode(tintMode)
    }

    override fun isStateful(): Boolean = open.isStateful || close.isStateful

    override fun onStateChange(state: IntArray): Boolean =
        open.setState(state) or close.setState(state)

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
