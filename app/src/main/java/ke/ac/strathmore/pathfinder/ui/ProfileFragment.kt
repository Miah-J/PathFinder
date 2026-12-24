package ke.ac.strathmore.pathfinder.ui

import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import java.text.NumberFormat
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.BuildConfig
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.MIN_SKILLS
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.data.StudyPrefs
import ke.ac.strathmore.pathfinder.databinding.DialogStudyCodeBinding
import ke.ac.strathmore.pathfinder.databinding.FragmentProfileBinding
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Nav argument for About and Skills: opened from Profile to change one answer, so the button reads "Done" and goes back. */
const val ARG_EDITING = "editing"

/**
 * The answers the next match will use, a way to change each one, and the Phase 2 study card. Everything here comes from
 * the draft on this phone, so it opens offline; only "Update my matches" needs a connection.
 */
class ProfileFragment : Fragment(R.layout.fragment_profile) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentProfileBinding? = null
    private val b get() = _b!!
    private var online = false
    private var joinDialog: AlertDialog? = null
    /** Every pick is shown, not only the first [MAX_CHIPS]; kept through a rebuild of the view. */
    private var skillsExpanded = false
    /** The pick labels the chips were last built from, so an unrelated update never rebuilds them. */
    private var chipLabels: List<String>? = null
    private var skillsToggle: Chip? = null
    /** The "Want to work with" row, where there is an Interests step (play). */
    private var wantsRow: ProfileWantsRow? = null
    /** False until the update area has been drawn with the run list loaded; until then every change counts as arrival. */
    private var updateSettled = false
    /** Puts the status title and reason back to polite live regions once a quiet change has been sent. */
    private val endQuiet = Runnable {
        _b?.let {
            it.statusTitle.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            it.updateReason.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fadeThrough()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentProfileBinding.bind(view)
        updateSettled = false
        skillsExpanded = savedInstanceState?.getBoolean(STATE_SKILLS_EXPANDED) ?: skillsExpanded
        chipLabels = null
        view.padForSystemBars(top = true, bottom = false)
        vm.warmUp() // "Update my matches" is on this screen; see AppViewModel.warmUp
        padForBottomNav()
        ViewCompat.setScreenReaderFocusable(b.statusRow, true)
        // The icon sits beside the title's first line at any text size, not halfway down a wrapped title.
        b.statusIcon.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = ((b.statusTitle.lineHeight - height) / 2).coerceAtLeast(0)
        }

        // Each answer row is one tap target and one TalkBack stop; its Change button only shows the way in.
        val editing = bundleOf(ARG_EDITING to true)
        mapOf(
            b.educationItem to R.id.toAboutFromProfile,
            b.yearsItem to R.id.toAboutFromProfile,
            b.skillsHeader to R.id.toSkillsFromProfile
        ).forEach { (row, action) ->
            row.softPress()
            row.setOnClickListener { findNavController().navigateFrom(R.id.profileFragment, action, editing) }
        }
        b.skillsHeader.contentDescription =
            profileRowDescription(getString(R.string.profile_skills), null, getString(R.string.profile_change))
        wantsRow = if (resources.getBoolean(R.bool.pf_interests)) {
            ProfileWantsRow(b.skillsHeader.parent.parent as ViewGroup) {
                findNavController().navigateFrom(R.id.profileFragment, R.id.toInterestsFromProfile, editing)
            }
        } else {
            null
        }
        if (resources.getBoolean(R.bool.pf_privacy)) {
            val content = b.study.parent as ViewGroup
            addPrivacyRow(content, content.indexOfChild(b.study) + 1) {
                findNavController().navigateFrom(R.id.profileFragment, R.id.toPrivacy)
            }
        }
        // Matches runs the match itself and clears the stack, so back from the new results leaves the app.
        b.btnUpdate.setOnClickListener { findNavController().navigate(R.id.runMatching, bundleOf("run" to true)) }

        setUpStudy()
        setUpAbout()
        watchConnection {
            online = it
            renderUpdate()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    // renderUpdate reads the current values; this only says when one of them changed.
                    combine(vm.draft, vm.draftChanged, vm.runProfile, vm.studyCode, vm.runs) { draft, _, _, _, _ -> draft }
                        .collect {
                            renderAnswers(it)
                            renderUpdate()
                            renderAbout()
                        }
                }
                if (vm.studyAvailable) launch { watchSync() }
                launch { vm.studyCode.collect { renderStudy(it) } }
            }
        }
    }

    private fun renderAnswers(draft: Profile) {
        b.education.text = SkillCatalog.educationById(draft.educationId)?.label ?: getString(R.string.profile_unset)
        b.years.text = draft.years?.let { resources.getQuantityString(R.plurals.years_count, it, it) }
            ?: getString(R.string.profile_unset)
        val change = getString(R.string.profile_change)
        b.educationItem.contentDescription =
            profileRowDescription(getString(R.string.profile_education), b.education.text.toString(), change)
        b.yearsItem.contentDescription =
            profileRowDescription(getString(R.string.profile_years), b.years.text.toString(), change)

        renderSkills(draft.skills.toList())
        wantsRow?.render(draft.wants, vm.repo.skillCatalog)
    }

    /** The skill chips in pick order, so the newest picks are the ones that fold into "+N more", and the count line. */
    private fun renderSkills(picks: List<String>) {
        val catalog = vm.repo.skillCatalog
        val labels = picks.map { catalog.label(it) }
        b.skills.isVisible = labels.isNotEmpty()
        b.skillsNone.isVisible = labels.isEmpty()
        b.skillCounts.text = resources.joinNatural(
            picksByTab(picks, catalog.categories).map { (key, n) -> resources.getQuantityString(tabCountPlural(key), n, n) }
        )
        b.skillCounts.isVisible = labels.isNotEmpty()
        if (labels == chipLabels) return
        chipLabels = labels

        // New picks (back from Skills): build the group afresh, without animation.
        val chips = profileChips(labels, skillsExpanded, MAX_CHIPS)
        b.skills.removeAllViews()
        chips.shown.forEach { b.skills.addView(staticChip(it, withIcon = true)) }
        skillsToggle = if (chips.expandable) toggleChip().also { b.skills.addView(it) } else null
        renderSkillsToggle(labels, chips)
    }

    /**
     * "+N more" / "Show fewer": adds or removes only the chips past the cut, as the Skills screen's "Show all" does.
     * The toggle keeps its view, so TalkBack keeps its place, and the status line announces the change.
     */
    private fun toggleSkills() {
        val labels = chipLabels ?: return
        val toggle = skillsToggle ?: return
        toggle.feel(Feel.SEGMENT)
        skillsExpanded = !skillsExpanded
        val chips = profileChips(labels, skillsExpanded, MAX_CHIPS)
        if (requireContext().motionEnabled()) {
            TransitionManager.beginDelayedTransition(
                b.root.getChildAt(0) as ViewGroup,
                TransitionSet()
                    .setOrdering(TransitionSet.ORDERING_TOGETHER)
                    .addTransition(Fade(Fade.OUT).setDuration(Motion.QUICK_EXIT).setInterpolator(Motion.EMPHASIZED_ACCELERATE))
                    .addTransition(ChangeBounds().setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE))
                    .addTransition(Fade(Fade.IN).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD))
            )
        }
        if (skillsExpanded) {
            labels.drop(MAX_CHIPS).forEachIndexed { i, label ->
                b.skills.addView(staticChip(label, withIcon = true), MAX_CHIPS + i)
            }
        } else {
            b.skills.removeViews(MAX_CHIPS, labels.size - MAX_CHIPS)
        }
        renderSkillsToggle(labels, chips)
        // The new chips push the toggle down; with touch exploration on, keep it in view so TalkBack keeps its place.
        val a11y = requireContext().getSystemService(AccessibilityManager::class.java)
        if (skillsExpanded && a11y?.isTouchExplorationEnabled == true) {
            toggle.doOnNextLayout { it.requestRectangleOnScreen(Rect(0, 0, it.width, it.height), true) }
        }
    }

    /** The toggle's words, the group's one-line description and the "Showing all" status for [chips]. */
    private fun renderSkillsToggle(labels: List<String>, chips: ProfileChips) {
        val total = labels.size
        skillsToggle?.apply {
            text = if (skillsExpanded) getString(R.string.profile_show_fewer) else getString(R.string.profile_more, chips.hidden)
            contentDescription = if (skillsExpanded) getString(R.string.profile_show_fewer_desc)
            else resources.getQuantityString(R.plurals.profile_show_all, total, total)
        }
        b.skills.contentDescription = resources.joinNatural(
            chips.shown + listOfNotNull(
                if (chips.hidden > 0) resources.getQuantityString(R.plurals.profile_more_desc, chips.hidden, chips.hidden)
                else null
            )
        )
        val status = if (skillsExpanded && chips.expandable) {
            resources.getQuantityString(R.plurals.profile_showing_all, total, total)
        } else ""
        // Only on a real change: the line is a live region, and TalkBack reads it each time its text is set.
        if (b.skillsStatus.text.toString() != status) b.skillsStatus.text = status
        b.skillsStatus.isVisible = status.isNotEmpty()
    }

    /** The last chip: a soft blue action, unlike the green picks, that opens or folds the list. 48dp to touch. */
    private fun toggleChip(): Chip =
        (layoutInflater.inflate(R.layout.chip_static, b.skills, false) as Chip).apply {
            setChipBackgroundColorResource(R.color.pf_soft)
            setTextColor(ContextCompat.getColor(requireContext(), R.color.pf_accent))
            isChipIconVisible = false
            setEnsureMinTouchTargetSize(true)
            isClickable = true
            isFocusable = true
            setOnClickListener { toggleSkills() }
        }

    private fun staticChip(text: String, withIcon: Boolean): Chip =
        (layoutInflater.inflate(R.layout.chip_static, b.skills, false) as Chip).apply {
            this.text = text
            isChipIconVisible = withIcon
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    /**
     * The status row, "Update my matches" and its reason. The first render happens in [onViewCreated], before the view
     * is attached, so arriving on Profile announces nothing and never animates; later changes (the connection, the
     * study code) move the area into place and announce once.
     */
    private fun renderUpdate() {
        val binding = _b ?: return
        val hasRun = vm.runProfile.value != null
        val runs = vm.runs.value
        // The newest run is the one on screen. Right after a restart the run list can still be loading.
        val latest = runs.firstOrNull()
        val runsLoaded = !hasRun || latest != null
        val runBeforeStudy = runsLoaded && runPredatesStudy(vm.studyCode.value, latest?.participantCode)
        val changed = vm.draftChanged.value
        val reason = updateBlocker(vm.draft.value, hasRun, changed, online, runBeforeStudy)
        val ui = profileUpdateUi(reason, hasRun, changed, runBeforeStudy)
        // Without the run's date the row has nothing true to say yet; it appears once the list has loaded.
        val status = if (runsLoaded) ui.status else null
        val date = latest?.let { runDate(it.createdAt) }.orEmpty()

        val title = when (status) {
            ProfileStatus.CURRENT -> getString(R.string.profile_status_current)
            ProfileStatus.CHANGED -> getString(R.string.profile_status_changed, date)
            ProfileStatus.STUDY_OWED -> getString(R.string.profile_status_study_owed)
            null -> null
        }
        val caption = if (status == ProfileStatus.CURRENT) getString(R.string.profile_status_matched_on, date) else null
        val reasonText = ui.reason?.let { resources.updateBlockerText(it) }

        // Arrival, including the row filling in late after a restart (the run list still loading), never animates or talks.
        val arrival = !updateSettled || !binding.root.isAttachedToWindow
        if (runsLoaded) updateSettled = true
        val animate = !arrival && binding.root.isLaidOut && requireContext().motionEnabled()
        val rowShown = binding.statusRow.isVisible
        val layoutChanges = rowShown != (title != null) ||
            binding.btnUpdate.isVisible != ui.showButton ||
            binding.updateReason.isVisible != (reasonText != null) ||
            binding.statusCaption.isVisible != (caption != null)
        if (animate && layoutChanges) animateUpdateArea(binding)

        // Row to row the text cross-fades in place; a row that appears or goes moves with the transition instead.
        val crossFade = animate && rowShown && title != null
        val titleChanges = title != null && binding.statusTitle.text.toString() != title
        val newReason = reasonText.orEmpty()
        val reasonChanges = binding.updateReason.text.toString() != newReason
        // One announcement per change. The line that isn't announcing has its live region off until the change has
        // been sent: the title's new text lands at the end of its fade, and text events are throttled after that.
        val announce = profileAnnounce(titleChanges, reasonChanges && newReason.isNotEmpty(), arrival)
        val handler = binding.root.handler
        binding.root.removeCallbacks(endQuiet)
        binding.statusTitle.accessibilityLiveRegion =
            if (announce == ProfileAnnounce.TITLE) View.ACCESSIBILITY_LIVE_REGION_POLITE else View.ACCESSIBILITY_LIVE_REGION_NONE
        binding.updateReason.accessibilityLiveRegion =
            if (announce == ProfileAnnounce.REASON) View.ACCESSIBILITY_LIVE_REGION_POLITE else View.ACCESSIBILITY_LIVE_REGION_NONE
        val fade = if (crossFade) Motion.QUICK_EXIT + Motion.EFFECT else 0L
        val quietFor = fade + 2 * A11Y_EVENT_THROTTLE
        if (handler != null) binding.root.postDelayed(endQuiet, quietFor) else endQuiet.run()

        if (title != null) {
            setStatusIcon(binding, status!!, crossFade)
            // Only on a real change: TalkBack reads a live region each time its text is set.
            if (crossFade) binding.statusTitle.crossFadeText(title) else if (titleChanges) binding.statusTitle.text = title
        }
        binding.statusRow.isVisible = title != null
        caption?.let { if (crossFade) binding.statusCaption.crossFadeText(it) else binding.statusCaption.text = it }
        binding.statusCaption.isVisible = caption != null

        binding.btnUpdate.isVisible = ui.showButton
        binding.btnUpdate.setEnabledFading(ui.buttonEnabled)

        if (reasonChanges) {
            // With the title, the reason changes as the title's new text arrives, so the two read as one change.
            if (crossFade && titleChanges) binding.updateReason.crossFadeText(newReason)
            else binding.updateReason.text = newReason
        }
        binding.updateReason.isVisible = reasonText != null
    }

    /** A check while the matches use these answers; a route while a new run is due. Tinted, not told apart by colour alone. */
    private fun setStatusIcon(binding: FragmentProfileBinding, status: ProfileStatus, crossFade: Boolean) {
        val current = status == ProfileStatus.CURRENT
        val icon = if (current) R.drawable.ic_check else R.drawable.ic_route
        val tint = ContextCompat.getColor(requireContext(), if (current) R.color.pf_green_icon else R.color.pf_accent)
        val view = binding.statusIcon
        if (view.getTag(R.id.status_icon) == icon) return
        view.setTag(R.id.status_icon, icon)
        fun apply() {
            view.setImageResource(icon)
            view.imageTintList = ColorStateList.valueOf(tint)
        }
        view.animate().cancel()
        if (!crossFade) {
            view.alpha = 1f
            apply()
            return
        }
        view.animate().alpha(0f).setDuration(Motion.QUICK_EXIT).setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction {
                apply()
                view.animate().alpha(1f).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD).start()
            }
            .start()
    }

    /**
     * Animates the next change to the area under the card, as the Career family feedback card does: everything below
     * moves to its new place ([ChangeBounds], [Motion.ENTER]) while what goes fades out and what arrives fades in.
     */
    private fun animateUpdateArea(binding: FragmentProfileBinding) {
        val change = TransitionSet()
            .setOrdering(TransitionSet.ORDERING_TOGETHER)
            .addTransition(Fade(Fade.OUT).setDuration(Motion.QUICK_EXIT).setInterpolator(Motion.EMPHASIZED_ACCELERATE))
            .addTransition(ChangeBounds().setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE))
            .addTransition(Fade(Fade.IN).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD))
        TransitionManager.beginDelayedTransition(binding.root.getChildAt(0) as ViewGroup, change)
    }

    /** "About PathFinder": what the app and model are, where the data comes from, and how to read the scores. */
    private fun setUpAbout() {
        b.aboutVersion.text = getString(R.string.profile_about_version, BuildConfig.VERSION_NAME)
        b.aboutCompared.text = getString(
            R.string.profile_about_compared, NumberFormat.getIntegerInstance().format(vm.repo.trainRows)
        )
        b.btnScores.setOnClickListener {
            val latest = vm.runs.value.firstOrNull() ?: return@setOnClickListener
            val years = vm.runProfile.value?.years ?: return@setOnClickListener
            ScoreSheet.show(childFragmentManager, latest.topScore, years, latest.modelVersion)
        }
        renderAbout()
    }

    /** The parts that depend on the latest run: its model version, and the score sheet, which needs a top score. */
    private fun renderAbout() {
        val binding = _b ?: return
        val latest = vm.runs.value.firstOrNull()
        val model = aboutModelVersion(latest?.modelVersion)
        binding.aboutModel.text = model?.let { getString(R.string.profile_about_model, it) }.orEmpty()
        binding.aboutModel.isVisible = model != null
        binding.btnScores.isVisible = latest != null && vm.runProfile.value?.years != null
    }

    /** The joined study card's sync line, from the rows under the code that the server has not accepted yet. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun watchSync() {
        val dao = vm.repo.dao
        vm.studyCode.flatMapLatest { code ->
            if (code == null) flowOf(null)
            else combine(dao.unsyncedRunCount(code), dao.unsyncedFeedbackCount(code)) { runs, answers -> syncStatus(runs, answers) }
        }.collect { renderSync(it) }
    }

    private fun renderSync(status: SyncStatus?) {
        val binding = _b ?: return
        val text = when (status) {
            null -> null
            SyncStatus.AllSent -> getString(R.string.study_sync_done)
            is SyncStatus.Waiting -> getString(
                R.string.study_sync_waiting,
                resources.joinNatural(status.parts().map { (part, n) ->
                    resources.getQuantityString(
                        if (part == SyncPart.MATCHES) R.plurals.study_sync_matches else R.plurals.study_sync_answers, n, n
                    )
                })
            )
        }
        binding.studySync.isVisible = text != null
        if (text != null) binding.studySync.crossFadeText(text)
    }

    /** The Phase 2 study card. Builds without a study key never show it. */
    private fun setUpStudy() {
        if (!vm.studyAvailable) return
        b.study.visibility = View.VISIBLE
        // Drawn now, before the view is attached, so opening Profile doesn't announce the card.
        renderStudy(vm.studyCode.value)
        b.btnStudy.setOnClickListener {
            if (vm.studyCode.value == null) showJoinDialog() else vm.stopSharing()
        }
    }

    private fun renderStudy(code: String?) {
        if (!vm.studyAvailable) return
        val joined = code != null
        b.studyTitle.visibility = if (joined) View.GONE else View.VISIBLE
        b.studyStatus.visibility = if (joined) View.VISIBLE else View.GONE
        val status = if (joined) getString(R.string.study_joined, code) else ""
        // Only on a real change: the status is a live region, and TalkBack reads it each time its text is set.
        if (b.studyStatus.text.toString() != status) b.studyStatus.text = status
        b.btnStudy.setText(if (joined) R.string.study_stop else R.string.study_enter_code)
    }

    /** "Join the study". The dialog stays open, with the error under the field, until the code is a real one. */
    private fun showJoinDialog() {
        val builder = MaterialAlertDialogBuilder(requireContext())
        val field = DialogStudyCodeBinding.inflate(LayoutInflater.from(builder.context))
        val dialog = builder
            .setTitle(R.string.study_dialog_title)
            .setMessage(R.string.study_dialog_body)
            .setView(field.root)
            .setPositiveButton(R.string.study_join, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        fun join() {
            val code = StudyPrefs.parseCode(field.code.text?.toString().orEmpty())
            if (code == null) {
                field.codeLayout.error = getString(R.string.study_code_error)
                return
            }
            vm.joinStudy(code)
            dialog.dismiss()
        }

        field.code.doAfterTextChanged { field.codeLayout.error = null }
        field.code.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { join(); true } else false
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { join() }
            field.code.requestFocus()
        }
        dialog.setOnDismissListener { if (joinDialog === dialog) joinDialog = null }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        joinDialog = dialog
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        joinDialog?.dismiss()
        joinDialog = null
        skillsToggle = null
        wantsRow = null
        _b?.root?.removeCallbacks(endQuiet)
        _b = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SKILLS_EXPANDED, skillsExpanded)
    }

    private companion object {
        /** Skills shown as chips; the rest fold into "+N more". */
        const val MAX_CHIPS = 12
        const val STATE_SKILLS_EXPANDED = "skillsExpanded"
        /**
         * How long Android holds back a view's repeated text-change events before sending them (the framework's
         * SEND_RECURRING_ACCESSIBILITY_EVENTS_INTERVAL_MILLIS, not public). A line kept quiet stays quiet past it.
         */
        const val A11Y_EVENT_THROTTLE = 100L
    }
}

