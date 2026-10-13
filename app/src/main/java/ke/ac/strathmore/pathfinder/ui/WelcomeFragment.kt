package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentWelcomeBinding

class WelcomeFragment : Fragment(R.layout.fragment_welcome) {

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
        b.btnStart.setOnClickListener { findNavController().navigate(R.id.toAbout) }
        if (requireContext().fontScale >= VERY_LARGE_TEXT) stackSteps(b)

        // The one orchestrated moment on this screen, played once: routes draw out from "You",
        // the end stops pop as each line arrives, labels slide in, then the steps and the button rise.
        val animate = requireContext().motionEnabled() && savedInstanceState == null
        if (!animate) {
            b.routeMap.setImageResource(R.drawable.route_map)
            return
        }
        val routes = AnimatedVectorDrawableCompat.create(requireContext(), R.drawable.avd_route_map)
        b.routeMap.setImageDrawable(routes)
        routes?.start()

        listOf(b.labelLow, b.labelMid, b.labelTop).forEachIndexed { i, label ->
            label.alpha = 0f
            label.translationX = 8f.dpF
            label.animate().alpha(1f).translationX(0f)
                .setStartDelay(800L + i * Motion.STAGGER)
                .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
        }
        rise(b.steps.children.toList(), startDelay = 1060, distance = 8f.dpF)
        rise(listOf(b.btnStart, b.note), startDelay = 1400, distance = 10f.dpF)
    }
}
