package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.engine.SkillEffect
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * What the Career family screen shows, decided without views. The fragments only bind these.
 */

/**
 * How far the status bar's scrim has turned from the hero's colour (0) to the screen colour (1) at [scrollY]: it
 * turns over the last [fade] px before the hero's end reaches the bottom of the [scrimHeight] bar. 0 before the hero
 * is laid out. All values in pixels.
 */
internal fun scrimToScreen(scrollY: Int, heroHeight: Int, scrimHeight: Int, fade: Float): Float {
    if (heroHeight == 0) return 0f
    val fadeStart = heroHeight - scrimHeight - fade
    return ((scrollY - fadeStart) / fade).coerceIn(0f, 1f)
}

/** True when [label] is the top family of the results on screen ("Your closest match"). */
internal fun isClosestFamily(results: List<Recommendation>, label: String): Boolean =
    results.firstOrNull()?.label == label

/**
 * "Why it fits you": the family's common skills that the run had, in the family's order. When none of them is among
 * the run's skills, the model's [reasons] for the family stand in.
 */
internal fun fitSkills(commonSkills: List<String>, ranWith: Set<String>, reasons: List<String>): List<String> =
    commonSkills.filter { it in ranWith }.ifEmpty { reasons }

/** "Skills to build next": the first [max] common skills of the family that the run did not have. */
internal fun gapSkills(commonSkills: List<String>, ranWith: Set<String>, max: Int = 3): List<String> =
    commonSkills.filterNot { it in ranWith }.take(max)

/**
 * The reasons offered under "What feels off?". The wording is stored with each answer in Room and synced to the study
 * database, so it must not change; it is not translated for the same reason.
 */
internal val FEEDBACK_REASONS = listOf(
    "I would not enjoy this work",
    "I am missing too many of the skills",
    "These jobs seem hard to find in Kenya",
    "Something else"
)

// ---------------------------------------------------------------- Career family version 2 (play): the pager

/** The families the pager offers, in rank order. The opened family is always among them, first if the run lacks it. */
internal fun pagerFamilies(ranked: List<String>, opened: String): List<String> =
    if (opened in ranked) ranked else listOf(opened) + ranked

/** The page the pager opens on: the opened family's place in [pagerFamilies]. */
internal fun pagerStart(ranked: List<String>, opened: String): Int =
    pagerFamilies(ranked, opened).indexOf(opened).coerceAtLeast(0)

/** At most this many skills under "Why it fits you", and under "Pulling you elsewhere". */
internal const val MAX_EFFECT_ADDS = 6
internal const val MAX_EFFECT_PULLS = 3

/** One skill's effect on a family: whole [points] (negative pulls elsewhere) and its bar's share of the longest bar. */
internal data class EffectRow(val skill: String, val points: Int, val fraction: Float)

internal data class EffectRows(val adds: List<EffectRow>, val pulls: List<EffectRow>) {
    val isEmpty: Boolean get() = adds.isEmpty() && pulls.isEmpty()
}

/**
 * "Why it fits you" from the engine's leave-one-out [effects]: skills that add whole points, largest first, then
 * skills that pull toward other families, largest pull first. An effect that rounds to 0 is left out. Bars are scaled
 * to the largest effect shown either way, so one bar's length compares with every other on the page.
 */
internal fun effectRows(effects: List<SkillEffect>): EffectRows {
    val rounded = effects.map { it.skill to it.points.roundToInt() }
    val adds = rounded.filter { it.second > 0 }.sortedByDescending { it.second }.take(MAX_EFFECT_ADDS)
    val pulls = rounded.filter { it.second < 0 }.sortedBy { it.second }.take(MAX_EFFECT_PULLS)
    val longest = (adds + pulls).maxOfOrNull { abs(it.second) } ?: return EffectRows(emptyList(), emptyList())
    fun row(p: Pair<String, Int>) = EffectRow(p.first, p.second, abs(p.second).toFloat() / longest)
    return EffectRows(adds.map(::row), pulls.map(::row))
}

