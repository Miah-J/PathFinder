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
