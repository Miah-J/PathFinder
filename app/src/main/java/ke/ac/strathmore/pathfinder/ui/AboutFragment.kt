package ke.ac.strathmore.pathfinder.ui

import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.RadioGroup
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import com.google.android.material.radiobutton.MaterialRadioButton
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.FragmentAboutBinding

class AboutFragment : Fragment(R.layout.fragment_about) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentAboutBinding? = null
    private val b get() = _b!!
    private val presets = listOf(0, 1, 2, 3, 5, 10)
    private var regular: Typeface? = null
    private var strong: Typeface? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentAboutBinding.bind(view)
        view.padForSystemBars(top = true, bottom = true)
        setupStepHeader(b.header, 0, getString(R.string.about_title))
        b.header.root.scrollAwayWithLargeText()
        regular = ResourcesCompat.getFont(requireContext(), R.font.dm_sans_regular)
        strong = ResourcesCompat.getFont(requireContext(), R.font.dm_sans_semibold)

        buildEducationOptions()
        buildPresets()

        b.btnMinus.setOnClickListener { v ->
            val years = vm.draft.value.years ?: return@setOnClickListener
            v.feel(Feel.SEGMENT)
            setYears(years - 1, -1)
        }
        // Years start unset; the first "+" picks 1.
        b.btnPlus.setOnClickListener {
            it.feel(Feel.SEGMENT)
            setYears(vm.draft.value.years?.plus(1) ?: 1, 1)
        }
        b.btnContinue.setOnClickListener { findNavController().navigate(R.id.toSkills) }

        renderYears()
        renderContinue()

        // Opened from Profile to change an answer: the change is already kept, so the button just goes back.
        if (arguments?.getBoolean(ARG_EDITING) == true) {
            b.header.progress.isVisible = false
            b.header.eyebrow.isVisible = false
            b.btnContinue.setText(R.string.done)
            b.btnContinue.setOnClickListener { findNavController().navigateUp() }
        }
    }

    private fun buildEducationOptions() {
        val ctx = requireContext()
        SkillCatalog.education.forEach { edu ->
            val rb = MaterialRadioButton(ctx).apply {
                id = View.generateViewId()
                tag = edu.id
                text = edu.label
                textSize = 16f
                setTextColor(ContextCompat.getColor(ctx, R.color.pf_ink))
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_option)
                // Reference indicator (filled check / grey ring) instead of the Material radio dot.
                isUseMaterialThemeColors = false
                buttonTintList = null
                buttonDrawable = ContextCompat.getDrawable(ctx, R.drawable.radio_pf)
                minHeight = 56.dp
                setPadding(14.dp, 0, 18.dp, 0)
                isChecked = vm.draft.value.educationId == edu.id
                typeface = if (isChecked) strong else regular
            }
            b.eduGroup.addView(rb, RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        b.eduGroup.setOnCheckedChangeListener { group, checkedId ->
            for (i in 0 until group.childCount) {
                val rb = group.getChildAt(i) as MaterialRadioButton
                rb.typeface = if (rb.id == checkedId) strong else regular
            }
            group.findViewById<View>(checkedId)?.feel(Feel.SEGMENT)
            vm.setEducation(group.findViewById<View>(checkedId)?.tag as String?)
            renderContinue()
        }
    }

    private fun buildPresets() {
        presets.forEach { n ->
            val chip = layoutInflater.inflate(R.layout.chip_preset, b.yearPresets, false) as Chip
            chip.id = View.generateViewId()
            chip.tag = n
            chip.text = if (n == 10) "10+" else n.toString()
            chip.contentDescription = if (n == 10) "10 or more years" else "$n ${yearsLabel(n)}"
            chip.isCheckedIconVisible = false
            chip.setOnClickListener {
                it.feel(Feel.SEGMENT)
                setYears(n, if (n > (vm.draft.value.years ?: -1)) 1 else -1)
            }
            b.yearPresets.addView(chip)
        }
    }

    private fun setYears(value: Int, direction: Int) {
        val next = value.coerceIn(0, 40)
        if (next == vm.draft.value.years) { renderYears(); return }
        vm.setYears(next)
        renderYears()
        renderContinue()
        // The number rolls in from the direction it moved: up for more, down for fewer.
        if (requireContext().motionEnabled()) {
            b.yearsValue.animate().cancel()
            b.yearsValue.translationY = direction * 12f.dpF
            b.yearsValue.alpha = 0f
            b.yearsValue.animate().translationY(0f).alpha(1f)
                .setDuration(Motion.ENTER).setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
        }
    }

    /** Shows the years, or a dash with no preset picked until the user chooses (zero is a real answer). */
    private fun renderYears() {
        val y = vm.draft.value.years
        if (y == null) {
            b.yearsValue.setText(R.string.years_unset)
            b.yearsUnit.text = ""
            b.yearsReadout.contentDescription = getString(R.string.years_unset_desc)
        } else {
            b.yearsValue.text = y.toString()
            b.yearsUnit.text = yearsLabel(y)
            b.yearsReadout.contentDescription =
                getString(R.string.years_readout_desc, resources.getQuantityString(R.plurals.years_count, y, y))
        }
        val canGoDown = y != null && y > 0
        b.btnMinus.isEnabled = canGoDown
        b.btnMinus.alpha = if (canGoDown) 1f else 0.4f
        for (i in 0 until b.yearPresets.childCount) {
            val chip = b.yearPresets.getChildAt(i) as Chip
            val n = chip.tag as Int
            chip.isChecked = y != null && (if (n == 10) y >= 10 else n == y)
        }
    }

    /** Continue needs an education level and a number of years. */
    private fun renderContinue() {
        val ready = vm.canContinue
        b.btnContinue.isEnabled = ready
        b.hint.visibility = if (ready) View.GONE else View.VISIBLE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
