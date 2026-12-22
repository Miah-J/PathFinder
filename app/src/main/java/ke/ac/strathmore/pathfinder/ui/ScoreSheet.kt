package ke.ac.strathmore.pathfinder.ui

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.activityViewModels
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.ScoreReading
import ke.ac.strathmore.pathfinder.databinding.SheetScoresBinding
import java.text.NumberFormat

/**
 * "How to read your scores", opened from the closest-match card. It says what a score is and is not, how often the top
 * family was right at a score like this one (only when calibration.json has a band for it), the early-career caveat
 * (only for two years of coding or fewer) and how the comparison is made.
 */
class ScoreSheet : BottomSheetDialogFragment() {

    private val vm: AppViewModel by activityViewModels()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        // The text is short, so the sheet opens fully rather than at a half-height peek; large type scrolls inside it.
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        // With animations removed the sheet appears and goes away at once, like every other motion in the app.
        if (!requireContext().motionEnabled()) dialog.window?.setWindowAnimations(0)
        return dialog
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val b = SheetScoresBinding.inflate(inflater, container, false)
        val args = requireArguments()
        val topScore = args.getInt(ARG_TOP_SCORE)
        val years = args.getInt(ARG_YEARS)
        val modelVersion = args.getString(ARG_MODEL_VERSION)

        ViewCompat.setAccessibilityHeading(b.title, true)
        ViewCompat.setAccessibilityHeading(b.worksTitle, true)
        ViewCompat.setAccessibilityPaneTitle(b.root, getString(R.string.score_sheet_title))

        // The figure belongs to the model that was measured, so it is shown only for a run that model scored.
        vm.repo.calibrations.forVersion(modelVersion).bandForRun(topScore, modelVersion)?.let { band ->
            b.calibration.text =
                getString(R.string.score_sheet_calibration, band.min, band.max, ScoreReading.timesInTen(band))
            b.calibration.isVisible = true
        }
        b.earlyCareer.isVisible = ScoreReading.showsEarlyCareerCaveat(years)
        b.compared.text = getString(
            R.string.score_sheet_compared, NumberFormat.getIntegerInstance().format(vm.repo.skillCatalog.trainRows)
        )
        b.btnClose.setOnClickListener { dismiss() }
        return b.root
    }

    companion object {
        private const val TAG = "score_sheet"
        private const val ARG_TOP_SCORE = "top_score"
        private const val ARG_YEARS = "years"
        private const val ARG_MODEL_VERSION = "model_version"

        /**
         * Shows the sheet for a run whose closest match scored [topScore], with [years] of coding. [modelVersion] is
         * the model that scored the run (null when it was not recorded).
         */
        fun show(manager: FragmentManager, topScore: Int, years: Int, modelVersion: String?) {
            if (manager.findFragmentByTag(TAG) != null) return
            ScoreSheet().apply {
                arguments = bundleOf(ARG_TOP_SCORE to topScore, ARG_YEARS to years, ARG_MODEL_VERSION to modelVersion)
            }.show(manager, TAG)
        }
    }
}
