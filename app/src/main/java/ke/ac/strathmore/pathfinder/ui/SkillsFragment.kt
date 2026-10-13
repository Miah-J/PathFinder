package ke.ac.strathmore.pathfinder.ui

import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.data.SkillOption
import ke.ac.strathmore.pathfinder.databinding.FragmentSkillsBinding
import ke.ac.strathmore.pathfinder.databinding.ViewSegmentBinding

class SkillsFragment : Fragment(R.layout.fragment_skills) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentSkillsBinding? = null
    private val b get() = _b!!

    private var tab = "lang"
    private val medium: Typeface? by lazy { ResourcesCompat.getFont(requireContext(), R.font.dm_sans_medium) }
    private val strong: Typeface? by lazy { ResourcesCompat.getFont(requireContext(), R.font.dm_sans_semibold) }
    private var query = ""
    /** Tabs opened past the first 20 options, and whether the current search shows all its matches. */
    private val expandedTabs = mutableSetOf<String>()
    private var searchExpanded = false
    private val catalog get() = vm.repo.skillCatalog
    private val segments: Map<String, ViewSegmentBinding>
        get() = mapOf("lang" to b.tabLang, "db" to b.tabDb, "plat" to b.tabPlat, "fw" to b.tabFw)
    /** Option names in the order their chips sit in the chip group. */
    private var shownNames: List<String> = emptyList()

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
        // The bottom pads for the keyboard too, so the chips end above it. While typing, the keyboard owns the bottom
        // of the screen: tuck the footer away so results stay visible.
        view.padForSystemBars(top = true, bottom = true, ime = true) { insets ->
            _b?.footer?.isVisible = !insets.isVisible(WindowInsetsCompat.Type.ime())
        }
        setupStepHeader(b.header, 1, getString(R.string.skills_title), getString(R.string.skills_body))
        b.header.root.scrollAwayWithLargeText()
        compactSkillsForLargeText(b)

        catalog.categories.forEach { cat ->
            val seg = segments.getValue(cat.key)
            seg.segLabel.text = cat.label
            seg.root.setOnClickListener {
                if (tab == cat.key && query.isEmpty()) return@setOnClickListener
                it.feel(Feel.SEGMENT)
                tab = cat.key
                if (query.isNotEmpty()) b.search.setText("") else renderChips()
                b.chipsScroll.scrollTo(0, 0)
            }
        }

        b.search.doAfterTextChanged {
            val next = it?.toString()?.trim().orEmpty()
            if (next != query) searchExpanded = false
            query = next
            renderChips()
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
        b.btnFind.setOnClickListener {
            vm.resetMatchState()
            findNavController().navigate(R.id.toMatching)
        }

        renderChips()
        renderFooter()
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

    private fun chipFor(option: SkillOption): Chip {
        val name = option.name
        val chip = layoutInflater.inflate(R.layout.chip_filter, b.chips, false) as Chip
        chip.text = option.label
        chip.tag = name
        chip.isChecked = name in vm.skills.value
        styleChip(chip)
        chip.setOnCheckedChangeListener { v, isChecked ->
            vm.setSkill(name, isChecked)
            styleChip(v as Chip)
            v.feel(if (isChecked) Feel.TOGGLE_ON else Feel.TOGGLE_OFF)
            renderFooter()
        }
        return chip
    }

    /** Segments show how many skills are picked in each category. No segment is active while searching. */
    private fun renderTabs() {
        catalog.categories.forEach { cat ->
            val seg = segments.getValue(cat.key)
            val n = cat.options.count { it.name in vm.skills.value }
            val active = query.isEmpty() && tab == cat.key
            seg.root.isSelected = active
            seg.segLabel.isSelected = active
            seg.segLabel.typeface = if (active) strong else medium
            seg.segCount.text = "$n picked"
            seg.segCount.visibility = if (n > 0) View.VISIBLE else View.GONE
            ViewCompat.setStateDescription(seg.root, if (active) "Selected" else null)
        }
    }

    private fun styleChip(chip: Chip) {
        chip.setTextAppearance(
            if (chip.isChecked) R.style.TextAppearance_PF_Label_Semibold else R.style.TextAppearance_PF_Label
        )
        // A text appearance carries its own colour; put the chip's checked/unchecked colours back.
        chip.setTextColor(ContextCompat.getColorStateList(requireContext(), R.color.chip_text))
    }

    /** Footer: removable picks tray, hint, and the gated "Find my matches" button. */
    private fun renderFooter() {
        val picked = vm.skills.value
        b.picks.removeAllViews()
        picked.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { catalog.label(it) }).forEach { name ->
            val label = catalog.label(name)
            val chip = layoutInflater.inflate(R.layout.chip_pick, b.picks, false) as Chip
            chip.text = label
            chip.contentDescription = "Remove $label"
            chip.closeIconContentDescription = "Remove $label"
            val remove = View.OnClickListener {
                it.feel(Feel.TOGGLE_OFF)
                vm.setSkill(name, false)
                renderChips()
                renderFooter()
            }
            chip.setOnCloseIconClickListener(remove)
            chip.setOnClickListener(remove)
            b.picks.addView(chip)
        }
        b.picksScroll.visibility = if (picked.isEmpty()) View.GONE else View.VISIBLE

        val total = picked.size
        b.hint.text = when {
            total >= 3 -> "$total skills picked. Add more for a sharper match."
            total > 0 -> "Pick ${3 - total} more to continue"
            else -> "Pick at least 3 so there is enough to match on"
        }
        b.btnFind.isEnabled = total >= 3
        renderTabs()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    private companion object {
        /** [listCopy] key for search results. */
        const val SEARCH = "search"
    }
}
