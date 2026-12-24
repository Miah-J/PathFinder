package ke.ac.strathmore.pathfinder.ui.journey

import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.RunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val A = "Data/AI"
private const val B = "Web Developer"

/** Runs for the Journey tests: newest first, as Room gives them. Results are kept beside the entities. */
internal class Runs(oldestFirst: List<Pair<Map<String, Int>?, String?>>) {
    constructor(vararg oldestFirst: Pair<Map<String, Int>?, String?>) : this(oldestFirst.toList())

    private val results = mutableMapOf<String, List<Recommendation>?>()
    val newestFirst: List<RunEntity> = oldestFirst.mapIndexed { i, (scores, model) ->
        val best = scores?.maxByOrNull { it.value }
        results["run$i"] = scores?.entries?.sortedByDescending { it.value }?.map { Recommendation(it.key, it.value) }
        RunEntity(
            uuid = "run$i", createdAt = i * DAY, skillCount = 4, topLabel = best?.key ?: A, topScore = best?.value ?: 0,
            resultsJson = "", profileJson = "", modelVersion = model
        )
    }.reversed()

    fun read(run: RunEntity): List<Recommendation>? = results[run.uuid]
    fun history() = JourneyHistory.of(newestFirst, ::read)

    companion object {
        const val DAY = 86_400_000L
    }
}

internal fun run(a: Int, b: Int, model: String? = "m1") = mapOf(A to a, B to b) to model

class JourneyHistoryTest {

    @Test
    fun runsAreOldestFirstAndCappedAtTwelve() {
        val history = Runs(List(15) { run(30 + it, 10) }).history()
        assertEquals(CHART_RUNS, history.runs.size)
        assertEquals("run3", history.runs.first().uuid)
        assertEquals("run14", history.runs.last().uuid)
        assertTrue(history.older)
        assertFalse(Runs(List(12) { run(30, 10) }).history().older)
    }

    @Test
    fun unreadableRunsAreLeftOutAndCounted() {
        val history = Runs(run(30, 10), null to "m1", emptyMap<String, Int>() to "m1", run(35, 10)).history()
        assertEquals(listOf("run0", "run3"), history.runs.map { it.uuid })
        assertEquals(2, history.unreadable)
    }

    @Test
    fun aRunThatThrowsWhileBeingReadIsUnreadable() {
        val runs = Runs(run(30, 10), run(35, 10))
        val history = JourneyHistory.of(runs.newestFirst) { check(it.uuid != "run0"); runs.read(it) }
        assertEquals(1, history.runs.size)
        assertEquals(1, history.unreadable)
    }

    @Test
    fun stretchesEndWhereTheModelChanges() {
        val history = Runs(run(1, 0, "m1"), run(2, 0, "m1"), run(3, 0, "m2"), run(4, 0, "m1")).history()
        assertEquals(listOf(0..1, 2..2, 3..3), history.stretches)
        assertTrue(history.modelChanged)
    }

    @Test
    fun aRunWithNoRecordedModelIsNeverCompared() {
        assertEquals(listOf(0..0, 1..1), Runs(run(1, 0, null), run(2, 0, null)).history().stretches)
        assertFalse(sameModel("", ""))
    }
}
