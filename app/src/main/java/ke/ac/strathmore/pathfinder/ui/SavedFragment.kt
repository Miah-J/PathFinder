package ke.ac.strathmore.pathfinder.ui

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.appcompat.widget.PopupMenu
import androidx.core.animation.addListener
import androidx.core.os.bundleOf
import androidx.core.view.doOnNextLayout
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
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
import androidx.transition.TransitionValues
import androidx.transition.Visibility
import com.google.android.material.snackbar.Snackbar
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.databinding.FragmentSavedBinding
import ke.ac.strathmore.pathfinder.databinding.ItemRunBinding
import ke.ac.strathmore.pathfinder.databinding.ItemSavedFamilyBinding
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * What a saved family's row shows. [latest] is true when the family is in the latest run: [score] is then its score
 * there and [change] the points gained (or lost, negative) since it was saved. Otherwise [score] is the saved score.
 */
internal data class SavedLine(val score: Int, val latest: Boolean, val change: Int?)

/** Picks [SavedLine] for a family saved at [savedScore], given the latest run's results (null when there is no run). */
internal fun savedLine(savedScore: Int, label: String, latest: List<Recommendation>?): SavedLine {
    val now = latest?.firstOrNull { it.label == label }?.score ?: return SavedLine(savedScore, latest = false, change = null)
    return SavedLine(now, latest = true, change = now - savedScore)
}

/** Runs shown before "Show all N runs". */
internal const val RUN_CUT = 5

/** How many runs the timeline shows: all of them up to [RUN_CUT], then the newest [RUN_CUT] until expanded. */
internal fun runsShown(total: Int, expanded: Boolean): Int = if (expanded || total <= RUN_CUT) total else RUN_CUT

internal fun runsNeedToggle(total: Int): Boolean = total > RUN_CUT

/**
 * Points the top family of [run] moved since [older], the run before it, or null for no movement line. When the top
 * family changed, it is compared with that family's own score in the older run (null if it wasn't there or that run
 * can't be read); the sentence above already says the family moved. No change is null too: "Still your closest match,
 * 44% last time" already says it held.
 */
internal fun topMovement(run: RunEntity, older: RunEntity?, results: (RunEntity) -> List<Recommendation>?): Int? {
    if (older == null) return null
    val before = if (older.topLabel == run.topLabel) {
        older.topScore
    } else {
        try {
            results(older)?.firstOrNull { it.label == run.topLabel }?.score
        } catch (e: RuntimeException) {
            null
        }
    } ?: return null
    return (run.topScore - before).takeIf { it != 0 }
}

