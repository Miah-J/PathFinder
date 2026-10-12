package ke.ac.strathmore.pathfinder.ui

import android.animation.AnimatorInflater
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.ViewStepHeaderBinding
import kotlin.math.roundToInt

val Int.dp: Int get() = (this * Resources.getSystem().displayMetrics.density).roundToInt()
val Float.dpF: Float get() = this * Resources.getSystem().displayMetrics.density

/** Strong ease-out for things entering the screen: fast start, gentle landing. */
val EaseOut = PathInterpolator(0.23f, 1f, 0.32f, 1f)
/** Ease-in-out for things moving or growing on screen (the route trunk). */
val EaseInOut = PathInterpolator(0.65f, 0f, 0.35f, 1f)

/** False when the user has turned animations off (Settings > Accessibility > Remove animations). */
fun Context.motionEnabled(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/** Small press-confirmation pop for chips and toggles. Starts from 0.92, never from nothing. */
fun View.pop() {
    if (!context.motionEnabled()) return
    scaleX = 0.92f; scaleY = 0.92f
    animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(2.4f)).start()
}

/** A light tick for selections (chips, stepper, segments). */
fun View.tick() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

/** A firmer confirmation for commits (save, feedback recorded). */
fun View.confirm() {
    val c = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    performHapticFeedback(c)
}

/** Gives a large tappable surface (card, row) the soft press squeeze. */
fun View.softPress() {
    stateListAnimator = AnimatorInflater.loadStateListAnimator(context, R.animator.press_scale_soft)
}

/** Fades and lifts views in one after another. Decorative: never blocks interaction. */
fun rise(views: List<View>, startDelay: Long = 0, stagger: Long = 60, distance: Float = 12f.dpF, duration: Long = 420) {
    views.forEachIndexed { i, v ->
        v.alpha = 0f
        v.translationY = distance
        v.animate().alpha(1f).translationY(0f)
            .setStartDelay(startDelay + i * stagger)
            .setDuration(duration)
            .setInterpolator(EaseOut)
            .start()
    }
}

/** Fills the shared step header: route-style progress, eyebrow, title, optional body. */
fun Fragment.setupStepHeader(h: ViewStepHeaderBinding, step: Int, title: String, body: String? = null) {
    val ctx = requireContext()
    val names = listOf("About you", "Skills", "Matching")
    h.eyebrow.text = "Step ${step + 1} of 3"
    h.title.text = title
    h.body.visibility = if (body == null) View.GONE else View.VISIBLE
    h.body.text = body
    h.progress.contentDescription = "Step ${step + 1} of 3: ${names[step]}"

    // Done stops are small and filled, the current stop is larger with a halo, later stops are hollow.
    val dots = listOf(h.dot1, h.dot2, h.dot3)
    dots.forEachIndexed { i, v ->
        val (res, size) = when {
            i < step -> R.drawable.step_done to 12.dp
            i == step -> R.drawable.step_current to 22.dp
            else -> R.drawable.step_future to 12.dp
        }
        v.setBackgroundResource(res)
        v.layoutParams = v.layoutParams.apply { width = size; height = size }
    }
    h.seg1.setBackgroundColor(ContextCompat.getColor(ctx, if (step >= 1) R.color.pf_primary else R.color.pf_line))
    h.seg2.setBackgroundColor(ContextCompat.getColor(ctx, if (step >= 2) R.color.pf_primary else R.color.pf_line))
    ViewCompat.setAccessibilityHeading(h.title, true)
    h.btnBack.setOnClickListener {
        if (!findNavController().navigateUp()) requireActivity().onBackPressedDispatcher.onBackPressed()
    }
}

fun yearsLabel(n: Int) = if (n == 1) "year" else "years"

/** "A", "A and B", "A, B and C" */
fun joinNatural(list: List<String>): String = when (list.size) {
    0 -> ""
    1 -> list[0]
    2 -> "${list[0]} and ${list[1]}"
    else -> list.dropLast(1).joinToString(", ") + " and " + list.last()
}
