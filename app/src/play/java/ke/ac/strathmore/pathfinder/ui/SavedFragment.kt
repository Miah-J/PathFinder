package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.ui.journey.JourneyActions
import ke.ac.strathmore.pathfinder.ui.journey.JourneyScreen
import ke.ac.strathmore.pathfinder.ui.journey.JourneyText
import ke.ac.strathmore.pathfinder.ui.journey.JourneyTheme
import ke.ac.strathmore.pathfinder.ui.journey.JourneyUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * The Journey tab: the public app's Saved, grown up. It has the study build's class name because both flavours share
 * one navigation graph. The screen itself is Compose ([JourneyScreen]); this reads the saved families and the runs from
 * Room, and goes where the screen asks. Everything is on the phone, so it needs no connection.
 */
class SavedFragment : Fragment() {

    private val vm: AppViewModel by activityViewModels()
    private var snackbar: Snackbar? = null
    /** Null until both tables have been read, so the empty state never flashes before the runs. */
    private var state by mutableStateOf<JourneyUiState?>(null)
    /** Read again each time the screen starts: "Remove animations" may have changed in between. */
    private var motion by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fadeThrough()
    }

    /**
     * The frame is the screen's root, the view that is padded for the system bars. The ComposeView can't be: Compose
     * puts its own insets listener on it when it is attached, which after a rotation or a theme change is later than ours.
     */
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FrameLayout(requireContext()).apply { addView(journeyView()) }

    private fun journeyView() = ComposeView(requireContext()).apply {
        // An id, so the list's place and the run picked survive a rotation.
        id = R.id.journey
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            val context = LocalContext.current
            val text = remember(context, LocalConfiguration.current) {
                JourneyText(context, vm.repo.catalog::displayName)
            }
            JourneyTheme { state?.let { JourneyScreen(it, text, motion, actions) } }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.padForSystemBars(top = true, bottom = false)
        padForBottomNav()
        openCompareOnPick(R.id.savedFragment, R.id.toCompareFromSaved)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(vm.saved, vm.runs) { saved, runs ->
                    JourneyUiState.of(saved, runs) { vm.repo.decodeResults(it.resultsJson) }
                }.flowOn(Dispatchers.Default).collect { state = it }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        motion = requireContext().motionEnabled()
    }

    private val actions = JourneyActions(
        openFamily = {
            val action = familyAction(R.id.toFamilyFromSaved, R.id.toFamilyPagerFromSaved)
            findNavController().navigateFrom(R.id.savedFragment, action, bundleOf("family" to it))
        },
        compareFamily = { CompareSheet.show(childFragmentManager, it) },
        removeFamily = ::remove,
        openRun = { RunSheet.show(childFragmentManager, it) },
        updateSkills = {
            if (findNavController().navigateFrom(R.id.savedFragment, R.id.toSkillsFromSaved)) vm.resetMatchState()
        },
        buildProfile = { findNavController().navigateFrom(R.id.savedFragment, R.id.toAboutFromSaved) }
    )

    /** Removes [family] at once and offers Undo, which puts it back with the score and date it was saved with. */
    private fun remove(family: SavedFamilyEntity) {
        view?.feel(Feel.TOGGLE_OFF)
        vm.unsave(family.label)
        snackbar?.dismiss()
        snackbar = undoSnackbar(R.string.removed_snack, anchor = requireActivity().findViewById(R.id.nav_bar)) { undo ->
            undo.feel(Feel.TOGGLE_ON)
            vm.restoreSaved(family)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        snackbar?.dismiss()
        snackbar = null
    }
}
