package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.view.View
import android.widget.ImageView
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.fragment.app.Fragment
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentMatchesBinding
import java.text.NumberFormat

/** How a row of the progress card looks. */
internal enum class StepStatus { DONE, CURRENT, WAITING }

/** Steps before [step] are done, [step] is in progress, later ones wait. */
internal fun stepStatus(index: Int, step: Int): StepStatus = when {
    index < step -> StepStatus.DONE
    index == step -> StepStatus.CURRENT
    else -> StepStatus.WAITING
}

/** Whether step [index] finished with this change from [shownStep] (-1: nothing shown yet), so its check pops once. */
internal fun stepJustFinished(index: Int, step: Int, shownStep: Int): Boolean =
    shownStep >= 0 && index in shownStep until step

/**
 * The loading view of Matches: the step header and the three-step card floating over the list, and the pulse of the
 * skeleton rows behind them. [onHeightChanged] gets the header's height whenever it changes, so the list can start
 * below it. Made with the screen's view and gone with it.
 */
internal class MatchesLoading(
    private val fragment: Fragment,
    private val b: FragmentMatchesBinding,
    onHeightChanged: (Int) -> Unit
) {
    /** The step the progress card shows, so a step that completes pops its check once. */
    private var shownStep = -1

    /** True from [retire] on: the header is on its way out and no longer pushes the list down. */
    private var retiring = false
    private var pulse: ValueAnimator? = null

    private val context get() = b.root.context
    val isShown get() = b.loadingHeader.isVisible

    init {
        b.loadingHeader.addOnLayoutChangeListener { header, _, _, _, _, _, _, _, _ ->
            if (header.isVisible && !retiring) onHeightChanged(header.height)
        }
    }

    /** Brings the header in with nothing done yet; [showStep] follows. The header's back button is [onCancel]. */
    fun show(trainRows: Int, onCancel: () -> Unit) {
        retiring = false
        b.loadingHeader.animate().cancel()
        b.loadingHeader.alpha = 1f
        b.loadingHeader.translationY = 0f
        b.loadingHeader.isVisible = true
        val header = b.stepHeader
        fragment.setupStepHeader(
            header, Step.MATCHING, context.getString(R.string.matching_title), context.getString(R.string.matching_sub)
        )
        header.title.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        header.body.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        // The step header's back button is Cancel here, like system back.
        header.btnBack.isEnabled = true
        header.btnBack.contentDescription = context.getString(R.string.matching_cancel)
        header.btnBack.setOnClickListener { onCancel() }
        b.footnote.text = context.getString(
            R.string.matching_footnote, NumberFormat.getIntegerInstance().format(trainRows)
        )
        shownStep = -1
    }

    /** Draws the card at [step]. A step that just finished pops its check. */
    fun showStep(step: Int) {
        val rows = listOf(
            Triple(b.step1, b.s1Icon, b.s1Label),
            Triple(b.step2, b.s2Icon, b.s2Label),
            Triple(b.step3, b.s3Icon, b.s3Label)
        )
        // The row's description replaces its children for TalkBack, so it carries the caption too.
        val details = listOf(b.s1Detail, b.s2Detail, b.s3Detail)
        rows.forEachIndexed { i, (row, icon, label) ->
            val (iconRes, colour, state) = when (stepStatus(i, step)) {
                StepStatus.DONE -> Triple(R.drawable.dot_done, R.color.pf_ink, R.string.matching_step_done)
                StepStatus.CURRENT -> Triple(R.drawable.dot_current, R.color.pf_ink, R.string.matching_step_current)
                StepStatus.WAITING ->
                    Triple(R.drawable.dot_wait, R.color.pf_disabled_ink, R.string.matching_step_waiting)
            }
            icon.setImageResource(iconRes)
            label.setTextColor(ContextCompat.getColor(context, colour))
            row.contentDescription = context.getString(state, label.text, details[i].text)
            if (stepJustFinished(i, step, shownStep)) popIcon(icon)
        }
        b.stepProgress.setProgressCompat(step.coerceAtMost(STEPS), context.motionEnabled() && shownStep >= 0)
        shownStep = step
    }

    private fun popIcon(icon: ImageView) {
        if (!icon.context.motionEnabled()) return
        icon.springTo(DynamicAnimation.SCALE_X, 1f, Motion.POP, from = POP_FROM)
        icon.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.POP, from = POP_FROM)
    }

    /** Cancel came too late: the button stops working and [message] takes the header's body. */
    fun refuseCancel(@StringRes message: Int) {
        b.stepHeader.btnBack.isEnabled = false
        b.stepHeader.body.text = context.getString(message)
    }

    /** The loading header says it is done and rises out as the results take over. */
    fun retire() {
        retiring = true
        showStep(STEPS)
        // Said by the screen, not by the title's live region: the title fades out at once, and an update on a
        // view that is leaving can go unread.
        b.stepHeader.title.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        b.stepHeader.title.text = context.getString(R.string.matching_title_done)
        b.root.announceForAccessibility(context.getString(R.string.matching_title_done))
        val header = b.loadingHeader
        header.animate().alpha(0f).translationY(-HEADER_RISE.dpF).setStartDelay(0)
            .setDuration(Motion.EXIT).setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction { header.isVisible = false }
            .start()
    }

    /** Takes the header away at once and stops the pulse. */
    fun hide() {
        stopPulse()
        b.loadingHeader.animate().cancel()
        b.loadingHeader.isVisible = false
    }

    /** The skeleton breathes while the model works. */
    fun startPulse() {
        if (pulse != null || !context.motionEnabled()) return
        pulse = ValueAnimator.ofFloat(1f, PULSE_LOW).apply {
            duration = Motion.PULSE / 2
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { setSkeletonAlpha(it.animatedValue as Float) }
            start()
        }
    }

    fun stopPulse() {
        pulse?.removeAllUpdateListeners()
        pulse?.cancel()
        pulse = null
        setSkeletonAlpha(1f)
    }

    private fun setSkeletonAlpha(alpha: Float) {
        for (i in 0 until b.list.childCount) {
            b.list.getChildAt(i).findViewById<View>(R.id.skel_bars)?.alpha = alpha
        }
    }

    private companion object {
        /** Steps in the progress card. */
        const val STEPS = 3
        /** How far the loading header rises as it leaves, in dp. */
        const val HEADER_RISE = 16f
        /** A step's check starts this small and pops to full size. */
        const val POP_FROM = 0.4f
        /** The skeleton's faintest point in its pulse. */
        const val PULSE_LOW = 0.45f
    }
}
