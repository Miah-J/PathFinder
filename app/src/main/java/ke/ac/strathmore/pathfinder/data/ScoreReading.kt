package ke.ac.strathmore.pathfinder.data

import kotlin.math.roundToInt

/** How far the top family leads the next one, in whole percentage points. [runnerUp] is the next family's label. */
sealed interface Lead {
    data class Clear(val points: Int, val runnerUp: String) : Lead
    data class Close(val points: Int, val runnerUp: String) : Lead
    data object Alone : Lead
}

/** Plain rules for reading a run's scores, kept apart from the screens so they can be tested on the JVM. */
object ScoreReading {

    /** A top family that leads by fewer points than this is a close call. */
    const val CLEAR_LEAD_POINTS = 10

    /** Under this score a family's skills barely overlap with the user's, so no reason is listed for it. */
    const val MIN_SCORE_FOR_REASON = 10

    /** "The first two years of coding", the wording of the caveat. */
    const val EARLY_CAREER_YEARS = 2

    /** [results] are best first, as the model returns them. */
    fun lead(results: List<Recommendation>): Lead {
        if (results.size < 2) return Lead.Alone
        val points = (results[0].score - results[1].score).coerceAtLeast(0)
        val runnerUp = results[1].label
        return if (points >= CLEAR_LEAD_POINTS) Lead.Clear(points, runnerUp) else Lead.Close(points, runnerUp)
    }

    /**
     * "About n times in 10": the band's share rounded to a whole number. It never says 10 unless every test row in the
     * band was right, because "10 in 10" would read as a promise.
     */
    fun timesInTen(band: Band): Int {
        val rounded = (band.top1Correct * 10).roundToInt()
        return if (rounded >= 10 && band.top1Correct < 1.0) 9 else rounded
    }

    fun showsReason(score: Int): Boolean = score >= MIN_SCORE_FOR_REASON

    /**
     * Whether the sheet adds "PathFinder is least sure for people in their first two years of coding". It follows
     * the years the calibration file measured, and holds even when the file is missing: the caveat is about the
     * model's known weak spot, not a figure that could be invented.
     */
    fun showsEarlyCareerCaveat(years: Int, calibration: Calibration): Boolean =
        years <= (calibration.earlyCareer?.max ?: EARLY_CAREER_YEARS)
}
