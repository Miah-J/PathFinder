package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.FragmentSkillsBinding

class SkillsFragment : Fragment(R.layout.fragment_skills) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentSkillsBinding? = null
    private val b get() = _b!!

    private var tab = "lang"
    private var query = ""
    private val tabIds by lazy {
        mapOf(R.id.tab_lang to "lang", R.id.tab_db to "db", R.id.tab_plat to "plat", R.id.tab_fw to "fw")
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentSkillsBinding.bind(view)
        setupStepHeader(b.header, 1, getString(R.string.skills_title), getString(R.string.skills_body))

        b.tabs.check(R.id.tab_lang)
        b.tabs.addOnButtonCheckedListener { _, id, checked ->
            if (checked) {
                tab = tabIds[id] ?: "lang"
                if (query.isNotEmpty()) b.search.setText("")
                renderChips()
            }
        }
        b.search.doAfterTextChanged {
            query = it?.toString()?.trim().orEmpty()
            renderChips()
        }
        b.btnClear.setOnClickListener { b.search.setText("") }
        b.btnFind.setOnClickListener {
            vm.resetMatchState()
            findNavController().navigate(R.id.toMatching)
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
            chip.setOnCheckedChangeListener { v, isChecked ->
                vm.setSkill(name, isChecked)
                v.pop()
                renderFooter()
            }
            b.chips.addView(chip)
        }
        b.chips.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        b.noResults.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        b.noResultsTitle.text = getString(R.string.skills_none_title, query)
        renderTabs()
    }

    private fun renderTabs() {
        SkillCatalog.categories.forEach { cat ->
            val id = tabIds.entries.first { it.value == cat.key }.key
            val n = cat.items.count { it in vm.skills.value }
            b.root.findViewById<MaterialButton>(id).text = if (n > 0) "${cat.label}\n$n picked" else cat.label
        }
    }

    /** Footer: removable picks tray, hint, and the gated "Find my matches" button. */
    private fun renderFooter() {
        val picked = vm.skills.value
        b.picks.removeAllViews()
        picked.sorted().forEach { name ->
            val chip = layoutInflater.inflate(R.layout.chip_pick, b.picks, false) as Chip
            chip.text = name
            chip.closeIconContentDescription = "Remove $name"
            val remove = View.OnClickListener {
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
