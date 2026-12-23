package ke.ac.strathmore.pathfinder.data

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class) // virtual time: testScheduler, advanceTimeBy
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
        save: suspend (Profile, RecommendResult) -> RunEntity = { _, _ -> savedRun },
        online: () -> Boolean = { true }
    ) = MatchRunner(
        recommend, save, online = online, minStepMs = 400, retryDelayMs = 2_000, now = { testScheduler.currentTime }
    )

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
        // Nothing is stored for a failed run, and the profile that was sent (twice: one quiet retry) is the one the
        // user entered.
        assertFalse(saved)
        assertEquals(listOf(profile, profile), sent)
    }

    @Test
    fun savedRunIsHandedTheProfileAndResult() = runTest {
        var savedWith: Pair<Profile, RecommendResult>? = null
        timeline(runner(recommend = { result }, save = { p, r -> savedWith = p to r; savedRun }))

        assertEquals(profile to result, savedWith)
    }

    @Test
    fun cancelDuringRecommendStopsWithoutFailedOrSave() = runTest {
        var saved = false
        val runner = runner(recommend = { delay(1_000); result }, save = { _, _ -> saved = true; savedRun })
        val seen = mutableListOf<MatchState>()
        val job = launch { runner.run(profile).collect { seen += it } }

        advanceTimeBy(600) // Running(1) began at 400; the API call is still waiting
        assertTrue(runner.cancel(job))
        advanceUntilIdle()

        // A cancel is not a failure: no error state, nothing stored.
        assertEquals(listOf(MatchState.Running(0), MatchState.Running(1)), seen)
        assertFalse(saved)
        assertTrue(job.isCancelled)
    }

    @Test
    fun cancelAfterSaveIsRefusedAndRunEndsWithDone() = runTest {
        var saves = 0
        val runner = runner(recommend = { result }, save = { _, _ -> saves++; savedRun })
        val seen = mutableListOf<MatchState>()
        val job = launch { runner.run(profile).collect { seen += it } }

        advanceTimeBy(900) // Running(2) and the save happened at 800; its 400 ms hold is still on screen
        assertEquals(MatchState.Running(2), seen.last())
        assertEquals(1, saves)
        assertFalse(runner.cancel(job))
        advanceUntilIdle()

        // The stored run is the one shown: the flow still finishes, and the next run starts uncommitted.
        assertEquals(MatchState.Done, seen.last())
        assertFalse(job.isCancelled)
        assertFalse(runner.committed)
    }

    @Test
    fun cancelDuringASlowSaveIsRefusedAndTheSaveFinishes() = runTest {
        var saves = 0
        val runner = runner(recommend = { result }, save = { _, _ -> delay(1_000); saves++; savedRun })
        val seen = mutableListOf<MatchState>()
        val job = launch { runner.run(profile).collect { seen += it } }

        advanceTimeBy(900) // the save began at 800 and is still suspended
        assertEquals(MatchState.Running(2), seen.last())
        assertEquals(0, saves)
        assertFalse(runner.cancel(job))
        advanceUntilIdle()

        assertEquals(1, saves)
        assertEquals(MatchState.Done, seen.last())
        assertFalse(job.isCancelled)
    }

    @Test
    fun newRunStopsARunThatHasNotStartedSaving() = runTest {
        val runner = runner(recommend = { delay(1_000); result })
        val first = launch { runner.run(profile).collect {} }
        advanceTimeBy(600) // still waiting for the model

        val seen = mutableListOf<MatchState>()
        launch {
            runner.replace(first)
            runner.run(profile).collect { seen += it }
        }
        advanceUntilIdle()

        assertTrue(first.isCancelled)
        assertEquals(MatchState.Done, seen.last())
    }

    @Test
    fun newRunWaitsForASaveInProgress() = runTest {
        val runner = runner(recommend = { result }, save = { _, _ -> delay(1_000); savedRun })
        val firstSeen = mutableListOf<Pair<MatchState, Long>>()
        val first = launch { runner.run(profile).collect { firstSeen += it to testScheduler.currentTime } }
        advanceTimeBy(900) // the first run is saving

        val secondSeen = mutableListOf<Pair<MatchState, Long>>()
        launch {
            runner.replace(first)
            runner.run(profile).collect { secondSeen += it to testScheduler.currentTime }
        }
        advanceUntilIdle()

        // The first run is kept and ends with Done before the second one starts.
        assertFalse(first.isCancelled)
        assertEquals(MatchState.Done, firstSeen.last().first)
        assertTrue(secondSeen.first().second >= firstSeen.last().second)
        assertEquals(MatchState.Done, secondSeen.last().first)
    }

    // ---- One quiet retry ----

    private fun httpError(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))

    @Test
    fun connectionTroubleAndServerErrorsAreWorthOneMoreTry() {
        assertTrue(retriable(UnknownHostException("Unable to resolve host")))
        assertTrue(retriable(ConnectException("Connection refused")))
        assertTrue(retriable(SocketTimeoutException("timeout")))
        assertTrue(retriable(IOException("unexpected end of stream")))
        assertTrue(retriable(httpError(502)))
        assertTrue(retriable(httpError(503)))
    }

    @Test
    fun aRejectedRequestOrABugIsNotRetried() {
        // A 4xx answer would come back the same, and a programming error is not the network's fault.
        assertFalse(retriable(httpError(400)))
        assertFalse(retriable(httpError(422)))
        // toRequest's requireNotNull throws this when the years are missing.
        assertFalse(retriable(IllegalArgumentException("years not chosen")))
    }

    @Test
    fun aDroppedFirstTryIsRetriedQuietly() = runTest {
        var tries = 0
        val (seen, _) = timeline(runner(recommend = {
            tries++
            if (tries == 1) throw UnknownHostException("Unable to resolve host") else result
        }))

        assertEquals(2, tries)
        // No error state in between: the card stays on "Comparing with developers" through the retry.
        assertEquals(
            listOf(MatchState.Running(0), MatchState.Running(1), MatchState.Running(2), MatchState.Done),
            seen.map { it.first }
        )
        assertEquals(2_000L, seen.timeOf(MatchState.Running(2)) - seen.timeOf(MatchState.Running(1)))
    }

    @Test
    fun aFailureWhileOfflineIsNotRetried() = runTest {
        var tries = 0
        val (seen, _) = timeline(
            runner(recommend = { tries++; throw UnknownHostException("Unable to resolve host") }, online = { false })
        )

        assertEquals(1, tries)
        val failed = seen.last().first
        assertTrue(failed is MatchState.Failed)
        // No 2 s wait for a retry that cannot work: the error follows the failed try at once.
        assertEquals(0L, seen.timeOf(failed) - seen.timeOf(MatchState.Running(1)))
    }

    @Test
    fun aDamagedModelFailsAtOnceWithoutARetryAndSaysSo() = runTest {
        var tries = 0
        val (seen, _) = timeline(
            runner(recommend = { tries++; throw ModelUnavailableException("model.pfm is damaged", null) }, online = { true })
        )

        assertEquals(1, tries)
        val failed = seen.last().first
        assertTrue(failed is MatchState.Failed && failed.modelDamaged)
        assertEquals(0L, seen.timeOf(failed) - seen.timeOf(MatchState.Running(1)))
    }

    @Test
    fun anyOtherFailureIsNotReportedAsADamagedModel() = runTest {
        val (seen, _) = timeline(runner(recommend = { throw httpError(422) }))
        val failed = seen.last().first
        assertTrue(failed is MatchState.Failed && !failed.modelDamaged)
    }

    @Test
    fun withoutAHoldEveryStepFollowsTheRealWorkAtOnce() = runTest {
        val noHold = MatchRunner(
            recommend = { result }, save = { _, _ -> savedRun }, online = { true },
            minStepMs = minStepMsFor(local = true), retryDelayMs = 2_000, now = { testScheduler.currentTime }
        )
        val (seen, end) = timeline(noHold)
        assertEquals(MatchState.Done, seen.last().first)
        assertEquals(0L, end)
    }

    @Test
    fun aRejectedRequestFailsAtOnce() = runTest {
        var tries = 0
        val (seen, _) = timeline(runner(recommend = { tries++; throw httpError(422) }))

        assertEquals(1, tries)
        assertTrue(seen.last().first is MatchState.Failed)
    }

    @Test
    fun aServerErrorIsRetriedOnce() = runTest {
        var tries = 0
        val (seen, _) = timeline(runner(recommend = { tries++; if (tries == 1) throw httpError(503) else result }))

        assertEquals(2, tries)
        assertEquals(MatchState.Done, seen.last().first)
    }

    @Test
    fun cancelDuringTheRetryStopsWithoutFailedOrSave() = runTest {
        var saved = false
        var tries = 0
        val runner = runner(
            recommend = { tries++; throw ConnectException("Connection refused") },
            save = { _, _ -> saved = true; savedRun }
        )
        val seen = mutableListOf<MatchState>()
        val job = launch { runner.run(profile).collect { seen += it } }

        advanceTimeBy(1_400) // the first try failed at 400; the retry waits until 2,400
        assertTrue(runner.cancel(job))
        advanceUntilIdle()

        assertEquals(1, tries)
        assertEquals(listOf(MatchState.Running(0), MatchState.Running(1)), seen)
        assertFalse(saved)
        assertTrue(job.isCancelled)
    }
}
