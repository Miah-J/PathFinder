package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import ke.ac.strathmore.pathfinder.R

/**
 * One skill's effect on a family, as a short bar: a 6dp track in pf_effect_track with a [fraction] of it filled in
 * [color], from the start edge. Decorative: the row it sits in carries the words. [grow] runs the bar out from nothing.
 */
class EffectBarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.pf_effect_track)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fraction = 0f
    private var progress = 1f
    private var grower: ValueAnimator? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun set(fraction: Float, color: Int) {
        this.fraction = fraction.coerceIn(0f, 1f)
        fillPaint.color = color
        invalidate()
    }

    /** Grows the bar from nothing over [Motion.ENTER] after [delay]. With motion off it is shown at length. */
    fun grow(delay: Long) {
        grower?.cancel()
        if (!context.motionEnabled()) {
            progress = 1f
            invalidate()
            return
        }
        progress = 0f
        grower = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = delay
            duration = Motion.ENTER
            interpolator = Motion.EMPHASIZED_DECELERATE
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        grower?.cancel()
        progress = 1f
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val r = h / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, trackPaint)
        val length = width * fraction * progress
        if (length <= 0f) return
        if (layoutDirection == LAYOUT_DIRECTION_RTL) {
            canvas.drawRoundRect(width - length, 0f, width.toFloat(), h, r, r, fillPaint)
        } else {
            canvas.drawRoundRect(0f, 0f, length, h, r, r, fillPaint)
        }
    }
}
