package ke.ac.strathmore.pathfinder.ui

import kotlin.math.roundToInt
import ke.ac.strathmore.pathfinder.data.engine.PlanStep

/*
 * Every decision the Route planner makes, as pure functions so they can be tested on the JVM. The screen
 * (PlannerFragment) only draws what these return.
 */

/** What a student said about a stop: learning it now, or done (which adds it to their answers). */
enum class PlanMark(val stored: String) {
    LEARNING("learning"),
    DONE("done");

    companion object {
        fun parse(stored: String): PlanMark? = entries.firstOrNull { it.stored == stored }
    }
}

/** The share of a family's developers who use a skill, and whether its question was asked only in some years. */
internal data class PlanFact(val share: Double, val partialYears: Boolean)

/** One stop on the route. [gain] is whole points; [sharePercent] is left out when no honest figure exists. */
internal data class PlannerStop(
    val skill: String,
    val gain: Int,
    val sharePercent: Int?,
    val inDemand: Boolean,
    val note: String?,
    val mark: PlanMark?
)

/**
 * The planner on screen: the family's score [now] (with the stops marked Done counted in), the score
 * [withEveryStop] added, and the stops. [empty] when no skill would move the score by more than a point.
 */
internal data class PlannerModel(val now: Int, val withEveryStop: Int, val stops: List<PlannerStop>) {
    val empty: Boolean get() = stops.isEmpty()
}

/** At most this many stops between "You" and the family. */
internal const val MAX_STOPS = 5

/** A stop must move the score by more than this many points; the route ends at the first that does not. */
internal const val MIN_STOP_GAIN = 1.0

/**
 * Builds the planner from today's model: [steps] from MatchEngine.plan (greedy, each gain counted on top of the
 * ones before), the family's score [base] on the run's answers and [nowWithDone] with the Done stops added, the
 * stored [marks], each skill's [fact], O*NET's [inDemand] list and the one-line [notes].
 *
 * The route is a prefix of the plan: a gain only holds after the stops before it, so the route ends at the first step
 * worth a point or less instead of skipping it.
 */
internal fun plannerModel(
    steps: List<PlanStep>,
    base: Double,
    nowWithDone: Double,
    marks: Map<String, PlanMark>,
    fact: (String) -> PlanFact?,
    inDemand: Set<String>,
    notes: Map<String, String>
): PlannerModel {
    val route = steps.takeWhile { it.gain > MIN_STOP_GAIN }.take(MAX_STOPS)
    val stops = route.map { step ->
        val share = fact(step.skill)?.takeIf { !it.partialYears }?.let { (it.share * PERCENT).roundToInt() }
        PlannerStop(
            skill = step.skill,
            gain = step.gain.roundToInt(),
            sharePercent = share?.takeIf { it >= 1 },
            inDemand = step.skill in inDemand,
            note = notes[step.skill],
            mark = marks[step.skill]
        )
    }
    val all = route.lastOrNull()?.scoreAfter ?: base
    return PlannerModel(now = nowWithDone.roundToInt(), withEveryStop = all.roundToInt(), stops = stops)
}

/** Tapping Learning or Done: the mark a stop already has comes off; any other mark replaces it. */
internal fun nextMark(current: PlanMark?, tapped: PlanMark): PlanMark? = if (current == tapped) null else tapped

internal enum class DraftChange { ADD, REMOVE, NONE }

/**
 * What a change of mark does to the answers. Done adds the skill; leaving Done takes it out again, but only if
 * Done put it there (a skill the run already had stays). Runs stay deliberate records: the answers change, and the
 * student updates their matches when they choose.
 */
internal fun draftChange(old: PlanMark?, new: PlanMark?, skill: String, runSkills: Set<String>): DraftChange = when {
    new == PlanMark.DONE && old != PlanMark.DONE -> DraftChange.ADD
    old == PlanMark.DONE && new != PlanMark.DONE && skill !in runSkills -> DraftChange.REMOVE
    else -> DraftChange.NONE
}
