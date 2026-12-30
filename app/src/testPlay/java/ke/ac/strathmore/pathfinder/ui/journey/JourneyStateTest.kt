package ke.ac.strathmore.pathfinder.ui.journey

import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val A = "Data/AI"
private const val B = "Web Developer"

class JourneyStateTest {

    private fun state(runs: Runs, vararg saved: SavedFamilyEntity) =
        JourneyUiState.of(saved.toList(), runs.newestFirst, runs::read)

    private fun saved(score: Int, afterRun: Int) = SavedFamilyEntity(A, score, afterRun * Runs.DAY + 1)

    @Test
    fun emptyOnlyWithNoRunsAndNothingSaved() {
        assertTrue(state(Runs()).isEmpty)
        assertFalse(state(Runs(), saved(30, 0)).isEmpty)
        assertFalse(state(Runs(null to "m")).isEmpty)
    }

    @Test
    fun aSavedFamilyIsComparedWithinOneModel() {
        val runs = Runs(mapOf(A to 30, B to 10) to "m", mapOf(A to 44, B to 10) to "m")
        val family = state(runs, saved(30, afterRun = 0)).saved.single()
        assertEquals(44, family.score)
        assertEquals(SavedChange.Points(14), family.change)
        assertTrue(family.comparable)
    }

    @Test
    fun aSavedFamilyIsNotComparedAcrossModels() {
        val runs = Runs(mapOf(A to 30, B to 10) to "m1", mapOf(A to 44, B to 10) to "m2")
        assertEquals(SavedChange.DifferentModel(30), state(runs, saved(30, afterRun = 0)).saved.single().change)
        assertEquals(SavedChange.Points(0), state(runs, saved(44, afterRun = 1)).saved.single().change)
    }

    @Test
    fun aFamilySavedFromTheLatestRunIsUnchangedEvenWithNoRecordedModel() {
        val runs = Runs(mapOf(A to 44, B to 10) to null)
        assertEquals(SavedChange.Points(0), state(runs, saved(44, afterRun = 0)).saved.single().change)
    }

    @Test
    fun aFamilyMissingFromTheLatestRunKeepsItsSavedScore() {
        val family = state(Runs(null to "m"), saved(30, afterRun = 0)).saved.single()
        assertEquals(30, family.score)
        assertFalse(family.onLatestRun)
        assertEquals(SavedChange.None, family.change)
        assertFalse(family.comparable)
    }

    @Test
    fun theTimelineTellsEachRunsStory() {
        val runs = state(
            Runs(
                mapOf(A to 20, B to 38) to "m1", mapOf(A to 41, B to 35) to "m1",
                mapOf(A to 44, B to 31) to "m1", mapOf(A to 60, B to 31) to "m2"
            )
        ).runs
        assertEquals(
            listOf(RunStory.DifferentModel, RunStory.SameTop(41), RunStory.NewTop(B), RunStory.First),
            runs.map { it.story }
        )
        assertEquals(listOf(null, 3, 21, null), runs.map { it.movement })
        assertNull(runs.last().movement)
    }
}
