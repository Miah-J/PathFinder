package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.ChipGroup
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.FragmentInterestsBinding
import kotlinx.coroutines.launch

/**
 * Step 3 in play (R.bool.pf_interests): what the student wants to work with next. "Keep working with" lists the picks,
 * ticked; "Want to try" suggests options often used with them and the ones most used in the family they lead in, with
 * a search across every option. Every tick is kept in the draft at once, as on Skills. "Find my matches" stores what is
 * ticked; "Skip this step" stores no wants, so the match uses the model without wants (the skip rule in Matcher.kt).
 * The decisions live in InterestsState.kt.
 */
class InterestsFragment : Fragment(R.layout.fragment_interests) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentInterestsBinding? = null
    private val b get() = _b!!

    private val catalog get() = vm.repo.skillCatalog
    private val picks: List<String> get() = vm.draft.value.skills.toList()
    private val editing get() = arguments?.getBoolean(ARG_EDITING) == true

    /** What is ticked on screen, in the order chosen; the draft's wants follow it once the student touches a chip. */
    private var selection: Set<String> = emptySet()
    private var query = ""
    /** The option names the "Want to try" chips show now, in order. */
    private var shownTry: List<String> = emptyList()
    /** The options most used in the family the picks lead in, once the engine has said which family that is. */
    private var familyOptions: List<String> = emptyList()
    private var footerShown = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentInterestsBinding.bind(view)
        footerShown = true
        selection = savedInstanceState?.getStringArrayList(STATE_SELECTION)?.toCollection(LinkedHashSet())
            ?: startingSelection(picks, vm.draft.value.wants)
        // While typing, the keyboard owns the bottom of the screen, so the footer steps aside.
        view.padForSystemBars(top = true, bottom = true, ime = true) { insets ->
            val show = !insets.isVisible(WindowInsetsCompat.Type.ime())
            if (show != footerShown) {
                footerShown = show
                _b?.footer?.fadeAsFooter(show) { footerShown }
            }
        }
        listOf(b.keepTitle, b.tryTitle).forEach { ViewCompat.setAccessibilityHeading(it, true) }
        setupStepHeader(
            b.header, Step.INTERESTS, getString(R.string.interests_title), getString(R.string.interests_body)
        )

        b.search.doAfterTextChanged {
            val next = it?.toString()?.trim().orEmpty()
            if (next == query) return@doAfterTextChanged
            query = next
            renderTry()
        }
        b.search.setOnEditorActionListener { v, action, _ ->
            if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            WindowInsetsControllerCompat(requireActivity().window, v).hide(WindowInsetsCompat.Type.ime())
            v.clearFocus()
            true
        }
        setUpFooter()
        renderKeep()
        renderTry()
        loadFamilyOptions()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_SELECTION, ArrayList(selection))
    }

    private fun setUpFooter() {
        b.btnInterestsFind.springOnPress()
        if (editing) {
            // Opened from Profile: the ticks are already kept, so the button just goes back.
            b.header.progress.isVisible = false
            b.header.eyebrow.isVisible = false
            b.btnSkip.isVisible = false
            b.btnInterestsFind.setText(R.string.done)
            b.btnInterestsFind.setOnClickListener {
                vm.setWants(wantsToStore(selection, skipped = false))
                findNavController().navigateUp()
            }
            return
        }
        // Stores the answer and runs the match, which clears the stack as "Find my matches" on Skills does.
        val finish = { skipped: Boolean ->
            val nav = findNavController()
            if (nav.currentDestination?.id == R.id.interestsFragment) {
                vm.setWants(wantsToStore(selection, skipped))
                nav.navigate(R.id.runMatching, bundleOf("run" to true))
            }
        }
        b.btnInterestsFind.setOnClickListener { finish(false) }
        b.btnSkip.setOnClickListener { finish(true) }
    }

    /** "Keep working with": every pick, in pick order, ticked while wanted. */
    private fun renderKeep() {
        b.keepChips.removeAllViews()
        keepGroup(picks, selection).forEach { item ->
            b.keepChips.addView(chipFor(item.name, b.keepChips).apply { useHaveColours() })
        }
        syncChecks()
    }

    /** "Want to try": search results while there is a query, otherwise the suggestions. */
    private fun renderTry() {
        val names = if (query.isNotEmpty()) {
            SkillCatalog.visibleOptions(catalog.search(query), selection, expanded = false).map { it.name }
        } else {
            trySuggestions(picks, selection, vm.repo.skillLinks, familyOptions)
        }
        b.tryChips.removeAllViews()
        names.forEach { b.tryChips.addView(chipFor(it, b.tryChips)) }
        shownTry = names
        val none = names.isEmpty()
        b.tryNone.isVisible = none
        b.tryNone.text = if (query.isNotEmpty()) getString(R.string.skills_none_title, query)
        else getString(R.string.interests_try_none)
    }

    /**
     * Asks the phone's engine which family the picks lead in, then adds that family's most used options to the end of
     * the suggestions, so nothing already on screen moves. Study has no engine and keeps the links alone.
     */
    private fun loadFamilyOptions() {
        val profile = vm.draft.value.copy(wants = emptySet())
        if (profile.skills.isEmpty()) return
        viewLifecycleOwner.lifecycleScope.launch {
            val options = vm.repo.withEngine(profile) { engine ->
                val leader = engine.scores(profile).maxByOrNull { it.value }?.key ?: return@withEngine emptyList()
                catalog.categories.flatMap { it.options }
                    .sortedByDescending { engine.facts.fact(leader, it).share }
                    .take(FAMILY_OPTIONS)
                    .map { it.name }
            } ?: return@launch
            if (_b == null) return@launch
            familyOptions = options
            if (query.isNotEmpty()) return@launch
            val added = trySuggestions(picks, selection, vm.repo.skillLinks, familyOptions).filter { it !in shownTry }
            val more = added.take((MAX_TRY_SUGGESTIONS - shownTry.size).coerceAtLeast(0))
            if (more.isEmpty()) return@launch
            more.forEach { b.tryChips.addView(chipFor(it, b.tryChips)) }
            shownTry = shownTry + more
            b.tryNone.isVisible = false
        }
    }

    private fun chipFor(name: String, group: ChipGroup): SkillChip {
        val chip = layoutInflater.inflate(R.layout.chip_filter, group, false) as SkillChip
        chip.text = catalog.label(name)
        chip.tag = name
        chip.isChecked = name in selection
        chip.setOnCheckedChangeListener { v, isChecked ->
            if ((name in selection) == isChecked) return@setOnCheckedChangeListener
            selection = toggled(selection, name, isChecked)
            vm.setWants(selection)
            v.feel(if (isChecked) Feel.TOGGLE_ON else Feel.TOGGLE_OFF)
            syncChecks()
        }
        return chip
    }

    /**
     * A pick found by search is the same option as its "Keep working with" chip: both show one state. Also updates
     * the kept count.
     */
    private fun syncChecks() {
        val count = keptCount(picks, selection)
        b.keepCount.text = resources.getQuantityString(R.plurals.interests_kept, count.of, count.kept, count.of)
        sequenceOf(b.keepChips, b.tryChips).flatMap { it.children }.filterIsInstance<SkillChip>().forEach { chip ->
            val on = chip.tag in selection
            if (chip.isChecked != on) chip.isChecked = on
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    private companion object {
        const val STATE_SELECTION = "interests_selection"
        /** Options taken from the leading family, most used first, before picks and repeats are left out. */
        const val FAMILY_OPTIONS = 20
    }
}

/**
 * Fades the footer out while the keyboard is open and back once it closes, or switches it at once when animations are
 * removed. [stillShown] is read when a fade out ends, so a keyboard that closes mid-fade leaves the footer on screen.
 */
private fun View.fadeAsFooter(show: Boolean, stillShown: () -> Boolean) {
    animate().cancel()
    if (!context.motionEnabled()) {
        alpha = 1f
        isVisible = show
    } else if (show) {
        isVisible = true
        animate().alpha(1f).setStartDelay(0).setDuration(Motion.ENTER)
            .setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
    } else {
        animate().alpha(0f).setStartDelay(0).setDuration(Motion.EXIT)
            .setInterpolator(Motion.EMPHASIZED_ACCELERATE)
            .withEndAction { if (!stillShown()) isVisible = false }
            .start()
    }
}
