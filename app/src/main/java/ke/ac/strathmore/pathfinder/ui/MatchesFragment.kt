package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import androidx.dynamicanimation.animation.DynamicAnimation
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
                    adapter.submit(results, run?.skills.orEmpty(), subtitle)
                    b.empty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
                    b.list.visibility = if (results.isEmpty()) View.GONE else View.VISIBLE

                    if (results.isNotEmpty() && !animated && requireContext().motionEnabled()) {
                        animated = true
                        b.list.doOnPreDraw { revealRoute(b.list) }
                    }
                }
            }
        }
    }

    /**
     * The one orchestrated reveal on this screen, once per visit: the trunk grows down from "You",
     * each stop pops as the line reaches it, and the rows slide in beside their stops.
     */
    private fun revealRoute(list: RecyclerView) {
        val trunks = mutableListOf<Triple<View, Int, Int>>() // view, top in list, height
        val stops = mutableListOf<View>()
        val rows = mutableListOf<View>()
        var note: View? = null

        list.children.forEach { child ->
            when (list.getChildViewHolder(child).itemViewType) {
                MatchesAdapter.TYPE_ORIGIN, MatchesAdapter.TYPE_TOP, MatchesAdapter.TYPE_OTHER -> {
                    val trunk = child.findViewById<View>(R.id.trunk)
                    trunks += Triple(trunk, child.top + trunk.top, trunk.height)
                    stops += child.findViewById<View>(R.id.stop)
                    rows += child.findViewById<View>(R.id.row) ?: child.findViewById(R.id.label)
                }
                MatchesAdapter.TYPE_NOTE -> note = child
            }
        }
        if (trunks.isEmpty()) return

        val spanTop = trunks.first().second.toFloat()
        val spanBottom = trunks.maxOf { it.second + it.third }.toFloat()
        trunks.forEach { (v, _, _) -> v.pivotY = 0f; v.scaleY = 0f }
        trunkAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.TRUNK
            interpolator = Motion.EMPHASIZED_DECELERATE
            addUpdateListener { a ->
                val y = spanTop + (a.animatedValue as Float) * (spanBottom - spanTop)
                trunks.forEach { (v, top, h) ->
                    v.scaleY = if (h <= 0) 1f else ((y - top) / h).coerceIn(0f, 1f)
                }
            }
            start()
        }

        stops.forEachIndexed { i, s ->
            val delay = 150L + i * 120
            s.alpha = 0f; s.scaleX = 0.4f; s.scaleY = 0.4f
            s.animate().alpha(1f).setStartDelay(delay).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD).start()
            s.postDelayed({
                s.springTo(DynamicAnimation.SCALE_X, 1f, Motion.POP)
                s.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.POP)
            }, delay)
        }
        rows.forEachIndexed { i, r ->
            r.alpha = 0f; r.translationX = 12f.dpF
            r.animate().alpha(1f).translationX(0f)
                .setStartDelay(200L + i * 120)
                .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
        }
        note?.let { n ->
            n.alpha = 0f
            n.animate().alpha(1f).setStartDelay(200L + rows.size * 120)
                .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
        }
    }

    override fun onDestroyView() {
        trunkAnimator?.cancel()
        trunkAnimator = null
        super.onDestroyView()
    }
}
