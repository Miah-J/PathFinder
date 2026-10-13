package ke.ac.strathmore.pathfinder.data

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow

/**
 * Runs one match and reports its three steps as they really happen:
 * 0 reading the profile, 1 waiting for the model, 2 saving the run. A step that finishes faster than [minStepMs] is
 * held on screen that long so the user can read it; a slow step is never padded. Nothing waits after [MatchState.Done].
 * Any failure (offline, timeout, server error) ends the flow with [MatchState.Failed]; nothing is saved then.
 */
class MatchRunner(
    private val recommend: suspend (Profile) -> RecommendResult,
    private val save: suspend (Profile, RecommendResult) -> RunEntity,
    private val minStepMs: Long = 400,
    private val now: () -> Long
) {

    fun run(profile: Profile): Flow<MatchState> = flow {
        emit(MatchState.Running(0))
        holdSince(now())

        emit(MatchState.Running(1))
        var started = now()
        val result = recommend(profile)
        holdSince(started)

        emit(MatchState.Running(2))
        started = now()
        save(profile, result)
        holdSince(started)

        emit(MatchState.Done)
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(MatchState.Failed(e.message ?: "Unknown error"))
    }

    /** Keeps the current step on screen until [minStepMs] has passed since [start]. */
    private suspend fun holdSince(start: Long) {
        val left = minStepMs - (now() - start)
        if (left > 0) delay(left)
    }
}
