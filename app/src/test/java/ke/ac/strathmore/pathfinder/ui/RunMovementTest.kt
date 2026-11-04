package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunMovementTest {

    private fun run(top: String, score: Int, results: String = "") = RunEntity(
        uuid = top + score, createdAt = 0, skillCount = 3, topLabel = top, topScore = score,
        resultsJson = results, profileJson = ""
    )

    /** Reads the "label=score,label=score" shorthand used here; anything else is unreadable. */
    private val results: (RunEntity) -> List<Recommendation>? = { r ->
        if (r.resultsJson == "broken") throw IllegalStateException("bad json")
        r.resultsJson.split(",").filter { it.isNotBlank() }.map {
            val (label, score) = it.split("=")
            Recommendation(label, score.toInt())
        }
    }

    @Test
    fun theFirstRunHasNoMovement() {
        assertNull(topMovement(run("Data/AI", 44), older = null, results))
    }

    @Test
    fun theSameTopFamilyComparesItsTwoScores() {
        assertEquals(12, topMovement(run("Data/AI", 56), run("Data/AI", 44), results))
        assertEquals(-3, topMovement(run("Data/AI", 41), run("Data/AI", 44), results))
    }

    @Test
    fun aNewTopFamilyComparesWithItsOwnEarlierScore() {
        val older = run("Web Developer", 84, "Web Developer=84,Data/AI=30,Mobile Developer=2")
        assertEquals(14, topMovement(run("Data/AI", 44), older, results))
    }

    @Test
    fun aNewTopFamilyMissingFromTheOlderRunHasNoMovement() {
        val older = run("Web Developer", 84, "Web Developer=84,Mobile Developer=2")
        assertNull(topMovement(run("Data/AI", 44), older, results))
    }

    @Test
    fun anUnreadableOlderRunHasNoMovement() {
        assertNull(topMovement(run("Data/AI", 44), run("Web Developer", 84, "broken"), results))
    }

    @Test
    fun noChangeShowsNoMovementLine() {
        // "Still your closest match, 44% last time." already says it held.
        assertNull(topMovement(run("Data/AI", 44), run("Data/AI", 44), results))
    }

    @Test
    fun fiveRunsOrFewerAllShow() {
        assertEquals(3, runsShown(total = 3, expanded = false))
        assertEquals(5, runsShown(total = 5, expanded = false))
    }

    @Test
    fun pastFiveTheNewestFiveShowUntilExpanded() {
        assertEquals(5, runsShown(total = 8, expanded = false))
        assertEquals(8, runsShown(total = 8, expanded = true))
    }

    @Test
    fun theToggleOnlyAppearsPastFive() {
        assertEquals(false, runsNeedToggle(5))
        assertEquals(true, runsNeedToggle(6))
    }
}
