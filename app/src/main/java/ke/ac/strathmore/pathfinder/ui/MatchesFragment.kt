package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.core.os.bundleOf
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.transition.MaterialSharedAxis
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.MatchesHeader
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.ScoreReading
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import ke.ac.strathmore.pathfinder.databinding.FragmentMatchesBinding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Matches, including matching itself. Opened with `run = true` (Find my matches) it starts the run and shows it
 * loading: the step header and the three-step card over a skeleton of the route. When the model answers, the header
 * leaves, the route slides up into its place and draws itself, and each family arrives as the line reaches it. The
 * screen's state comes from [reduce]; see MatchesState.kt.
 *
 * The fragment decides what shows and when. The drawing is in the parts it holds: [MatchesLoading], [MatchesResults]
 * and [MatchesReveal]; arriving, leaving and the bottom bar are in MatchesNavigation.kt.
 */
class MatchesFragment : Fragment(R.layout.fragment_matches) {

    private val vm: AppViewModel by activityViewModels()

    /** What the fragment keeps for as long as its view lives. */
    private class Parts(
        val b: FragmentMatchesBinding,
        val loading: MatchesLoading,
        val results: MatchesResults,
        val reveal: MatchesReveal,
        val navBar: MatchesNavBar,
        val snackbar: SnackbarAfterNavBar
    )

    private var _parts: Parts? = null
    private val parts get() = _parts!!
    private val b get() = parts.b

    /** What the screen shows now, so a repeated state does not restart anything. */
    private var shown: MatchesUi? = null
    /** The newest model, kept while the screen is not drawing (a reveal), so the end of the reveal can catch up. */
    private var latest: MatchesModel? = null
    /** True once the screen is going back to Skills: it draws nothing more on its way out. */
    private var leaving = false
    /** True once Cancel came too late because the run is saving: back then does nothing until the run ends. */
    private var cancelRefused = false

    private val online = MutableStateFlow(true)
    private val entrance = MatchesEntrance(this)
    private val cardTransform = MatchesCardTransform(this)

