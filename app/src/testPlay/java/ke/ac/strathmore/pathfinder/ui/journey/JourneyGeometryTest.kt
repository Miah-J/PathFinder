package ke.ac.strathmore.pathfinder.ui.journey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val A = "Data/AI"
private const val B = "Web Developer"

class JourneyGeometryTest {

    private fun history(vararg scores: Pair<Int, String>) =
        Runs(scores.map { (score, model) -> mapOf(A to score, B to 1) to model }).history()

    @Test
    fun theAxisEndsAtTheNextStep() {
        assertEquals(40, axisTop(history(12 to "m")))
        assertEquals(40, axisTop(history(40 to "m")))
        assertEquals(60, axisTop(history(41 to "m")))
        assertEquals(100, axisTop(history(100 to "m")))
    }

    @Test
    fun runsAreEvenlySpacedAndATapPicksTheNearest() {
        val scale = ChartScale(runs = 3, axisTop = 60, left = 10f, top = 0f, right = 210f, bottom = 120f)
        assertEquals(110f, scale.x(1f), 0f)
        assertEquals(60f, scale.y(30f), 0f)
        assertEquals(0, scale.runAt(-40f))
        assertEquals(0, scale.runAt(59f))
        assertEquals(1, scale.runAt(61f))
        assertEquals(2, scale.runAt(500f))
    }

    @Test
    fun aSingleRunSitsInTheMiddle() {
        val scale = ChartScale(runs = 1, axisTop = 60, left = 10f, top = 0f, right = 210f, bottom = 120f)
        assertEquals(110f, scale.x(0f), 0f)
        assertEquals(0, scale.runAt(200f))
    }

    @Test
    fun aLineIsDrawnPartOfTheWay() {
        val history = history(10 to "m", 20 to "m", 40 to "m")
        assertEquals(listOf(LinePiece(listOf(0f to 10f, 1f to 20f, 1.5f to 30f))), history.linePieces(A, 1.5f))
        assertEquals(1.5f to 30f, history.stopAt(A, 1.5f))
        assertEquals(listOf(LinePiece(listOf(0f to 10f, 1f to 20f, 2f to 40f))), history.linePieces(A, 2f))
    }

    @Test
    fun aLineBreaksWhereTheModelChanges() {
        val history = history(10 to "m1", 20 to "m1", 40 to "m2")
        assertEquals(
            listOf(LinePiece(listOf(0f to 10f, 1f to 20f)), LinePiece(listOf(2f to 40f))), history.linePieces(A, 2f)
        )
        // The stop waits at the end of its line, then appears on the other side.
        assertEquals(1f to 20f, history.stopAt(A, 1.7f))
        assertEquals(2f to 40f, history.stopAt(A, 2f))
    }

    @Test
    fun aFamilyThatIsNotThereYetHasNoStop() {
        val history = Runs(mapOf(B to 5) to "m", mapOf(A to 9, B to 5) to "m").history()
        assertNull(history.stopAt(A, 0.5f))
        assertEquals(1f to 9f, history.stopAt(A, 1f))
        assertEquals(listOf(A, B), history.families)
    }

    @Test
    fun theRunReachedCountsOnlyWholeSteps() {
        val history = history(10 to "m", 20 to "m", 40 to "m")
        assertEquals(0, history.runReached(0.9f))
        assertEquals(1, history.runReached(0.9999f))
        assertEquals(2, history.runReached(2f))
    }
}
