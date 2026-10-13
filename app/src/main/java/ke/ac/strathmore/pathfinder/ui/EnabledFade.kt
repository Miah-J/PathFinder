package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import androidx.core.animation.addListener
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import ke.ac.strathmore.pathfinder.R

private val ENABLED_STATE = intArrayOf(android.R.attr.state_enabled)
private val DISABLED_STATE = intArrayOf(-android.R.attr.state_enabled)

/** A colour fade in progress on a button: its real colour lists, and the colours it shows right now. */
private class EnabledFade(
    val background: ColorStateList,
    val text: ColorStateList,
    var shownBackground: Int,
    var shownText: Int
) {
    var animator: ValueAnimator? = null
}

/**
 * Enables or disables the button, cross-fading its fill and label colours over [Motion.EFFECT] instead of snapping.
 * The button's own colour lists take over again when the fade ends. A change in the middle of a fade starts from the
 * colours on screen, so a quick flip back never jumps. With motion off, or before the button is laid out, it switches
 * at once.
 */
fun MaterialButton.setEnabledFading(enabled: Boolean) {
    if (isEnabled == enabled) return
    val running = getTag(R.id.pf_enabled_fade) as? EnabledFade
    // Mid-fade the button shows plain colours; its real lists are kept on the fade.
    val backgroundList = running?.background ?: backgroundTintList
    val textList = running?.text ?: textColors
    val current = if (isEnabled) ENABLED_STATE else DISABLED_STATE
    val fromBackground = running?.shownBackground ?: backgroundList?.colorFor(current)
    val fromText = running?.shownText ?: textList.colorFor(current)
    // The end listener ignores a cancel, so cancelling leaves the colours where they are.
    running?.animator?.cancel()
    isEnabled = enabled

    if (backgroundList == null || fromBackground == null || !isLaidOut || !shouldAnimate(context.motionEnabled())) {
        setTag(R.id.pf_enabled_fade, null)
        if (running != null) {
            backgroundTintList = backgroundList
            setTextColor(textList)
        }
        return
    }
    val target = if (enabled) ENABLED_STATE else DISABLED_STATE
    val toBackground = backgroundList.colorFor(target)
    val toText = textList.colorFor(target)
    val fade = EnabledFade(backgroundList, textList, fromBackground, fromText)
    var cancelled = false
    fade.animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Motion.EFFECT
        interpolator = Motion.STANDARD
        addUpdateListener {
            val f = it.animatedValue as Float
            fade.shownBackground = ColorUtils.blendARGB(fromBackground, toBackground, f)
            fade.shownText = ColorUtils.blendARGB(fromText, toText, f)
            backgroundTintList = ColorStateList.valueOf(fade.shownBackground)
            setTextColor(fade.shownText)
        }
        addListener(
            onCancel = { cancelled = true },
            onEnd = {
                if (!cancelled) {
                    backgroundTintList = backgroundList
                    setTextColor(textList)
                    if (getTag(R.id.pf_enabled_fade) === fade) setTag(R.id.pf_enabled_fade, null)
                }
            }
        )
    }
    setTag(R.id.pf_enabled_fade, fade)
    fade.animator?.start()
}

private fun ColorStateList.colorFor(state: IntArray): Int = getColorForState(state, defaultColor)
