package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Calibration
import ke.ac.strathmore.pathfinder.data.SkillLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillsStateTest {

    private val scores = mapOf(
        "Data/AI" to 44.0, "DevOps/Cloud" to 6.0, "Game/Graphics" to 2.0,
        "Mobile Developer" to 4.0, "Systems/Embedded" to 9.0, "Web Developer" to 35.0
    )

    // ---- stripState ----

    @Test
    fun underThreePicksEveryStopIsEqualAndNothingLeads() {
        val s = stripState(scores, picks = 2, previous = null)
        assertFalse(s.moving)
        assertNull(s.leader)
        assertEquals(List(6) { STRIP_EQUAL_SIZE }, s.sizes)
    }

    @Test
    fun withoutScoresTheStripWaits() {
        val s = stripState(null, picks = 5, previous = FamilyLine.WEB)
        assertFalse(s.moving)
        assertNull(s.leader)
    }

    @Test
    fun fromThreePicksTheHighestScoreLeadsAndSizesFollow() {
        val s = stripState(scores, picks = 3, previous = null)
        assertTrue(s.moving)
        assertEquals(FamilyLine.DATA, s.leader)
        assertEquals(1f, s.sizes[FamilyLine.DATA.ordinal], 1e-6f)
        // Square root against the leader, so the weak stops still show.
        assertEquals(kotlin.math.sqrt(35.0 / 44.0).toFloat(), s.sizes[FamilyLine.WEB.ordinal], 1e-6f)
        assertTrue(s.sizes.all { it in 0f..1f })
    }

    @Test
    fun aTieKeepsTheCurrentLeader() {
        val tied = scores + ("Web Developer" to 44.2) // 44 and 44 in whole points
        assertEquals(FamilyLine.WEB, stripState(tied, picks = 4, previous = FamilyLine.WEB).leader)
        assertEquals(FamilyLine.DATA, stripState(tied, picks = 4, previous = FamilyLine.DATA).leader)
    }

    @Test
    fun aTieWithNoCurrentLeaderGoesToWelcomeOrder() {
        val tied = scores + ("Web Developer" to 43.6)
        assertEquals(FamilyLine.DATA, stripState(tied, picks = 3, previous = null).leader)
        // A previous leader outside the tie does not hold on.
        assertEquals(FamilyLine.DATA, stripState(tied, picks = 3, previous = FamilyLine.GAME).leader)
    }

    @Test
    fun theLeaderChangesOnlyWhenAnotherFamilyGoesAhead() {
        val ahead = scores + ("Web Developer" to 46.0)
        assertEquals(FamilyLine.WEB, stripState(ahead, picks = 6, previous = FamilyLine.DATA).leader)
    }

    @Test
    fun leadChangePlaysOnlyBetweenTwoFamiliesAndIsAnnouncedOnArrival() {
        assertFalse(leadChanged(null, FamilyLine.DATA))
        assertTrue(leadAnnounced(null, FamilyLine.DATA))
        assertTrue(leadChanged(FamilyLine.DATA, FamilyLine.WEB))
        assertTrue(leadAnnounced(FamilyLine.DATA, FamilyLine.WEB))
        assertFalse(leadChanged(FamilyLine.WEB, FamilyLine.WEB))
        assertFalse(leadAnnounced(FamilyLine.WEB, FamilyLine.WEB))
        // Dropping under three picks: nothing leads, nothing is said.
        assertFalse(leadChanged(FamilyLine.WEB, null))
        assertFalse(leadAnnounced(FamilyLine.WEB, null))
    }

    // ---- suggestions ----

    private val links = SkillLinks(
        """{"links":{
          "LanguageHaveWorkedWith_Python":[
            {"column":"MiscTechHaveWorkedWith_Pandas","lift":5.0},
            {"column":"MiscTechHaveWorkedWith_NumPy","lift":4.5},
            {"column":"LanguageHaveWorkedWith_R","lift":3.0},
            {"column":"LanguageHaveWorkedWith_SQL","lift":1.6}],
          "LanguageHaveWorkedWith_SQL":[{"column":"DatabaseHaveWorkedWith_PostgreSQL","lift":2.0}]}}"""
    )

    @Test
    fun suggestionsFollowTheLatestPickInTheTabAndSkipPicks() {
        val languages = setOf("Python", "R", "SQL", "Java")
        assertEquals(Suggestions("Python", listOf("R")), suggestions(listOf("SQL", "Python"), links, languages))
        assertEquals(
            Suggestions("Python", listOf("Pandas", "NumPy", "R", "SQL")),
            suggestions(listOf("Python"), links, inTab = null)
        )
        assertEquals(
            Suggestions("SQL", listOf("PostgreSQL")),
            suggestions(listOf("Python", "SQL"), links, inTab = null)
        )
    }

    @Test
    fun withNothingForTheLatestPickInTheTabTheyFallBackToAnEarlierPick() {
        val languages = setOf("Python", "R", "SQL", "Java")
        // SQL's links (PostgreSQL) are not languages, so the row speaks for Python instead.
        assertEquals(Suggestions("Python", listOf("R")), suggestions(listOf("Python", "SQL"), links, languages))
        // Go has no links at all; the pick before it has.
        assertEquals(Suggestions("SQL", listOf("PostgreSQL")), suggestions(listOf("SQL", "Go"), links, null))
    }

    @Test
    fun suggestionsAreCappedAndNoneWithoutPicksOrLinks() {
        assertEquals(
            Suggestions("Python", listOf("Pandas", "NumPy")),
            suggestions(listOf("Python"), links, null, limit = 2)
        )
        assertNull(suggestions(emptyList(), links, null))
        assertNull(suggestions(listOf("Go"), links, null))
        assertNull(suggestions(listOf("Python"), SkillLinks("not json"), null))
        // Every pick's links are in other tabs: no row.
        assertNull(suggestions(listOf("SQL"), links, setOf("Python", "R")))
    }

    // ---- strengthFigure ----

    private val table = Calibration(
        """{"model_version":"m1","by_skill_count":[
          {"min":3,"max":3,"top1_correct":0.52,"n":800},
          {"min":4,"max":5,"top1_correct":0.58,"n":900},
          {"min":13,"top1_correct":0.995,"n":400},
          {"min":6,"max":8,"top1_correct":0.61,"n":0}]}"""
    )

    @Test
    fun strengthFigureComesOnlyFromTheTable() {
        assertEquals(5, strengthFigure(3, table, "m1"))
        assertEquals(6, strengthFigure(5, table, "m1"))
        assertEquals(9, strengthFigure(40, table, "m1")) // open bucket; never "10 in 10" below 100%
        assertNull(strengthFigure(7, table, "m1")) // an entry with no rows carries no figure
        assertNull(strengthFigure(10, table, "m1")) // no entry
    }

    @Test
    fun strengthFigureNeedsThreePicksTheSameModelAndATable() {
        assertNull(strengthFigure(2, table, "m1"))
        assertNull(strengthFigure(5, table, "m2"))
        assertNull(strengthFigure(5, table, null))
        assertNull(strengthFigure(5, Calibration("""{"model_version":"m1"}"""), "m1"))
        assertNull(strengthFigure(5, Calibration(""), "m1"))
    }

    @Test
    fun fromLargeTextTheStripGivesWayToItsLine() {
        assertTrue(liveStripShowsStops(1.0f))
        assertTrue(liveStripShowsStops(1.15f))
        assertFalse(liveStripShowsStops(1.3f))
        assertFalse(liveStripShowsStops(2.0f))
    }

    @Test
    fun onlyTheLeaderIsNamed() {
        val waiting = stripState(mapOf("Data/AI" to 60.0, "Web Developer" to 30.0), picks = 2, previous = null)
        assertNull(waiting.labelled)
        val moving = stripState(mapOf("Data/AI" to 60.0, "Web Developer" to 30.0), picks = 3, previous = null)
        assertEquals(FamilyLine.DATA, moving.labelled)
        assertNull(stripState(null, picks = 5, previous = FamilyLine.WEB).labelled)
    }
}
