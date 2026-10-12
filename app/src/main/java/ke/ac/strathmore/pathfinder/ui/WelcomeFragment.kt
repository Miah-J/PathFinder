package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentWelcomeBinding

class WelcomeFragment : Fragment(R.layout.fragment_welcome) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentWelcomeBinding.bind(view)

        // The one orchestrated moment on this screen: routes draw in from "You".
        val routes = AnimatedVectorDrawableCompat.create(requireContext(), R.drawable.avd_route_map)
        b.routeMap.setImageDrawable(routes)
        if (requireContext().motionEnabled()) routes?.start()
        else b.routeMap.setImageResource(R.drawable.route_map)

        b.btnStart.setOnClickListener { findNavController().navigate(R.id.toAbout) }
    }
}
