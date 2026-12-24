package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import androidx.core.animation.doOnEnd
import androidx.core.view.doOnPreDraw
import androidx.recyclerview.widget.RecyclerView

/**
 * The focal moment: matching hands over to the results in one move (motion reference, scene 1). The header leaves
 * while the route slides up into its place; "Your matches" arrives; then the trunk grows from "You" and each family's
 * row arrives as the line reaches its stop.
 *
 * [onThirdFamily] runs as the line reaches the third family, which is when the bottom bar comes in, and [onFinished]
 * once the route is drawn. Neither runs after [release].
 */
internal class MatchesReveal(
    private val list: RecyclerView,
    private val adapter: MatchesAdapter,
    private val route: RouteDecoration,
    private val onThirdFamily: () -> Unit,
    private val onFinished: () -> Unit
) {
    /** True while the route is drawing itself; data arriving meanwhile waits for the end. */
    var isRunning = false
        private set
    private var familiesReached = 0
    private var trunk: ValueAnimator? = null
    private var released = false

    /**
     * Draws the route, coming from [previous]. [submit] swaps the skeleton for the results, once the place of "You"
     * is known: from the loading view the route starts there and slides into its new place. From Pending, "Your
     * matches" and "You" came in with the screen and stay put; only the route grows.
     */
    fun start(previous: MatchesUi?, submit: () -> Unit) {
        isRunning = true
        familiesReached = 0
        val youBefore = if (previous is MatchesUi.Loading) originTop() else null
        submit()
        route.skeleton = false
        route.onStopReached = ::onStopReached
        route.progress = 0f
        list.doOnPreDraw {
            if (released) return@doOnPreDraw
            slideFrom(youBefore)
            if (previous != MatchesUi.Pending) dropHeading()
            growTrunk(trunkDelayAfter(previous))
        }
    }

    /** Slides the route up from where "You" sat ([youBefore]) into its new place. */
    private fun slideFrom(youBefore: Float?) {
        val youAfter = originTop()
        if (youBefore == null || youAfter == null) return
        list.translationY = youBefore - youAfter
        list.animate().translationY(0f).setStartDelay(0).setDuration(Motion.ROUTE_SETTLE)
            .setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
    }

    private fun dropHeading() {
        val header = list.findViewHolderForAdapterPosition(0)?.itemView ?: return
        header.alpha = 0f
        header.translationY = HEADER_DROP.dpF
        header.animate().alpha(1f).translationY(0f).setStartDelay(Motion.HEADER_HANDOVER)
            .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
    }

    private fun growTrunk(delay: Long) {
        trunk = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = delay
            duration = Motion.TRUNK
            interpolator = Motion.EMPHASIZED_DECELERATE
            addUpdateListener { route.progress = it.animatedValue as Float }
            // release removes this listener before cancelling, so it never runs on a destroyed view.
            doOnEnd { finish() }
            start()
        }
    }

    /** The line reached [position]: its stop pops and its row arrives. */
    private fun onStopReached(position: Int) {
        if (released) return
        route.popStop(position)
        // Look the row up now rather than when the reveal started: the list may have scrolled and reused views.
        adapter.reveal(position, list.findViewHolderForAdapterPosition(position))
        if (adapter.strengthAt(position) != Strength.ORIGIN && ++familiesReached == NAV_BAR_AFTER_STOPS) {
            onThirdFamily()
        }
    }

    private fun finish() {
        isRunning = false
        route.onStopReached = null
        adapter.endReveal(list)
        onFinished()
    }

    /** The top of the "You are here" row in the window, or null when it is off screen. */
    private fun originTop(): Float? {
        val row = (0 until list.childCount).map(list::getChildAt).firstOrNull { child ->
            val position = list.getChildAdapterPosition(child)
            position != RecyclerView.NO_POSITION && adapter.strengthAt(position) == Strength.ORIGIN
        } ?: return null
        val location = IntArray(2)
        row.getLocationInWindow(location)
        return location[1].toFloat()
    }

    fun release() {
        released = true
        // Listeners first: cancelling would otherwise run the end action on a view that is going away.
        trunk?.removeAllListeners()
        trunk?.removeAllUpdateListeners()
        trunk?.cancel()
        trunk = null
    }

    private companion object {
        /** How far below its place "Your matches" starts, in dp. */
        const val HEADER_DROP = 10f
    }
}
