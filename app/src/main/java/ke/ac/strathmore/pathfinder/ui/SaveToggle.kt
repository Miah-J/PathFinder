package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.view.View
import android.widget.Button
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.fragment.app.Fragment
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R

/**
 * The Career family Save toggle: a layout [button] holding both icons and both labels, always laid out (one of each
 * hidden), so it keeps one width and the swap can cross-fade. Saving or removing confirms in a snackbar with Undo.
 *
 * Its scale has one driver, its press spring ([springOnPress]); the new state shows in the icon and label.
 */
class SaveToggle(
    private val fragment: Fragment,
    private val vm: AppViewModel,
    private val button: View,
    private val saveIcon: View,
    private val savedIcon: View,
    private val saveLabel: View,
    private val savedLabel: View
) {
    /** Whether the button shows saved; null until it is first drawn for this family. */
    private var shown: Boolean? = null
    /** Set by a tap on Save or Undo, so only a change the person made animates (never the first draw). */
    private var changePending = false
    private var fillAnimator: ValueAnimator? = null
    private var snackbar: Snackbar? = null

    /** Wires the button to save or remove the family [label] names at the time of the tap. */
    fun bind(label: () -> String) {
        button.springOnPress(Motion.SMALL_PRESSED_SCALE)
        // The button is a layout, so TalkBack is told it is a button. Its description says Save or Saved.
        ViewCompat.setAccessibilityDelegate(button, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
            }
        })
        button.setOnClickListener { toggle(label()) }
    }

    /**
     * Saves or removes the family, plays the matching haptic and confirms in a snackbar with Undo. The snackbar floats
     * over the screen, so the hero keeps its height. Undo after a removal puts back the score and date first saved.
     */
    private fun toggle(label: String) {
        val wasSaved = vm.saved.value.firstOrNull { it.label == label }
        changePending = true
        snackbar?.dismiss()
        if (wasSaved == null) {
            vm.toggleSave(label)
            button.feel(Feel.TOGGLE_ON)
            snackbar = fragment.undoSnackbar(R.string.saved_snack) { undo ->
                changePending = true
                undo.feel(Feel.TOGGLE_OFF)
                vm.unsave(label)
            }
        } else {
            vm.unsave(label)
            button.feel(Feel.TOGGLE_OFF)
            snackbar = fragment.undoSnackbar(R.string.removed_snack) { undo ->
                changePending = true
                undo.feel(Feel.TOGGLE_ON)
                vm.restoreSaved(wasSaved)
            }
        }
    }

    /**
     * Shows Save or Saved. After a tap or Undo the change animates: the fill changes colour and the labels cross-fade
     * over [Motion.EFFECT], and the filled bookmark pops in from small on [Motion.POP] (removing is a plain
     * cross-fade).
     * The first draw, and any change with motion off, shows the state at once.
     */
    fun render(saved: Boolean) {
        if (saved == shown) return
        val context = button.context
        val animate = shown != null && changePending && context.motionEnabled()
        shown = saved
        changePending = false
        button.contentDescription = context.getString(if (saved) R.string.saved else R.string.save)
        button.isActivated = saved // the ripple colour follows the fill
        val fill = ContextCompat.getColor(context, if (saved) R.color.pf_on_primary else R.color.pf_primary_deep)
        val savedViews = listOf(savedIcon, savedLabel)
        val saveViews = listOf(saveIcon, saveLabel)
        val (arriving, leaving) = if (saved) savedViews to saveViews else saveViews to savedViews
        fillAnimator?.cancel()
        if (!animate) {
            (arriving + leaving).forEach { it.animate().cancel() }
            arriving.forEach { it.alpha = 1f }
            leaving.forEach { it.alpha = 0f }
            button.backgroundTintList = ColorStateList.valueOf(fill)
            return
        }
        animateChange(saved, fill, arriving, leaving)
    }

    /** The fill blends to [fill], [leaving] fades out, [arriving] fades in, and a new Saved bookmark pops. */
    private fun animateChange(saved: Boolean, fill: Int, arriving: List<View>, leaving: List<View>) {
        leaving.forEach {
            it.animate().alpha(0f).setDuration(Motion.EFFECT).setInterpolator(Motion.EMPHASIZED_ACCELERATE).start()
        }
        arriving.forEach { it.animate().alpha(1f).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD).start() }
        if (saved) {
            savedIcon.springTo(DynamicAnimation.SCALE_X, 1f, Motion.POP, from = ICON_POP_FROM)
            savedIcon.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.POP, from = ICON_POP_FROM)
        }
        // From the colour on screen, so a second tap mid-change turns back smoothly.
        val from = button.backgroundTintList?.defaultColor ?: fill
        fillAnimator = ValueAnimator.ofArgb(from, fill).apply {
            duration = Motion.EFFECT
            interpolator = Motion.STANDARD
            addUpdateListener { button.backgroundTintList = ColorStateList.valueOf(it.animatedValue as Int) }
            start()
        }
    }

    /** The next [render] is a first draw, shown at once: the button now speaks for another family. */
    fun forget() {
        shown = null
        changePending = false
        snackbar?.dismiss()
        snackbar = null
    }

    /** Stops what is running. Undo belongs to the screen, so its snackbar goes with it. */
    fun release() {
        fillAnimator?.cancel()
        fillAnimator = null
        forget()
    }

    private companion object {
        /** The filled bookmark's scale as it starts to pop in. */
        const val ICON_POP_FROM = 0.6f
    }
}
