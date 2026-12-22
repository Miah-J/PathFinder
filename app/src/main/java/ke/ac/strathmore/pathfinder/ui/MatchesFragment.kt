package ke.ac.strathmore.pathfinder.ui

import android.animation.ValueAnimator
import android.os.Bundle
import android.os.Looper
import android.os.MessageQueue
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import androidx.activity.OnBackPressedCallback
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.Transition
import androidx.transition.TransitionListenerAdapter
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.transition.MaterialElevationScale
import com.google.android.material.transition.MaterialSharedAxis
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.MatchesHeader
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.ScoreReading
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import ke.ac.strathmore.pathfinder.databinding.FragmentMatchesBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.concurrent.TimeUnit

/**
 * Matches, including matching itself. Opened with `run = true` (Find my matches) it starts the run and shows it
 * loading: the step header and the three-step card over a skeleton of the route. When the model answers, the header
 * leaves, the route slides up into its place and draws itself, and each family arrives as the line reaches it. The
 * screen's state comes from [reduce]; see MatchesState.kt.
 */
class MatchesFragment : Fragment(R.layout.fragment_matches) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentMatchesBinding? = null
    private val b get() = _b!!
    private var adapter: MatchesAdapter? = null
    private var route: RouteDecoration? = null

    /** What the screen shows now, so a repeated state does not restart anything. */
    private var shown: MatchesUi? = null
    /** The model whose results are in the list, or null while it shows none (loading, empty). */
    private var drawn: MatchesModel? = null
    /** The newest model, kept while the screen is not drawing (a reveal), so the end of the reveal can catch up. */
    private var latest: MatchesModel? = null
    /** The step the progress card shows, so a step that completes pops its check once. */
    private var shownStep = -1
    /** True while the route is drawing itself; data arriving meanwhile waits for the end. */
    private var revealing = false
    /** True once the screen is going back to Skills: it draws nothing more on its way out. */
    private var leaving = false
    /** A family opened with the container transform is on top: on the way back this screen waits for its card. */
    private var returningFromCard = false
    /** True once Cancel came too late because the run is saving: back then does nothing until the run ends. */
    private var cancelRefused = false
    private var familiesReached = 0
    private var trunk: ValueAnimator? = null
    /** The "Update cancelled" snackbar, and its show while it waits for the bottom bar. */
    private var snackbar: Snackbar? = null
    private var pendingSnackbar: Runnable? = null
    private var pulse: ValueAnimator? = null
    /** The list's top padding from the layout; while loading it also clears the header floating over it. */
    private var listTop = 0

    private val online = MutableStateFlow(true)

    /**
     * False while the screen's entering transition still runs on a run started here, when matching is on the phone:
     * the results wait for it so the route draws itself in full view ([reduce]). Kept by the fragment, not its view.
     */
    private val entered = MutableStateFlow(true)

    /**
     * The bottom bar this view last asked for, or null before it has asked. It is shown or hidden only while Matches is
     * the current screen ([setNavBarShown]), and applied when Matches becomes current again.
     */
    private var navBarWanted: Boolean? = null
    private val becameCurrent = NavController.OnDestinationChangedListener { _, destination, _ ->
        if (matchesOwnsNavBar(destination.id)) navBarWanted?.let { (activity as? MainActivity)?.setNavBarShown(it) }
    }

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
                if (matchingIsLocal && savedInstanceState == null) waitForEntrance(it)
            }
        }
        // Start the run once per screen: not again when the view is rebuilt after Career family, and not when the
        // app comes back after being closed in the background (the saved results show instead).
        if (runRequested && savedInstanceState == null) vm.runMatching()
    }

    /**
     * Holds this run's results until [transition] has brought the screen in ([entered]). A transition that never
     * reports its end (the system skipped it) lets them through once it should have finished.
     */
    private fun waitForEntrance(transition: Transition) {
        entered.value = false
        transition.addListener(object : TransitionListenerAdapter() {
            override fun onTransitionEnd(transition: Transition) {
                entered.value = true
            }

            override fun onTransitionCancel(transition: Transition) {
                entered.value = true
            }
        })
        lifecycleScope.launch {
            delay(Motion.SCREEN + ENTRANCE_SLACK_MS)
            entered.value = true
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentMatchesBinding.bind(view)
        shown = null
        drawn = null
        latest = null
        shownStep = -1
        revealing = false
        leaving = false
        restoredRun = runRequested && savedInstanceState != null
        navBarWanted = null
        findNavController().addOnDestinationChangedListener(becameCurrent)
        view.padForSystemBars(top = true, bottom = false)
        padForBottomNav()
        if (returningFromCard) {
            // The card must be laid out before the transform can shrink the family into it.
            postponeEnterTransition(Motion.CONTAINER, TimeUnit.MILLISECONDS)
            view.postDelayed(::afterCardReturn, Motion.CONTAINER)
        }

        val adapter = MatchesAdapter(
            vm.repo.catalog,
            vm.repo.skillCatalog,
            onOpen = ::openFamily,
            onExplain = { topScore ->
                vm.runProfile.value?.years?.let { ScoreSheet.show(childFragmentManager, topScore, it, vm.resultsModelVersion) }
            },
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
        ).also { this.adapter = it }
        // A family opened as a card leaves its own exit behind; Compare opens with the screen's usual one.
        openCompareOnPick(R.id.matchesFragment, R.id.toCompare, before = ::fadeThrough)
        b.list.layoutManager = WholeListLayoutManager(requireContext())
        b.list.adapter = adapter
        // Rows open with a layout transition (MatchesAdapter.toggle); an item animator would fight it.
        b.list.itemAnimator = null
        val route = RouteDecoration(requireContext(), adapter::strengthAt, adapter::lineAt).also { this.route = it }
        b.list.addItemDecoration(route)
        adapter.onExpandedChanged = { label, position ->
            vm.setExpandedFamily(label)
            route.setExpanded(position)
        }
        listTop = b.list.paddingTop
        // While loading, the list starts below the header floating over it, whatever height the header has.
        b.loadingHeader.addOnLayoutChangeListener { header, _, _, _, _, _, _, _, _ ->
            val list = _b?.list ?: return@addOnLayoutChangeListener
            val top = listTop + header.height
            if (!header.isVisible || revealing || list.paddingTop == top) return@addOnLayoutChangeListener
            list.updatePadding(top = top)
            // A list keeps its rows where they were when its padding changes, which would leave "You" and the
            // closest match under the header; start it again from the top.
            list.scrollToPosition(0)
        }

        b.btnBuild.setOnClickListener { findNavController().navigateFrom(R.id.matchesFragment, R.id.toStart) }
        b.btnRetry.setOnClickListener { vm.runMatching() }
        b.btnOpenEarlier.setOnClickListener { vm.resetMatchState() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)
        watchConnection { online.value = it }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // A re-run can bring the same scores from different answers, so the run's profile is part of the
                // model too; the runs list gives the date shown while offline. Emissions that change nothing on
                // screen (the study sync stamping a stored run) stop here.
                // The banner's button follows the draft and the connection too (updateBlock).
                val banner = combine(vm.draft, vm.draftChanged, online, ::DraftState)
                // A run on the phone also waits out its grace and the screen's entrance (MatchesUi.Pending).
                val run = combine(vm.matchState, vm.loadingGraceOver, entered, ::RunGate)
                combine(run, vm.results, vm.runProfile, vm.runs, online) { gate, results, profile, runs, isOnline ->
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
                    .distinctUntilChanged().collect(::render)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (shown is MatchesUi.Loading) startPulse()
    }

    override fun onStop() {
        stopPulse()
        super.onStop()
    }

    private fun render(model: MatchesModel) {
        latest = model
        if (revealing) return // finishReveal draws whatever arrived meanwhile
        if (leaving) return
        // After the app was closed mid-run, wait (under the splash screen) until the phone's runs have been read.
        if (restoredRun && model.hasEarlierRun == null) return
        if (lostFirstRun(restoredRun, model.ui, hasEarlierRun = model.hasEarlierRun == true)) {
            backToSkills()
            return
        }
        val ui = model.ui
        val previous = shown
        shown = ui
        back.isEnabled = handlesBack(ui)
        // The error's buttons sit at the bottom while the bottom bar is away. Only there: the loading view and the reveal
        // keep the bar's space, so the list does not change height as the bar arrives mid-reveal.
        b.root.setBottomNavAway(ui is MatchesUi.Failed)
        show(ui, previous, model)
        if (ui != MatchesUi.Revealing) setNavBarShown(navBarShownFor(ui))
    }

    /** Moves the screen from [previous] to [ui]; a state shown again only refreshes what changed. */
    private fun show(ui: MatchesUi, previous: MatchesUi?, model: MatchesModel) {
        when (ui) {
            is MatchesUi.Loading -> showLoading(ui.step, entering = previous !is MatchesUi.Loading)
            MatchesUi.Pending -> if (previous != MatchesUi.Pending) showPending()
            MatchesUi.Revealing -> startReveal(model, previous)
            MatchesUi.Shown -> if (previous == MatchesUi.Shown) refreshResults(model) else showResults(model)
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
        stopPulse()
        b.loadingHeader.animate().cancel()
        b.loadingHeader.isVisible = false
        b.errorGroup.isVisible = false
        b.empty.isVisible = false
        b.list.translationY = 0f
        b.list.updatePadding(top = listTop)
        b.list.isVisible = true
        drawn = null
        adapter?.showHeaderOnly(subtitleFor(MatchesHeader.of(vm.draft.value)))
        route?.setExpanded(null, animate = false)
        route?.skeleton = false
        route?.progress = 0f
        b.list.scrollToPosition(0)
        Looper.myQueue().addIdleHandler(rowsAhead)
    }

    /** While the results wait, builds their rows one at a time between frames ([MatchesAdapter.buildRowAhead]). */
    private val rowsAhead = MessageQueue.IdleHandler {
        val list = _b?.list
        shown == MatchesUi.Pending && list != null && adapter?.buildRowAhead(list) == true
    }

    private fun showLoading(step: Int, entering: Boolean) {
        if (entering) {
            b.errorGroup.isVisible = false
            b.empty.isVisible = false
            b.list.isVisible = true
            b.loadingHeader.animate().cancel()
            b.loadingHeader.alpha = 1f
            b.loadingHeader.translationY = 0f
            b.loadingHeader.isVisible = true
            val header = b.stepHeader
            setupStepHeader(header, Step.MATCHING, getString(R.string.matching_title), getString(R.string.matching_sub))
            header.title.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            header.body.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            // The step header's back button is Cancel here, like system back.
            header.btnBack.isEnabled = true
            header.btnBack.contentDescription = getString(R.string.matching_cancel)
            header.btnBack.setOnClickListener { cancel() }
            cancelRefused = false
            b.footnote.text = getString(
                R.string.matching_footnote, NumberFormat.getIntegerInstance().format(vm.repo.skillCatalog.trainRows)
            )
            shownStep = -1
            drawn = null
            adapter?.showSkeleton()
            route?.setExpanded(null, animate = false)
            b.list.scrollToPosition(0)
            route?.skeleton = true
            route?.progress = 1f
            if (isStarted()) startPulse()
        }
        renderSteps(step)
    }

    /** Steps before [step] are done, [step] is in progress, later ones wait. A step that just finished pops its check. */
    private fun renderSteps(step: Int) {
        val context = requireContext()
        val rows = listOf(
            Triple(b.step1, b.s1Icon, b.s1Label),
            Triple(b.step2, b.s2Icon, b.s2Label),
            Triple(b.step3, b.s3Icon, b.s3Label)
        )
        // The row's description replaces its children for TalkBack, so it carries the caption too.
        val details = listOf(b.s1Detail, b.s2Detail, b.s3Detail)
        rows.forEachIndexed { i, (row, icon, label) ->
            val (iconRes, colour, state) = when {
                i < step -> Triple(R.drawable.dot_done, R.color.pf_ink, R.string.matching_step_done)
                i == step -> Triple(R.drawable.dot_current, R.color.pf_ink, R.string.matching_step_current)
                else -> Triple(R.drawable.dot_wait, R.color.pf_disabled_ink, R.string.matching_step_waiting)
            }
            icon.setImageResource(iconRes)
            label.setTextColor(ContextCompat.getColor(context, colour))
            row.contentDescription = getString(state, label.text, details[i].text)
            if (i < step && i >= shownStep && shownStep >= 0) popIcon(icon)
        }
        b.stepProgress.setProgressCompat(step.coerceAtMost(STEPS), context.motionEnabled() && shownStep >= 0)
        shownStep = step
    }

    private fun popIcon(icon: ImageView) {
        if (!icon.context.motionEnabled()) return
        icon.springTo(DynamicAnimation.SCALE_X, 1f, Motion.POP, from = POP_FROM)
        icon.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.POP, from = POP_FROM)
    }

    /** Cancel and system back while loading. */
    private fun cancel() {
        // After a refusal the message has been said once; saying it again on every back press is noise.
        if (leaving || cancelRefused) return
        // The run may have finished a moment before this screen drew it: its results are saved and the reveal is on its
        // way, so there is nothing to cancel, and "Update cancelled" over the new results would be wrong.
        if (vm.matchState.value !is AppViewModel.MatchState.Running) return
        val action = onCancel(hasEarlier = vm.results.value.isNotEmpty())
        // Cancelling sets the state to Idle, which on a first run reads as "No matches yet". That run leaves for
        // Skills, so the screen stops drawing first rather than show the empty state on its way out.
        leaving = action == CancelAction.BACK_TO_SKILLS
        // A run that has started saving is kept: say so and let it finish into the reveal.
        if (!vm.cancelMatching()) {
            leaving = false
            cancelRefused = true
            b.stepHeader.btnBack.isEnabled = false
            b.stepHeader.body.text = getString(R.string.matching_cancel_refused)
            return
        }
        when (action) {
            // The state is Idle now, so the earlier results show; the snackbar says why.
            CancelAction.SHOW_EARLIER -> showSnackbar(R.string.matches_update_cancelled)
            CancelAction.BACK_TO_SKILLS -> backToSkills()
        }
    }

    /**
     * A first run that was cancelled or failed: back to Skills with the picks intact and About underneath, moving
     * backward as a back press would. The run cleared the stack, so the two screens are added again.
     */
    private fun backToSkills() {
        leaving = true
        val nav = findNavController()
        if (requireContext().motionEnabled()) {
            exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).setDuration(Motion.SCREEN)
            // Skills sets a forward entrance when it is created; turn it round so it arrives from the left.
            parentFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentCreated(fm: FragmentManager, f: Fragment, savedInstanceState: Bundle?) {
                    if (f !is SkillsFragment) return
                    f.enterTransition = MaterialSharedAxis(MaterialSharedAxis.X, false).setDuration(Motion.SCREEN)
                    fm.unregisterFragmentLifecycleCallbacks(this)
                }
            }, false)
        }
        nav.navigate(R.id.aboutFragment, null, navOptions { popUpTo(R.id.nav_graph) { inclusive = true } })
        nav.navigate(R.id.skillsFragment)
    }

    // ---- Results ----

    /** Results in full, at once: a return visit, a cancelled update, or the reveal with animations off. */
    private fun showResults(model: MatchesModel) {
        stopPulse()
        b.loadingHeader.animate().cancel()
        b.loadingHeader.isVisible = false
        b.list.translationY = 0f
        b.list.updatePadding(top = listTop)
        b.errorGroup.isVisible = false
        submit(model, reveal = false)
        route?.skeleton = false
        route?.progress = 1f
        b.empty.isVisible = model.results.isEmpty()
        b.list.isVisible = model.results.isNotEmpty()
    }

    /**
     * Results already on screen: redraws only what [model] changes. Drawing the whole list again would snap an open
     * row shut and back, so going offline changes the "Results from" line alone.
     */
    private fun refreshResults(model: MatchesModel) {
        when (resultsChange(drawn, model)) {
            ResultsChange.NONE -> Unit
            ResultsChange.HEADER_ONLY -> {
                adapter?.updateHeader(resultsFromText(model), model.answersChanged, updateReasonText(model))
                drawn = model
            }
            ResultsChange.ALL -> showResults(model)
        }
    }

    private fun resultsFromText(model: MatchesModel): String? =
        model.resultsFrom?.let { getString(R.string.matches_results_from, runDate(it)) }

    private fun updateReasonText(model: MatchesModel): String? =
        model.updateBlock?.let { resources.updateBlockerText(it) }

    /**
     * "Update my matches" from the answers-changed banner: a new run on the changed answers, the same way Skills and
     * Profile start one. Only from shown results, never while a run or its reveal is under way, and only when the
     * answers can be matched ([bannerBlocker], checked here against the draft as it is now).
     */
    private fun updateMatches() {
        if (shown != MatchesUi.Shown || revealing) return
        if (bannerBlocker(vm.draft.value, online.value) != null) return
        findNavController().navigate(R.id.runMatching, bundleOf("run" to true))
    }

    /**
     * Opens a family. With the container transform on (play, R.bool.pf_container_transform) the tapped [card] grows
     * into the family pager while this screen sinks back a little, and it rises again on the way back; the screen's
     * usual fade through comes back once that return has started (see onViewCreated).
     */
    private fun openFamily(label: String, card: View) {
        val nav = findNavController()
        if (nav.currentDestination?.id != R.id.matchesFragment) return
        val action = familyAction(R.id.toFamily, R.id.toFamilyPager)
        val transform = action == R.id.toFamilyPager && useContainerTransform(
            flag = resources.getBoolean(R.bool.pf_container_transform),
            motion = requireContext().motionEnabled(),
            fromMatches = true,
            restored = false
        )
        if (!transform) {
            nav.navigateFrom(R.id.matchesFragment, action, bundleOf("family" to label))
            return
        }
        exitTransition = MaterialElevationScale(false).setDuration(Motion.CONTAINER)
        reenterTransition = MaterialElevationScale(true).setDuration(Motion.CONTAINER)
        returningFromCard = true
        val extras = FragmentNavigatorExtras(card to familyTransitionName(label))
        nav.navigate(action, bundleOf("family" to label, FamilyPagerFragment.ARG_TRANSFORM to true), null, extras)
    }

    private fun submit(model: MatchesModel, reveal: Boolean) {
        // The subtitle and "you already have" describe the run these results came from, not the draft.
        val subtitle = vm.header()?.let(::subtitleFor).orEmpty()
        // A plain show brings back the row that was open. A reveal is a new run, and a new run starts with every
        // row closed (AppViewModel.saveRun), since the line draws past them.
        adapter?.restoreExpanded(if (reveal) null else vm.expandedFamily.value)
        adapter?.submit(
            model.results, model.profile?.skills.orEmpty(), subtitle, resultsFromText(model), reveal,
            answersChanged = model.answersChanged, updateReason = updateReasonText(model)
        )
        route?.setExpanded(if (reveal) null else adapter?.expandedPosition(), animate = false)
        drawn = model
        if (returningFromCard) b.list.doOnPreDraw {
            startPostponedEnterTransition()
            b.list.post(::afterCardReturn)
        }
    }

    /** Once the return from a card has started, other screens get the usual fade through again. */
    private fun afterCardReturn() {
        if (!returningFromCard) return
        returningFromCard = false
        startPostponedEnterTransition()
        fadeThrough()
    }

    /** "Based on 5 skills, a bachelor's degree and 2 years of coding." */
    private fun subtitleFor(header: MatchesHeader) = getString(
        R.string.matches_subtitle,
        resources.getQuantityString(R.plurals.skills_count, header.skillCount, header.skillCount),
        getString(header.educationPhrase),
        resources.getQuantityString(R.plurals.years_count, header.years, header.years)
    )

    /**
     * The focal moment: matching hands over to the results in one move (motion reference, scene 1). The header
     * leaves while the route slides up into its place; "Your matches" arrives; then the trunk grows from "You" and
     * each family's row arrives as the line reaches its stop. The navigation bar comes after the third family.
     */
    /** With animations removed: the results at once, then focus and the announcement, and the bottom bar. */
    private fun showResultsAtOnce(model: MatchesModel) {
        showResults(model)
        // Focus first, then the announcement, so moving the focus does not cut it off.
        b.list.doOnPreDraw {
            focusHeading()
            _b?.root?.announceForAccessibility(getString(R.string.matching_title_done))
        }
        shown = MatchesUi.Shown
        setNavBarShown(true)
    }

    /** The loading header says it is done and rises out as the results take over. */
    private fun retireLoadingHeader() {
        renderSteps(STEPS)
        // Said by the screen, not by the title's live region: the title fades out at once, and an update on a
        // view that is leaving can go unread.
        b.stepHeader.title.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
        b.stepHeader.title.text = getString(R.string.matching_title_done)
        b.root.announceForAccessibility(getString(R.string.matching_title_done))
        // Hide the header this animation moved: by its end the screen may have a new view.
        val header = b.loadingHeader
        header.animate().alpha(0f).translationY(-HEADER_RISE.dpF).setStartDelay(0)
            .setDuration(Motion.EXIT).setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction { header.isVisible = false }
            .start()
    }

    private fun startReveal(model: MatchesModel, previous: MatchesUi?) {
        val fromLoading = previous is MatchesUi.Loading
        // From Pending, "Your matches" and "You" came in with the screen and stay put; only the route grows.
        val fromPending = previous == MatchesUi.Pending
        vm.revealDue = false
        b.root.feel(Feel.CONFIRM)
        val list = b.list
        val decoration = route ?: return
        if (!requireContext().motionEnabled()) {
            showResultsAtOnce(model)
            return
        }
        revealing = true
        familiesReached = 0
        stopPulse()
        b.errorGroup.isVisible = false
        b.empty.isVisible = false
        list.isVisible = true

        // Where "You" sits now, so the route can start from there and slide into its new place.
        val youBefore = if (fromLoading) originTop() else null
        val fromHeader = fromLoading && b.loadingHeader.isVisible
        // Without the loading header (a run on the phone goes straight to its results) the screen says it all the same.
        if (!fromHeader) b.root.announceForAccessibility(getString(R.string.matching_title_done))
        if (fromHeader) retireLoadingHeader()
        list.updatePadding(top = listTop)
        submit(model, reveal = true)
        decoration.skeleton = false
        decoration.onStopReached = ::onStopReached
        decoration.progress = 0f

        list.doOnPreDraw {
            if (_b == null) return@doOnPreDraw
            val youAfter = originTop()
            if (youBefore != null && youAfter != null) {
                list.translationY = youBefore - youAfter
                list.animate().translationY(0f).setStartDelay(0).setDuration(Motion.ROUTE_SETTLE)
                    .setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
            }
            if (!fromPending) list.findViewHolderForAdapterPosition(0)?.itemView?.let { header ->
                header.alpha = 0f
                header.translationY = HEADER_DROP.dpF
                header.animate().alpha(1f).translationY(0f).setStartDelay(Motion.HEADER_HANDOVER)
                    .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
            }
            trunk = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = trunkDelayAfter(previous)
                duration = Motion.TRUNK
                interpolator = Motion.EMPHASIZED_DECELERATE
                addUpdateListener { route?.progress = it.animatedValue as Float }
                // onDestroyView removes this listener before cancelling, so it never runs on a destroyed view.
                doOnEnd { finishReveal() }
                start()
            }
        }
    }

    /** The line reached [position]: its stop pops and its row arrives. */
    private fun onStopReached(position: Int) {
        val list = _b?.list ?: return
        route?.popStop(position)
        // Look the row up now rather than when the reveal started: the list may have scrolled and reused views.
        adapter?.reveal(position, list.findViewHolderForAdapterPosition(position))
        if (adapter?.strengthAt(position) != Strength.ORIGIN && ++familiesReached == NAV_BAR_AFTER_STOPS) {
            setNavBarShown(true)
        }
    }

    private fun finishReveal() {
        val binding = _b ?: return
        revealing = false
        route?.onStopReached = null
        adapter?.endReveal(binding.list)
        focusHeading()
        shown = MatchesUi.Shown
        setNavBarShown(true)
        // Anything that arrived while the route drew itself (going offline, say) shows now.
        latest?.takeIf { it.ui != MatchesUi.Revealing }?.let(::render)
    }

    /**
     * Puts TalkBack on "Your matches" once the route is drawn, so a screen-reader user starts at the top of the results
     * rather than wherever the loading view left them. Without a screen reader this does nothing.
     */
    private fun focusHeading() {
        val list = _b?.list ?: return
        list.findViewHolderForAdapterPosition(0)?.itemView?.findViewById<View>(R.id.title)
            ?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
    }

    /** The top of the "You are here" row in the window, or null when it is off screen. */
    private fun originTop(): Float? {
        val list = _b?.list ?: return null
        for (i in 0 until list.childCount) {
            val child = list.getChildAt(i)
            val position = list.getChildAdapterPosition(child)
            if (position != RecyclerView.NO_POSITION && adapter?.strengthAt(position) == Strength.ORIGIN) {
                val location = IntArray(2)
                child.getLocationInWindow(location)
                return location[1].toFloat()
            }
        }
        return null
    }

    // ---- Failed and empty ----

    private fun showFailed(hasEarlier: Boolean, copy: FailureCopy) {
        stopPulse()
        b.loadingHeader.animate().cancel()
        b.loadingHeader.isVisible = false
        b.list.isVisible = false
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
        drawn = null
        stopPulse()
        b.loadingHeader.isVisible = false
        b.errorGroup.isVisible = false
        b.list.isVisible = false
        b.empty.isVisible = true
    }

    // ---- Helpers ----

    /** The skeleton breathes while the model works. */
    private fun startPulse() {
        val list = _b?.list ?: return
        if (pulse != null || !list.context.motionEnabled()) return
        pulse = ValueAnimator.ofFloat(1f, PULSE_LOW).apply {
            duration = Motion.PULSE / 2
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { animator ->
                val alpha = animator.animatedValue as Float
                for (i in 0 until list.childCount) list.getChildAt(i).findViewById<View>(R.id.skel_bars)?.alpha = alpha
            }
            start()
        }
    }

    private fun stopPulse() {
        pulse?.removeAllUpdateListeners()
        pulse?.cancel()
        pulse = null
        _b?.list?.let { list ->
            for (i in 0 until list.childCount) list.getChildAt(i).findViewById<View>(R.id.skel_bars)?.alpha = 1f
        }
    }

    private fun isStarted() = viewLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    /**
     * Shows or hides the bottom bar, but only while Matches is the current screen. This view can outlive that: a reveal
     * still drawing while Career family opens over it, or a back swipe from Career family that builds this view for
     * its preview and is then let go. Either would otherwise bring the bar back over Career family. The request is
     * kept and applied if Matches becomes the current screen ([becameCurrent]).
     */
    private fun setNavBarShown(shown: Boolean) {
        if (_b == null) return
        navBarWanted = shown
        if (!matchesOwnsNavBar(findNavController().currentDestination?.id)) return
        (activity as? MainActivity)?.setNavBarShown(shown)
    }

    /**
     * Shows [text] above the navigation bar once the bar has slid back in (the cancelled run brings it back), so the
     * snackbar is not anchored to where the hidden bar sat. It belongs to this view and goes with it.
     */
    private fun showSnackbar(text: Int) {
        val root = _b?.root ?: return
        pendingSnackbar?.let(root::removeCallbacks)
        val show = Runnable {
            pendingSnackbar = null
            if (_b == null) return@Runnable
            snackbar?.dismiss()
            snackbar = pfSnackbar(text, anchor = requireActivity().findViewById(R.id.nav_bar)).also { it.show() }
        }
        pendingSnackbar = show
        root.postDelayed(show, if (root.context.motionEnabled()) Motion.ENTER else 0L)
    }

    override fun onDestroyView() {
        // Listeners first: cancelling would otherwise run the end action on a view that is going away.
        trunk?.removeAllListeners()
        trunk?.removeAllUpdateListeners()
        trunk?.cancel()
        trunk = null
        stopPulse()
        Looper.myQueue().removeIdleHandler(rowsAhead)
        route?.cancel()
        route = null
        adapter = null
        findNavController().removeOnDestinationChangedListener(becameCurrent)
        pendingSnackbar?.let { _b?.root?.removeCallbacks(it) }
        pendingSnackbar = null
        snackbar?.dismiss()
        snackbar = null
        _b = null
        super.onDestroyView()
    }

    /** The draft, whether it changed since the run on screen, and the connection: what the banner's button follows. */
    private data class DraftState(val draft: Profile, val changed: Boolean, val online: Boolean)

    /** The match state with what holds a run on the phone back: its loading grace and the screen's entrance. */
    private data class RunGate(val state: AppViewModel.MatchState, val graceOver: Boolean, val entered: Boolean)

    private companion object {
        /** Steps in the progress card. */
        const val STEPS = 3
        /** How far the loading header rises as it leaves, in dp. */
        const val HEADER_RISE = 16f
        /** How far below its place "Your matches" starts, in dp. */
        const val HEADER_DROP = 10f
        /** A step's check starts this small and pops to full size. */
        const val POP_FROM = 0.4f
        /** The skeleton's faintest point in its pulse. */
        const val PULSE_LOW = 0.45f
        /** How long past the entering transition's length its results wait at most if its end never comes. */
        const val ENTRANCE_SLACK_MS = 100L
    }
}
