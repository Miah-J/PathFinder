package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.engine.MatchEngine
import ke.ac.strathmore.pathfinder.databinding.FragmentCompareBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Compare two families (play): what the run on screen has in common between them, what counts toward one alone, and
 * the skills that would add most to each. Scores are the run's own as stored; the skills and gains are worked out by
 * the phone's model on the run's answers, wants included. CompareState decides everything.
 */
class CompareFragment : Fragment(R.layout.fragment_compare) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentCompareBinding? = null
    private val b get() = _b!!
    private val first: String get() = requireArguments().getString(ARG_FIRST).orEmpty()

    /** The second family, which "Change the second family" replaces. Kept through rotation and process death. */
    private var second = ""

    /** The pair the lines have drawn themselves for, so they don't again on the way back or after a rebuild. */
    private var drawnFor: String? = null
    private var watching: Job? = null
    private val binder by lazy { CompareBinder(requireContext(), vm.repo.catalog, vm.repo.skillCatalog) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisZ()
        second = savedInstanceState?.getString(ARG_SECOND) ?: requireArguments().getString(ARG_SECOND).orEmpty()
        if (savedInstanceState != null) drawnFor = second
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(ARG_SECOND, second)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentCompareBinding.bind(view)
        view.padForSystemBars(top = false, bottom = false) { insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            b.topBar.updatePadding(top = bars.top + 12.dp)
            b.scroll.updatePadding(bottom = bars.bottom)
        }
        b.title.keepWordsWhole(MIN_NAME_SP)
        b.btnBack.setOnClickListener { findNavController().navigateUp() }
        b.btnChange.setOnClickListener { CompareSheet.show(childFragmentManager, first, chosen = second) }
        CompareSheet.listen(this) { _, picked ->
            if (picked == second) return@listen
            second = picked
            b.scroll.scrollTo(0, 0)
            watch()
        }
        watch()
    }

    /** Shows the pair for the run on screen, again whenever that run or the saved scores change. */
    private fun watch() {
        b.title.text = getString(R.string.compare_title, binder.nameOf(first), binder.nameOf(second))
        ViewCompat.setAccessibilityPaneTitle(b.root, b.title.text)
        watching?.cancel()
        watching = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(vm.runProfile, vm.results, vm.saved, vm.hasEarlierRun) { profile, results, saved, hasRun ->
                    fun score(label: String) =
                        compareScore(label, results, saved.firstOrNull { it.label == label }?.score)
                    Inputs(profile, score(first), score(second), loaded = hasRun != null)
                }.distinctUntilChanged().collectLatest(::load)
            }
        }
    }

    private data class Inputs(
        val profile: Profile?, val first: CompareScore, val second: CompareScore, val loaded: Boolean
    )

    private suspend fun load(inputs: Inputs) {
        // The run is read from Room after process death: nothing is shown, right or wrong, until it is here.
        if (!inputs.loaded) return
        val worked = inputs.profile?.let {
            vm.repo.withEngine(it) { engine ->
                if (first !in engine.families || second !in engine.families) return@withEngine null
                compareModel(engine.on(it, first), engine.on(it, second)) to engine.modelVersion
            }
        }
        _b?.let { show(it, worked, inputs) }
    }

    private fun show(binding: FragmentCompareBinding, worked: Pair<CompareModel, String>?, inputs: Inputs) {
        binding.comparison.isVisible = worked != null
        binding.unavailable.isVisible = worked == null
        binding.btnChange.isVisible = true // not before, or it would jump down as the comparison arrives
        if (worked == null) return
        val (model, engineModel) = worked
        binding.earlierModel.isVisible = scoredByEarlierModel(vm.resultsModelVersion, engineModel)
        val skillCount = inputs.profile?.skills?.size ?: 0
        binder.bindRoute(binding.route, model, inputs.first, inputs.second, skillCount, draw = drawnFor != second)
        drawnFor = second
        binder.bindGroups(binding, model)
    }

    private fun MatchEngine.on(profile: Profile, family: String) =
        FamilyEffects(family, effects(profile, family), gains(profile, family))

    override fun onDestroyView() {
        super.onDestroyView()
        watching = null
        _b = null
    }

    companion object {
        private const val ARG_FIRST = "family"
        private const val ARG_SECOND = "second"

        fun args(first: String, second: String): Bundle = bundleOf(ARG_FIRST to first, ARG_SECOND to second)
    }
}