/**
 * True when the student entered study code [studyCode] after the run on screen was made, so a run under the code is
 * still owed. Runs record the code they were made under ([latestRunCode], null for none); [studyCode] is null when the
 * student isn't taking part, including after they stop sharing.
 */
internal fun runPredatesStudy(studyCode: String?, latestRunCode: String?): Boolean =
    studyCode != null && latestRunCode != studyCode

/** Why "Update my matches" can't run yet; Profile and the Matches banner each show one line for it. */
enum class UpdateBlocker { NEED_ANSWERS, NEED_SKILLS, UP_TO_DATE, OFFLINE }

/** The line that says [reason], the same on Profile and under the Matches banner's button. */
internal fun Resources.updateBlockerText(reason: UpdateBlocker): String = when (reason) {
    UpdateBlocker.NEED_ANSWERS -> getString(R.string.profile_need_answers)
    UpdateBlocker.NEED_SKILLS -> getQuantityString(R.plurals.profile_need_skills, MIN_SKILLS, MIN_SKILLS)
    UpdateBlocker.UP_TO_DATE -> getString(R.string.profile_up_to_date)
    UpdateBlocker.OFFLINE -> getString(R.string.update_offline)
}

/**
 * Why "Update my matches" can't run yet, or null when it can. It runs only when there is something new to match and a
 * connection to match it with; the most fixable reason comes first. Answers that haven't changed still count as new
 * when the study code was entered after the run on screen ([runBeforeStudy]), so a participant can make a coded run.
 */
