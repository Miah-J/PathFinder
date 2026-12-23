package ke.ac.strathmore.pathfinder.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import ke.ac.strathmore.pathfinder.AppViewModel
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.GuideLinks
import ke.ac.strathmore.pathfinder.data.PlanItemEntity
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.SkillNotes
import ke.ac.strathmore.pathfinder.data.engine.MatchEngine
import ke.ac.strathmore.pathfinder.data.engine.PlanStep
import ke.ac.strathmore.pathfinder.databinding.FragmentPlannerBinding
import ke.ac.strathmore.pathfinder.databinding.ItemPlanStopBinding
import kotlinx.coroutines.launch
import java.text.NumberFormat

/**
 * Route planner (play): the skills that would bring this family closest, as stops on a route from "You", worked out
 * with today's model (MatchEngine.plan) on the answers of the matches on screen. Each stop says what it adds, what the
 * family's developers use and why it matters; Learning is a reminder, Done adds the skill to the answers and offers
 * "Update my matches" (runs stay deliberate). Marks are kept in Room (plan_items). PlannerState decides everything.
 */
class PlannerFragment : Fragment(R.layout.fragment_planner) {

    private val vm: AppViewModel by activityViewModels()
    private var _b: FragmentPlannerBinding? = null
    private val b get() = _b!!
    private val label: String get() = requireArguments().getString(ARG_FAMILY).orEmpty()

    /** The plan, worked out once per view from the run's answers; marks never change it. */
    private var steps: List<PlanStep>? = null
    private var base = 0.0
    private var marks: Map<String, PlanMark> = emptyMap()
    private var shownNow: Int? = null
    private var stopViews: List<ItemPlanStopBinding> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedAxisX()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentPlannerBinding.bind(view)
        steps = null
        shownNow = null
        stopViews = emptyList()
        view.padForSystemBars(top = false, bottom = false) { insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            b.topBar.updatePadding(top = bars.top + 12.dp)
            b.scroll.updatePadding(bottom = bars.bottom)
        }
        val family = vm.repo.catalog.find(label)
        val name = inlineName(vm.repo.catalog.displayName(label))
        bindStatic(name)
        val profile = vm.runProfile.value ?: vm.draft.value
        b.origin.text = resources.getQuantityString(R.plurals.planner_you, profile.skills.size, profile.skills.size)

