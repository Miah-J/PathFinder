package ke.ac.strathmore.pathfinder.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.R
import kotlin.math.roundToInt

/**
 * A skill option on the Skills screen. It never changes width: a 16 dp mark always sits before the label, a plus
 * when the skill is not picked and a check when it is, and the label keeps one weight. Picking cross-fades the fill
 * and pops the check in, so nothing next to the chip moves under the user's thumb.
 *
 * The press squeeze follows the pressed state rather than raw touches. Inside the scrolling chip list Android sets it
 * a moment after touch-down, so a drag that starts on a chip scrolls without squeezing it. One spring drives the
 * scale; the style has no press StateListAnimator.
 */
class SkillChip(context: Context, attrs: AttributeSet?) : Chip(context, attrs) {

    // Null until the constructor finishes: Chip calls setChecked from its own constructor.
    private var mark: ChipMark? = null
    private var fillAnimator: ValueAnimator? = null
    /** 0 shows the not-picked colours, 1 the picked ones. */
    private var fill = 0f

    private val surface = ContextCompat.getColor(context, R.color.pf_surface)
    private val line = ContextCompat.getColor(context, R.color.pf_line)
    private val ink = ContextCompat.getColor(context, R.color.pf_ink)
    // The picked colours: primary fill with white text, or the green "you have this" pair (useHaveColours).
    private var pickedFill = ContextCompat.getColor(context, R.color.pf_primary)
    private var pickedStroke = pickedFill
    private var pickedText = ContextCompat.getColor(context, R.color.pf_on_primary)

    init {
        val icon = ChipMark(context)
        mark = icon
        chipIcon = icon
        isChipIconVisible = true
        isCheckedIconVisible = false
        icon.show(isChecked, animate = false)
        setFill(if (isChecked) 1f else 0f)
    }

    /**
     * Picked, the chip takes the green pair Draft 3 uses for "you have this skill" (the Interests step's "Keep working
     * with"), instead of the primary fill. Call before the chip is shown.
     */
    fun useHaveColours() {
        pickedFill = ContextCompat.getColor(context, R.color.pf_green_bg)
        pickedStroke = ContextCompat.getColor(context, R.color.pf_green)
        pickedText = ContextCompat.getColor(context, R.color.pf_green_ink)
        mark?.tintCheck(ContextCompat.getColor(context, R.color.pf_green_icon))
        setFill(fill)
    }

    override fun setChecked(checked: Boolean) {
        val was = isChecked
        super.setChecked(checked)
        val icon = mark ?: return
        if (was == isChecked) return
        // A chip built already picked (a list being drawn) shows its state at once; a tap animates.
        val animate = isAttachedToWindow && context.motionEnabled()
        icon.show(isChecked, animate)
        animateFill(if (isChecked) 1f else 0f, animate)
    }

    override fun setPressed(pressed: Boolean) {
        val changed = pressed != isPressed
        super.setPressed(pressed)
        if (!changed) return
        val scale = if (pressed) Motion.SMALL_PRESSED_SCALE else 1f
        springTo(DynamicAnimation.SCALE_X, scale, Motion.SETTLE)
        springTo(DynamicAnimation.SCALE_Y, scale, Motion.SETTLE)
    }

    private fun animateFill(to: Float, animate: Boolean) {
        fillAnimator?.cancel()
        if (!animate) {
            setFill(to)
            return
        }
        fillAnimator = ValueAnimator.ofFloat(fill, to).apply {
            duration = Motion.EFFECT
            interpolator = Motion.STANDARD
            addUpdateListener { setFill(it.animatedValue as Float) }
            start()
        }
    }

    /** Blends background, outline and text between the not-picked and picked colours. */
    private fun setFill(value: Float) {
        fill = value
        chipBackgroundColor = ColorStateList.valueOf(ColorUtils.blendARGB(surface, pickedFill, value))
        chipStrokeColor = ColorStateList.valueOf(ColorUtils.blendARGB(line, pickedStroke, value))
        setTextColor(ColorUtils.blendARGB(ink, pickedText, value))
    }
}

/**
 * The mark at the start of a skill chip: a plus in the accent colour, or a check on the picked fill. Both share one
 * slot. Picking fades the plus out and pops the check in on a spring; unpicking fades the check out and brings the
 * plus back.
 */
internal class ChipMark(context: Context) : Drawable() {

    private val plus = ContextCompat.getDrawable(context, R.drawable.ic_plus)!!.mutate().apply {
        setTint(ContextCompat.getColor(context, R.color.pf_accent))
    }
    private val check = ContextCompat.getDrawable(context, R.drawable.ic_check_chip)!!.mutate().apply {
        setTint(ContextCompat.getColor(context, R.color.pf_on_primary))
    }
    private val size = MARK_SIZE.dp