internal fun updateBlocker(
    draft: Profile,
    hasRun: Boolean,
    changed: Boolean,
    online: Boolean,
    runBeforeStudy: Boolean = false
): UpdateBlocker? = when {
    draft.educationId == null || draft.years == null -> UpdateBlocker.NEED_ANSWERS
    draft.skills.size < MIN_SKILLS -> UpdateBlocker.NEED_SKILLS
    hasRun && !changed && !runBeforeStudy -> UpdateBlocker.UP_TO_DATE
    !online -> UpdateBlocker.OFFLINE
    else -> null
}

/** What the status row under Profile's card says about the matches on screen. */
enum class ProfileStatus { CURRENT, CHANGED, STUDY_OWED }

/**
 * What Profile shows under its card: a status row ([status], none before the first run) and "Update my matches"
 * ([showButton]), disabled with [reason] under it while there is something to fix first.
 */
internal data class ProfileUpdateUi(val status: ProfileStatus?, val showButton: Boolean, val reason: UpdateBlocker?) {
    val buttonEnabled: Boolean get() = showButton && reason == null
}

/**
 * Profile's update area for [blocker] (from [updateBlocker]). Matches that already use the answers get a quiet status
 * and no button; otherwise the button shows, with its reason when it can't run yet, and the row says why a new run is
 * due: the answers changed, or the study code was entered after the run on screen ([runBeforeStudy]).
 */
