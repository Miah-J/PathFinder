package ke.ac.strathmore.pathfinder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How a run's scores are read: the lead line on the top card, the reason on weak rows, the "x in 10" figure. */
class ScoreReadingTest {

    private fun results(vararg scores: Pair<String, Int>) = scores.map { (label, score) -> Recommendation(label, score) }

    @Test
    fun clearLeadAtTenPoints() {
        val lead = ScoreReading.lead(results("Web Developer" to 45, "Data/AI" to 35, "Mobile Developer" to 5))
        assertEquals(Lead.Clear(10, "Data/AI"), lead)
    }

    @Test
    fun closeCallUnderTen() {
        val lead = ScoreReading.lead(results("Web Developer" to 41, "Data/AI" to 38))
        assertEquals(Lead.Close(3, "Data/AI"), lead)
    }

    @Test
    fun nineIsStillACloseCallAndTenIsNot() {
        assertEquals(Lead.Close(9, "B"), ScoreReading.lead(results("A" to 50, "B" to 41)))
        assertEquals(Lead.Clear(10, "B"), ScoreReading.lead(results("A" to 50, "B" to 40)))
    }

    @Test
    fun tieIsCloseCallWithZeroPoints() {
        assertEquals(Lead.Close(0, "Data/AI"), ScoreReading.lead(results("Web Developer" to 40, "Data/AI" to 40)))
    }

    @Test
    fun aSingleResultStandsAlone() {
        assertEquals(Lead.Alone, ScoreReading.lead(results("Web Developer" to 80)))
    }

    @Test
    fun noResultsStandAloneToo() {
        assertEquals(Lead.Alone, ScoreReading.lead(emptyList()))
    }

    @Test
    fun allWeakRowsShowLittleOverlap() {
        val weak = results("A" to 9, "B" to 7, "C" to 3, "D" to 0)
        assertTrue(weak.none { ScoreReading.showsReason(it.score) })
        assertFalse(ScoreReading.showsReason(9))
        assertTrue(ScoreReading.showsReason(10))
    }

    @Test
    fun timesInTenRoundsTheShare() {
        assertEquals(6, ScoreReading.timesInTen(Band(0, 40, 0.574, 953)))
        assertEquals(8, ScoreReading.timesInTen(Band(60, 80, 0.786, 1458)))
        assertEquals(5, ScoreReading.timesInTen(Band(40, 60, 0.5, 10)))
    }

    @Test
    fun earlyCareerCaveatIsForTwoYearsOrFewer() {
        assertTrue(ScoreReading.showsEarlyCareerCaveat(0))
        assertTrue(ScoreReading.showsEarlyCareerCaveat(2))
        assertFalse(ScoreReading.showsEarlyCareerCaveat(3))
    }

    @Test
    fun neverClaimsTenInTenUnlessEveryRowWasRight() {
        assertEquals(9, ScoreReading.timesInTen(Band(90, 100, 0.9517, 601)))
        assertEquals(10, ScoreReading.timesInTen(Band(90, 100, 1.0, 40)))
    }
    // ---- The close set's lead line (play) ----

    @Test
    fun closeLeadWithoutAThresholdIsClearAtTenPoints() {
        assertEquals(
            Lead.Clear(10, "Web Developer"),
            ScoreReading.closeLead(results("Data/AI" to 50, "Web Developer" to 40), setThreshold = null)
        )
    }

    @Test
    fun closeLeadWithoutAThresholdNamesTwoFamiliesUnderTen() {
        assertEquals(
            Lead.Between("Web Developer"),
            ScoreReading.closeLead(results("Data/AI" to 45, "Web Developer" to 36), setThreshold = null)
        )
        // A tie is the same two families, not a third wording.
        assertEquals(
            Lead.Between("Web Developer"),
            ScoreReading.closeLead(results("Data/AI" to 40, "Web Developer" to 40), setThreshold = null)
        )
    }

    @Test
    fun closeLeadWithAThresholdCountsTheFamiliesItTakes() {
        val r = results("Data/AI" to 50, "Web Developer" to 30, "DevOps/Cloud" to 15, "Mobile Developer" to 5)
        assertEquals(Lead.Clear(20, "Web Developer"), ScoreReading.closeLead(r, setThreshold = 0.5))
        assertEquals(Lead.Between("Web Developer"), ScoreReading.closeLead(r, setThreshold = 0.8))
        assertEquals(Lead.Several, ScoreReading.closeLead(r, setThreshold = 0.9))
    }

    @Test
    fun closeLeadOfOneResultStandsAlone() {
        assertEquals(Lead.Alone, ScoreReading.closeLead(results("Data/AI" to 90), setThreshold = null))
        assertEquals(Lead.Alone, ScoreReading.closeLead(results("Data/AI" to 90), setThreshold = 0.95))
    }

    // ---- Resemblance words ----

    private val bands = ResemblanceBands(strong = 60, partial = 25, slight = 10)

    @Test
    fun resemblanceBandsStartAtTheirMinimum() {
        assertEquals(Resemblance.STRONG, bands.of(60))
        assertEquals(Resemblance.PARTIAL, bands.of(59))
        assertEquals(Resemblance.PARTIAL, bands.of(25))
        assertEquals(Resemblance.SLIGHT, bands.of(24))
        assertEquals(Resemblance.SLIGHT, bands.of(10))
        assertEquals(Resemblance.LITTLE, bands.of(9))
        assertEquals(Resemblance.LITTLE, bands.of(0))
        assertEquals(Resemblance.STRONG, bands.of(100))
    }
}
