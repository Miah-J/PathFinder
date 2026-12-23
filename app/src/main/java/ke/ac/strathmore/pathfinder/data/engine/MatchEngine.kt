package ke.ac.strathmore.pathfinder.data.engine

import kotlin.math.roundToInt
import ke.ac.strathmore.pathfinder.data.Calibration
import ke.ac.strathmore.pathfinder.data.FamilyFacts
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.RecommendResult
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.ScoreReading
import ke.ac.strathmore.pathfinder.data.SkillOption

/** How much one skill moves one family's score, in percentage points (positive raises it). */
data class SkillEffect(val skill: String, val points: Double)

/** One step of a plan: the skill to add, the points it adds, and the family's score once it is added. */
data class PlanStep(val skill: String, val gain: Double, val scoreAfter: Double)

/**
 * Matches, explanations and "what if" on the phone, from the exported model.
 *
 * Scores are the model's probabilities on 0..100, unrounded; they describe how closely a profile resembles developers
 * in each family, never the odds of a career. An effect is leave-one-out: the family's score with the skill minus its
 * score without it. A candidate for [gains] and [plan] is an unpicked catalog option that at least 5% of the family's
 * developers ticked, whose lift for the family is positive, and that the model has a column for.
 *
 * One encoded row and one probability buffer are reused: effects, gains and plans flip an option's columns in place
 * and put them back instead of re-encoding the profile. Not thread-safe: use one engine per thread.
 */
