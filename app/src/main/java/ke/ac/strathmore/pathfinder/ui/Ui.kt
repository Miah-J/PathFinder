package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import android.content.res.Resources
import android.provider.Settings
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.ViewStepHeaderBinding
import kotlin.math.roundToInt

val Int.dp: Int get() = (this * Resources.getSystem().displayMetrics.density).roundToInt()

/** False when the user has turned animations off (Settings > Accessibility > Remove animations). */
fun Context.motionEnabled(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/** Small press-confirmation pop for chips and toggles. */
fun View.pop() {
    if (!context.motionEnabled()) return
    scaleX = 0.92f; scaleY = 0.92f
    animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(2.4f)).start()
}

/** Fills the shared step header: route-style progress, eyebrow, title, optional body. */
fun Fragment.setupStepHeader(h: ViewStepHeaderBinding, step: Int, title: String, body: String? = null) {
    val ctx = requireContext()
    h.eyebrow.text = "Step ${step + 1} of 3"
    h.title.text = title
    h.body.visibility = if (body == null) View.GONE else View.VISIBLE
    h.body.text = body
    h.progress.contentDescription = "Step ${step + 1} of 3"
    val dots = listOf(h.dot1, h.dot2, h.dot3)
    dots.forEachIndexed { i, v ->
        v.setBackgroundResource(if (i <= step) R.drawable.stop_small_filled else R.drawable.stop_small)
    }
    h.seg1.setBackgroundColor(ContextCompat.getColor(ctx, if (step >= 1) R.color.pf_primary else R.color.pf_line))
    h.seg2.setBackgroundColor(ContextCompat.getColor(ctx, if (step >= 2) R.color.pf_primary else R.color.pf_line))
    h.btnBack.setOnClickListener {
        if (!findNavController().navigateUp()) requireActivity().onBackPressedDispatcher.onBackPressed()
    }
}

fun yearsLabel(n: Int) = if (n == 1) "year" else "years"
