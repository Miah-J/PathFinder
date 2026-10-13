package ke.ac.strathmore.pathfinder.ui

import android.view.View
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.R

/**
 * Shows [text] at the bottom of the screen with an Undo action, in the offline banner's colours. A snackbar floats
 * over the screen, so nothing below it moves (an inline status line would grow the layout). It sits above the
 * navigation bar ([aboveSystemBars]), or above [anchor] (the bottom navigation) when one is given. Material has TalkBack
 * read it and leaves it up longer for people who need more time. [undo] gets the Undo button, for its haptic.
 *
 * The caller keeps the snackbar and dismisses it when its screen goes, so Undo never acts on a screen that has left.
 */
fun Fragment.undoSnackbar(@StringRes text: Int, anchor: View? = null, undo: (View) -> Unit): Snackbar {
    val ctx = requireContext()
    val snackbar = Snackbar.make(requireView(), text, Snackbar.LENGTH_LONG)
        .setBackgroundTint(ContextCompat.getColor(ctx, R.color.pf_banner))
        .setTextColor(ContextCompat.getColor(ctx, R.color.pf_on_primary))
        .setActionTextColor(ContextCompat.getColor(ctx, R.color.pf_on_primary_soft))
        .setAction(R.string.undo) { undo(it) }
    snackbar.anchorView = anchor
    snackbar.aboveSystemBars().show()
    return snackbar
}