class MatchEngine(
    private val model: TreeModel,
    private val encoder: ProfileEncoder,
    /** What the training rows say about each family (the Career family page shows one fact from it). */
    val facts: FamilyFacts,
    private val calibration: Calibration
) {
    val modelVersion: String get() = model.version

    /** The model's family labels, in model order. */
    val families: List<String> get() = model.classes

    private val row = DoubleArray(model.columns.size)
    private val probs = DoubleArray(model.classes.size)
    private val classIndex = model.classes.withIndex().associate { (i, label) -> label to i }

    /** Every catalog option the model has a column for, in catalog order, with the columns it sets. */
    private val options: List<Pair<SkillOption, IntArray>> =
        encoder.catalog.categories.flatMap { it.options }.distinctBy { it.name }
            .map { it to encoder.featureIndices(it.name) }
            .filter { it.second.isNotEmpty() }

    /** The same options with their want columns, for a student who said what they want to work with. */
    private val optionsWithWants by lazy { options.map { (o, columns) -> o to columns + encoder.wantIndices(o.name) } }

    /** Six families, best first, scores rounded to whole points; reasons are the three largest positive effects. */
    fun match(profile: Profile): RecommendResult {
        val scores = scores(profile)
        val ranked = scores.entries.sortedByDescending { it.value }
        return RecommendResult(
            modelVersion = modelVersion,
            recommendations = ranked.map { (family, score) ->
                Recommendation(
                    label = family,
                    score = score.roundToInt(),
                    reasons = effects(profile, family).filter { it.points > 0 }.take(MAX_REASONS).map { it.skill }
                )
            }
        )
    }

    /** Family label to its score on 0..100, unrounded, in model class order. */
    fun scores(profile: Profile): Map<String, Double> {
        encoder.encode(profile, row)
        model.probabilities(row, probs)
        return model.classes.withIndex().associate { (i, label) -> label to probs[i] * 100 }
    }

    /** Each picked skill the model knows, with its leave-one-out effect on [family], largest first. */
    fun effects(profile: Profile, family: String): List<SkillEffect> {
        val c = index(family)
        encoder.encode(profile, row)
        val base = score(c)
        val effects = ArrayList<SkillEffect>()
        for (skill in profile.skills) {
            val columns = encoder.featureIndices(skill)
            if (columns.isEmpty()) continue
            val without = flipped(columns, 0.0, c)
            effects += SkillEffect(skill, base - without)
        }
        return effects.sortedByDescending { it.points }
    }

    /**
     * What adding each unpicked candidate would do to [family]'s score, largest first, at most [limit]. Negative gains
     * are included (a candidate can lower the score); callers filter them: [plan] stops under half a point, and screens
     * show only positive gains.
     */
    fun gains(profile: Profile, family: String, limit: Int = 12): List<SkillEffect> {
        val c = index(family)
        encoder.encode(profile, row)
        val base = score(c)
        val gains = ArrayList<SkillEffect>()
        for ((option, columns) in candidates(profile.skills, family, profile.wants.isNotEmpty())) {
            gains += SkillEffect(option.name, flipped(columns, 1.0, c) - base)
        }
        return gains.sortedByDescending { it.points }.take(limit)
    }

    /**
     * A greedy plan for [family]: add the candidate with the largest gain, then look again, at most [steps] times.
     * It stops early when the best gain is under half a point.
     */
    fun plan(profile: Profile, family: String, steps: Int = 5): List<PlanStep> {
        val c = index(family)
        encoder.encode(profile, row)
        var current = score(c)
        val taken = LinkedHashSet(profile.skills)
        val plan = ArrayList<PlanStep>()
        repeat(steps) {
            var best: Pair<SkillOption, IntArray>? = null
            var bestScore = Double.NEGATIVE_INFINITY
            for (candidate in candidates(taken, family, profile.wants.isNotEmpty())) {
                val s = flipped(candidate.second, 1.0, c)
                if (s > bestScore) {
                    bestScore = s
                    best = candidate
                }
            }
            val chosen = best ?: return plan
            val gain = bestScore - current
            if (gain < MIN_PLAN_GAIN) return plan
            for (i in chosen.second) row[i] = 1.0
            current = bestScore
            taken += chosen.first.name
            plan += PlanStep(chosen.first.name, gain, current)
        }
        return plan
    }

    /**
     * The families a profile is close to, best first. With a set_threshold in calibration.json, families are taken
     * in descending score until their scores cover that share; without one, the top family plus the next when it
     * leads by fewer than ScoreReading.CLEAR_LEAD_POINTS whole points (the rule the Matches lead line uses).
     */
    fun closeSet(scores: Map<String, Double>): List<String> {
        val ranked = scores.entries.sortedByDescending { it.value }
        if (ranked.isEmpty()) return emptyList()
        val threshold = calibration.setThreshold
        if (threshold != null) {
            val set = ArrayList<String>()
            var covered = 0.0
            for ((family, score) in ranked) {
                set += family
                covered += score / 100
                if (covered >= threshold) break
            }
            return set
        }
        val top = ranked[0]
        val next = ranked.getOrNull(1) ?: return listOf(top.key)
        val lead = top.value.roundToInt() - next.value.roundToInt()
        return if (lead < ScoreReading.CLEAR_LEAD_POINTS) listOf(top.key, next.key) else listOf(top.key)
    }

    private fun index(family: String): Int =
        requireNotNull(classIndex[family]) { "\"$family\" is not one of the model's families ${model.classes}" }

    private fun score(c: Int): Double = model.probabilities(row, probs)[c] * 100

    /** [c]'s score with [columns] set to [value], then the row put back exactly as it was. */
    private fun flipped(columns: IntArray, value: Double, c: Int): Double {
        var saved = 0L                                  // one bit per column that was already 1 (an option has 1 to 4)
        for (j in columns.indices) {
            if (row[columns[j]] == 1.0) saved = saved or (1L shl j)
            row[columns[j]] = value
        }
        val s = score(c)
        for (j in columns.indices) row[columns[j]] = if (saved and (1L shl j) != 0L) 1.0 else 0.0
        return s
    }

    /** The options worth adding, with the columns adding one sets: its want too when [wanted] (Profile.withSkill). */
    private fun candidates(picked: Set<String>, family: String, wanted: Boolean): List<Pair<SkillOption, IntArray>> =
        (if (wanted) optionsWithWants else options).filter { (option, _) ->
            if (option.name in picked) return@filter false
            val fact = facts.fact(family, option)
            fact.share >= MIN_CANDIDATE_SHARE && fact.lift > 0
        }

    private companion object {
        const val MAX_REASONS = 3
        const val MIN_CANDIDATE_SHARE = 0.05
        const val MIN_PLAN_GAIN = 0.5
    }
}
