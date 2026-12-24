package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import androidx.transition.Transition
import androidx.transition.TransitionListenerAdapter
import com.google.android.material.transition.MaterialElevationScale
import com.google.android.material.transition.MaterialSharedAxis
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/*
 * How Matches arrives, opens a family, goes back to Skills, and what it does with the bottom bar meanwhile.
 */

/**
 * Whether the screen has finished arriving. [entered] is false while its entering transition still runs on a run
 * started here, when matching is on the phone: the results wait for it so the route draws itself in full view
 * ([reduce]). Kept by the fragment, not its view.
 */
internal class MatchesEntrance(private val fragment: Fragment) {
    private val _entered = MutableStateFlow(true)
    val entered: StateFlow<Boolean> = _entered.asStateFlow()

    /**
     * Holds this run's results until [transition] has brought the screen in. A transition that never reports its end
     * (the system skipped it) lets them through once it should have finished.
     */
    fun waitFor(transition: Transition) {
        _entered.value = false
        transition.addListener(object : TransitionListenerAdapter() {
            override fun onTransitionEnd(transition: Transition) {
                _entered.value = true
            }

            override fun onTransitionCancel(transition: Transition) {
                _entered.value = true
            }
        })
        fragment.lifecycleScope.launch {
            delay(Motion.SCREEN + ENTRANCE_SLACK_MS)
            _entered.value = true
        }
    }

    private companion object {
        /** How long past the entering transition's length its results wait at most if its end never comes. */
        const val ENTRANCE_SLACK_MS = 100L
    }
}

/**
 * Shows or hides the bottom bar, but only while Matches is the current screen. Its view can outlive that: a reveal
 * still drawing while Career family opens over it, or a back swipe from Career family that builds this view for its
 * preview and is then let go. Either would otherwise bring the bar back over Career family. The request is kept and
 * applied if Matches becomes the current screen. Made with the screen's view and gone with it.
 */
internal class MatchesNavBar(private val fragment: Fragment) {
    /** What this view last asked for, or null before it has asked. */
    private var wanted: Boolean? = null
    private var released = false
    private val becameCurrent = NavController.OnDestinationChangedListener { _, destination, _ ->
        if (matchesOwnsNavBar(destination.id)) wanted?.let(::apply)
    }

    init {
        fragment.findNavController().addOnDestinationChangedListener(becameCurrent)
    }

    fun setShown(shown: Boolean) {
        if (released) return
        wanted = shown
        if (matchesOwnsNavBar(fragment.findNavController().currentDestination?.id)) apply(shown)
    }

    private fun apply(shown: Boolean) {
        (fragment.activity as? MainActivity)?.setNavBarShown(shown)
    }

    fun release() {
        released = true
        fragment.findNavController().removeOnDestinationChangedListener(becameCurrent)
    }
}

/**
 * Opens a family from its card. With the container transform on (play, R.bool.pf_container_transform) the tapped card
 * grows into the family pager while Matches sinks back a little, and it rises again on the way back; the screen's
 * usual fade through comes back once that return has started. Kept by the fragment, not its view: the view is rebuilt
 * while a family is open.
 */
internal class MatchesCardTransform(private val fragment: Fragment) {
    /** A family opened with the container transform is on top: on the way back this screen waits for its card. */
    private var returning = false

    fun open(label: String, card: View) {
        val nav = fragment.findNavController()
        if (nav.currentDestination?.id != R.id.matchesFragment) return
        val action = fragment.familyAction(R.id.toFamily, R.id.toFamilyPager)
        val transform = action == R.id.toFamilyPager && useContainerTransform(
            flag = fragment.resources.getBoolean(R.bool.pf_container_transform),
            motion = fragment.requireContext().motionEnabled(),
            fromMatches = true,
            restored = false
        )
        if (!transform) {
            nav.navigateFrom(R.id.matchesFragment, action, bundleOf("family" to label))
            return
        }
        fragment.exitTransition = MaterialElevationScale(false).setDuration(Motion.CONTAINER)
        fragment.reenterTransition = MaterialElevationScale(true).setDuration(Motion.CONTAINER)
        returning = true
        val extras = FragmentNavigatorExtras(card to familyTransitionName(label))
        nav.navigate(action, bundleOf("family" to label, FamilyPagerFragment.ARG_TRANSFORM to true), null, extras)
    }

    /** The view was built again: the card must be laid out before the transform can shrink the family into it. */
    fun onViewCreated(view: View) {
        if (!returning) return
        fragment.postponeEnterTransition(Motion.CONTAINER, TimeUnit.MILLISECONDS)
        view.postDelayed(::finishReturn, Motion.CONTAINER)
    }

    /** The results are in [list], so the return can start once their cards are laid out. */
    fun onResultsSubmitted(list: View) {
        if (!returning) return
        list.doOnPreDraw {
            fragment.startPostponedEnterTransition()
            list.post(::finishReturn)
        }
    }

    /** Once the return from a card has started, other screens get the usual fade through again. */
    private fun finishReturn() {
        if (!returning) return
        returning = false
        fragment.startPostponedEnterTransition()
        fragment.fadeThrough()
    }
}

/**
 * A first run that was cancelled or failed: back to Skills with the picks intact and About underneath, moving backward
 * as a back press would. The run cleared the stack, so the two screens are added again.
 */
internal fun Fragment.returnToSkills() {
    val nav = findNavController()
    if (requireContext().motionEnabled()) {
        exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).setDuration(Motion.SCREEN)
        // Skills sets a forward entrance when it is created; turn it round so it arrives from the left.
        parentFragmentManager.registerFragmentLifecycleCallbacks(EnterSkillsBackward(), false)
    }
    nav.navigate(R.id.aboutFragment, null, navOptions { popUpTo(R.id.nav_graph) { inclusive = true } })
    nav.navigate(R.id.skillsFragment)
}

private class EnterSkillsBackward : FragmentManager.FragmentLifecycleCallbacks() {
    override fun onFragmentCreated(fm: FragmentManager, f: Fragment, savedInstanceState: Bundle?) {
        if (f !is SkillsFragment) return
        f.enterTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).setDuration(Motion.SCREEN)
        fm.unregisterFragmentLifecycleCallbacks(this)
    }
}