    /** While loading, back cancels; on the error, back leaves the error. Otherwise the system handles it. */
    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            when (val ui = shown) {
                is MatchesUi.Loading, MatchesUi.Pending -> cancel()
                is MatchesUi.Failed -> leaveError(ui.hasEarlier)
                else -> Unit
            }
        }
    }

    private val runRequested get() = arguments?.getBoolean("run") == true
    /** Opened to run, and rebuilt from saved state: the run may have died with the app ([lostFirstRun]). */
    private var restoredRun = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fadeThrough()
        // Arriving from Skills it is step 3 of the same flow, so it slides in like the steps before it.
        if (runRequested && enterTransition != null) {
            enterTransition = MaterialSharedAxis(MaterialSharedAxis.X, true).setDuration(Motion.SCREEN).also {
                if (matchingIsLocal && savedInstanceState == null) entrance.waitFor(it)
            }
        }
        // Start the run once per screen: not again when the view is rebuilt after Career family, and not when the
        // app comes back after being closed in the background (the saved results show instead).
        if (runRequested && savedInstanceState == null) vm.runMatching()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        shown = null
        latest = null
        leaving = false
        restoredRun = runRequested && savedInstanceState != null
        view.padForSystemBars(top = true, bottom = false)
        padForBottomNav()
        cardTransform.onViewCreated(view)
        _parts = createParts(FragmentMatchesBinding.bind(view))
        // A family opened as a card leaves its own exit behind; Compare opens with the screen's usual one.
        openCompareOnPick(R.id.matchesFragment, R.id.toCompare, before = ::fadeThrough)

        b.btnBuild.setOnClickListener { findNavController().navigateFrom(R.id.matchesFragment, R.id.toStart) }
        b.btnRetry.setOnClickListener { vm.runMatching() }
        b.btnOpenEarlier.setOnClickListener { vm.resetMatchState() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)
        watchConnection { online.value = it }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { models().collect(::render) }
        }
    }

    private fun createParts(b: FragmentMatchesBinding): Parts {
        val adapter = createAdapter()
        val route = RouteDecoration(requireContext(), adapter::strengthAt, adapter::lineAt)
        adapter.onExpandedChanged = { label, position ->
            vm.setExpandedFamily(label)
            route.setExpanded(position)
        }
        val results = MatchesResults(b.list, adapter, route)
        val navBar = MatchesNavBar(this)
        return Parts(
            b,
            loading = MatchesLoading(this, b, onHeightChanged = results::startBelow),
            results = results,
            reveal = MatchesReveal(
                b.list, adapter, route, onThirdFamily = { navBar.setShown(true) }, onFinished = ::finishReveal
            ),
            navBar = navBar,
            snackbar = SnackbarAfterNavBar(this)
        )
    }

    private fun createAdapter() = MatchesAdapter(
        vm.repo.catalog,
        vm.repo.skillCatalog,
        onOpen = cardTransform::open,
        onExplain = ::explainScores,
        onUpdateAnswers = ::updateMatches,
        // On the phone the lead line names the close set of families: one, two, or several.
        leadFor = if (matchingIsLocal) {
            { results ->
                val calibration = vm.repo.calibrations.forVersion(vm.resultsModelVersion)
                ScoreReading.closeLead(results, calibration.setThreshold)
            }
        } else {
            ScoreReading::lead
        },
        onCompare = if (resources.getBoolean(R.bool.pf_compare)) {
            { label -> CompareSheet.show(childFragmentManager, label) }
        } else {
            null
        }
    )

    private fun explainScores(topScore: Int) {
        val years = vm.runProfile.value?.years ?: return
        ScoreSheet.show(childFragmentManager, topScore, years, vm.resultsModelVersion)
    }

    /**
     * Everything the screen draws, one model per change it shows. A re-run can bring the same scores from different
     * answers, so the run's profile is part of the model too; the runs list gives the date shown while offline.
     * Emissions that change nothing on screen (the study sync stamping a stored run) stop here.
     */
    private fun models(): Flow<MatchesModel> {
        // The banner's button follows the draft and the connection too (updateBlock).
        val banner = combine(vm.draft, vm.draftChanged, online, ::DraftState)
        // A run on the phone also waits out its grace and the screen's entrance (MatchesUi.Pending).
        val run = combine(vm.matchState, vm.loadingGraceOver, entrance.entered, ::RunGate)
        return combine(run, vm.results, vm.runProfile, vm.runs, online) { gate, results, profile, runs, isOnline ->
            // Whenever there are results, they are a run kept on this phone.
            val ui = reduce(
                gate.state, hasEarlier = results.isNotEmpty(), revealed = !vm.revealDue,
                local = matchingIsLocal, graceOver = gate.graceOver, entered = gate.entered
            )
            MatchesModel(
                ui, results, profile, resultsFromFor(runs, isOnline), hasEarlierRun = null,
                failure = failureCopy(ui, online = vm.failedOnline, modelDamaged = vm.failedModelDamaged)
            )
        }.combine(vm.hasEarlierRun) { model, hadRun -> model.copy(hasEarlierRun = hadRun) }
            .combine(banner) { model, draft -> model.withBanner(draft.draft, draft.changed, draft.online) }
            .distinctUntilChanged()
    }

    override fun onStart() {
        super.onStart()
        if (shown is MatchesUi.Loading) parts.loading.startPulse()
    }

    override fun onStop() {
        _parts?.loading?.stopPulse()
        super.onStop()
    }

    private fun render(model: MatchesModel) {
        latest = model
        // After the app was closed mid-run, wait (under the splash screen) until the phone's runs have been read.
        val waiting = restoredRun && model.hasEarlierRun == null
        // While the route draws itself, finishReveal draws whatever arrived meanwhile.
        if (parts.reveal.isRunning || leaving || waiting) return
        if (lostFirstRun(restoredRun, model.ui, hasEarlierRun = model.hasEarlierRun == true)) {
            backToSkills()
            return
        }
        val ui = model.ui
        val previous = shown
        shown = ui
        back.isEnabled = handlesBack(ui)
        // The error's buttons sit at the bottom while the bottom bar is away. Only there: the loading view and the
        // reveal keep the bar's space, so the list does not change height as the bar arrives mid-reveal.
        b.root.setBottomNavAway(ui is MatchesUi.Failed)
        show(ui, previous, model)
        if (ui != MatchesUi.Revealing) parts.navBar.setShown(navBarShownFor(ui))
    }

    /** Moves the screen from [previous] to [ui]; a state shown again only refreshes what changed. */
    private fun show(ui: MatchesUi, previous: MatchesUi?, model: MatchesModel) {
        when (ui) {
            is MatchesUi.Loading -> showLoading(ui.step, entering = previous !is MatchesUi.Loading)
            MatchesUi.Pending -> if (previous != MatchesUi.Pending) showPending()
            MatchesUi.Revealing -> startReveal(model, previous)
            MatchesUi.Shown ->
                if (previous == MatchesUi.Shown) parts.results.refresh(model) { showResults(model) }
                else showResults(model)
            is MatchesUi.Failed -> showFailed(ui.hasEarlier, model.failure ?: FailureCopy.OFFLINE)
            MatchesUi.Empty -> showEmpty()
        }
    }

    // ---- Loading ----

    /**
     * Matching on the phone, before it has been slow enough to show the loading state, or while its results wait for
     * the screen to finish arriving: "Your matches" and "You are here" only, so they come in with the screen and the
     * route grows from them once it has arrived. The subtitle describes the answers being matched, the run's own.
     */
    private fun showPending() {
        parts.loading.hide()
        b.errorGroup.isVisible = false
        b.empty.isVisible = false
        parts.results.showHeaderOnly(resources.matchesSubtitle(MatchesHeader.of(vm.draft.value)))
    }

    private fun showLoading(step: Int, entering: Boolean) {
        if (entering) {
            b.errorGroup.isVisible = false
            b.empty.isVisible = false
            cancelRefused = false
            parts.loading.show(vm.repo.trainRows, onCancel = ::cancel)
            parts.results.showSkeleton()
            if (viewLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                parts.loading.startPulse()
            }
        }
        parts.loading.showStep(step)
    }

    /** Cancel and system back while loading. */
    private fun cancel() {
        // After a refusal the message has been said once; saying it again on every back press is noise.
        // The run may also have finished a moment before this screen drew it: its results are saved and the reveal is
        // on its way, so there is nothing to cancel, and "Update cancelled" over the new results would be wrong.
        if (leaving || cancelRefused || vm.matchState.value !is AppViewModel.MatchState.Running) return
        val action = onCancel(hasEarlier = vm.results.value.isNotEmpty())
        // Cancelling sets the state to Idle, which on a first run reads as "No matches yet". That run leaves for
        // Skills, so the screen stops drawing first rather than show the empty state on its way out.
        leaving = action == CancelAction.BACK_TO_SKILLS
        // A run that has started saving is kept: say so and let it finish into the reveal.
        if (!vm.cancelMatching()) {
            leaving = false
            cancelRefused = true
            parts.loading.refuseCancel(R.string.matching_cancel_refused)
            return
        }
        when (action) {
            // The state is Idle now, so the earlier results show; the snackbar says why.
            CancelAction.SHOW_EARLIER -> parts.snackbar.show(R.string.matches_update_cancelled)
            CancelAction.BACK_TO_SKILLS -> backToSkills()
        }
    }

    private fun backToSkills() {
        leaving = true
        returnToSkills()
    }

    // ---- Results ----

    /** Results in full, at once: a return visit, a cancelled update, or the reveal with animations off. */
    private fun showResults(model: MatchesModel) {
        parts.loading.hide()
        b.list.translationY = 0f
        parts.results.startAtTop()
        b.errorGroup.isVisible = false
        submit(model, reveal = false)
        parts.results.showInFull()
        b.empty.isVisible = model.results.isEmpty()
        b.list.isVisible = model.results.isNotEmpty()
    }

    private fun submit(model: MatchesModel, reveal: Boolean) {
        // The subtitle and "you already have" describe the run these results came from, not the draft. A plain show
        // brings back the row that was open; a new run starts with every row closed (AppViewModel.saveRun).
        val subtitle = vm.header()?.let(resources::matchesSubtitle).orEmpty()
        parts.results.submit(model, subtitle, expanded = vm.expandedFamily.value, reveal = reveal)
        cardTransform.onResultsSubmitted(b.list)
    }

    /**
     * "Update my matches" from the answers-changed banner: a new run on the changed answers, the same way Skills and
     * Profile start one. Only from shown results, never while a run or its reveal is under way, and only when the
     * answers can be matched ([bannerBlocker], checked here against the draft as it is now).
     */
    private fun updateMatches() {
        if (shown != MatchesUi.Shown || parts.reveal.isRunning) return
        if (bannerBlocker(vm.draft.value, online.value) != null) return
        findNavController().navigate(R.id.runMatching, bundleOf("run" to true))
    }

    /** Hands the loading view over to the results ([MatchesReveal]). The bottom bar comes after the third family. */
    private fun startReveal(model: MatchesModel, previous: MatchesUi?) {
        vm.revealDue = false
        b.root.feel(Feel.CONFIRM)
        if (!requireContext().motionEnabled()) {
            showResultsAtOnce(model)
            return
        }
        parts.loading.stopPulse()
        b.errorGroup.isVisible = false
        b.empty.isVisible = false
        b.list.isVisible = true
        parts.reveal.start(previous) {
            if (previous is MatchesUi.Loading && parts.loading.isShown) {
                parts.loading.retire()
            } else {
                // Without the loading header (a run on the phone goes straight to its results) the screen says it.
                b.root.announceForAccessibility(getString(R.string.matching_title_done))
            }
            parts.results.startAtTop()
            submit(model, reveal = true)
        }
    }

    /** With animations removed: the results at once, then focus and the announcement, and the bottom bar. */
    private fun showResultsAtOnce(model: MatchesModel) {
        showResults(model)
        // Focus first, then the announcement, so moving the focus does not cut it off.
        b.list.doOnPreDraw {
            val parts = _parts ?: return@doOnPreDraw
            parts.results.focusHeading()
            parts.b.root.announceForAccessibility(getString(R.string.matching_title_done))
        }
        shown = MatchesUi.Shown
        parts.navBar.setShown(true)
    }

    private fun finishReveal() {
        parts.results.focusHeading()
        shown = MatchesUi.Shown
        parts.navBar.setShown(true)
        // Anything that arrived while the route drew itself (going offline, say) shows now.
        latest?.takeIf { it.ui != MatchesUi.Revealing }?.let(::render)
    }

    // ---- Failed and empty ----

    private fun showFailed(hasEarlier: Boolean, copy: FailureCopy) {
        parts.loading.hide()
        parts.results.hide()
        b.empty.isVisible = false
        // The connection is blamed only when the phone had none as the run failed (failureCopy). The text is set
        // before the group shows, and only when it changes: the title is a live region, read out on each change.
        val (title, body) = when (copy) {
            FailureCopy.OFFLINE -> R.string.error_title to R.string.error_body
            FailureCopy.SERVER -> R.string.error_server_title to R.string.error_server_body
            FailureCopy.MODEL -> ModelFailureCopy.title to ModelFailureCopy.body
        }
        if (b.errorTitle.text.toString() != getString(title)) {
            b.errorTitle.setText(title)
            b.errorBody.setText(body)
        }
        b.errorGroup.isVisible = true
        b.btnOpenEarlier.isVisible = hasEarlier
        b.btnErrorBack.setOnClickListener { leaveError(hasEarlier) }
        if (vm.rejectDue) {
            vm.rejectDue = false
            b.root.feel(Feel.REJECT)
        }
    }

    /** Back from the error: to the earlier results if there are any, otherwise to Skills. */
    private fun leaveError(hasEarlier: Boolean) {
        if (leaving) return
        if (hasEarlier) vm.resetMatchState() else backToSkills()
    }

    private fun showEmpty() {
        parts.loading.hide()
        parts.results.hide()
        b.errorGroup.isVisible = false
        b.empty.isVisible = true
    }

    override fun onDestroyView() {
        parts.reveal.release()
        parts.loading.stopPulse()
        parts.results.release()
        parts.navBar.release()
        parts.snackbar.dismiss()
        _parts = null
        super.onDestroyView()
    }

    /** The draft, whether it changed since the run on screen, and the connection: what the banner's button follows. */
    private data class DraftState(val draft: Profile, val changed: Boolean, val online: Boolean)

    /** The match state with what holds a run on the phone back: its loading grace and the screen's entrance. */
    private data class RunGate(val state: AppViewModel.MatchState, val graceOver: Boolean, val entered: Boolean)
}
