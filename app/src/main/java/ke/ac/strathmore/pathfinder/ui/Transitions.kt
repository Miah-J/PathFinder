package ke.ac.strathmore.pathfinder.ui

import androidx.fragment.app.Fragment
import androidx.transition.Transition
import com.google.android.material.transition.MaterialFadeThrough
import com.google.android.material.transition.MaterialSharedAxis

/*
 * Screen transitions. Each screen sets its own in onCreate: arriving (enter), leaving forward (exit), coming back
 * (reenter) and leaving backward (return). Material transitions can be scrubbed, so a back swipe previews the screen
 * behind and follows the finger, and letting go early puts everything back. The curve is Material's emphasized easing,
 * which these transitions read from the theme. With animations off a screen sets none, and navigation cuts at once.
 *
 * A screen's root needs android:transitionGroup="true" so it moves as one piece rather than view by view.
 */

/** Steps of one flow, such as About you and Skills: forward slides left, back slides right. */
fun Fragment.sharedAxisX() = setScreenTransitions { forward -> MaterialSharedAxis(MaterialSharedAxis.X, forward) }

/** Opening a detail, such as a career family: forward zooms in, back zooms out. */
fun Fragment.sharedAxisZ() = setScreenTransitions { forward -> MaterialSharedAxis(MaterialSharedAxis.Z, forward) }

/** Moving between top-level screens, such as Matches and Saved: one fades out, then the other fades in. */
fun Fragment.fadeThrough() = setScreenTransitions { MaterialFadeThrough() }

/** Arriving and leaving cut at once. */
fun Fragment.noTransitions() {
    enterTransition = null
    exitTransition = null
    reenterTransition = null
    returnTransition = null
}

private fun Fragment.setScreenTransitions(make: (forward: Boolean) -> Transition) {
    if (!requireContext().motionEnabled()) {
        noTransitions()
        return
    }
    enterTransition = make(true).setDuration(Motion.SCREEN)
    exitTransition = make(true).setDuration(Motion.SCREEN)
    reenterTransition = make(false).setDuration(Motion.SCREEN)
    returnTransition = make(false).setDuration(Motion.SCREEN)
}
