package ke.ac.strathmore.pathfinder.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.RadioGroup
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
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

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentAboutBinding.bind(view)
        setupStepHeader(b.header, 0, getString(R.string.about_title))

        buildEducationOptions()
        buildPresets()

        b.btnMinus.setOnClickListener { setYears(vm.years.value - 1, -1) }
        b.btnPlus.setOnClickListener { setYears(vm.years.value + 1, 1) }
        b.btnContinue.setOnClickListener { findNavController().navigate(R.id.toSkills) }

        renderYears()
        renderContinue()
    }

    private fun buildEducationOptions() {
        val ctx = requireContext()
        val regular = ResourcesCompat.getFont(ctx, R.font.dm_sans_regular)
        SkillCatalog.education.forEach { edu ->
            val rb = MaterialRadioButton(ctx).apply {
                id = View.generateViewId()
                tag = edu.id
                text = edu.label
                textSize = 16f
                typeface = regular
                setTextColor(ContextCompat.getColor(ctx, R.color.pf_ink))
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_option)
                buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pf_primary))
                minHeight = 56.dp
                setPadding(14.dp, 0, 18.dp, 0)
                isChecked = vm.educationId.value == edu.id
            }
            b.eduGroup.addView(rb, RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        b.eduGroup.setOnCheckedChangeListener { group, checkedId ->
            vm.educationId.value = group.findViewById<View>(checkedId)?.tag as String?
            renderContinue()
        }
    }

    private fun buildPresets() {
        presets.forEach { n ->
            val chip = layoutInflater.inflate(R.layout.chip_filter, b.yearPresets, false) as Chip
            chip.id = View.generateViewId()
            chip.tag = n
            chip.text = if (n == 10) "10+" else n.toString()
            chip.contentDescription = if (n == 10) "10 or more years" else "$n ${yearsLabel(n)}"
            chip.isCheckedIconVisible = false
            chip.setOnClickListener { setYears(n, if (n > vm.years.value) 1 else -1) }
            b.yearPresets.addView(chip)
        }
    }

    private fun setYears(value: Int, direction: Int) {
        val next = value.coerceIn(0, 40)
        if (next == vm.years.value) { renderYears(); return }
        vm.years.value = next
        renderYears()
        if (requireContext().motionEnabled()) {
            b.yearsValue.translationY = direction * 10f.dpF()
            b.yearsValue.alpha = 0.3f
            b.yearsValue.animate().translationY(0f).alpha(1f).setDuration(220).start()
        }
    }

    private fun renderYears() {
        val y = vm.years.value
        b.yearsValue.text = y.toString()
        b.yearsUnit.text = yearsLabel(y)
        b.btnMinus.isEnabled = y > 0
        for (i in 0 until b.yearPresets.childCount) {
            val chip = b.yearPresets.getChildAt(i) as Chip
            chip.isChecked = chip.tag == y
        }
    }

    private fun renderContinue() {
        val ready = vm.educationId.value != null
        b.btnContinue.isEnabled = ready
        b.hint.visibility = if (ready) View.GONE else View.VISIBLE
    }

    private fun Float.dpF() = this * resources.displayMetrics.density

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