internal fun profileUpdateUi(
    blocker: UpdateBlocker?,
    hasRun: Boolean,
    changed: Boolean,
    runBeforeStudy: Boolean
): ProfileUpdateUi {
    if (blocker == UpdateBlocker.UP_TO_DATE) return ProfileUpdateUi(ProfileStatus.CURRENT, showButton = false, reason = null)
    val status = when {
        !hasRun -> null
        changed -> ProfileStatus.CHANGED
        runBeforeStudy -> ProfileStatus.STUDY_OWED
        else -> null
    }
    return ProfileUpdateUi(status, showButton = true, reason = blocker)
}

/**
 * What TalkBack reads for a tappable Profile row: its label, its answer ([value], left out when there is none), then
 * the action, so the whole row is one stop ("Education, At university, no degree yet, Change").
 */
internal fun profileRowDescription(label: String, value: String?, action: String): String =
    listOfNotNull(label, value?.takeIf { it.isNotBlank() }, action).joinToString(", ")

/**
 * How many of [picks] sit in each Skills tab, as (catalog key, count) in tab order. Tabs with no picks are left out,
 * and so are names the catalog no longer knows. The tabs are the catalog's own [categories].
 */
internal fun picksByTab(picks: Collection<String>, categories: List<SkillCatalog.Category>): List<Pair<String, Int>> {
    val picked = picks.toHashSet()
    return categories
        .map { cat -> cat.key to cat.options.count { it.name in picked } }
        .filter { it.second > 0 }
}

