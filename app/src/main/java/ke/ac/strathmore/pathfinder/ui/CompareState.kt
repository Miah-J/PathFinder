package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.engine.SkillEffect
import kotlin.math.roundToInt

/*
 * What Compare shows for two families, decided without views. CompareFragment only binds these.
 */

/** Each branch shows at most this many gains. */
internal const val MAX_COMPARE_GAINS = 3

/** What the engine says about one family for the run on screen: its [effects] and [gains] (MatchEngine). */
internal data class FamilyEffects(val label: String, val effects: List<SkillEffect>, val gains: List<SkillEffect>)

/** A skill the student does not have, and the whole points it would add. */
internal data class CompareGain(val skill: String, val points: Int)

/** One branch: the student's skills that count toward this family alone ([own]), and its best [gains]. */
internal data class CompareSide(val label: String, val own: List<String>, val gains: List<CompareGain>)

internal data class CompareModel(val shared: List<String>, val first: CompareSide, val second: CompareSide)

/**
 * Sorts the run's skills by what they add in whole points, the unit every other screen shows: a skill that adds to
 * both families is shared, one that adds to a single family is that family's own, and one that adds to neither (or
 * rounds to nothing) is left out. Largest first, a shared skill by its points over both.
 */
internal fun compareModel(first: FamilyEffects, second: FamilyEffects): CompareModel {
    val a = adds(first.effects)
    val b = adds(second.effects)
    val shared = a.keys.intersect(b.keys).sortedByDescending { a.getValue(it) + b.getValue(it) }
    fun own(points: Map<String, Int>) = (points.keys - shared.toSet()).sortedByDescending { points.getValue(it) }
    return CompareModel(
        shared,
        CompareSide(first.label, own(a), bestGains(first.gains)),
        CompareSide(second.label, own(b), bestGains(second.gains))
    )
}

private fun adds(effects: List<SkillEffect>): Map<String, Int> =
    effects.associate { it.skill to it.points.roundToInt() }.filterValues { it > 0 }

private fun bestGains(gains: List<SkillEffect>): List<CompareGain> =
    adds(gains).map { CompareGain(it.key, it.value) }.sortedByDescending { it.points }.take(MAX_COMPARE_GAINS)

/** Where a family's score comes from. A stored score is never worked out again. */
internal sealed interface CompareScore {
    data class OnRun(val score: Int) : CompareScore

    /** The latest run has no score for this saved family, so the one it was saved with is shown and named as that. */
    data class WhenSaved(val score: Int) : CompareScore
    data object Unknown : CompareScore
}

internal fun compareScore(label: String, results: List<Recommendation>, savedScore: Int?): CompareScore =
    results.firstOrNull { it.label == label }?.let { CompareScore.OnRun(it.score) }
        ?: savedScore?.let { CompareScore.WhenSaved(it) }
        ?: CompareScore.Unknown

/** The families offered beside [first]: every other family of the run, in rank order. */
internal fun compareChoices(ranked: List<String>, first: String): List<String> = ranked.filter { it != first }

/**
 * Whether the two branches run one under the other instead of side by side: from 150% text, or when the [longestWord]
 * of a branch's labels is wider than its [column] (px).
 */
internal fun stackBranches(fontScale: Float, longestWord: Float, column: Float): Boolean =
    fontScale >= VERY_LARGE_TEXT || longestWord > column
