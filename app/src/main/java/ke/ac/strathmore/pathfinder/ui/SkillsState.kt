package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Calibration
import ke.ac.strathmore.pathfinder.data.SkillLinks
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Picks before the live strip starts to move: the same three a match needs. */
const val STRIP_MIN_PICKS = 3

/** Suggestions shown at most in the "Often used with" row. */
const val MAX_SUGGESTIONS = 6

/**
 * The live strip on Skills (play): one size per family in [FamilyLine] order, 0 to 1, and the family leading so far.
 * Under [STRIP_MIN_PICKS] picks, or with no scores, every stop is the same size and nothing leads ([moving] false).
 */
data class StripState(val sizes: List<Float>, val leader: FamilyLine?, val moving: Boolean)

/** Size of every stop while the strip waits for enough picks. */
const val STRIP_EQUAL_SIZE = 0.5f

/**
 * The strip for the live [scores] (family label to 0..100, from MatchEngine.scores) after [picks] picks. A stop's
 * size is the square root of its score against the leader's, so a weak family still shows. The leader is the family
 * with the highest whole-point score; on a tie the [previous] leader keeps the lead, so the name does not flicker
 * between equals, and otherwise the first tied family in Welcome order leads.
 */
fun stripState(scores: Map<String, Double>?, picks: Int, previous: FamilyLine?): StripState {
    val lines = FamilyLine.entries
    if (scores == null || picks < STRIP_MIN_PICKS) return StripState(lines.map { STRIP_EQUAL_SIZE }, null, false)
    val values = lines.map { (scores[it.label] ?: 0.0).coerceAtLeast(0.0) }
    val top = values.max()
    if (top <= 0.0) return StripState(lines.map { STRIP_EQUAL_SIZE }, null, false)
    val rounded = values.map { it.roundToInt() }
    val best = rounded.max()
    val tied = lines.filterIndexed { i, _ -> rounded[i] == best }
    val leader = if (previous != null && previous in tied) previous else tied.first()
    return StripState(values.map { sqrt(it / top).toFloat() }, leader, true)
}

/** Whether the lead moved from one family to another, which plays [Feel.LEAD]. The first leader does not. */
fun leadChanged(previous: FamilyLine?, next: FamilyLine?): Boolean =
    previous != null && next != null && previous != next

/** Whether TalkBack hears the strip: only when a family takes the lead, the first one included. */
fun leadAnnounced(previous: FamilyLine?, next: FamilyLine?): Boolean = next != null && next != previous

/**
 * Up to [limit] options often used with the latest pick ([picks] is in pick order), from [links], that are not picked
 * yet and belong to the tab on screen ([inTab], null while searching across every tab). Strongest link first.
 */
fun suggestions(
    picks: List<String>,
    links: SkillLinks,
    inTab: Set<String>?,
    limit: Int = MAX_SUGGESTIONS
): List<String> {
    val latest = picks.lastOrNull() ?: return emptyList()
    val picked = picks.toSet()
    return links.linked(latest).asSequence()
        .filter { it !in picked && (inTab == null || it in inTab) }
        .take(limit)
        .toList()
}

/**
 * "About n times in 10" for a profile of [count] skills, from calibration.json's table by number of skills, or null:
 * under three picks, without a table entry for that count, or when the file measured another model than
 * [modelVersion] (the one that will score the run). No figure is ever shown that the file does not carry.
 */
fun strengthFigure(count: Int, calibration: Calibration, modelVersion: String?): Int? {
    if (count < STRIP_MIN_PICKS) return null
    if (modelVersion == null || calibration.modelVersion != modelVersion) return null
    return calibration.skillCountBand(count)?.let { timesInTen(it.top1Correct) }
}

/** "About n in 10", never 10 unless every test row was right (as ScoreReading.timesInTen). */
internal fun timesInTen(share: Double): Int {
    val rounded = (share * 10).roundToInt()
    return if (rounded >= 10 && share < 1.0) 9 else rounded
}
