package ke.ac.strathmore.pathfinder.ui

import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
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
    private val showAllText = mapOf(
        "lang" to R.string.skills_show_all_lang, "db" to R.string.skills_show_all_db,
        "plat" to R.string.skills_show_all_plat, "fw" to R.string.skills_show_all_fw
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentSkillsBinding.bind(view)
        setupStepHeader(b.header, 1, getString(R.string.skills_title), getString(R.string.skills_body))

        catalog.categories.forEach { cat ->
            val seg = segments.getValue(cat.key)
            seg.segLabel.text = cat.label
            seg.root.setOnClickListener {
                if (tab == cat.key && query.isEmpty()) return@setOnClickListener
                it.tick()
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
            it.tick()
            if (query.isEmpty()) expandedTabs += tab else searchExpanded = true
            renderChips()
        }
        b.btnFind.setOnClickListener {
            vm.resetMatchState()
            findNavController().navigate(R.id.toMatching)
        }

        // While typing, the keyboard owns the bottom of the screen: tuck the footer away so results stay visible.
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { _, insets ->
            _b?.footer?.isVisible = !insets.isVisible(WindowInsetsCompat.Type.ime())
            insets
        }

        renderChips()
        renderFooter()
    }

    /**
     * Rebuilds the option chips for the current tab, or across all tabs while searching. A list opens at its 20 most
     * used options (plus anything already picked), so a keystroke rebuilds about 20 chips, not the whole catalog.
     */
    private fun renderChips() {
        val searching = query.isNotEmpty()
        val all = if (searching) catalog.search(query) else catalog.categories.first { it.key == tab }.options
        val expanded = if (searching) searchExpanded else tab in expandedTabs
        val items = SkillCatalog.visibleOptions(all, vm.skills.value, expanded)
        b.chips.removeAllViews()
        items.forEach { option ->
            val name = option.name
            val chip = layoutInflater.inflate(R.layout.chip_filter, b.chips, false) as Chip
            chip.text = option.label
            chip.isChecked = name in vm.skills.value
            styleChip(chip)
            chip.setOnCheckedChangeListener { v, isChecked ->
                vm.setSkill(name, isChecked)
                styleChip(v as Chip)
                v.pop()
                v.tick()
                renderFooter()
            }
            b.chips.addView(chip)
        }
        b.chips.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        b.btnShowAll.visibility = if (items.size < all.size) View.VISIBLE else View.GONE
        b.btnShowAll.text = if (searching) getString(R.string.skills_show_all_matches, all.size)
        else getString(showAllText.getValue(tab), all.size)
        b.noResults.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        b.noResultsTitle.text = getString(R.string.skills_none_title, query)
        renderTabs()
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
            seg.root.contentDescription = buildString {
                append(cat.label)
                if (n > 0) append(", $n picked")
            }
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
                it.tick()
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
}