    private var plusAlpha = 1f
    private var plusScale = 1f
    private var checkAlpha = 0f
    private var checkScale = HIDDEN_SCALE
    /** Alpha the chip sets on the whole mark (0..255), applied on top of each part's own. */
    private var wholeAlpha = 255

    private val fades = mutableListOf<ValueAnimator>()
    private val checkPop = SpringAnimation(this, CHECK_SCALE).apply {
        spring = SpringForce().setStiffness(Motion.POP.stiffness).setDampingRatio(Motion.POP.damping)
        // A custom property defaults to a one-unit threshold, which would stop a 0.6-to-1 scale at once.
        minimumVisibleChange = DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE
    }

    /** Paints the check in [color] (the picked text colour of the chip it sits on). */
    fun tintCheck(color: Int) {
        check.setTint(color)
        invalidateSelf()
    }

    /** Shows the check ([checked]) or the plus, animated or at once. */
    fun show(checked: Boolean, animate: Boolean) {
        fades.forEach { it.cancel() }
        fades.clear()
        checkPop.cancel()
        if (!animate) {
            plusAlpha = if (checked) 0f else 1f
            plusScale = if (checked) HIDDEN_SCALE else 1f
            checkAlpha = if (checked) 1f else 0f
            checkScale = if (checked) 1f else HIDDEN_SCALE
            invalidateSelf()
            return
        }
        val plusFrom = plusAlpha to plusScale
        val checkFrom = checkAlpha to checkScale
        if (checked) {
            // The plus leaves quickly while the check fades in and pops to full size on a spring.
            tween(Motion.QUICK_EXIT, Motion.EMPHASIZED_ACCELERATE) { f ->
                plusAlpha = lerp(plusFrom.first, 0f, f)
                plusScale = lerp(plusFrom.second, HIDDEN_SCALE, f)
            }
            tween(Motion.QUICK_EXIT, Motion.STANDARD) { f -> checkAlpha = lerp(checkFrom.first, 1f, f) }
            if (checkFrom.first == 0f) checkScale = HIDDEN_SCALE
            checkPop.animateToFinalPosition(1f)
        } else {
            // The check leaves quickly; the plus comes back a little slower, as anything arriving does.
            tween(Motion.QUICK_EXIT, Motion.EMPHASIZED_ACCELERATE) { f ->
                checkAlpha = lerp(checkFrom.first, 0f, f)
                checkScale = lerp(checkFrom.second, HIDDEN_SCALE, f)
            }
            tween(Motion.EFFECT, Motion.STANDARD) { f ->
                plusAlpha = lerp(plusFrom.first, 1f, f)
                plusScale = lerp(plusFrom.second, 1f, f)
            }
        }
    }

    private fun tween(length: Long, curve: TimeInterpolator, step: (Float) -> Unit) {
        fades += ValueAnimator.ofFloat(0f, 1f).apply {
            duration = length
            interpolator = curve
            addUpdateListener {
                step(it.animatedValue as Float)
                invalidateSelf()
            }
            start()
        }
    }

    override fun draw(canvas: Canvas) {
        drawPart(canvas, plus, plusAlpha, plusScale)
        drawPart(canvas, check, checkAlpha, checkScale)
    }

    private fun drawPart(canvas: Canvas, part: Drawable, partAlpha: Float, scale: Float) {
        if (partAlpha <= 0f || scale <= 0f) return
        val saved = canvas.save()
        canvas.scale(scale, scale, bounds.exactCenterX(), bounds.exactCenterY())
        part.alpha = (partAlpha * wholeAlpha).roundToInt().coerceIn(0, 255)
        part.draw(canvas)
        canvas.restoreToCount(saved)
    }

    override fun onBoundsChange(bounds: Rect) {
        plus.bounds = bounds
        check.bounds = bounds
    }

    override fun setAlpha(alpha: Int) {
        wholeAlpha = alpha
        invalidateSelf()
    }

    override fun getAlpha(): Int = wholeAlpha

    override fun setColorFilter(colorFilter: ColorFilter?) {
        plus.colorFilter = colorFilter
        check.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth(): Int = size

    override fun getIntrinsicHeight(): Int = size

    private companion object {
        /** Size a mark shrinks to as it leaves, and the check's starting size as it pops in. */
        const val HIDDEN_SCALE = 0.6f
        /** The mark slot, in dp. The chip style's chipIconSize matches it. */
        const val MARK_SIZE = 16

        fun lerp(from: Float, to: Float, f: Float) = from + (to - from) * f

        val CHECK_SCALE = object : FloatPropertyCompat<ChipMark>("checkScale") {
            override fun getValue(mark: ChipMark) = mark.checkScale
            override fun setValue(mark: ChipMark, value: Float) {
                mark.checkScale = value
                mark.invalidateSelf()
            }
        }
    }
}
