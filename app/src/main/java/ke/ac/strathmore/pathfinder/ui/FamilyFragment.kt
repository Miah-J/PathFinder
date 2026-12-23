package ke.ac.strathmore.pathfinder.ui

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerFamily
import ke.ac.strathmore.pathfinder.databinding.FragmentFamilyBinding
import kotlinx.coroutines.launch

/**
 * One career family (Draft 3): the hero with Save, roles, why it fits, skills to build next, feedback and a summary to
 * share. Decisions live in FamilyState.kt; the save toggle, feedback card and status bar have their own helpers.
 */
class FamilyFragment : Fragment(R.layout.fragment_family) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentFamilyBinding? = null
    private val b get() = _b!!
    private val statusBar = HeroStatusBar(this, R.color.pf_primary)
    private var save: SaveToggle? = null
    private var feedback: FeedbackCard? = null
    /** True once the sections have risen in. Coming back to this screen shows them at once. */
    private var entered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisZ()
        statusBar.watchTransitions()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentFamilyBinding.bind(view)
        val label = requireArguments().getString("family").orEmpty()
        val family = vm.repo.catalog.find(label)
        if (family == null) { findNavController().navigateUp(); return }

        b.btnBack.setOnClickListener { findNavController().navigateUp() }

        // The hero runs under the status bar (white icons), behind a scrim in its own colour. When it scrolls away,
        // the scrim turns to the screen colour and the icons turn dark again (HeroStatusBar).
        view.padForSystemBars(top = false, bottom = true) { insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
            b.hero.updatePadding(top = top + 16.dp)
            b.statusScrim.layoutParams = b.statusScrim.layoutParams.apply { height = top }
        }
        b.scroll.setOnScrollChangeListener { _: View, _: Int, _: Int, _: Int, _: Int -> statusBar.update() }
        statusBar.attach(
            b.statusScrim,
            heroHeight = { _b?.hero?.height ?: 0 },
            scrollY = { _b?.scroll?.scrollY ?: 0 },
            freshEntry = savedInstanceState == null
        )

        // Hero
        val score = vm.scoreFor(label)
        val closest = isClosestFamily(vm.results.value, label)
        b.eyebrow.setText(if (closest) R.string.your_closest else R.string.career_family)
        b.name.text = inlineName(family.name)
        // At 200% text a long word ("development") would otherwise split in the middle, and "&" start a line.
        b.name.keepWordsWhole(minSp = MIN_NAME_SP)
        b.score.text = score?.let { "$it%" } ?: ""
        b.score.contentDescription = score?.let { getString(R.string.family_score_desc, it) }
        b.score.isVisible = score != null
        b.scoreCaption.isVisible = score != null
        b.description.text = family.description

        // The skills from the run on screen, not the answers being edited.
        val ranWith = vm.runProfile.value?.skills ?: vm.skills.value
        bindRoles(b.roles, family)
        bindFits(family, label, ranWith)
        bindGaps(b.gaps, b.onetNote, family, ranWith, vm.repo.skillCatalog)
        feedback = FeedbackCard(
            vm, b.scroll.getChildAt(0) as ViewGroup, b.fbTitle, b.fbAsk, b.btnYes, b.btnNo,
            b.fbReasons, b.fbDone, b.fbThanks, b.btnChange
        ).also { it.bind(label) }

        save = SaveToggle(this, vm, b.btnSave, b.saveIcon, b.savedIcon, b.saveLabel, b.savedLabel).also {
            it.bind { label }
            it.render(vm.isSaved(label))
        }
        b.btnShare.setOnClickListener { shareFamilySummary(vm, family, score) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.saved.collect { list -> save?.render(list.any { it.label == label }) }
            }
        }

        // The sections rise in one after another as the hero lands, once. A screen rebuilt later shows them at once.
        if (savedInstanceState == null && !entered) {
            val sections = listOf(b.sectionRoles, b.sectionFits, b.sectionGaps, b.feedback, b.sectionTalk)
            rise(sections, startDelay = Motion.SCREEN / 2, distance = 16f.dpF)
        }
        entered = true
    }

    private fun bindFits(family: CareerFamily, label: String, ranWith: Set<String>) {
        val have = fitSkills(family.commonSkills, ranWith, vm.reasonsFor(label))
        b.fits.removeAllViews()
        have.forEach { skill ->
            val chip = layoutInflater.inflate(R.layout.chip_static, b.fits, false) as Chip
            chip.text = vm.repo.skillCatalog.label(skill)
            b.fits.addView(chip)
        }
        if (have.isEmpty()) b.fitsBody.setText(R.string.fits_none)
    }

    override fun onDestroyView() {
        save?.release()
        save = null
        feedback?.release()
        feedback = null
        statusBar.detach()
        super.onDestroyView()
        _b = null
    }
}