/** A picked skill with the [share] of the family's developers who ticked it, and the survey [questions] it sits in. */
internal data class FactCandidate(val skill: String, val share: Double, val questions: List<String>)

/** "71% of developers in this family use SQL." */
internal data class FamilyFactRow(val skill: String, val percent: Int)

/**
 * Survey questions some training years did not ask (libraries: 2023 and 2024 only). A share from one of them is taken
 * over fewer developers than the family's training count, so the caption's n would overstate it: no fact comes from
 * them until family_facts.json carries an n per option.
 */
internal val PARTIAL_YEAR_QUESTIONS = setOf("MiscTechHaveWorkedWith")

/** The one fact the page shows: the candidate most of the family uses, from a question every year asked; or none. */
internal fun familyFact(candidates: List<FactCandidate>): FamilyFactRow? =
    candidates.filter { c -> c.questions.none { it in PARTIAL_YEAR_QUESTIONS } }
        .maxByOrNull { it.share }
        ?.let { FamilyFactRow(it.skill, (it.share * 100).roundToInt()) }
        ?.takeIf { it.percent >= 1 }

/** How far the pager slides the hero's name and score for a page at [position] (0 in place, -1 one page left). */
internal fun heroParallax(position: Float, pageWidth: Int): Float =
    -position.coerceIn(-1f, 1f) * pageWidth * Motion.PARALLAX

/**
 * What a page says about where its numbers come from. [score] is always the stored one from the run on screen, never
 * worked out again. [earlierModel] is true when that run was scored by a model other than the phone's (a run from the
 * 0.5 study build, or from before a retrain). [effectsToday] is true whenever the effects come from the phone's model,
 * which they always do, so they are labelled "With today's model" and never share a sentence with the stored score.
 */
internal data class PageLabels(val score: Int?, val earlierModel: Boolean, val effectsToday: Boolean)

internal fun pageLabels(storedScore: Int?, runModel: String?, engineModel: String?): PageLabels =
    PageLabels(
        score = storedScore,
        earlierModel = storedScore != null && engineModel != null && scoredByEarlierModel(runModel, engineModel),
        effectsToday = engineModel != null
    )

/**
 * Where the family screen sits while a predictive back gesture is under way: shrunk toward [Motion.BACK_SCALE], moved
 * away from the edge the thumb started at until its far side is [edgeMargin] from the screen's edge, nudged by a tenth
 * of the thumb's vertical travel [dy] (never more than [edgeMargin]), with corners rounding up to [maxRadius].
 */
internal data class BackPose(val scale: Float, val translationX: Float, val translationY: Float, val cornerRadius: Float)

internal fun backPose(progress: Float, fromLeft: Boolean, width: Int, dy: Float, edgeMargin: Float, maxRadius: Float): BackPose {
    val p = progress.coerceIn(0f, 1f)
    val scale = 1f - (1f - Motion.BACK_SCALE) * p
    val fullShift = (width - width * Motion.BACK_SCALE) / 2f - edgeMargin
    val x = fullShift.coerceAtLeast(0f) * p * if (fromLeft) 1f else -1f
    val y = (dy * 0.1f).coerceIn(-edgeMargin, edgeMargin) * p
    return BackPose(scale, x, y, maxRadius * p)
}

/**
 * The card-to-screen container transform runs only when it is switched on ([flag], R.bool.pf_container_transform),
 * animations are on, the family was opened from a Matches card, and the screen is new (rebuilt after process death,
 * there is no card to grow from).
 */
internal fun useContainerTransform(flag: Boolean, motion: Boolean, fromMatches: Boolean, restored: Boolean): Boolean =
    flag && motion && fromMatches && !restored

/** The shared transition name of a family's Matches card and of the family screen showing it. */
internal fun familyTransitionName(label: String): String = "family_$label"