        viewLifecycleOwner.lifecycleScope.launch {
            val planned = vm.repo.withEngine(profile) { engine ->
                if (label !in engine.families) return@withEngine null
                Planned(engine.plan(profile, label), engine.scores(profile).getValue(label), engine)
            }
            val binding = _b ?: return@launch
            if (planned == null) {
                // No model on this build or a family it does not know: nothing honest to plan.
                binding.empty.isVisible = true
                binding.btnBackTo.isVisible = true
                binding.scores.isVisible = false
                binding.caption.isVisible = false
                return@launch
            }
            steps = planned.steps
            base = planned.base
            val catalog = vm.repo.skillCatalog
            val facts = planned.engine.facts
            val notes = family?.let { SkillNotes.forFamily(vm.repo.catalog, label) }.orEmpty()
            val inDemand = family?.inDemand.orEmpty().toSet()
            val factOf = { skill: String ->
                catalog.option(skill)?.let { option ->
                    PlanFact(facts.fact(label, option).share, option.columns.any { it in PARTIAL_YEAR_QUESTIONS })
                }
            }
            binding.shareCaption.text = shareCaption(requireContext(), facts.trainRows(label), facts.surveyYears, name)

            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.repo.dao.planItems(label).collect { items ->
                    marks = items.mapNotNull { item -> PlanMark.parse(item.state)?.let { item.skill to it } }.toMap()
                    val done = marks.filterValues { it == PlanMark.DONE }.keys
                    val withDone = done.fold(profile) { answers, skill -> answers.withSkill(skill) }
                    val nowWithDone = if (done.isEmpty()) base else vm.repo.withEngine(withDone) { engine ->
                        engine.scores(withDone).getValue(label)
                    } ?: base
                    val model = plannerModel(planned.steps, base, nowWithDone, marks, factOf, inDemand, notes)
                    render(model, profile)
                }
            }
        }
    }

    /** Everything on the screen that does not depend on the plan: the names, Back, and the large-text layout. */
    private fun bindStatic(name: String) {
        b.btnBack.setOnClickListener { findNavController().navigateUp() }
        b.destination.text = getString(R.string.planner_to, name)
        b.familyStop.text = name
        b.btnBackTo.text = getString(R.string.planner_back_to, name)
        b.btnBackTo.setOnClickListener { findNavController().navigateUp() }
        // From 150% text the two scores stack, each on its own line.
        if (requireContext().fontScale >= VERY_LARGE_TEXT) {
            b.scores.orientation = LinearLayout.VERTICAL
            stackFullWidth(b.scores.getChildAt(0), b.allGroup)
            b.allGroup.updatePadding(top = 12.dp)
        }
    }

    private class Planned(val steps: List<PlanStep>, val base: Double, val engine: MatchEngine)

    private fun render(model: PlannerModel, profile: Profile) {
        val binding = _b ?: return
        val words = ScoreWords(requireContext())
        val ctx = requireContext()

        // The score now rolls when a stop is marked or unmarked; the first time it is simply set.
        val previous = shownNow
        binding.nowValue.text = scoreText(model.now, words, R.color.pf_muted)
        if (previous != null && previous != model.now) {
            roll(binding, scoreText(previous, words, R.color.pf_muted), if (model.now > previous) 1 else -1)
        }
        shownNow = model.now
        binding.allValue.text = scoreText(model.withEveryStop, words, R.color.pf_muted)
        binding.allGroup.isVisible = !model.empty
        val nowSpoken = words.spoken(model.now) ?: getString(R.string.family_score_desc, model.now)
        val allSpoken = words.spoken(model.withEveryStop) ?: getString(R.string.family_score_desc, model.withEveryStop)
        binding.scores.contentDescription = if (model.empty) {
            "$nowSpoken. ${getString(R.string.planner_now)}"
        } else {
            getString(R.string.planner_scores_desc, nowSpoken, allSpoken)
        }
        binding.caption.isVisible = !model.empty
        binding.empty.isVisible = model.empty
        binding.btnBackTo.isVisible = model.empty
        val anyShare = model.stops.any { it.sharePercent != null }
        binding.shareCaption.isVisible = anyShare && binding.shareCaption.text.isNotEmpty()

        if (stopViews.size != model.stops.size) {
            binding.stops.removeAllViews()
            stopViews = model.stops.map { ItemPlanStopBinding.inflate(LayoutInflater.from(ctx), binding.stops, true) }
        }
        val name = vm.repo.catalog.displayName(label)
        val stacked = ctx.fontScale >= VERY_LARGE_TEXT
        model.stops.forEachIndexed { i, stop -> bindStop(stopViews[i], stop, name, profile, stacked) }
        binding.route.setRoute(FamilyLine.of(label), model.stops.map { it.mark == PlanMark.DONE })
    }

    private fun bindStop(
        v: ItemPlanStopBinding,
        stop: PlannerStop,
        familyName: String,
        profile: Profile,
        stacked: Boolean,
    ) {
        val skillName = vm.repo.skillCatalog.label(stop.skill)
        v.skill.text = skillName
        v.gain.text = resources.getQuantityString(R.plurals.planner_gain, stop.gain, stop.gain)
        v.note.text = stop.note
        v.note.isVisible = stop.note != null
        v.share.text = stop.sharePercent?.let { getString(R.string.planner_share, it, familyName) }
        v.share.isVisible = stop.sharePercent != null
        v.inDemand.isVisible = stop.inDemand
        v.info.contentDescription = listOfNotNull(
            skillName, v.gain.text, stop.note, v.share.text?.takeIf { stop.sharePercent != null },
            getString(R.string.gap_in_demand).takeIf { stop.inDemand }
        ).joinToString(". ")

        if (stacked) {
            v.actions.orientation = LinearLayout.VERTICAL
            stackFullWidth(v.btnLearning, v.btnDone)
            v.btnLearning.minHeight = resources.getDimensionPixelSize(R.dimen.pf_button_h)
            v.btnDone.minHeight = resources.getDimensionPixelSize(R.dimen.pf_button_h)
        }
        markButton(v.btnLearning, stop.mark == PlanMark.LEARNING, done = false)
        markButton(v.btnDone, stop.mark == PlanMark.DONE, done = true)
        v.btnLearning.setOnClickListener { mark(stop, PlanMark.LEARNING, skillName, profile, it) }
        v.btnDone.setOnClickListener { mark(stop, PlanMark.DONE, skillName, profile, it) }

        val guide = GuideLinks.forStop(stop.skill, label, profile.years)
        v.btnGuide.isVisible = guide != null
        v.btnGuide.contentDescription = getString(R.string.planner_guide_desc, skillName)
        v.btnGuide.setOnClickListener { guide?.let(::openGuide) }
    }

    /** A marked button fills and shows a check, so the mark never rests on colour alone. */
    private fun markButton(button: MaterialButton, marked: Boolean, done: Boolean) {
        val ctx = requireContext()
        button.isChecked = marked
        button.icon = if (marked) ContextCompat.getDrawable(ctx, R.drawable.ic_check) else null
        val fill = when {
            !marked -> R.color.pf_surface
            done -> R.color.pf_green_bg
            else -> R.color.pf_soft
        }
        val ink = when {
            !marked -> R.color.pf_ink
            done -> R.color.pf_green_ink
            else -> R.color.pf_accent
        }
        button.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, fill))
        button.setTextColor(ContextCompat.getColor(ctx, ink))
        val iconColour = if (done) R.color.pf_green_icon else R.color.pf_accent
        button.iconTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, iconColour))
        button.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(ctx, if (marked) ink else R.color.pf_line))
    }

    private fun mark(stop: PlannerStop, tapped: PlanMark, skillName: String, profile: Profile, button: View) {
        val old = marks[stop.skill]
        val new = nextMark(old, tapped)
        button.feel(if (new != null) Feel.TOGGLE_ON else Feel.TOGGLE_OFF)
        val dao = vm.repo.dao
        viewLifecycleOwner.lifecycleScope.launch {
            if (new == null) dao.clearPlanItem(label, stop.skill)
            else dao.setPlanItem(PlanItemEntity(label, stop.skill, new.stored, System.currentTimeMillis()))
        }
        when (draftChange(old, new, stop.skill, profile.skills)) {
            DraftChange.ADD -> {
                vm.setSkill(stop.skill, true)
                pfSnackbar(R.string.planner_added).setText(getString(R.string.planner_added, skillName))
                    .setAction(R.string.profile_update) { updateMatches() }
                    .show()
            }
            DraftChange.REMOVE -> {
                vm.setSkill(stop.skill, false)
                pfSnackbar(R.string.planner_removed).setText(getString(R.string.planner_removed, skillName)).show()
            }
            DraftChange.NONE -> Unit
        }
    }

    /** A new run on the answers as they now are, the same way Profile and the Matches banner start one. */
    private fun updateMatches() {
        val nav = findNavController()
        if (nav.currentDestination?.id != R.id.plannerFragment) return
        nav.navigate(R.id.runMatching, bundleOf("run" to true))
    }

    /** Says where the guide leads before leaving the app (reports R2: links only, the site named, its cost shown). */
    private fun openGuide(url: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.planner_guide_title)
            .setMessage(getString(R.string.planner_guide_body, GuideLinks.SITE))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.planner_guide_open) { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                } catch (_: ActivityNotFoundException) {
                    // No browser on the phone: nothing to open.
                }
            }
            .show()
    }

    override fun onDestroyView() {
        stopViews = emptyList()
        super.onDestroyView()
        _b = null
    }

    companion object {
        const val ARG_FAMILY = "family"
    }
}

