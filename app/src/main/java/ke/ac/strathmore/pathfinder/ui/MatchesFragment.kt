package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import androidx.core.animation.doOnEnd
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.databinding.FragmentMatchesBinding
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MatchesFragment : Fragment(R.layout.fragment_matches) {

    private val vm: AppViewModel by activityViewModels()
    private var animated = false
    private var trunkAnimator: ValueAnimator? = null
    private var route: RouteDecoration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fadeThrough()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentMatchesBinding.bind(view)
        view.padForSystemBars(top = true, bottom = false)
        padForBottomNav()
        val adapter = MatchesAdapter(
            vm.repo.catalog,
            vm.repo.skillCatalog,
            onOpen = { label -> findNavController().navigate(R.id.toFamily, bundleOf("family" to label)) },
            onExplain = { topScore ->
                vm.runProfile.value?.years?.let { ScoreSheet.show(childFragmentManager, topScore, it, vm.resultsModelVersion) }
            }
        )
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = adapter
        // Rows open with a layout transition (MatchesAdapter.toggle); an item animator would fight it.
        b.list.itemAnimator = null
        val route = RouteDecoration(requireContext(), adapter::strengthAt).also { this.route = it }
        b.list.addItemDecoration(route)
        adapter.onExpandedChanged = { label, position ->
            vm.setExpandedFamily(label)
            route.setExpanded(position)
        }
        b.btnBuild.setOnClickListener { findNavController().navigate(R.id.toStart) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // A re-run can bring the same scores from different answers, so the run's profile triggers a redraw too.
                combine(vm.results, vm.runProfile) { results, run -> results to run }.collect { (results, run) ->
                    // The subtitle and "you already have" describe the run these results came from, not the draft.
                    val header = vm.header()
                    val subtitle = header?.let {
                        getString(
                            R.string.matches_subtitle,
                            resources.getQuantityString(R.plurals.skills_count, it.skillCount, it.skillCount),
                            getString(it.educationPhrase),
                            resources.getQuantityString(R.plurals.years_count, it.years, it.years)
                        )
                    }.orEmpty()
                    adapter.restoreExpanded(vm.expandedFamily.value)
                    adapter.submit(results, run?.skills.orEmpty(), subtitle)
                    route.setExpanded(adapter.expandedPosition(), animate = false)
                    b.empty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
                    b.list.visibility = if (results.isEmpty()) View.GONE else View.VISIBLE

                    if (results.isNotEmpty() && !animated && requireContext().motionEnabled()) {
                        animated = true
                        b.list.doOnPreDraw { revealRoute(b.list, route) }
                    }
                }
            }
        }
    }

    /**
     * The one orchestrated reveal on this screen, once per visit: the trunk grows down from "You",
     * each stop pops as the line reaches it, and its row slides in beside it.
     */
    private fun revealRoute(list: RecyclerView, route: RouteDecoration) {
        val rows = HashMap<Int, View>()
        var note: View? = null
        list.children.forEach { child ->
            when (list.getChildViewHolder(child).itemViewType) {
                MatchesAdapter.TYPE_ORIGIN, MatchesAdapter.TYPE_TOP, MatchesAdapter.TYPE_OTHER ->
                    rows[list.getChildAdapterPosition(child)] = child.findViewById(R.id.row) ?: child.findViewById(R.id.label)
                MatchesAdapter.TYPE_NOTE -> note = child
            }
        }
        if (rows.isEmpty()) return
        rows.values.forEach { it.alpha = 0f; it.translationX = 12f.dpF }
        note?.alpha = 0f

        fun slideIn(row: View) = row.animate().alpha(1f).translationX(0f)
            .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()

        route.onStopReached = { position ->
            route.popStop(position)
            rows.remove(position)?.let(::slideIn)
        }
        route.progress = 0f
        trunkAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.TRUNK
            interpolator = Motion.EMPHASIZED_DECELERATE
            addUpdateListener { route.progress = it.animatedValue as Float }
            doOnEnd {
                // Rows whose stop the line never crossed on screen (scrolled away mid-reveal) still arrive.
                rows.values.forEach(::slideIn)
                rows.clear()
                note?.animate()?.alpha(1f)?.setDuration(Motion.ENTER)?.setInterpolator(Motion.EMPHASIZED_DECELERATE)?.start()
            }
            start()
        }
    }

    override fun onDestroyView() {
        trunkAnimator?.cancel()
        trunkAnimator = null
        route?.cancel()
        route = null
        super.onDestroyView()
    }
}
