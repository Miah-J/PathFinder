package ke.ac.strathmore.pathfinder.ui

import ke.ac.strathmore.pathfinder.data.Recommendation
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedLineTest {

    private val latest = listOf(
        Recommendation("Web Developer", 70),
        Recommendation("Data/AI", 44),
        Recommendation("Mobile Developer", 9)
    )

    @Test
    fun aHigherLatestScoreIsAnIncrease() {
        assertEquals(SavedLine(70, latest = true, change = 6), savedLine(64, "Web Developer", latest))
    }

    @Test
    fun aLowerLatestScoreIsADecrease() {
        assertEquals(SavedLine(9, latest = true, change = -4), savedLine(13, "Mobile Developer", latest))
    }

    @Test
    fun oneSingleStepEitherWay() {
        assertEquals(1, savedLine(69, "Web Developer", latest).change)
        assertEquals(-1, savedLine(45, "Data/AI", latest).change)
    }

    @Test
    fun savedFromTheLatestRunIsUnchanged() {
        assertEquals(SavedLine(44, latest = true, change = 0), savedLine(44, "Data/AI", latest))
    }

    @Test
    fun aFamilyMissingFromTheLatestRunKeepsItsSavedScore() {
        assertEquals(SavedLine(64, latest = false, change = null), savedLine(64, "Game/Graphics", latest))
    }

    @Test
    fun withNoRunTheSavedScoreStands() {
        assertEquals(SavedLine(64, latest = false, change = null), savedLine(64, "Data/AI", null))
    }

    @Test
    fun anEmptyResultListKeepsTheSavedScore() {
        assertEquals(SavedLine(64, latest = false, change = null), savedLine(64, "Data/AI", emptyList()))
    }
}
