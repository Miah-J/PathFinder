package ke.ac.strathmore.pathfinder.ui

import android.content.Context
import androidx.core.view.isVisible
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.CareerCatalog
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.databinding.FragmentCompareBinding
import ke.ac.strathmore.pathfinder.databinding.ViewCompareGroupBinding

/** Puts a [CompareModel] into words, on the drawing's labels, in the three groups and for TalkBack. */
internal class CompareBinder(
    private val context: Context,
    private val catalog: CareerCatalog,
    private val skills: SkillCatalog,
) {
    private val resources = context.resources
    private val words = ScoreWords(context)

    fun nameOf(label: String): String = inlineName(catalog.displayName(label))

    private fun skill(option: String): String = skills.label(option)

    // ---------------------------------------------------------------- the drawing

    /** Shows the two routes for a run with [skillCount] skills; with [draw] they draw themselves. */
    fun bindRoute(
        route: CompareRouteView, model: CompareModel, first: CompareScore, second: CompareScore,
        skillCount: Int, draw: Boolean
    ) {
        route.show(
            youText = resources.getQuantityString(R.plurals.planner_you, skillCount, skillCount),
            sharedTexts = model.shared.map { context.getString(R.string.compare_helps_both, skill(it)) },
            first = branch(model.first, first),
            second = branch(model.second, second),
            draw = draw
        )
        route.contentDescription = context.getString(
            R.string.compare_route_desc, spoken(model.first, first), spoken(model.second, second)
        )
    }

    private fun branch(side: CompareSide, score: CompareScore) = CompareBranch(
        line = FamilyLine.of(side.label),
        own = side.own.map(::skill),
        gains = side.gains.map { it.copy(skill = skill(it.skill)) },
        name = nameOf(side.label),
        score = if (score is CompareScore.OnRun) scoreText(score.score, words, R.color.pf_muted) else sentence(score),
        scoreIsNumber = score is CompareScore.OnRun
    )

    private fun spoken(side: CompareSide, score: CompareScore): String = context.getString(
        R.string.compare_score_desc,
        catalog.displayName(side.label),
        if (score is CompareScore.OnRun) spokenScore(context, score.score, words) else sentence(score)
    )

    /** What stands in for a score the latest run does not have. */
    private fun sentence(score: CompareScore): String =
        if (score is CompareScore.WhenSaved) context.getString(R.string.saved_score, score.score)
        else context.getString(R.string.compare_no_score)

    // ---------------------------------------------------------------- the three groups

    fun bindGroups(binding: FragmentCompareBinding, model: CompareModel) {
        val shared = model.shared.map(::skill)
        val list = resources.joinNatural(shared)
        binding.groupShared.bind(
            context.getString(R.string.compare_shared),
            if (shared.isEmpty()) context.getString(R.string.compare_shared_none)
            else resources.getQuantityString(R.plurals.compare_shared_skills, shared.size, list),
            gains = null
        )
        bindSide(binding.groupFirst, model.first)
        bindSide(binding.groupSecond, model.second)
    }

    private fun bindSide(group: ViewCompareGroupBinding, side: CompareSide) {
        val own = side.own.map(::skill)
        val shown = side.gains.map { context.getString(R.string.compare_gain, skill(it.skill), it.points) }
        val said = side.gains.map {
            resources.getQuantityString(R.plurals.compare_gain_desc, it.points, skill(it.skill), it.points)
        }
        val (gains, gainsSpoken) = listOf(shown, said).map {
            if (it.isEmpty()) context.getString(R.string.compare_gains_none)
            else context.getString(R.string.compare_gains, resources.joinNatural(it))
        }
        group.bind(
            context.getString(R.string.compare_only, nameOf(side.label)),
            if (own.isEmpty()) context.getString(R.string.compare_only_none)
            else context.getString(R.string.compare_only_skills, resources.joinNatural(own)),
            gains, gainsSpoken
        )
    }
}

/** One group is one TalkBack stop: its title, the skills, then the gains with their points in words. */
private fun ViewCompareGroupBinding.bind(title: String, skills: String, gains: String?, gainsSpoken: String? = gains) {
    groupTitle.text = title
    groupSkills.text = skills
    groupGains.text = gains
    groupGains.isVisible = gains != null
    root.contentDescription = listOfNotNull("$title.", skills, gainsSpoken).joinToString(" ")
}

/** "44 percent, Partial resemblance", or the number alone where the build shows no words. */
internal fun spokenScore(context: Context, score: Int, words: ScoreWords): String =
    words.spoken(score) ?: context.getString(R.string.family_score_desc, score)
