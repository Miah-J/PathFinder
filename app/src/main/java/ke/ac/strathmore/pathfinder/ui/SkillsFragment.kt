package ke.ac.strathmore.pathfinder.ui

import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.core.view.doOnNextLayout
import androidx.core.view.isEmpty
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.MIN_SKILLS
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.data.SkillOption
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import ke.ac.strathmore.pathfinder.databinding.FragmentSkillsBinding
import ke.ac.strathmore.pathfinder.databinding.ViewSegmentBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Tray chips to take away and skills to add at the end, from what the tray shows and what is picked. */
internal class TrayChanges(val removed: List<String>, val added: List<String>)

/**
 * The tray keeps the order skills were picked in: a new pick joins at the end and the others stay where they are.
 * [shown] lists the tray's chips that are not already on their way out.
 */
internal fun trayChanges(shown: List<String>, picked: Set<String>): TrayChanges =
    TrayChanges(removed = shown.filter { it !in picked }, added = picked.filter { it !in shown })

/**
 * Step 2: what the user has worked with. Nothing moves under the user's thumb: chips keep their width when picked,
 * the tray's height is always reserved, and new picks join the tray at its end.
 */
class SkillsFragment : Fragment(R.layout.fragment_skills) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentSkillsBinding? = null
    private val b get() = _b!!

    private var tab = "lang"
    private val medium: Typeface? by lazy { ResourcesCompat.getFont(requireContext(), R.font.dm_sans_medium) }
    private val strong: Typeface? by lazy { ResourcesCompat.getFont(requireContext(), R.font.dm_sans_semibold) }
    private var query = ""
    /** Set while a tab tap clears the search, so the chips change once, inside the tab's fade, not twice. */
    private var switchingTab = false
    /** Tabs opened past the first 20 options, and whether the current search shows all its matches. */
    private val expandedTabs = mutableSetOf<String>()
    private var searchExpanded = false
    private val catalog get() = vm.repo.skillCatalog
    private val segments: Map<String, ViewSegmentBinding>
        get() = mapOf("lang" to b.tabLang, "db" to b.tabDb, "plat" to b.tabPlat, "fw" to b.tabFw)
    /** Option names in the order their chips sit in the chip group. */
    private var shownNames: List<String> = emptyList()
    /** Whether the footer is shown or on its way in; it hides while the keyboard is open. */
    private var footerShown = true
    /** Whether "Your picks will appear here" is shown or on its way in. The layout starts with it shown. */
    private var trayPlaceholderShown = true

    // Play only (matching on the phone): the live strip and the "Often used with" row, inflated from their stubs.
    private var live: View? = null
    private var liveStrip: LiveRouteStrip? = null
    private var closest: TextView? = null
    private var suggest: View? = null
    private var suggestTitle: TextView? = null
    private var suggestChips: ChipGroup? = null
    /** The family leading on the strip, or null while it waits for three picks. */
    private var leader: FamilyLine? = null
    private var liveJob: Job? = null
    /** What the suggestion row shows now: its title and options, so an unchanged row is never faded. */
    private var shownSuggestions: Pair<String, List<String>>? = null

    /** Copy for the "Show all" / "Show fewer" toggle and its status line, per tab and for search results. */
    private class ListCopy(val showAll: Int, val showFewer: Int, val showingAll: Int)
    private val listCopy = mapOf(
        "lang" to ListCopy(
            R.string.skills_show_all_lang, R.string.skills_show_fewer_lang, R.string.skills_showing_all_lang
        ),
        "db" to ListCopy(R.string.skills_show_all_db, R.string.skills_show_fewer_db, R.string.skills_showing_all_db),
        "plat" to ListCopy(
            R.string.skills_show_all_plat, R.string.skills_show_fewer_plat, R.string.skills_showing_all_plat
        ),
        "fw" to ListCopy(R.string.skills_show_all_fw, R.string.skills_show_fewer_fw, R.string.skills_showing_all_fw),
        SEARCH to ListCopy(
            R.string.skills_show_all_matches, R.string.skills_show_fewer_matches, R.string.skills_showing_all_matches
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentSkillsBinding.bind(view)
        vm.warmUp() // "Find my matches" is on this screen; see AppViewModel.warmUp
        footerShown = true
        trayPlaceholderShown = true
        // The bottom pads for the keyboard too, so the chips end above it. While typing, the keyboard owns the bottom
        // of the screen: the footer fades away so results stay visible. While the keyboard is still sliding,
        // followKeyboard carries the footer on top of it instead, and this runs again once it stops.
        view.padForSystemBars(top = true, bottom = true, ime = true) { insets ->
            if (!view.keyboardMoving) showFooter(!insets.isVisible(WindowInsetsCompat.Type.ime()))
        }
        view.followKeyboard(b.footer) { opening -> if (!opening) showFooter(true) }
        setupStepHeader(b.header, Step.SKILLS, getString(R.string.skills_title), getString(R.string.skills_body))
        b.header.root.scrollAwayWithLargeText()
        compactSkillsForLargeText(b)

        catalog.categories.forEach { cat ->
            val seg = segments.getValue(cat.key)
            seg.segLabel.text = cat.label
            seg.root.setOnClickListener {
                if (tab == cat.key && query.isEmpty()) return@setOnClickListener
                it.feel(Feel.SEGMENT)
                tab = cat.key
                showTab()
            }
        }

        b.search.doAfterTextChanged {
            val next = it?.toString()?.trim().orEmpty()
            if (next != query) searchExpanded = false
            query = next
            if (!switchingTab) renderChips()
        }
        b.search.setOnEditorActionListener { v, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                WindowInsetsControllerCompat(requireActivity().window, v).hide(WindowInsetsCompat.Type.ime())
                v.clearFocus()
                true
            } else false
        }
        b.btnClear.setOnClickListener { b.search.setText("") }
        b.btnShowAll.setOnClickListener {
            it.feel(Feel.SEGMENT)
            toggleList()
        }
        // A spring drives the button's scale (press and wake-up), so it has no press StateListAnimator.
        b.btnFind.springOnPress()
        setUpNext()

        if (matchingIsLocal) inflateLiveViews()
        renderChips()
        renderFooter(first = true)

        if (editing) {
            b.header.progress.isVisible = false
            b.header.eyebrow.isVisible = false
        }
    }

    /** The main button: find matches (study), continue to Interests (play), or Done when opened from Profile. */
    private fun setUpNext() {
        when (skillsNext(resources.getBoolean(R.bool.pf_interests), editing)) {
            // Matches starts the run and shows it loading, then draws the results in place.
            SkillsNext.FIND_MATCHES ->
                b.btnFind.setOnClickListener { findNavController().navigate(R.id.runMatching, bundleOf("run" to true)) }
            SkillsNext.INTERESTS -> {
                b.btnFind.setText(R.string.skills_continue)
                b.btnFind.setOnClickListener {
                    findNavController().navigateFrom(R.id.skillsFragment, R.id.toInterests)
                }
            }
            // Opened from Profile to change the picks: they are already kept, so the button just goes back.
            SkillsNext.DONE -> {
                b.btnFind.setText(R.string.done)
                b.btnFind.setOnClickListener { findNavController().navigateUp() }
            }
        }
    }

    private val editing get() = arguments?.getBoolean(ARG_EDITING) == true

    /**
     * A tab tap: the white tile slides to the tab straight away, while the chips fade out, change and fade back in
     * at the top of the new list. A tap during a search clears it.
     */
    private fun showTab() {
        if (query.isNotEmpty()) {
            switchingTab = true
            b.search.setText("")
            switchingTab = false
        }
        renderTabs()
        val scroll = b.chipsScroll
        val swap = {
            renderChips()
            scroll.scrollTo(0, 0)
        }
        if (!requireContext().motionEnabled()) {
            swap()
            return
        }
        scroll.animate().alpha(0f).setStartDelay(0).setDuration(Motion.QUICK_EXIT)
            .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction {
                if (_b == null) return@withEndAction
                swap()
                scroll.animate().alpha(1f).setStartDelay(0).setDuration(Motion.EFFECT)
                    .setInterpolator(Motion.STANDARD).start()
            }
            .start()
    }

    /**
     * Rebuilds the option chips for the current tab, or across all tabs while searching. A list opens at its 20 most
     * used options (plus anything already picked), so a keystroke rebuilds about 20 chips, not the whole catalog.
     */
    private fun renderChips() {
        val all = currentOptions()
        val items = SkillCatalog.visibleOptions(all, vm.skills.value, isExpanded())
        b.chips.removeAllViews()
        items.forEach { b.chips.addView(chipFor(it)) }
        shownNames = items.map { it.name }
        renderSuggestions(animate = false)
        b.chips.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        b.noResults.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        b.noResultsTitle.text = getString(R.string.skills_none_title, query)
        renderListToggle(all)
        renderTabs()
    }

    /**
     * "Show all" / "Show fewer": adds or removes only the chips past the cut. The chips already on screen are kept
     * and the toggle stays in place, so a screen reader keeps its place; the status line announces the change.
     */
    private fun toggleList() {
        if (query.isNotEmpty()) searchExpanded = !searchExpanded
        else if (!expandedTabs.add(tab)) expandedTabs.remove(tab)
        val all = currentOptions()
        val target = SkillCatalog.visibleOptions(all, vm.skills.value, isExpanded())
        val changes = SkillCatalog.listChanges(shownNames, target)
        b.chips.children.filter { it.tag in changes.removed }.toList().forEach { b.chips.removeView(it) }
        changes.inserted.forEach { (index, option) -> b.chips.addView(chipFor(option), index) }
        shownNames = target.map { it.name }
        renderListToggle(all)
        // The new chips push the toggle down. On screen it keeps TalkBack's focus; scrolled away, TalkBack drops its
        // place and starts again at the top. So with touch exploration on, scroll just enough to keep it in view.
        val a11y = requireContext().getSystemService(AccessibilityManager::class.java)
        if (changes.inserted.isNotEmpty() && a11y?.isTouchExplorationEnabled == true) {
            b.btnShowAll.doOnNextLayout { it.requestRectangleOnScreen(Rect(0, 0, it.width, it.height), true) }
        }
    }

    /** The current tab's options, or every match while searching. */
    private fun currentOptions(): List<SkillOption> =
        if (query.isNotEmpty()) catalog.search(query) else catalog.categories.first { it.key == tab }.options

    private fun isExpanded() = if (query.isNotEmpty()) searchExpanded else tab in expandedTabs

    /** The toggle shows only when the short list leaves something out; the status line only while all are shown. */
    private fun renderListToggle(all: List<SkillOption>) {
        val copy = listCopy.getValue(if (query.isNotEmpty()) SEARCH else tab)
        val expanded = isExpanded()
        val needed = SkillCatalog.visibleOptions(all, vm.skills.value, expanded = false).size < all.size
        b.btnShowAll.visibility = if (needed) View.VISIBLE else View.GONE
        b.btnShowAll.text = if (expanded) getString(copy.showFewer) else getString(copy.showAll, all.size)
        b.listStatus.text = getString(copy.showingAll, all.size)
        b.listStatus.visibility = if (needed && expanded) View.VISIBLE else View.GONE
    }

    private fun chipFor(option: SkillOption): SkillChip {
        val name = option.name
        val chip = layoutInflater.inflate(R.layout.chip_filter, b.chips, false) as SkillChip
        chip.text = option.label
        chip.tag = name
        chip.isChecked = name in vm.skills.value
        chip.setOnCheckedChangeListener { v, isChecked ->
            // The tray also unchecks this chip after removing the skill; the profile already agrees then.
            if ((name in vm.skills.value) == isChecked) return@setOnCheckedChangeListener
            vm.setSkill(name, isChecked)
            v.feel(if (isChecked) Feel.TOGGLE_ON else Feel.TOGGLE_OFF)
            renderFooter()
        }
        return chip
    }

    /** Segments show how many skills are picked in each category. No segment is active while searching. */
    private fun renderTabs() {
        catalog.categories.forEach { cat ->
            val seg = segments.getValue(cat.key)
            val active = query.isEmpty() && tab == cat.key
            seg.root.isSelected = active
            seg.segLabel.isSelected = active
            seg.segLabel.typeface = if (active) strong else medium
            setCount(seg, cat.options.count { it.name in vm.skills.value })
            ViewCompat.setStateDescription(seg.root, if (active) getString(R.string.skills_tab_selected) else null)
        }
        b.tabs.select(if (query.isEmpty()) b.tabs.indexOfChild(segments.getValue(tab).root) else null)
    }

    /**
     * The "n picked" line under a tab label. A new number cross-fades in place. When the line appears or goes, it
     * fades while the label slides to make room; the segment's height is reserved, so nothing outside it moves.
     */
    private fun setCount(seg: ViewSegmentBinding, n: Int) {
        val count = seg.segCount
        val text = resources.getQuantityString(R.plurals.skills_tab_picked, n, n)
        val show = n > 0
        if (show == count.isVisible) {
            if (show) count.crossFadeText(text)
            return
        }
        if (requireContext().motionEnabled()) {
            TransitionManager.beginDelayedTransition(
                seg.root,
                TransitionSet().addTransition(ChangeBounds()).addTransition(Fade())
                    .setDuration(Motion.EFFECT).setInterpolator(Motion.STANDARD)
            )
        }
        // A line that appears gets its text first. A line that goes keeps its old text as it fades, rather than
        // flashing "0 picked".
        if (show) count.crossFadeText(text, animate = false)
        count.isVisible = show
    }

    /** Footer: the picks tray, the hint and the "Find my matches" button, which needs three picks. */
    private fun renderFooter(first: Boolean = false) {
        val picked = vm.skills.value
        syncTray(picked)
        val total = picked.size
        val missing = MIN_SKILLS - total
        // On the phone, a large enough profile also says how often matches of its size were right in testing, from the
        // calibration file of the model that will score it (the wants model's when wants are picked).
        val figure = if (matchingIsLocal) {
            val calibration = vm.repo.calibrations.forProfile(vm.draft.value)
            strengthFigure(total, calibration, calibration.modelVersion)
        } else {
            null
        }
        b.hint.crossFadeText(
            when {
                // Opened from Profile: Profile's own line explains a short list, so this just counts.
                editing -> resources.getQuantityString(R.plurals.skills_hint_editing, total, total)
                figure != null -> resources.getQuantityString(R.plurals.skills_strength, figure, figure)
                missing <= 0 -> resources.getQuantityString(R.plurals.skills_hint_enough, total, total)
                total > 0 -> resources.getQuantityString(R.plurals.skills_hint_more, missing, missing)
                else -> getString(R.string.skills_hint_none, MIN_SKILLS)
            }
        )
        setFindEnabled(editing || total >= MIN_SKILLS)
        renderTabs()
        if (live != null) {
            updateLive(animate = !first)
            renderSuggestions(animate = !first)
        }
    }

    // ---- Live strip and suggestions (play) ----

    private fun inflateLiveViews() {
        live = b.liveStripStub.inflate().also { group ->
            liveStrip = group.findViewById(R.id.live_strip)
            closest = group.findViewById(R.id.closest)
            // From 130% text the stops give way to the leader's name alone. Below that the leader is named under its
            // stop, so the line would say it twice; it stays out to keep the footer short.
            val stops = liveStripShowsStops(requireContext().fontScale)
            liveStrip?.isVisible = stops
            if (stops) closest?.isVisible = false
            group.contentDescription = getString(R.string.skills_strip_waiting)
        }
        suggest = b.suggestionsStub.inflate().also { group ->
            suggestTitle = group.findViewById(R.id.suggest_title)
            suggestChips = group.findViewById(R.id.suggest_chips)
        }
    }

    /**
     * Brings the strip in line with the picks: from three picks it asks the engine for each family's score (off the
     * main thread, under the engine's lock) and springs the stops; the leader's name changes by cross-fade, and a new
     * leader plays [Feel.LEAD] and is announced once. A newer pick cancels a score still being worked out.
     */
    private fun updateLive(animate: Boolean) {
        liveJob?.cancel()
        val profile = vm.draft.value
        val picks = profile.skills.size
        liveJob = viewLifecycleOwner.lifecycleScope.launch {
            val scores = if (picks >= STRIP_MIN_PICKS) vm.repo.liveScores(profile) else null
            val group = live ?: return@launch
            val previous = leader
            val state = stripState(scores, picks, previous)
            leader = state.leader
            liveStrip?.show(state, animate)
            val name = state.leader?.let { inlineName(getString(it.shortName)) }
            val text = name?.let { getString(R.string.skills_closest, it) }
            closest?.takeIf { liveStrip?.isVisible != true }?.let { line ->
                if (text != null) {
                    line.crossFadeText(text, animate)
                    line.visibility = View.VISIBLE
                } else {
                    line.visibility = View.INVISIBLE
                }
            }
            group.contentDescription = text ?: getString(R.string.skills_strip_waiting)
            if (animate && leadChanged(previous, state.leader)) group.feel(Feel.LEAD)
            if (animate && text != null && leadAnnounced(previous, state.leader)) group.announceForAccessibility(text)
        }
    }

    /**
     * The "Often used with" row: options linked to the latest pick, in the tab on screen (every tab while searching),
     * not picked yet. It changes only when the picks, the tab or the search change, by cross-fade, at a fixed height.
     */
    private fun renderSuggestions(animate: Boolean) {
        val group = suggest ?: return
        val picks = vm.skills.value.toList()
        val inTab = if (query.isNotEmpty()) null
        else catalog.categories.firstOrNull { it.key == tab }?.options?.map { it.name }?.toSet()
        val found = suggestions(picks, vm.repo.skillLinks, inTab)
        // No pick yet: an invitation. Picks without links in this tab: the row empties but keeps its height.
        val title = when {
            found != null -> getString(R.string.skills_suggest_title, catalog.label(found.from))
            picks.isEmpty() -> getString(R.string.skills_suggest_empty)
            else -> ""
        }
        val options = found?.options.orEmpty()
        val next = title to options
        if (next != shownSuggestions) {
            shownSuggestions = next
            swapSuggestions(group, title, options, animate)
        }
    }

    /** Puts [title] and chips for [options] in the row, by cross-fade when [animate] and motion is on. */
    private fun swapSuggestions(group: View, title: String, options: List<String>, animate: Boolean) {
        val swap = {
            suggestTitle?.text = title
            suggestChips?.let { chips ->
                chips.removeAllViews()
                options.mapNotNull(catalog::option).forEach { chips.addView(suggestionChip(chips, it)) }
            }
        }
        if (!animate || !requireContext().motionEnabled() || !group.isLaidOut) {
            group.animate().cancel()
            group.alpha = 1f
            swap()
            return
        }
        group.animate().alpha(0f).setStartDelay(0).setDuration(Motion.QUICK_EXIT)
            .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction {
                if (_b == null) return@withEndAction
                swap()
                group.animate().alpha(1f).setStartDelay(0).setDuration(Motion.EFFECT)
                    .setInterpolator(Motion.STANDARD).start()
            }
            .start()
    }

    /** A suggested option: tapping it picks the skill, checks its chip in the grid if shown, and refreshes the row. */
    private fun suggestionChip(parent: ChipGroup, option: SkillOption): SkillChip {
        val name = option.name
        val chip = layoutInflater.inflate(R.layout.chip_filter, parent, false) as SkillChip
        chip.text = option.label
        chip.tag = name
        chip.isChecked = false
        chip.setOnCheckedChangeListener { v, isChecked ->
            if (!isChecked || name in vm.skills.value) return@setOnCheckedChangeListener
            vm.setSkill(name, true)
            v.feel(Feel.TOGGLE_ON)
            b.chips.findViewWithTag<SkillChip>(name)?.isChecked = true
            renderFooter()
        }
        return chip
    }

    /** Brings the tray in line with the picks: removed picks leave, new ones join at the end. */
    private fun syncTray(picked: Set<String>) {
        val shown = b.picks.children.mapNotNull { it.tag as? String }.toList()
        val changes = trayChanges(shown, picked)
        changes.removed.forEach { name -> b.picks.findViewWithTag<View>(name)?.let { leaveTray(it) } }
        // The placeholder fades out before the first pick slides in, and comes back only once the last pick has
        // gone (see leaveTray), so the two are never on screen together.
        val entranceDelay = if (picked.isNotEmpty() && setTrayPlaceholder(false)) Motion.QUICK_EXIT else 0L
        changes.added.forEach { joinTray(it, entranceDelay) }
        if (picked.isEmpty() && b.picks.isEmpty()) setTrayPlaceholder(true)
    }

    /**
     * A new pick slides in from the right at the end of the tray after [delay], and the tray scrolls to show it.
     */
    private fun joinTray(name: String, delay: Long) {
        val label = catalog.label(name)
        val chip = layoutInflater.inflate(R.layout.chip_pick, b.picks, false) as Chip
        chip.text = label
        chip.tag = name
        val removeLabel = getString(R.string.skills_remove_pick, label)
        chip.contentDescription = removeLabel
        chip.closeIconContentDescription = removeLabel
        val remove = View.OnClickListener { removeFromTray(name, it) }
        chip.setOnCloseIconClickListener(remove)
        chip.setOnClickListener(remove)
        b.picks.addView(chip)
        // On a fresh screen the tray is filled before the first layout: no entrance, and it starts at the left.
        if (!b.picks.isLaidOut) return
        val motion = requireContext().motionEnabled()
        if (motion) {
            chip.alpha = 0f
            chip.translationX = TRAY_ENTER_DISTANCE.dpF
            chip.animate().alpha(1f).translationX(0f).setStartDelay(delay).setDuration(Motion.ENTER)
                .setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
        }
        b.picks.doOnNextLayout {
            val scroll = _b?.picksScroll ?: return@doOnNextLayout
            if (motion) scroll.smoothScrollTo(it.width, 0) else scroll.scrollTo(it.width, 0)
        }
    }

    /** The user took a skill out of the tray. The grid chip un-picks in place if this tab shows it. */
    private fun removeFromTray(name: String, chip: View) {
        if (name !in vm.skills.value) return // already on its way out
        chip.feel(Feel.TOGGLE_OFF)
        vm.setSkill(name, false)
        b.chips.findViewWithTag<SkillChip>(name)?.isChecked = false
        renderFooter()
    }

    /** A pick leaves: it shrinks a little and fades, faster than one arrives, then the picks after it close the gap. */
    private fun leaveTray(chip: View) {
        chip.tag = null // no longer counted as shown, so picking the skill again adds a new chip at the end
        chip.setOnClickListener(null)
        (chip as Chip).setOnCloseIconClickListener(null)
        if (!requireContext().motionEnabled() || !b.picks.isLaidOut) {
            b.picks.removeView(chip)
            return
        }
        chip.animate().scaleX(LEAVING_SCALE).scaleY(LEAVING_SCALE).alpha(0f).translationX(0f).setStartDelay(0)
            .setDuration(Motion.EFFECT).setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction {
                val picks = _b?.picks ?: return@withEndAction
                TransitionManager.beginDelayedTransition(
                    picks, ChangeBounds().setDuration(Motion.CLOSE_GAP).setInterpolator(Motion.STANDARD)
                )
                picks.removeView(chip)
                if (picks.isEmpty() && vm.skills.value.isEmpty()) setTrayPlaceholder(true)
            }
            .start()
    }

    /**
     * Shows or hides "Your picks will appear here", which holds the tray's place while nothing is picked. Returns
     * true when it starts fading out, so the first pick can wait for it.
     */
    private fun setTrayPlaceholder(show: Boolean): Boolean {
        val placeholder = _b?.trayEmpty ?: return false
        if (show == trayPlaceholderShown) return false
        trayPlaceholderShown = show
        if (!placeholder.context.motionEnabled() || !placeholder.isLaidOut) {
            placeholder.animate().cancel()
            placeholder.alpha = 1f
            placeholder.visibility = if (show) View.VISIBLE else View.INVISIBLE
            return false
        }
        if (show) {
            if (placeholder.visibility != View.VISIBLE) placeholder.alpha = 0f
            placeholder.visibility = View.VISIBLE
            placeholder.animate().alpha(1f).setStartDelay(0).setDuration(Motion.EFFECT)
                .setInterpolator(Motion.STANDARD).start()
            return false
        }
        placeholder.animate().alpha(0f).setStartDelay(0).setDuration(Motion.QUICK_EXIT)
            .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction { if (!trayPlaceholderShown) _b?.trayEmpty?.visibility = View.INVISIBLE }
            .start()
        return true
    }

    /**
     * "Find my matches" wakes at three picks: its colours cross-fade ([setEnabledFading]) and it settles from slightly
     * small. Dropping back to two cross-fades the colours back.
     */
    private fun setFindEnabled(enabled: Boolean) {
        val button = b.btnFind
        if (button.isEnabled == enabled) return
        button.setEnabledFading(enabled)
        if (enabled) {
            button.springTo(DynamicAnimation.SCALE_X, 1f, Motion.SETTLE, from = WAKE_SCALE)
            button.springTo(DynamicAnimation.SCALE_Y, 1f, Motion.SETTLE, from = WAKE_SCALE)
        }
    }

    /** Fades the footer in or out. It goes only once the keyboard is fully open, and comes back as it starts to close. */
    private fun showFooter(show: Boolean) {
        val footer = _b?.footer ?: return
        if (show == footerShown) return
        footerShown = show
        if (!footer.context.motionEnabled()) {
            footer.animate().cancel()
            footer.alpha = 1f
            footer.isVisible = show
            return
        }
        if (show) {
            footer.isVisible = true
            footer.animate().alpha(1f).setStartDelay(0).setDuration(Motion.ENTER)
                .setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
        } else {
            footer.animate().alpha(0f).setStartDelay(0).setDuration(Motion.EXIT)
                .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
                .withEndAction { if (!footerShown) _b?.footer?.isVisible = false }
                .start()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // The keyboard callback holds the footer and the root; drop it with the view.
        _b?.footer?.let { ViewCompat.setWindowInsetsAnimationCallback(it, null) }
        liveJob?.cancel()
        liveJob = null
        live = null
        liveStrip = null
        closest = null
        suggest = null
        suggestTitle = null
        suggestChips = null
        shownSuggestions = null
        leader = null
        _b = null
    }

    private companion object {
        /** [listCopy] key for search results. */
        const val SEARCH = "search"
        /** How far right of its place a new tray pick starts, in dp. */
        const val TRAY_ENTER_DISTANCE = 16f
        /** Size a removed pick shrinks to as it fades. */
        const val LEAVING_SCALE = 0.92f
        /** Size "Find my matches" settles from when it wakes. */
        const val WAKE_SCALE = 0.98f
    }
}
