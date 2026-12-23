package ke.ac.strathmore.pathfinder.ui

import android.animation.AnimatorInflater
import android.content.res.Resources
import android.os.Bundle
import android.view.View
import androidx.annotation.IdRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.navigation.NavController
import androidx.navigation.fragment.findNavController
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.ViewStepHeaderBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val Int.dp: Int get() = (this * Resources.getSystem().displayMetrics.density).roundToInt()
val Float.dpF: Float get() = this * Resources.getSystem().displayMetrics.density

/** Gives a large tappable surface (card, row) the soft press squeeze. */
fun View.softPress() {
    stateListAnimator = AnimatorInflater.loadStateListAnimator(context, R.animator.press_scale_soft)
}

/**
 * Fills the shared step header: route-style progress, eyebrow, title, optional body. The steps are About you, Skills,
 * Interests (only where R.bool.pf_interests is on) and matching; the layout has one stop for each (four in play).
 */
fun Fragment.setupStepHeader(h: ViewStepHeaderBinding, step: Step, title: String, body: String? = null) {
    val ctx = requireContext()
    val shown = steps(ctx.resources.getBoolean(R.bool.pf_interests))
    val index = shown.indexOf(step)
    h.eyebrow.text = getString(R.string.step_of, index + 1)
    h.title.text = title
    h.body.visibility = if (body == null) View.GONE else View.VISIBLE
    h.body.text = body
    h.progress.contentDescription = getString(R.string.step_progress_desc, index + 1, getString(step.label))

    // The progress row alternates stops and segments: stop, segment, stop, ... Done stops are small and filled, the
    // current stop is larger with a halo, later stops are hollow; a segment is drawn once the step it leads to is.
    h.progress.children.forEachIndexed { at, v ->
        val i = at / 2
        if (at % 2 == 1) {
            val line = if (index >= i + 1) R.color.pf_accent else R.color.pf_line
            v.setBackgroundColor(ContextCompat.getColor(ctx, line))
            return@forEachIndexed
        }
        val (res, size) = when {
            i < index -> R.drawable.step_done to 12.dp
            i == index -> R.drawable.step_current to 22.dp
            else -> R.drawable.step_future to 12.dp
        }
        v.setBackgroundResource(res)
        v.layoutParams = v.layoutParams.apply { width = size; height = size }
    }
    ViewCompat.setAccessibilityHeading(h.title, true)
    h.btnBack.setOnClickListener {
        if (!findNavController().navigateUp()) requireActivity().onBackPressedDispatcher.onBackPressed()
    }
}

/**
 * Runs [action] only while [sourceId] is still the current screen, and says whether it did. A screen stays touchable
 * during its exit transition, so a second quick tap would otherwise run an action the next screen does not have and
 * crash the app.
 */
fun NavController.navigateFrom(@IdRes sourceId: Int, @IdRes action: Int, args: Bundle? = null): Boolean {
    if (!shouldNavigate(currentDestination?.id, sourceId)) return false
    navigate(action, args)
    return true
}

/** Whether a tap on screen [sourceId] may navigate: only while that screen is the current one ([currentId]). */
internal fun shouldNavigate(currentId: Int?, sourceId: Int): Boolean = currentId == sourceId

/** "A", "A and B", "A, B and C" */
fun Resources.joinNatural(list: List<String>): String = when (list.size) {
    0 -> ""
    1 -> list[0]
    else -> getString(R.string.join_and, list.dropLast(1).joinToString(", "), list.last())
}

/** How Saved and Matches write the date of a run, for example "13 Oct 2026". */
fun runDate(millis: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
