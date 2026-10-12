package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.FragmentMatchesBinding
import kotlinx.coroutines.launch

class MatchesFragment : Fragment(R.layout.fragment_matches) {

    private val vm: AppViewModel by activityViewModels()
    private var animated = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentMatchesBinding.bind(view)
        val adapter = MatchesAdapter(vm.repo.catalog) { label ->
            findNavController().navigate(R.id.toFamily, bundleOf("family" to label))
        }
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = adapter
        b.btnBuild.setOnClickListener { findNavController().navigate(R.id.toStart) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.results.collect { results ->
                    val p = vm.profile()
                    val edu = SkillCatalog.educationById(p.educationId)?.label?.lowercase() ?: "your education"
                    val subtitle = "Based on ${p.skills.size} skills, $edu and ${p.years} ${yearsLabel(p.years)} of coding."
                    adapter.submit(results, p.skills, subtitle, vm.repo.usingDemoModel)
                    b.empty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
                    b.list.visibility = if (results.isEmpty()) View.GONE else View.VISIBLE

                    // One reveal: the route list rises in once per visit.
                    if (results.isNotEmpty() && !animated && requireContext().motionEnabled()) {
                        animated = true
                        b.list.alpha = 0f; b.list.translationY = 24f
                        b.list.animate().alpha(1f).translationY(0f).setDuration(380).start()
                    }
                }
            }
        }
    }
}