/** A score as its number, then "%" and the resemblance word set small in [color]. */
internal fun scoreText(score: Int, words: ScoreWords, color: Int): CharSequence =
    SpannableStringBuilder().append(score.toString()).append(words.suffix(score, color))

/**
 * The years odometer's roll: the old value leaves one way while the new one arrives from the direction of change.
 */
private fun roll(binding: FragmentPlannerBinding, old: CharSequence, direction: Int) {
    if (!binding.root.context.motionEnabled()) return
    val value = binding.nowValue
    val out = binding.nowValueOut
    value.animate().cancel()
    out.animate().cancel()
    out.text = old
    out.visibility = View.VISIBLE
    out.alpha = 1f
    out.translationY = 0f
    out.animate().translationY(-direction * ROLL_DP.dpF).alpha(0f)
        .setDuration(Motion.EFFECT).setInterpolator(Motion.EMPHASIZED_ACCELERATE)
        .withEndAction { out.visibility = View.INVISIBLE }
        .start()
    value.translationY = direction * ROLL_DP.dpF
    value.alpha = 0f
    value.animate().translationY(0f).alpha(1f)
        .setDuration(Motion.VALUE_IN).setInterpolator(Motion.EMPHASIZED_DECELERATE)
        .start()
}

/** "Of 12,345 Data & AI developers in the Stack Overflow surveys, 2023 to 2026."; empty without both n and years. */
private fun shareCaption(context: Context, n: Int?, years: List<Int>, name: String): String =
    if (n != null && years.isNotEmpty()) {
        val count = NumberFormat.getIntegerInstance().format(n)
        context.getString(R.string.fact_caption, count, name, years.min(), years.max())
    } else {
        ""
    }

private const val ROLL_DP = 12f

/** Children of a row that now stacks: each takes the full width instead of its share of the row. */
private fun stackFullWidth(vararg views: View) = views.forEach {
    it.layoutParams = (it.layoutParams as LinearLayout.LayoutParams).apply {
        width = LinearLayout.LayoutParams.MATCH_PARENT
        weight = 0f
    }
}
