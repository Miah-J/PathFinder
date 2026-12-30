package ke.ac.strathmore.pathfinder.ui.journey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

private const val A = "Data/AI"
private const val B = "Web Developer"

/** The sentence under the chart, before it is put into words ([JourneyTextTest] has those). */
class JourneySummaryTest {

    private fun summary(vararg runs: Pair<Map<String, Int>?, String?>) = journeySummary(Runs(runs.toList()).history())

    @Test
    fun oneRunIsNotATrend() {
        assertEquals(JourneySummary.Single(A, 44, emptyList(), only = true), summary(run(44, 31)))
    }

    @Test
    fun theLatestClosestMatchIsFollowedFromTheFirstRun() {
        assertEquals(
            JourneySummary.Trend(3, all = true, top = A, from = 30, to = 44, tiedWith = emptyList()),
            summary(run(30, 38), run(41, 35), run(44, 31))
        )
    }

    @Test
    fun aFallAndNoChangeAreTold() {
        assertEquals(
            JourneySummary.Trend(2, all = true, top = A, from = 50, to = 44, tiedWith = emptyList()),
            summary(run(50, 20), run(44, 31))
        )
        assertEquals(
            JourneySummary.Trend(2, all = true, top = A, from = 44, to = 44, tiedWith = emptyList()),
            summary(run(44, 20), run(44, 31))
        )
    }

    @Test
    fun aTieNamesTheOtherFamily() {
        assertEquals(
            JourneySummary.Trend(2, all = true, top = A, from = 30, to = 40, tiedWith = listOf(B)),
            summary(run(30, 20), run(40, 40))
        )
    }

    @Test
    fun runsByAnotherModelAreNotPartOfTheTrend() {
        assertEquals(
            JourneySummary.Trend(2, all = false, top = A, from = 40, to = 44, tiedWith = emptyList()),
            summary(run(10, 38, "m1"), run(40, 35, "m2"), run(44, 31, "m2"))
        )
        assertEquals(
            JourneySummary.Single(A, 44, emptyList(), only = false),
            summary(run(10, 38, "m1"), run(44, 31, "m2"))
        )
    }

    @Test
    fun moreRunsThanTheChartShowsAreNotAllOfThem() {
        val summary = journeySummary(Runs(List(13) { run(20 + it, 10) }).history()) as JourneySummary.Trend
        assertEquals(CHART_RUNS, summary.runs)
        assertFalse(summary.all)
        assertEquals(21, summary.from)
    }

    @Test
    fun aFamilyMissingFromOldRunsStartsAtTheFirstRunThatHasIt() {
        assertEquals(
            JourneySummary.Trend(2, all = false, top = A, from = 30, to = 44, tiedWith = emptyList()),
            summary(mapOf(B to 20) to "m1", run(30, 20), run(44, 31))
        )
    }

    @Test
    fun noReadableRun() {
        assertEquals(JourneySummary.Unreadable, summary(null to "m1", null to "m1"))
    }
}
