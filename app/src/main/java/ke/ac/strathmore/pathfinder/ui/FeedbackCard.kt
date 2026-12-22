package ke.ac.strathmore.pathfinder.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.google.android.material.button.MaterialButton
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R

/**
 * "Does this match feel right?" -> optional reason -> thanks, for one family. Stored in Room for the evaluation. Each
 * step's [title] is the card's only live region, so TalkBack says where the card has moved to. [content] is the
 * group whose children move when the card changes size.
 */
class FeedbackCard(
    private val vm: AppViewModel,
    private val content: ViewGroup,
    private val title: TextView,
    private val ask: View,
    private val yes: MaterialButton,
    private val no: MaterialButton,
    private val reasons: LinearLayout,
    private val done: View,
    private val thanks: TextView,
    private val change: View
) {
    private val context get() = title.context
    private var feedbackId: Long? = null
    private var answerFill: ValueAnimator? = null
    /** Holds the next step until the chosen answer has filled and the others have faded. */
    private var step: ValueAnimator? = null

    fun bind(label: String) {
        yes.setOnClickListener {
            if (step != null) return@setOnClickListener
            it.feel(Feel.CONFIRM)
            vm.recordFeedback(label, fits = true, reason = null) { id -> feedbackId = id }
            choose(yes, others = listOf(no)) { showThanks(context.getString(R.string.fb_thanks_fits)) }
        }
        no.setOnClickListener {
            if (step != null) return@setOnClickListener
            it.feel(Feel.SEGMENT)
            choose(no, others = listOf(yes)) { showReasons(label) }
        }
        change.setOnClickListener {
            feedbackId?.let { vm.deleteFeedback(it) }
            feedbackId = null
            animateChange(fadeIn = true)
            listOf(yes, no).forEach { unfill(it) }
            title.setText(R.string.fb_question)
            ask.visibility = View.VISIBLE
            reasons.visibility = View.GONE
            done.visibility = View.GONE
            focusTitle()
        }
    }

    /**
     * Each change to the card hides the button TalkBack was on, which would leave its focus nowhere, so the focus
     * moves to the card's title. Without a screen reader this does nothing.
     */
    private fun focusTitle() {
        title.post { title.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
    }

    /**
     * The chosen answer fills over [Motion.EFFECT] while the others fade out over [Motion.EXIT], then [next] moves the
     * card on, so the choice is seen before it goes. With motion off the card moves on at once.
     */
    private fun choose(chosen: MaterialButton, others: List<View>, next: () -> Unit) {
        if (!context.motionEnabled()) {
            next()
            return
        }
        fill(chosen)
        // No start delay: the reasons keep the one their entrance stagger set on the same animator.
        others.forEach {
            it.animate().alpha(0f).setStartDelay(0).setDuration(Motion.EXIT)
                .setInterpolator(Motion.EMPHASIZED_ACCELERATE).start()
        }
        step = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.EXIT
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    step = null
                    if (!cancelled) next()
                }
            })
            start()
        }
    }

    /** Fills an outlined answer button with the primary colour, its outline and text following. */
    private fun fill(button: MaterialButton) {
        val colours = listOf(
            R.color.pf_bg to R.color.pf_primary,
            R.color.pf_line to R.color.pf_primary,
            R.color.pf_ink to R.color.pf_on_primary
        ).map { (from, to) -> ContextCompat.getColor(context, from) to ContextCompat.getColor(context, to) }
        val blend = ArgbEvaluator()
        answerFill?.cancel()
        answerFill = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.EFFECT
            interpolator = Motion.STANDARD
            addUpdateListener {
                val (bg, stroke, text) = colours.map { (from, to) ->
                    blend.evaluate(it.animatedFraction, from, to) as Int
                }
                button.backgroundTintList = ColorStateList.valueOf(bg)
                button.strokeColor = ColorStateList.valueOf(stroke)
                button.setTextColor(text)
            }
            start()
        }
    }

    /** Puts an answer button back to its outlined look (the colours set in the layout and style). */
    private fun unfill(button: MaterialButton) {
        button.animate().cancel()
        button.alpha = 1f
        button.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pf_bg))
        button.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pf_line))
        button.setTextColor(ContextCompat.getColor(context, R.color.pf_ink))
    }

    /**
     * Animates the next change to the card: the card and everything under it move to their new size ([ChangeBounds],
     * [Motion.ENTER]) while the old content fades out and, with [fadeIn], the new content fades in. With motion off
     * the change happens at once.
     */
    private fun animateChange(fadeIn: Boolean) {
        if (!context.motionEnabled()) return
        val change = TransitionSet()
            .setOrdering(TransitionSet.ORDERING_TOGETHER)
            .addTransition(Fade(Fade.OUT).setDuration(Motion.EFFECT).setInterpolator(Motion.EMPHASIZED_ACCELERATE))
            .addTransition(ChangeBounds().setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE))
        if (fadeIn) change.addTransition(Fade(Fade.IN).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD))
        TransitionManager.beginDelayedTransition(content, change)
    }

    /** The card grows to fit the reasons, which arrive one after another. */
    private fun showReasons(label: String) {
        animateChange(fadeIn = false)
        title.setText(R.string.fb_why)
        ask.visibility = View.GONE
        reasons.visibility = View.VISIBLE
        reasons.removeAllViews()
        val inflater = LayoutInflater.from(context)
        val buttons = FEEDBACK_REASONS.mapIndexed { i, text ->
            val btn = inflater.inflate(R.layout.button_reason, reasons, false) as MaterialButton
            btn.text = text
            (btn.layoutParams as LinearLayout.LayoutParams).topMargin = if (i == 0) 0 else 8.dp
            btn.setOnClickListener {
                if (step != null) return@setOnClickListener
                it.feel(Feel.CONFIRM)
                vm.recordFeedback(label, fits = false, reason = text) { id -> feedbackId = id }
                choose(btn, others = reasons.children.filter { other -> other !== btn }.toList()) {
                    showThanks(context.getString(R.string.fb_thanks_reason, text))
                }
            }
            reasons.addView(btn)
            btn
        }
        rise(buttons, stagger = Motion.STAGGER_DETAIL, distance = 8f.dpF)
        focusTitle()
    }

    /** The thanks cross-fades in where the question or reasons were. */
    private fun showThanks(message: String) {
        animateChange(fadeIn = true)
        title.setText(R.string.fb_thanks)
        ask.visibility = View.GONE
        reasons.visibility = View.GONE
        done.visibility = View.VISIBLE
        thanks.text = message
        focusTitle()
    }

    fun release() {
        answerFill?.cancel()
        answerFill = null
        step?.cancel()
        step = null
    }
}
