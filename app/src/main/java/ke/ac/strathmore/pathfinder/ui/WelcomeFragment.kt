package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentWelcomeBinding

class WelcomeFragment : Fragment(R.layout.fragment_welcome) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentWelcomeBinding.bind(view)
        b.btnStart.setOnClickListener { findNavController().navigate(R.id.toAbout) }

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
                .setStartDelay(800L + i * 60).setDuration(300).setInterpolator(EaseOut).start()
        }
        rise(b.steps.children.toList(), startDelay = 1060, stagger = 80, distance = 8f.dpF, duration = 320)
        rise(listOf(b.btnStart, b.note), startDelay = 1400, stagger = 40, distance = 10f.dpF, duration = 380)
    }
}
