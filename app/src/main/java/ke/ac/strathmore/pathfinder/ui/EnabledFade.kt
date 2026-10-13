package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import androidx.core.animation.doOnEnd
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import ke.ac.strathmore.pathfinder.R

private val ENABLED_STATE = intArrayOf(android.R.attr.state_enabled)
private val DISABLED_STATE = intArrayOf(-android.R.attr.state_enabled)

/**
 * Enables or disables the button, cross-fading its fill and label colours over [Motion.EFFECT] instead of snapping.
 * The button's own colour lists take over again when the fade ends. With motion off, or before the button is laid out,
 * it switches at once.
 */
fun MaterialButton.setEnabledFading(enabled: Boolean) {
    if (isEnabled == enabled) return
    // Cancelling first puts the real colour lists back if a fade is still running.
    (getTag(R.id.pf_enabled_fade) as? ValueAnimator)?.cancel()
    val background = backgroundTintList
    val text = textColors
    isEnabled = enabled
    if (background == null || !isLaidOut || !shouldAnimate(context.motionEnabled())) return
    val from = if (enabled) DISABLED_STATE else ENABLED_STATE
    val to = if (enabled) ENABLED_STATE else DISABLED_STATE
    val fade = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Motion.EFFECT
        interpolator = Motion.STANDARD
        addUpdateListener {
            val f = it.animatedValue as Float
            backgroundTintList = ColorStateList.valueOf(blend(background, from, to, f))
            setTextColor(blend(text, from, to, f))
        }
        doOnEnd {
            backgroundTintList = background
            setTextColor(text)
        }
    }
    setTag(R.id.pf_enabled_fade, fade)
    fade.start()
}

private fun blend(colors: ColorStateList, from: IntArray, to: IntArray, f: Float): Int =
    ColorUtils.blendARGB(colors.getColorForState(from, colors.defaultColor), colors.getColorForState(to, colors.defaultColor), f)