/** Everything here comes from Room, so it opens with no connection. */
class SavedFragment : Fragment(R.layout.fragment_saved) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentSavedBinding? = null
    private val b get() = _b!!
    /** The connection state on screen; null until this view has shown one. */
    private var shownOnline: Boolean? = null
    private var snackbar: Snackbar? = null
    /** "Show all N runs" is on. Kept across rotation. */
    private var runsExpanded = false
    private var shownRunsList: List<RunEntity> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fadeThrough()
        runsExpanded = savedInstanceState?.getBoolean(STATE_RUNS_EXPANDED) ?: false
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentSavedBinding.bind(view)
        view.padForSystemBars(top = true, bottom = false)
        padForBottomNav()
        b.btnUpdate.setOnClickListener {
            if (findNavController().navigateFrom(R.id.savedFragment, R.id.toSkillsFromSaved)) vm.resetMatchState()
        }
        b.btnRunsAll.setOnClickListener {
            it.feel(Feel.SEGMENT)
            toggleRuns()
        }
        b.btnBuild.setOnClickListener { findNavController().navigateFrom(R.id.savedFragment, R.id.toAboutFromSaved) }

        openCompareOnPick(R.id.savedFragment, R.id.toCompareFromSaved)

        shownOnline = null
        watchConnection(::setOnline)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(vm.saved, vm.runs) { saved, runs -> saved to runs }
                        .collect { (saved, runs) -> render(saved, runs) }
                }
            }
        }
    }

    private fun render(saved: List<SavedFamilyEntity>, runs: List<RunEntity>) {
        val empty = saved.isEmpty() && runs.isEmpty()
        b.empty.visibility = if (empty) View.VISIBLE else View.GONE
        b.content.visibility = if (empty) View.GONE else View.VISIBLE
        val catalog = vm.repo.catalog

        b.savedList.removeAllViews()
        b.savedHint.visibility = if (saved.isEmpty() && runs.isNotEmpty()) View.VISIBLE else View.GONE
        // Runs are newest first, so the first one is the run Matches shows.
        // A damaged latest row reads as "no run", so each family keeps the score it was saved with.
        val latest = runs.firstOrNull()?.let { runCatching { vm.repo.decodeResults(it.resultsJson) }.getOrNull() }
        saved.forEach { s ->
            val row = ItemSavedFamilyBinding.inflate(layoutInflater, b.savedList, false)
            val name = catalog.displayName(s.label)
            val line = savedLine(s.score, s.label, latest)
            row.name.text = name
            row.root.softPress()
            if (line.latest) {
                row.desc.text = getString(R.string.saved_latest, line.score)
                row.change.text = changeText(line.change ?: 0, spoken = false)
                row.change.visibility = View.VISIBLE
                row.root.contentDescription = getString(
                    R.string.saved_row_desc_latest, name, line.score, changeText(line.change ?: 0, spoken = true)
                )
            } else {
                row.desc.text = getString(R.string.saved_score, line.score)
                row.root.contentDescription = getString(R.string.saved_row_desc, name, line.score)
            }
            row.root.setOnClickListener {
                val action = familyAction(R.id.toFamilyFromSaved, R.id.toFamilyPagerFromSaved)
                findNavController().navigateFrom(R.id.savedFragment, action, bundleOf("family" to s.label))
            }
            row.btnMore.contentDescription = getString(R.string.saved_more, catalog.displayName(s.label))
            val comparable = canCompare(s.label, latest)
            row.btnMore.setOnClickListener { showRowMenu(it, s, comparable) }
            if (comparable) {
                ViewCompat.addAccessibilityAction(row.root, getString(R.string.compare)) { _, _ ->
                    CompareSheet.show(childFragmentManager, s.label)
                    true
                }
            }
            // The same action from TalkBack's actions menu, without finding the small button.
            ViewCompat.addAccessibilityAction(row.root, getString(R.string.remove_from_saved)) { view, _ ->
                remove(view, s)
                true
            }
            b.savedList.addView(row.root)
        }

        shownRunsList = runs
        b.runs.removeAllViews()
        val count = runsShown(runs.size, runsExpanded)
        for (i in 0 until count) b.runs.addView(runRow(runs, i, lastShown = count - 1))
        renderRunsToggle(runs.size)
    }

    /** One row of "How your matches moved": [i] is its place in [runs], newest first. */
    private fun runRow(runs: List<RunEntity>, i: Int, lastShown: Int): View {
        val catalog = vm.repo.catalog
        val run = runs[i]
        val older = runs.getOrNull(i + 1)
        val row = ItemRunBinding.inflate(layoutInflater, b.runs, false)
        row.metaLeft.text = runDate(run.createdAt)
        row.metaRight.text = resources.getQuantityString(R.plurals.skills_count, run.skillCount, run.skillCount)
        row.name.text = catalog.displayName(run.topLabel)
        row.value.text = "${run.topScore}%"
        // The card reads its own text to TalkBack; the action says what a double tap does.
        row.card.softPress()
        row.card.setOnClickListener { RunSheet.show(childFragmentManager, run.uuid) }
        ViewCompat.replaceAccessibilityAction(
            row.card, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK, getString(R.string.run_open), null
        )
        row.desc.text = when {
            older == null -> getString(R.string.history_first)
            older.topLabel != run.topLabel -> getString(
                R.string.history_moved,
                inlineName(catalog.displayName(run.topLabel)),
                inlineName(catalog.displayName(older.topLabel))
            )
            else -> getString(R.string.history_same, older.topScore)
        }
        val move = topMovement(run, older) { vm.repo.decodeResults(it.resultsJson) }
        if (move != null) {
            row.movement.visibility = View.VISIBLE
            row.movementIcon.setImageResource(if (move > 0) R.drawable.ic_move_up else R.drawable.ic_move_down)
            row.movementText.text = resources.getQuantityString(
                if (move > 0) R.plurals.run_move_up else R.plurals.run_move_down, abs(move), abs(move)
            )
        }
        // Newest run is a filled stop. The line runs from the newest stop to the last one shown.
        if (i == 0) row.stop.setBackgroundResource(R.drawable.stop_small_filled)
        styleRunLine(row.line, i, lastShown)
        return row.root
    }

    /** The timeline's line starts at the first stop and ends at the last stop shown. */
    private fun styleRunLine(line: View, i: Int, lastShown: Int) {
        val lp = line.layoutParams as FrameLayout.LayoutParams
        lp.topMargin = if (i == 0) 25.dp else 0
        lp.height = if (i == lastShown) 25.dp - lp.topMargin else FrameLayout.LayoutParams.MATCH_PARENT
        line.visibility = if (lastShown > 0) View.VISIBLE else View.INVISIBLE
        line.layoutParams = lp
    }

    /**
     * "Show all N runs" / "Show fewer runs", the Skills pattern: only the rows past the cut are added or removed, the
     * toggle stays where it is, and the status line announces the change.
     */
    private fun toggleRuns() {
        val runs = shownRunsList
        val before = b.runs.childCount
        runsExpanded = !runsExpanded
        val after = runsShown(runs.size, runsExpanded)
        if (after > before) {
            for (i in before until after) b.runs.addView(runRow(runs, i, lastShown = after - 1))
            // The old last row now carries the line on to the rows below it.
            b.runs.getChildAt(before - 1)?.findViewById<View>(R.id.line)?.let { styleRunLine(it, before - 1, after - 1) }
        } else if (after < before) {
            b.runs.removeViews(after, before - after)
            b.runs.getChildAt(after - 1)?.findViewById<View>(R.id.line)?.let { styleRunLine(it, after - 1, after - 1) }
        }
        renderRunsToggle(runs.size)
        val a11y = requireContext().getSystemService(AccessibilityManager::class.java)
        if (after > before && a11y?.isTouchExplorationEnabled == true) {
            b.btnRunsAll.doOnNextLayout { it.requestRectangleOnScreen(Rect(0, 0, it.width, it.height), true) }
        }
    }

    private fun renderRunsToggle(total: Int) {
        val needed = runsNeedToggle(total)
        b.btnRunsAll.visibility = if (needed) View.VISIBLE else View.GONE
        b.btnRunsAll.text = if (runsExpanded) getString(R.string.runs_show_fewer) else getString(R.string.runs_show_all, total)
        b.runsStatus.text = getString(R.string.runs_showing_all, total)
        b.runsStatus.visibility = if (needed && runsExpanded) View.VISIBLE else View.GONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_RUNS_EXPANDED, runsExpanded)
    }

    /** "Up 6 points since you saved it", or its lower-case form for the end of a spoken row. */
    private fun changeText(change: Int, spoken: Boolean): String = when {
        change > 0 -> resources.getQuantityString(
            if (spoken) R.plurals.saved_change_up_desc else R.plurals.saved_change_up, change, change
        )
        change < 0 -> resources.getQuantityString(
            if (spoken) R.plurals.saved_change_down_desc else R.plurals.saved_change_down, -change, -change
        )
        else -> getString(if (spoken) R.string.saved_change_same_desc else R.string.saved_change_same)
    }

    /** Compare is offered where the build has it and the latest run has another family to compare with. */
    private fun canCompare(label: String, latest: List<Recommendation>?): Boolean =
        resources.getBoolean(R.bool.pf_compare) && compareChoices(latest.orEmpty().map { it.label }, label).isNotEmpty()

    /** The overflow on a saved family: Compare, where it is offered, and Remove from Saved. */
    private fun showRowMenu(anchor: View, family: SavedFamilyEntity, comparable: Boolean) {
        PopupMenu(requireContext(), anchor).apply {
            if (comparable) menu.add(R.string.compare).setOnMenuItemClickListener {
                CompareSheet.show(childFragmentManager, family.label)
                true
            }
            menu.add(R.string.remove_from_saved).setOnMenuItemClickListener {
                remove(anchor, family)
                true
            }
            show()
        }
    }

    /** Removes [family] at once and offers Undo, which puts it back with the score and date it was saved with. */
    private fun remove(source: View, family: SavedFamilyEntity) {
        source.feel(Feel.TOGGLE_OFF)
        vm.unsave(family.label)
        snackbar?.dismiss()
        snackbar = undoSnackbar(R.string.removed_snack, anchor = requireActivity().findViewById(R.id.nav_bar)) { undo ->
            undo.feel(Feel.TOGGLE_ON)
            vm.restoreSaved(family)
        }
    }

    private fun setOnline(online: Boolean) {
        val binding = _b ?: return
        if (online == shownOnline) return
        val firstShow = shownOnline == null
        shownOnline = online
        // A change while the screen is open moves: the banner drops in or slides away, and what is below follows it.
        if (!firstShow && binding.root.isLaidOut && binding.root.context.motionEnabled()) {
            TransitionManager.beginDelayedTransition(binding.offline.parent as ViewGroup, connectionTransition(online))
        }
        // New matches come from the remote model, so updating waits for a connection.
        binding.offline.visibility = if (online) View.GONE else View.VISIBLE
        binding.btnUpdate.setEnabledFading(online)
        binding.updateNote.visibility = if (online) View.GONE else View.VISIBLE
    }

    /**
     * Going offline the banner arrives (ENTER, decelerating); coming back online it leaves (EXIT, standard), faster.
     * The banner and the content it pushes are one motion, so they share a curve and a duration: on different curves
     * the content would overtake the leaving banner and draw over it. The reason line fades on the same curve and timing
     * as the button's colours, so the two change together.
     */
    private fun connectionTransition(online: Boolean): TransitionSet {
        val time = if (online) Motion.EXIT else Motion.ENTER
        val curve = if (online) Motion.STANDARD else Motion.EMPHASIZED_DECELERATE
        return TransitionSet()
            .setOrdering(TransitionSet.ORDERING_TOGETHER)
            .addTransition(DropFromTop().addTarget(R.id.offline).setDuration(time).setInterpolator(curve))
            .addTransition(ChangeBounds().excludeTarget(R.id.offline, true).setDuration(time).setInterpolator(curve))
            .addTransition(Fade().addTarget(R.id.update_note).setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD))
    }

    /**
     * The offline banner drops in from just above its own top edge, and goes back up the same way. A change that
     * interrupts a slide carries on from where the banner is, instead of jumping it back to rest first.
     */
    private class DropFromTop : Visibility() {
        override fun onAppear(
            sceneRoot: ViewGroup, view: View, startValues: TransitionValues?, endValues: TransitionValues?
        ): Animator {
            // At rest the banner is reset to 0 and fully opaque; anything else means a slide away was interrupted.
            val interrupted = view.translationY != 0f || view.alpha < 1f
            return slide(
                view,
                from = if (interrupted) view.translationY else -view.height.toFloat(), to = 0f,
                alphaFrom = if (interrupted) view.alpha else 0f, alphaTo = 1f
            )
        }

        override fun onDisappear(
            sceneRoot: ViewGroup, view: View, startValues: TransitionValues?, endValues: TransitionValues?
        ): Animator = slide(view, from = view.translationY, to = -view.height.toFloat(), alphaFrom = view.alpha, alphaTo = 0f)

        private fun slide(view: View, from: Float, to: Float, alphaFrom: Float, alphaTo: Float): Animator {
            var cancelled = false
            return ObjectAnimator.ofPropertyValuesHolder(
                view,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, from, to),
                PropertyValuesHolder.ofFloat(View.ALPHA, alphaFrom, alphaTo)
            ).apply {
                // Back to rest only when the slide finished; a cancelled one hands its position to the next slide.
                addListener(
                    onCancel = { cancelled = true },
                    onEnd = {
                        if (!cancelled) {
                            view.translationY = 0f
                            view.alpha = 1f
                        }
                    }
                )
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        snackbar?.dismiss()
        snackbar = null
        _b = null
    }

    private companion object {
        const val STATE_RUNS_EXPANDED = "runs_expanded"
    }
}