/** The skill chips Profile shows: [shown] in pick order, [hidden] folded into "+N more", and whether a toggle shows. */
internal data class ProfileChips(val shown: List<String>, val hidden: Int, val expandable: Boolean)

/** Every pick when [expanded], else the first [max]; the toggle shows whenever there are more picks than [max]. */
internal fun profileChips(labels: List<String>, expanded: Boolean, max: Int): ProfileChips {
    val shown = if (expanded) labels else labels.take(max)
    return ProfileChips(shown, hidden = labels.size - shown.size, expandable = labels.size > max)
}

/** "4 languages", "2 databases" and so on, by catalog key; the words match the Skills tabs. */
private fun tabCountPlural(key: String): Int = when (key) {
    "lang" -> R.plurals.profile_count_lang
    "db" -> R.plurals.profile_count_db
    "plat" -> R.plurals.profile_count_plat
    else -> R.plurals.profile_count_fw
}

/** Which line under Profile's card TalkBack reads after a change. */
enum class ProfileAnnounce { NONE, TITLE, REASON }

/**
 * One announcement per change: a new status title wins over a new reason, which then changes quietly; nothing is read
 * on [arrival], including a row that fills in late after a restart. [reasonChanges] is false when the reason goes away.
 */
internal fun profileAnnounce(titleChanges: Boolean, reasonChanges: Boolean, arrival: Boolean): ProfileAnnounce = when {
    arrival -> ProfileAnnounce.NONE
    titleChanges -> ProfileAnnounce.TITLE
    reasonChanges -> ProfileAnnounce.REASON
    else -> ProfileAnnounce.NONE
}

/** The model version line in "About PathFinder": the latest run's model, or null when there is none to name. */
internal fun aboutModelVersion(latest: String?): String? = latest?.takeIf { it.isNotBlank() }

/** One kind of row the study sync still has to send. */
enum class SyncPart { MATCHES, ANSWERS }

/** What the joined study card says about sending: everything is sent, or what is still waiting. */
sealed interface SyncStatus {
    data object AllSent : SyncStatus
    /** [runs] matches and [answers] feedback answers (withdrawn ones included) not accepted by the server yet. */
    data class Waiting(val runs: Int, val answers: Int) : SyncStatus {
        /** The parts of "2 matches and 1 answer waiting to send", zero parts left out. */
        fun parts(): List<Pair<SyncPart, Int>> =
            listOf(SyncPart.MATCHES to runs, SyncPart.ANSWERS to answers).filter { it.second > 0 }
    }
}

/** The study card's sync line from the counts of rows under the code that are waiting to send. */
internal fun syncStatus(runs: Int, answers: Int): SyncStatus =
    if (runs == 0 && answers == 0) SyncStatus.AllSent else SyncStatus.Waiting(runs, answers)
