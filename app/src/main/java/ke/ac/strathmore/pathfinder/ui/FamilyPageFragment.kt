package ke.ac.strathmore.pathfinder.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.chip.Chip
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerFamily
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.engine.SkillEffect
import ke.ac.strathmore.pathfinder.databinding.FragmentFamilyPageBinding
import ke.ac.strathmore.pathfinder.databinding.ItemEffectBinding
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.NumberFormat
import kotlin.math.abs

/** What a page needs from the pager around it. */
interface FamilyPageHost {
    /** Height the pager's top bar (status bar, Back, Save, indicator) covers, in px. */
    val topClearance: StateFlow<Int>
    /** Height the pager's action bar covers at the bottom, in px. */
    val bottomClearance: StateFlow<Int>
    fun pageShown(label: String, page: FamilyPageFragment)
    fun pageGone(label: String)
    fun pageScrolled(label: String)
}

/**
 * One career family inside the pager (Career family version 2, play). The hero shows the run's stored score; "Why it
 * fits you" shows what each picked skill does to this family with the phone's model, labelled as such, and one fact
 * from the training rows with its n. Roles, skills to build next and feedback follow, as on Draft 3.
 */
class FamilyPageFragment : Fragment(R.layout.fragment_family_page) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentFamilyPageBinding? = null
    private val b get() = _b!!
    private var feedback: FeedbackCard? = null
    private val host get() = parentFragment as? FamilyPageHost
    private val label get() = requireArguments().getString(ARG_FAMILY).orEmpty()

    /** Vertical scroll of this page and its hero's height, read by the pager for its top bar and status bar. */
    val scrollY: Int get() = _b?.scroll?.scrollY ?: 0
    val heroHeight: Int get() = _b?.hero?.height ?: 0

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val family = vm.repo.catalog.find(label) ?: return
        _b = FragmentFamilyPageBinding.bind(view)
        val arriving = savedInstanceState == null && requireArguments().getBoolean(ARG_ARRIVE)
        requireArguments().putBoolean(ARG_ARRIVE, false) // only the first time the page is drawn

        b.name.text = inlineName(family.name)
        b.name.keepWordsWhole(minSp = MIN_NAME_SP)
        b.description.text = family.description
        FamilyLine.of(label)?.let { b.familyIcon.setImageResource(it.icon) }
        b.scroll.setOnScrollChangeListener { _: View, _: Int, _: Int, _: Int, _: Int -> host?.pageScrolled(label) }

        // The skills from the run on screen, not the answers being edited.
        val ranWith = vm.runProfile.value?.skills ?: vm.skills.value
        bindRoles(b.roles, family)
        bindGaps(b.gaps, b.onetNote, family, ranWith, vm.repo.skillCatalog)
        feedback = FeedbackCard(
            vm, b.content, b.fbTitle, b.fbAsk, b.btnYes, b.btnNo, b.fbReasons, b.fbDone, b.fbThanks, b.btnChange
        ).also { it.bind(label) }

        val lifecycle = viewLifecycleOwner
        lifecycle.lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { host?.topClearance?.collect { b.hero.updatePadding(top = it + HERO_GAP.dp) } }
                launch { host?.bottomClearance?.collect { b.content.updatePadding(bottom = it + 24.dp) } }
                // After a restart the run loads a moment after the page is drawn: the hero follows it.
                launch { vm.results.collect { bindHero(engineModel = shownEngineModel) } }
            }
        }
        // The run's profile, or the draft before any run; effects follow a new run.
        lifecycle.lifecycleScope.launch {
            combine(vm.runProfile, vm.draft) { run, draft -> run ?: draft }.distinctUntilChanged().collect { profile ->
                bindEffects(family, profile, arriving)
            }
        }

        if (arriving) {
            val sections = listOf(b.sectionFits, b.sectionRoles, b.sectionGaps, b.feedback)
            rise(sections, startDelay = Motion.SCREEN / 2, distance = 16f.dpF)
        }
    }

    override fun onStart() {
        super.onStart()
        host?.pageShown(label, this)
    }

    override fun onStop() {
        host?.pageGone(label)
        super.onStop()
    }

    /** The model version the effects came from, once known; null until then or without the engine. */
    private var shownEngineModel: String? = null

    private fun bindHero(engineModel: String?) {
        val binding = _b ?: return
        val labels = pageLabels(vm.scoreFor(label), vm.resultsModelVersion, engineModel)
        val closest = isClosestFamily(vm.results.value, label)
        binding.eyebrow.setText(if (closest) R.string.your_closest else R.string.career_family)
        val score = labels.score
        val words = ScoreWords(requireContext())
        // "44%" then the resemblance word, set small on the number's baseline (ScoreWords keeps its spans).
        binding.score.text = score?.let {
            SpannableStringBuilder().append(it.toString()).append(words.suffix(it, R.color.pf_on_primary_soft))
        }
        binding.score.contentDescription = score?.let { words.spoken(it) ?: getString(R.string.family_score_desc, it) }
        binding.score.isVisible = score != null
        binding.scoreCaption.isVisible = score != null
        binding.earlierModel.isVisible = labels.earlierModel
    }

    /** Works out the effects off the main thread, then shows them; without the engine, Draft 3's chips stand in. */
    private suspend fun bindEffects(family: CareerFamily, profile: Profile, arriving: Boolean) {
        val catalog = vm.repo.skillCatalog
        // A family the phone's model does not know (a label from another model) gets Draft 3's chips, never a crash.
        val result = vm.repo.withEngine(profile) { engine ->
            if (label !in engine.families) return@withEngine null
            val effects = engine.effects(profile, label)
            val adding = effects.filter { it.points >= MIN_FACT_POINTS }.map { it.skill }
            val candidates = adding.mapNotNull { skill ->
                catalog.option(skill)?.let { FactCandidate(skill, engine.facts.fact(label, it).share, it.columns) }
            }
            val facts = engine.facts
            EffectsResult(
                engine.modelVersion, effects, familyFact(candidates), facts.trainRows(label), facts.surveyYears
            )
        }
        val binding = _b ?: return
        shownEngineModel = result?.engineModel
        bindHero(result?.engineModel)
        binding.effectsToday.isVisible = result != null
        if (result == null) {
            showChips(family, profile.skills)
            return
        }
        val rows = effectRows(result.effects)
        binding.fitsBody.isVisible = rows.isEmpty
        if (rows.isEmpty) binding.fitsBody.setText(R.string.effects_none)
        val line = FamilyLine.of(label)
        val ctx = requireContext()
        val lineColour = line?.let { RoutePainter(ctx, draft4 = true).colorOf(it) }
            ?: ContextCompat.getColor(ctx, R.color.pf_accent)
        fillRows(binding.effects, rows.adds, lineColour, arriving, first = 0)
        binding.pullsTitle.isVisible = rows.pulls.isNotEmpty()
        val trunk = ContextCompat.getColor(ctx, R.color.pf_trunk)
        fillRows(binding.pulls, rows.pulls, trunk, arriving, first = rows.adds.size)
        bindFact(result, family, lineColour)
    }

    private fun fillRows(container: ViewGroup, rows: List<EffectRow>, barColour: Int, arriving: Boolean, first: Int) {
        container.removeAllViews()
        val catalog = vm.repo.skillCatalog
        rows.forEachIndexed { i, row ->
            val item = ItemEffectBinding.inflate(layoutInflater, container, false)
            val name = catalog.label(row.skill)
            val points = abs(row.points)
            item.skill.text = name
            val adds = row.points > 0
            item.points.text = resources.getQuantityString(
                if (adds) R.plurals.effect_points_add else R.plurals.effect_points_pull, points, points
            )
            val pointsColour = if (adds) R.color.pf_accent else R.color.pf_muted
            item.points.setTextColor(ContextCompat.getColor(requireContext(), pointsColour))
            item.bar.set(row.fraction, barColour)
            // One TalkBack stop per skill: "Python, adds about 14 points".
            ViewCompat.setScreenReaderFocusable(item.root, true)
            item.root.contentDescription = resources.getQuantityString(
                if (adds) R.plurals.effect_add_desc else R.plurals.effect_pull_desc, points, name, points
            )
            container.addView(item.root)
            if (arriving) item.bar.grow(staggerDelay(first + i, Motion.SCREEN / 2, Motion.STAGGER_DETAIL))
        }
    }

    /**
     * "71% of developers in this family use SQL." with the family's training n and survey years. No fact without both.
     */
    private fun bindFact(result: EffectsResult, family: CareerFamily, lineColour: Int) {
        val binding = _b ?: return
        val fact = result.fact
        val n = result.trainRows
        val years = result.surveyYears
        binding.fact.isVisible = fact != null && n != null && years.isNotEmpty()
        if (!binding.fact.isVisible || fact == null || n == null) return
        binding.factText.text = getString(R.string.fact_share, fact.percent, vm.repo.skillCatalog.label(fact.skill))
        binding.factCaption.text = getString(
            R.string.fact_caption, NumberFormat.getIntegerInstance().format(n), family.name, years.min(), years.max()
        )
        FamilyLine.of(label)?.let { binding.factIcon.setImageResource(it.icon) }
        binding.factIcon.imageTintList = ColorStateList.valueOf(lineColour)
        binding.fact.contentDescription = "${binding.factText.text} ${binding.factCaption.text}"
    }

    private fun showChips(family: CareerFamily, ranWith: Set<String>) {
        val binding = _b ?: return
        val have = fitSkills(family.commonSkills, ranWith, vm.reasonsFor(label))
        binding.fits.isVisible = true
        binding.fits.removeAllViews()
        have.forEach { skill ->
            val chip = layoutInflater.inflate(R.layout.chip_static, binding.fits, false) as Chip
            chip.text = vm.repo.skillCatalog.label(skill)
            binding.fits.addView(chip)
        }
        binding.fitsBody.isVisible = true
        binding.fitsBody.setText(if (have.isEmpty()) R.string.fits_none else R.string.fits_body)
    }

    override fun onDestroyView() {
        feedback?.release()
        feedback = null
        super.onDestroyView()
        _b = null
    }

    private class EffectsResult(
        val engineModel: String,
        val effects: List<SkillEffect>,
        val fact: FamilyFactRow?,
        val trainRows: Int?,
        val surveyYears: List<Int>
    )

    companion object {
        private const val ARG_FAMILY = "family"
        private const val ARG_ARRIVE = "arrive"
        /** Space between the pager's indicator and the hero's first line, in dp. */
        private const val HERO_GAP = 4

        fun newInstance(label: String, arrive: Boolean) = FamilyPageFragment().apply {
            arguments = bundleOf(ARG_FAMILY to label, ARG_ARRIVE to arrive)
        }
    }
}
