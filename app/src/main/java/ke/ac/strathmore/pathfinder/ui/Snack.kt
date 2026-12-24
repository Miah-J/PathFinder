package ke.ac.strathmore.pathfinder.ui

import android.view.View
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.R

/**
 * A snackbar with [text] in the offline banner's colours, so every message in the app looks the same in light and
 * dark. A snackbar floats over the screen, so nothing below it moves (an inline status line would grow the layout). It
 * sits above the navigation bar ([aboveSystemBars]), or above [anchor] (the bottom navigation) when one is given.
 * Material has TalkBack read it and leaves it up longer for people who need more time. The caller shows it.
 */
fun Fragment.pfSnackbar(@StringRes text: Int, anchor: View? = null): Snackbar {
    val ctx = requireContext()
    val snackbar = Snackbar.make(requireView(), text, Snackbar.LENGTH_LONG)
        .setBackgroundTint(ContextCompat.getColor(ctx, R.color.pf_banner))
        .setTextColor(ContextCompat.getColor(ctx, R.color.pf_on_primary))
        .setActionTextColor(ContextCompat.getColor(ctx, R.color.pf_on_primary_soft))
    snackbar.anchorView = anchor
    return snackbar.aboveSystemBars() // once, after the anchor: it is not idempotent
}

/**
 * Shows [text] in a [pfSnackbar] with an Undo action. [undo] gets the Undo button, for its haptic.
 *
 * The caller keeps the snackbar and dismisses it when its screen goes, so Undo never acts on a screen that has left.
 */
fun Fragment.undoSnackbar(@StringRes text: Int, anchor: View? = null, undo: (View) -> Unit): Snackbar =
    pfSnackbar(text, anchor).setAction(R.string.undo) { undo(it) }.also { it.show() }

/**
 * A snackbar for a screen that has just brought the bottom bar back: it waits until the bar has slid in, so it is not
 * anchored to where the hidden bar sat. It belongs to the screen's view and goes with it ([dismiss]).
 */
internal class SnackbarAfterNavBar(private val fragment: Fragment) {
    private var snackbar: Snackbar? = null
    /** The show that is waiting for the bottom bar, if any. */
    private var pending: Runnable? = null

    fun show(@StringRes text: Int) {
        val root = fragment.requireView()
        pending?.let(root::removeCallbacks)
        val show = Runnable {
            pending = null
            snackbar?.dismiss()
            val bar = fragment.requireActivity().findViewById<View>(R.id.nav_bar)
            snackbar = fragment.pfSnackbar(text, anchor = bar).also { it.show() }
        }
        pending = show
        root.postDelayed(show, if (root.context.motionEnabled()) Motion.ENTER else 0L)
    }

    fun dismiss() {
        pending?.let { fragment.view?.removeCallbacks(it) }
        pending = null
        snackbar?.dismiss()
        snackbar = null
    }
}
