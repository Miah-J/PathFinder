package ke.ac.strathmore.pathfinder.ui

import android.graphics.Color
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.fragment.app.Fragment
import androidx.transition.Fade
import androidx.transition.Transition
import com.google.android.material.transition.MaterialContainerTransform
import ke.ac.strathmore.pathfinder.R

/*
 * Card becomes screen (play, behind R.bool.pf_container_transform). Opening a family from its Matches card grows the
 * card into the family screen with a MaterialContainerTransform over Motion.CONTAINER, and a plain back (the Back
 * button, or a back gesture on Android 13 and earlier) shrinks it into the card again.
 *
 * Material's container transform cannot be scrubbed, so the predictive back gesture is our own: while the thumb moves
 * the whole screen shrinks toward Motion.BACK_SCALE, slides away from the edge and rounds its corners (backPose). Let
 * go early and it springs back on Motion.SETTLE. Commit and the shrunk screen fades out over Matches, which grows back
 * in place; the transform does not run then, because it would start from the full-size screen and jump.
 */

/** Sets the family screen's transitions for a card-to-screen transform (see the file comment). */
fun Fragment.containerTransformIn() {
    val surface = requireContext().getColor(R.color.pf_bg)
    fun transform() = MaterialContainerTransform().apply {
        drawingViewId = R.id.nav_host
        duration = Motion.CONTAINER
        scrimColor = Color.TRANSPARENT
        setAllContainerColors(surface)
    }
    sharedElementEnterTransition = transform()
    sharedElementReturnTransition = transform()
    // The transform carries the whole screen: nothing else of it moves on the way in.
    enterTransition = null
    returnTransition = null
    exitTransition = null
    reenterTransition = null
}

/**
 * The family screen's own predictive back, for the container transform (see the file comment). [target] is the view
 * that shrinks, the screen's root; [onFade] hears of the fade that ends a committed gesture; [leave] pops the screen.
 */
class ContainerBack(
    private val fragment: Fragment,
    private val target: () -> View?,
    private val onFade: (Transition) -> Unit,
    private val leave: () -> Unit
) : OnBackPressedCallback(true) {

    private var startY = 0f
    private var fromLeft = true
    private var gesture = false
    private var radius = 0f

    private val rounded = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) =
            outline.setRoundRect(0, 0, view.width, view.height, radius)
    }

    override fun handleOnBackStarted(backEvent: BackEventCompat) {
        val view = target() ?: return
        gesture = true
        startY = backEvent.touchY
        fromLeft = backEvent.swipeEdge == BackEventCompat.EDGE_LEFT
        view.outlineProvider = rounded
        view.clipToOutline = true
    }

    override fun handleOnBackProgressed(backEvent: BackEventCompat) {
        val view = target() ?: return
        if (!gesture) return
        val pose = backPose(
            backEvent.progress, fromLeft, view.width, backEvent.touchY - startY,
            edgeMargin = EDGE_MARGIN.dpF, maxRadius = CORNER.dpF
        )
        view.scaleX = pose.scale
        view.scaleY = pose.scale
        view.translationX = pose.translationX
        view.translationY = pose.translationY
        radius = pose.cornerRadius
        view.invalidateOutline()
    }

    override fun handleOnBackCancelled() {
        val view = target()
        gesture = false
        if (view == null) return
        view.springTo(DynamicAnimation.SCALE_X, 1f, Motion.SETTLE)
        view.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.SETTLE)
        view.springTo(DynamicAnimation.TRANSLATION_X, 0f, Motion.SETTLE)
        view.springTo(DynamicAnimation.TRANSLATION_Y, 0f, Motion.SETTLE)
        radius = 0f
        view.invalidateOutline()
        view.clipToOutline = false
    }

    override fun handleOnBackPressed() {
        isEnabled = false
        if (gesture) {
            // Fade the shrunk screen out where it is; the transform would start from full size and jump.
            fragment.sharedElementReturnTransition = null
            val fade = Fade(Fade.OUT).setDuration(Motion.EXIT)
            fragment.returnTransition = fade
            onFade(fade)
        }
        gesture = false
        leave()
    }

    private companion object {
        const val EDGE_MARGIN = 8f
        const val CORNER = 28f
    }
}
