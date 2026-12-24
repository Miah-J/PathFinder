package ke.ac.strathmore.pathfinder.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentWelcomeBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WelcomeFragment : Fragment(R.layout.fragment_welcome) {

    companion object {
        /** Set when "Delete everything" has just brought the user back here. */
        const val ARG_DELETED = "deleted"

        /** Steps rise once the first routes are out; the button and then the note finish by WELCOME_CTA_BY. */
        private const val STEPS_AT = Motion.SPLASH_FADE + Motion.ENTER
        private const val CTA_AT = Motion.SPLASH_FADE + Motion.WELCOME_CTA_BY - Motion.ENTER - Motion.STAGGER
        /**
         * If another window still holds focus by now, the finished screen shows instead of waiting for a touch. A slow
         * emulator's cold start reached focus within 3 s of the screen being created, so this leaves room for slow phones.
         */
        private const val FOCUS_TIMEOUT = 6000L
    }

    private val vm: AppViewModel by activityViewModels()
    /** The intro plays once per launch, not again when the user comes back from About. */
    private var played = false
    private var focusListener: ViewTreeObserver.OnWindowFocusChangeListener? = null
    private var focusTimeout: Job? = null

    /**
     * Runs [onFocus] once the window has focus, or [onTimeout] if it doesn't get it in time. The listener sits on the
     * window's decor view: this screen's views leave the window before onDestroyView, and a listener added through them
     * could not be removed after that. A returning user's Welcome is replaced before focus, so that path is common.
     */
    private fun onceVisible(onFocus: () -> Unit, onTimeout: () -> Unit) {
        val decor = requireActivity().window.decorView
        if (decor.hasWindowFocus()) return onFocus()
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                stopWaiting()
                onFocus()
            }
        }
        focusListener = listener
        decor.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        focusTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(FOCUS_TIMEOUT)
            focusTimeout = null
            stopWaiting()
            onTimeout()
        }
    }

    private fun stopWaiting() {
        focusListener?.let { activity?.window?.decorView?.viewTreeObserver?.removeOnWindowFocusChangeListener(it) }
        focusListener = null
        focusTimeout?.cancel()
        focusTimeout = null
    }

    override fun onDestroyView() {
        stopWaiting()
        super.onDestroyView()
    }

    /**
     * The intro plays only with motion on and nobody exploring by touch. TalkBack's touch exploration sends hover events,
     * which never reach the touch listener that ends the intro, and it can't find the button while it is at alpha 0.
     */
    private fun introAllowed(context: Context): Boolean =
        context.motionEnabled() &&
            context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled != true

    /** The views that rise in after the map: the three steps, the button and the note. */
    private fun entering(b: FragmentWelcomeBinding): List<View> = b.steps.children.toList() + listOf(b.btnStart, b.note)

    /** Ends the intro at once: the finished map, with the steps, button and note in place. */
    private fun showAll(b: FragmentWelcomeBinding) {
        stopWaiting()
        b.routeMap.finish()
        entering(b).forEach {
            it.animate().cancel(); it.alpha = 1f; it.translationY = 0f
        }
    }

    /** Any touch ends the intro. The listener only watches: it never consumes the touch, so it is not a click. */
    @SuppressLint("ClickableViewAccessibility")
    private fun finishOnTouch(b: FragmentWelcomeBinding) {
        b.root.setOnTouchListener { root, _ ->
            root.setOnTouchListener(null)
            showAll(b)
            false
        }
    }

    /**
     * At very large text the three steps don't fit side by side without breaking words, so they stack:
     * number left, label right, joined by a vertical line through the numbers.
     */
    private fun stackSteps(b: FragmentWelcomeBinding) {
        b.steps.orientation = LinearLayout.VERTICAL
        b.steps.children.forEachIndexed { i, item ->
            item as LinearLayout
            item.orientation = LinearLayout.HORIZONTAL
            item.gravity = Gravity.CENTER_VERTICAL
            item.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { if (i > 0) topMargin = 12.dp }
            val label = item.getChildAt(1) as TextView
            label.gravity = Gravity.START
            label.layoutParams = (label.layoutParams as LinearLayout.LayoutParams).apply { topMargin = 0; marginStart = 14.dp }
        }
        // Vertical connector through the 32dp number circles: centred at 16dp, from the first centre to the last.
        b.stepsLine.layoutParams = FrameLayout.LayoutParams(2.dp, FrameLayout.LayoutParams.MATCH_PARENT).apply {
            marginStart = 15.dp; topMargin = 16.dp; bottomMargin = 16.dp
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentWelcomeBinding.bind(view)
        view.padForSystemBars(top = true, bottom = true)
        // Welcome opens every time the app starts. Someone who has run PathFinder before goes on to their matches
        // (they open offline too); someone new builds a profile. The splash waits until this is known, so the first
        // frame already shows the right button.
        viewLifecycleOwner.lifecycleScope.launch {
            val returning = vm.hasEarlierRun.filterNotNull().first()
            b.btnStart.setText(if (returning) R.string.welcome_cta_returning else R.string.welcome_cta)
            b.note.isVisible = !returning
        }
        if (arguments?.getBoolean(ARG_DELETED) == true) {
            arguments?.remove(ARG_DELETED) // said once, not again when About is left
            if (savedInstanceState == null) pfSnackbar(R.string.privacy_deleted, anchor = b.btnStart).show()
        }
        b.btnStart.setOnClickListener {
            val next = if (vm.hasEarlierRun.value == true) R.id.toMatchesFromWelcome else R.id.toAbout
            findNavController().navigateFrom(R.id.welcomeFragment, next)
        }
        // Wakes the model API while the student fills in the profile, so their first match answers sooner.
        vm.warmUp()
        if (requireContext().fontScale >= VERY_LARGE_TEXT) stackSteps(b)

        // The one orchestrated moment on this screen, played once: the routes draw out from "You" one by one, each
        // stop pops and its label fades in as its line arrives. The steps and the button are in place by 900 ms,
        // and any touch finishes the intro at once.
        if (played || !introAllowed(requireContext()) || savedInstanceState != null) {
            showAll(b)
            return
        }
        played = true
        // Hold the first frame until the window has focus, which comes as the system splash lets go;
        // otherwise the intro plays behind a splash whose length varies from launch to launch.
        b.routeMap.prepare()
        entering(b).forEach { it.alpha = 0f }
        onceVisible(
            onFocus = {
                // Animations can be turned off, battery saver come on or TalkBack start while the splash is up.
                if (!introAllowed(view.context)) {
                    showAll(b)
                } else {
                    b.routeMap.play(startDelay = Motion.SPLASH_FADE)
                    rise(b.steps.children.toList(), startDelay = STEPS_AT, distance = 8f.dpF)
                    rise(listOf(b.btnStart, b.note), startDelay = CTA_AT, distance = 10f.dpF)
                }
            },
            onTimeout = { showAll(b) }
        )
        finishOnTouch(b)
    }
}
