package ke.ac.strathmore.pathfinder.ui.journey

import kotlin.math.floor
import kotlin.math.roundToInt

/** The score axis goes up in steps of this many points. */
internal const val SCORE_STEP = 20
private const val SCORE_MAX = 100

/** The top of the score axis: the first step at or above the best score, and never under two steps. */
internal fun axisTop(history: JourneyHistory): Int {
    val best = history.runs.maxOfOrNull { it.topScore } ?: 0
    val steps = (best + SCORE_STEP - 1) / SCORE_STEP
    return (steps * SCORE_STEP).coerceIn(2 * SCORE_STEP, SCORE_MAX)
}

/**
 * Where runs and scores sit in the plot, in pixels: [runs] columns evenly spaced from [left] to [right], and scores
 * from 0 at [bottom] to [axisTop] at [top]. Runs are spaced by order, not by date, so a busy day stays readable. A
 * single run sits in the middle.
 */
internal class ChartScale(
    private val runs: Int,
    private val axisTop: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    /** [position] counts runs from 0 and may fall between two of them. */
    fun x(position: Float): Float =
        if (runs <= 1) (left + right) / 2f else left + (right - left) * position / (runs - 1)

    fun y(score: Float): Float = bottom - (bottom - top) * score / axisTop

    /** The run whose column is closest to [x]. */
    fun runAt(x: Float): Int {
        if (runs <= 1 || right <= left) return 0
        return ((x - left) / (right - left) * (runs - 1)).roundToInt().coerceIn(0, runs - 1)
    }
}

/** One unbroken piece of a family's line: its corners as run position and score. */
internal data class LinePiece(val points: List<Pair<Float, Float>>)

/**
 * A family's line up to [position] (runs from 0, between two of them while it draws). It breaks where the model
 * changes and where a run doesn't have the family.
 */
internal fun JourneyHistory.linePieces(label: String, position: Float): List<LinePiece> = stretches.flatMap { stretch ->
    val pieces = mutableListOf<MutableList<Pair<Float, Float>>>()
    for (i in stretch) {
        val score = runs[i].scores[label]?.toFloat()
        val before = if (i > stretch.first) runs[i - 1].scores[label]?.toFloat() else null
        when {
            score == null || i - position >= 1f -> Unit
            i <= position -> if (before == null) pieces += mutableListOf(i.toFloat() to score)
            else pieces.last() += i.toFloat() to score
            // Part of the way to run i.
            before != null -> pieces.last() += position to before + (score - before) * (position - (i - 1))
        }
    }
    pieces.map(::LinePiece)
}

/** Where a family's stop is at [position]: the end of its line so far, or null before its first run. */
internal fun JourneyHistory.stopAt(label: String, position: Float): Pair<Float, Float>? =
    linePieces(label, position).lastOrNull()?.points?.last()

/** The run the chart has reached at [position]. */
internal fun JourneyHistory.runReached(position: Float): Int =
    floor(position + REACHED_SLACK).toInt().coerceIn(0, runs.lastIndex)

/** An animation that ends at run n can stop a hair before it. */
private const val REACHED_SLACK = 0.001f
