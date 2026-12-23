package ke.ac.strathmore.pathfinder.ui

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.MatchesHeader
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.databinding.ItemRoleBinding
import ke.ac.strathmore.pathfinder.databinding.SheetRunBinding
import kotlinx.coroutines.launch

/** What the run sheet can show for a stored run. */
internal sealed interface RunView {
    /** The run as stored: its families in score order and the profile it was made from. */
    data class Shown(val families: List<Recommendation>, val profile: Profile) : RunView

    /** The stored JSON can't be read (a damaged row). The sheet says so instead of crashing. */
    data object Unreadable : RunView
}

/**
 * Reads [run] with the repository's decoders. Any failure to decode, a missing field or an empty result list makes the
 * run [RunView.Unreadable]: runs from every version share one stored shape, but a damaged row must never crash Saved.
 */
internal fun readRun(
    run: RunEntity,
    decodeResults: (String) -> List<Recommendation>?,
    decodeProfile: (String) -> Profile?
): RunView = try {
    val families = decodeResults(run.resultsJson)?.filterNotNull()?.sortedByDescending { it.score }
    val profile = decodeProfile(run.profileJson)
    // Gson fills fields without Kotlin's null checks, so a label typed non-null can still be null here.
    @Suppress("SENSELESS_COMPARISON")
    val missingLabel = families?.any { it.label == null } == true
    if (families.isNullOrEmpty() || profile == null || missingLabel) RunView.Unreadable
    else RunView.Shown(families, profile)
} catch (e: RuntimeException) {
    RunView.Unreadable
}

/**
 * True when the run records a model other than [current], the one this build ships. A run with no recorded model is
 * unknown, not earlier, so it is not flagged.
 */
internal fun scoredByEarlierModel(runModel: String?, current: String): Boolean =
    !runModel.isNullOrEmpty() && runModel != current

/**
 * True when the run records a model this build does not match with ([isCurrent] false for it). The play flavour has
 * two current models (with and without wants), so a run from either is not an earlier one.
 */
internal fun scoredByEarlierModel(runModel: String?, isCurrent: (String) -> Boolean): Boolean =
    !runModel.isNullOrEmpty() && !isCurrent(runModel)

/**
 * An earlier run, opened from a row of "How your matches moved". Everything comes from the run as stored in Room, so it
 * opens offline. Only the run's uuid is an argument: after rotation or process death the sheet finds the run again.
 */
class RunSheet : BottomSheetDialogFragment() {

    private val vm: AppViewModel by activityViewModels()
    private var shown = false

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        // Opens fully, as the score sheet does; large type scrolls inside it.
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        if (!requireContext().motionEnabled()) dialog.window?.setWindowAnimations(0)
        return dialog
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val b = SheetRunBinding.inflate(inflater, container, false)
        listOf(b.title, b.matchesTitle, b.skillsTitle).forEach { ViewCompat.setAccessibilityHeading(it, true) }
        b.btnClose.setOnClickListener { dismiss() }
        val uuid = requireArguments().getString(ARG_UUID)
        shown = false
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.runs.collect { runs ->
                    val run = runs.firstOrNull { it.uuid == uuid }
                    when {
                        run != null && !shown -> {
                            shown = true
                            render(b, run)
                        }
                        // The list is loaded and the run is gone: nothing to show.
                        run == null && runs.isNotEmpty() -> dismissAllowingStateLoss()
                    }
                }
            }
        }
        return b.root
    }

    private fun render(b: SheetRunBinding, run: RunEntity) {
        b.title.text = runDate(run.createdAt)
        ViewCompat.setAccessibilityPaneTitle(b.root, b.title.text)
        when (val view = readRun(run, vm.repo::decodeResults, vm.repo::decodeProfile)) {
            RunView.Unreadable -> {
                b.subtitle.isVisible = false
                b.details.isVisible = false
                b.unreadable.isVisible = true
            }
            is RunView.Shown -> {
                val header = MatchesHeader.of(view.profile)
                b.subtitle.text = getString(
                    R.string.matches_subtitle,
                    resources.getQuantityString(R.plurals.skills_count, header.skillCount, header.skillCount),
                    getString(header.educationPhrase),
                    resources.getQuantityString(R.plurals.years_count, header.years, header.years)
                )
                b.earlierModel.isVisible = scoredByEarlierModel(run.modelVersion, vm.repo.calibrations::isCurrent)
                renderFamilies(b, view.families)
                renderSkills(b, view.profile)
            }
        }
    }

    /** The six families on a small route, top first, built from the timeline's own row and stops. */
    private fun renderFamilies(b: SheetRunBinding, families: List<Recommendation>) {
        val catalog = vm.repo.catalog
        b.families.removeAllViews()
        families.forEachIndexed { i, family ->
            val row = ItemRoleBinding.inflate(layoutInflater, b.families, false)
            val name = inlineName(catalog.displayName(family.label))
            row.name.text = name
            row.value.visibility = View.VISIBLE
            row.value.text = "${family.score}%"
            row.desc.visibility = View.GONE
            // The sheet is the same colour as a row card, so a shadowed card shows only its shadow. Records here are
            // soft-filled instead, like "Skills to build next": not tappable, so no outline either.
            row.card.setBackgroundResource(R.drawable.bg_soft)
            row.card.elevation = 0f
            if (i == 0) {
                row.meta.visibility = View.VISIBLE
                row.metaLeft.text = getString(R.string.closest_match)
                row.stop.setBackgroundResource(R.drawable.stop_small_filled)
            }
            val lp = row.line.layoutParams as FrameLayout.LayoutParams
            if (i == 0) lp.topMargin = 25.dp
            if (i == families.lastIndex) lp.height = 25.dp - lp.topMargin
            row.line.visibility = if (families.size > 1) View.VISIBLE else View.INVISIBLE
            row.line.layoutParams = lp
            row.root.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            row.root.contentDescription = getString(
                if (i == 0) R.string.run_family_top_desc else R.string.run_family_desc, name, family.score
            )
            b.families.addView(row.root)
        }
    }

    private fun renderSkills(b: SheetRunBinding, profile: Profile) {
        val labels = profile.skills.map { vm.repo.skillCatalog.label(it) }
        b.skills.removeAllViews()
        labels.forEach { label ->
            val chip = layoutInflater.inflate(R.layout.chip_static, b.skills, false) as Chip
            chip.text = label
            chip.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            b.skills.addView(chip)
        }
        b.skills.contentDescription = resources.joinNatural(labels)
        b.skills.isVisible = labels.isNotEmpty()
        b.skillsTitle.isVisible = labels.isNotEmpty()
    }

    companion object {
        private const val TAG = "run_sheet"
        private const val ARG_UUID = "run_uuid"

        /** Shows the sheet for the stored run with this [uuid], unless one is already showing. */
        fun show(manager: FragmentManager, uuid: String) {
            if (manager.findFragmentByTag(TAG) != null) return
            RunSheet().apply { arguments = bundleOf(ARG_UUID to uuid) }.show(manager, TAG)
        }
    }
}
