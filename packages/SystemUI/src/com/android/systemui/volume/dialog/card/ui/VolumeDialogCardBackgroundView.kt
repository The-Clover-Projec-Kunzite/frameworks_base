package com.android.systemui.volume.dialog.card.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import com.android.systemui.res.R
import kotlin.math.roundToInt

class VolumeDialogCardBackgroundView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val shape: Drawable = context.getDrawable(R.drawable.volume_dialog_background)!!.mutate()
    private val button = GradientDrawable()
    private var hasButton = false

    fun setShapeBounds(left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
        shape.setBounds(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
        (shape as? GradientDrawable)?.cornerRadius = radius
        invalidate()
    }

    fun setButtonShape(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radii: FloatArray,
        color: Int,
    ) {
        button.setBounds(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())
        button.cornerRadii = radii
        button.setColor(color)
        hasButton = true
        invalidate()
    }

    fun clearButtonShape() {
        if (!hasButton) return
        hasButton = false
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        shape.draw(canvas)
        if (hasButton) button.draw(canvas)
    }
}
