package ke.ac.strathmore.pathfinder.ui

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.databinding.ItemCompareChoiceBinding
import ke.ac.strathmore.pathfinder.databinding.SheetCompareBinding
import kotlinx.coroutines.launch

/**
 * Picks the family to compare [ARG_FIRST] with, from the run on screen in rank order. The screen that shows it hears
 * the pick through [listen], which also works when either was rebuilt while the sheet was open.
 */
class CompareSheet : BottomSheetDialogFragment() {

    private val vm: AppViewModel by activityViewModels()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        // Opens fully, as the other sheets do; large type scrolls inside it.
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        if (!requireContext().motionEnabled()) dialog.window?.setWindowAnimations(0)
        return dialog
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val b = SheetCompareBinding.inflate(inflater, container, false)
        val first = requireArguments().getString(ARG_FIRST).orEmpty()
        b.title.text = getString(R.string.compare_sheet_title, inlineName(vm.repo.catalog.displayName(first)))
        ViewCompat.setAccessibilityHeading(b.title, true)
        ViewCompat.setAccessibilityPaneTitle(b.root, b.title.text)
        b.btnCancel.setOnClickListener { dismiss() }
        // After process death the run is read again, so the list waits for it.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.results.collect { results -> render(b, results, first) }
            }
        }
        return b.root
    }

    private fun render(b: SheetCompareBinding, results: List<Recommendation>, first: String) {
        val chosen = requireArguments().getString(ARG_CHOSEN)
        val words = ScoreWords(requireContext())
        b.choices.removeAllViews()
        compareChoices(results.map { it.label }, first).forEach { label ->
            val score = results.first { it.label == label }.score
            val name = vm.repo.catalog.displayName(label)
            val row = ItemCompareChoiceBinding.inflate(layoutInflater, b.choices, true)
            FamilyLine.of(label)?.let { row.icon.setImageResource(it.icon) }
            row.name.text = inlineName(name)
            row.score.text = scoreText(score, words, R.color.pf_muted)
            row.check.isVisible = label == chosen
            row.root.isSelected = label == chosen
            row.root.contentDescription =
                getString(R.string.compare_score_desc, name, spokenScore(requireContext(), score, words))
            row.root.setOnClickListener {
                setFragmentResult(RESULT, bundleOf(ARG_FIRST to first, ARG_CHOSEN to label))
                dismiss()
            }
        }
    }

    companion object {
        private const val TAG = "compare_sheet"
        private const val RESULT = "compare_pick"
        private const val ARG_FIRST = "first"
        private const val ARG_CHOSEN = "chosen"

        /** Shows the sheet for [first], with [chosen] marked when a comparison is already open. */
        fun show(manager: FragmentManager, first: String, chosen: String? = null) {
            if (manager.findFragmentByTag(TAG) != null || manager.isStateSaved) return
            CompareSheet().apply { arguments = bundleOf(ARG_FIRST to first, ARG_CHOSEN to chosen) }.show(manager, TAG)
        }

        /** Calls [onPick] with both families when one is picked in a sheet that [host] showed. */
        fun listen(host: Fragment, onPick: (first: String, second: String) -> Unit) {
            host.childFragmentManager.setFragmentResultListener(RESULT, host.viewLifecycleOwner) { _, result ->
                val first = result.getString(ARG_FIRST)
                val second = result.getString(ARG_CHOSEN)
                if (first != null && second != null) onPick(first, second)
            }
        }
    }
}

/** Opens Compare from screen [source] when a second family is picked in its sheet. */
fun Fragment.openCompareOnPick(@IdRes source: Int, @IdRes action: Int, before: () -> Unit = {}) =
    CompareSheet.listen(this) { first, second ->
        before()
        findNavController().navigateFrom(source, action, CompareFragment.args(first, second))
    }
