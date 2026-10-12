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
    private val segments: Map<String, ViewSegmentBinding>
        get() = mapOf("lang" to b.tabLang, "db" to b.tabDb, "plat" to b.tabPlat, "fw" to b.tabFw)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentSkillsBinding.bind(view)
        setupStepHeader(b.header, 1, getString(R.string.skills_title), getString(R.string.skills_body))

        SkillCatalog.categories.forEach { cat ->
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
            query = it?.toString()?.trim().orEmpty()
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

    /** Rebuilds the option chips for the current tab, or across all tabs while searching. */
    private fun renderChips() {
        val items = if (query.isEmpty()) {
            SkillCatalog.categories.first { it.key == tab }.items
        } else {
            SkillCatalog.categories.flatMap { it.items }.filter { it.contains(query, ignoreCase = true) }
        }
        b.chips.removeAllViews()
        items.forEach { name ->
            val chip = layoutInflater.inflate(R.layout.chip_filter, b.chips, false) as Chip
            chip.text = name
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
        b.noResults.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        b.noResultsTitle.text = getString(R.string.skills_none_title, query)
        renderTabs()
    }

    /** Segments show how many skills are picked in each category. No segment is active while searching. */
    private fun renderTabs() {
        SkillCatalog.categories.forEach { cat ->
            val seg = segments.getValue(cat.key)
            val n = cat.items.count { it in vm.skills.value }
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
        picked.sorted().forEach { name ->
            val chip = layoutInflater.inflate(R.layout.chip_pick, b.picks, false) as Chip
            chip.text = name
            chip.contentDescription = "Remove $name"
            chip.closeIconContentDescription = "Remove $name"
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
