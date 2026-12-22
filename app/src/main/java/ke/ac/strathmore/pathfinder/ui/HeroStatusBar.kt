package ke.ac.strathmore.pathfinder.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import androidx.annotation.ColorRes
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.Fragment
import androidx.transition.Transition
import androidx.transition.TransitionListenerAdapter
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R

/**
 * The status bar over a screen whose hero runs under it (Career family). The [scrim] behind the bar is always opaque,
 * so nothing that scrolls up (Back, Save) ever shows under the icons. While the hero is under the bar the scrim has the
 * hero's colour, which at the top is invisible against the hero itself; as the hero's end passes under the bar it
 * turns to the screen colour and the icons turn dark.
 *
 * Arriving, the hero fades in over the light screen it replaces, so the white icons wait until halfway through the
 * enter transition. Leaving, they turn dark as soon as the return transition starts.
 */
class HeroStatusBar(private val fragment: Fragment, @ColorRes private val heroColour: Int) {

    private var scrim: View? = null
    private var heroHeight: () -> Int = { 0 }
    private var scrollY: () -> Int = { 0 }
    private var darkIcons: Boolean? = null
    /** Counts down to the white status icons halfway through arriving. */
    private var iconTimer: ValueAnimator? = null
    /** True from a fresh entry until the enter transition starts and takes over the status icons. */
    private var waiting = false

    /** Call in onCreate, after the screen's transitions are set. */
    fun watchTransitions() {
        // Counted from when the transition really starts, which a slow phone can delay.
        val enter = (fragment.enterTransition ?: fragment.sharedElementEnterTransition) as? Transition
        enter?.addListener(object : TransitionListenerAdapter() {
            override fun onTransitionStart(transition: Transition, isReverse: Boolean) {
                if (scrim == null || isReverse || !waiting) return
                waiting = false
                changeIconsHalfway { update() }
            }
        })
        // A back swipe that is let go of plays the transition back to its start: the hero is in view again, and so
        // are white icons.
        ((fragment.returnTransition ?: fragment.sharedElementReturnTransition) as? Transition)?.let(::watchReturn)
    }

    /** Call for a return transition set after [watchTransitions], such as the fade that ends a predictive back. */
    fun watchReturn(transition: Transition) {
        transition.addListener(object : TransitionListenerAdapter() {
            override fun onTransitionStart(transition: Transition, isReverse: Boolean) {
                if (scrim == null) return
                iconTimer?.cancel()
                if (!isReverse) setHeroIcons(false)
            }

            override fun onTransitionEnd(transition: Transition, isReverse: Boolean) {
                if (scrim == null) return
                iconTimer?.cancel()
                if (isReverse) update()
            }
        })
    }

    /**
     * Call in onViewCreated. A fresh entry ([freshEntry]) with motion waits for the enter transition. Otherwise (motion
     * off, or the screen rebuilt after a configuration change) the icons are set at once.
     */
    fun attach(scrim: View, heroHeight: () -> Int, scrollY: () -> Int, freshEntry: Boolean) {
        this.scrim = scrim
        this.heroHeight = heroHeight
        this.scrollY = scrollY
        waiting = freshEntry && fragment.enterTransition != null
        if (!waiting) update()
    }

    /** Sets the scrim's colour and the icons for the scroll position now. */
    fun update() {
        val view = scrim ?: return
        val t = scrimToScreen(scrollY(), heroHeight(), view.layoutParams.height, 24f.dpF)
        val context = view.context
        view.setBackgroundColor(ColorUtils.blendARGB(context.getColor(heroColour), context.getColor(R.color.pf_bg), t))
        setHeroIcons(t <= ICONS_TURN_AT)
    }

    /**
     * Runs [change] halfway through a screen transition. The wait is an animator rather than a plain delay, so it
     * stretches with the system animation speed exactly as the transition does.
     */
    private fun changeIconsHalfway(change: () -> Unit) {
        iconTimer?.cancel()
        iconTimer = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.SCREEN / 2
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) { if (!cancelled) change() }
            })
            start()
        }
    }

    /** White status icons while the hero is under the status bar, the theme's icons otherwise. */
    private fun setHeroIcons(overHero: Boolean) {
        val dark = !overHero
        if (dark == darkIcons) return
        darkIcons = dark
        (fragment.activity as? MainActivity)?.setStatusIconsLight(overHero)
    }

    /** Call in onDestroyView: the theme's icons come back. */
    fun detach() {
        iconTimer?.cancel()
        iconTimer = null
        waiting = false
        scrim = null
        (fragment.activity as? MainActivity)?.setStatusIconsLight(false)
        darkIcons = null
    }

    private companion object {
        /** Where in the scrim's blend the status bar icons turn dark: halfway. */
        const val ICONS_TURN_AT = 0.5f
    }
}
