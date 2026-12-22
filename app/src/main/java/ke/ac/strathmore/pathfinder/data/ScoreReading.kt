package ke.ac.strathmore.pathfinder.data

import kotlin.math.roundToInt

/** How far the top family leads the next one, in whole percentage points. [runnerUp] is the next family's label. */
sealed interface Lead {
    data class Clear(val points: Int, val runnerUp: String) : Lead
    data class Close(val points: Int, val runnerUp: String) : Lead
    data object Alone : Lead

    /** The close set holds the top family and [runnerUp] ([ScoreReading.closeLead]). */
    data class Between(val runnerUp: String) : Lead

    /** The close set holds three families or more. */
    data object Several : Lead
}

/** The word beside a score: how closely the skills resemble developers in that family. */
enum class Resemblance { STRONG, PARTIAL, SLIGHT, LITTLE }

/**
 * Where each [Resemblance] word starts, in whole percentage points. The values come from resources
 * (`pf_resemblance_*_min`) and are placeholders until the calibration file fixes them.
 */
data class ResemblanceBands(val strong: Int, val partial: Int, val slight: Int) {
    fun of(score: Int): Resemblance = when {
        score >= strong -> Resemblance.STRONG
        score >= partial -> Resemblance.PARTIAL
        score >= slight -> Resemblance.SLIGHT
        else -> Resemblance.LITTLE
    }
}

/** Plain rules for reading a run's scores, kept apart from the screens so they can be tested on the JVM. */
object ScoreReading {

    /** A top family that leads by fewer points than this is a close call. */
    const val CLEAR_LEAD_POINTS = 10

    /** Under this score a family's skills barely overlap with the user's, so no reason is listed for it. */
    const val MIN_SCORE_FOR_REASON = 10

    /** "The first two years of coding", the wording of the caveat. */
    const val EARLY_CAREER_YEARS = 2
    /** Scores are percentages; set thresholds are shares. */
    private const val PERCENT = 100.0
    private const val TEN = 10

    /** [results] are best first, as the model returns them. */
    fun lead(results: List<Recommendation>): Lead {
        if (results.size < 2) return Lead.Alone
        val points = (results[0].score - results[1].score).coerceAtLeast(0)
        val runnerUp = results[1].label
        return if (points >= CLEAR_LEAD_POINTS) Lead.Clear(points, runnerUp) else Lead.Close(points, runnerUp)
    }

    /**
     * The lead line from the close set of families, as the engine forms it (MatchEngine.closeSet): with a
     * [setThreshold] (calibration.json's set_threshold), families are taken best first until their scores cover that
     * share; without one, the top family plus the next when it leads by fewer than [CLEAR_LEAD_POINTS]. One family
     * is a clear lead, two are named together, three or more fit several. [results] are best first.
     */
    fun closeLead(results: List<Recommendation>, setThreshold: Double?): Lead {
        if (results.size < 2) return Lead.Alone
        val points = (results[0].score - results[1].score).coerceAtLeast(0)
        val runnerUp = results[1].label
        val size = if (setThreshold == null) {
            if (points < CLEAR_LEAD_POINTS) 2 else 1
        } else {
            var covered = 0.0
            var taken = 0
            for (r in results) {
                taken++
                covered += r.score / PERCENT
                if (covered >= setThreshold) break
            }
            taken
        }
        return when (size) {
            1 -> Lead.Clear(points, runnerUp)
            2 -> Lead.Between(runnerUp)
            else -> Lead.Several
        }
    }

    /**
     * "About n times in 10": the band's share rounded to a whole number. It never says 10 unless every test row in the
     * band was right, because "10 in 10" would read as a promise.
     */
    fun timesInTen(band: Band): Int = timesInTen(band.top1Correct)

    /** "About n times in 10" for a [share] of rows that were right (0 to 1), with the same rule as for a band. */
    fun timesInTen(share: Double): Int {
        val rounded = (share * TEN).roundToInt()
        return if (rounded >= TEN && share < 1.0) TEN - 1 else rounded
    }

    fun showsReason(score: Int): Boolean = score >= MIN_SCORE_FOR_REASON

    /**
     * Whether the sheet adds "PathFinder is least sure for people in their first two years of coding". The words say
     * two years, so the decision uses the same two; it does not depend on the calibration file, because the caveat is
     * about the model's known weak spot, not a figure that could be invented.
     */
    fun showsEarlyCareerCaveat(years: Int): Boolean = years <= EARLY_CAREER_YEARS
}
