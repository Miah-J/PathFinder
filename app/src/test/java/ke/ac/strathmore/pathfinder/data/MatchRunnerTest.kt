package ke.ac.strathmore.pathfinder.data

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.IOException

class MatchRunnerTest {

    private val profile = Profile("bach", 3, linkedSetOf("Python", "SQL", "Django"))
    private val result = RecommendResult("v1", listOf(Recommendation("Data/AI", 64), Recommendation("Web Developer", 21)))
    private val savedRun = RunEntity(
        id = 1, uuid = "u", createdAt = 0, skillCount = 3, topLabel = "Data/AI", topScore = 64,
        resultsJson = "[]", profileJson = "{}"
    )

    /** Every state the runner emits, with the virtual time it arrived, and the time the flow finished. */
    private suspend fun TestScope.timeline(runner: MatchRunner): Pair<List<Pair<MatchState, Long>>, Long> {
        val seen = mutableListOf<Pair<MatchState, Long>>()
        runner.run(profile).collect { seen += it to testScheduler.currentTime }
        return seen to testScheduler.currentTime
    }

    private fun TestScope.runner(
        recommend: suspend (Profile) -> RecommendResult,
        save: suspend (Profile, RecommendResult) -> RunEntity = { _, _ -> savedRun }
    ) = MatchRunner(recommend, save, minStepMs = 400, now = { testScheduler.currentTime })

    private fun List<Pair<MatchState, Long>>.timeOf(state: MatchState) = first { it.first == state }.second

    @Test
    fun emitsStepsInOrderWithRealWork() = runTest {
        val (seen, _) = timeline(runner(recommend = { delay(1_000); result }))

        assertEquals(
            listOf(MatchState.Running(0), MatchState.Running(1), MatchState.Running(2), MatchState.Done),
            seen.map { it.first }
        )
        // The API call takes 1,000 ms, so "Comparing with developers" shows for exactly that long, not 1,400.
        assertEquals(1_000L, seen.timeOf(MatchState.Running(2)) - seen.timeOf(MatchState.Running(1)))
    }

    @Test
    fun fastStepsHeldToMinimum() = runTest {
        val (seen, _) = timeline(runner(recommend = { result }))

        assertEquals(400L, seen.timeOf(MatchState.Running(1)) - seen.timeOf(MatchState.Running(0)))
        assertEquals(400L, seen.timeOf(MatchState.Running(2)) - seen.timeOf(MatchState.Running(1)))
        assertEquals(400L, seen.timeOf(MatchState.Done) - seen.timeOf(MatchState.Running(2)))
    }

    @Test
    fun noWaitAfterDone() = runTest {
        val (seen, finishedAt) = timeline(runner(recommend = { delay(700); result }))

        assertEquals(MatchState.Done, seen.last().first)
        assertEquals(seen.timeOf(MatchState.Done), finishedAt)
    }

    @Test
    fun failureEmitsFailedAndKeepsProfile() = runTest {
        var saved = false
        val sent = mutableListOf<Profile>()
        val (seen, _) = timeline(
            runner(
                recommend = { sent += it; throw IOException("No connection") },
                save = { _, _ -> saved = true; savedRun }
            )
        )

        assertEquals(
            listOf(MatchState.Running(0), MatchState.Running(1), MatchState.Failed("No connection")),
            seen.map { it.first }
        )
        // Nothing is stored for a failed run, and the profile that was sent is the one the user entered.
        assertFalse(saved)
        assertEquals(listOf(profile), sent)
    }

    @Test
    fun savedRunIsHandedTheProfileAndResult() = runTest {
        var savedWith: Pair<Profile, RecommendResult>? = null
        timeline(runner(recommend = { result }, save = { p, r -> savedWith = p to r; savedRun }))

        assertEquals(profile to result, savedWith)
    }
}
