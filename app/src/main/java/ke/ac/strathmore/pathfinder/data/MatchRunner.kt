package ke.ac.strathmore.pathfinder.data

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.withContext

/**
 * Runs one match and reports its three steps as they really happen:
 * 0 reading the profile, 1 waiting for the model, 2 saving the run. A step that finishes faster than [minStepMs] is
 * held on screen that long so the user can read it; a slow step is never padded. Nothing waits after [MatchState.Done].
 * Any failure (offline, timeout, server error) ends the flow with [MatchState.Failed]; nothing is saved then.
 * Once the save starts the run is kept: [cancel] refuses to stop it, and it still ends with [MatchState.Done].
 */
class MatchRunner(
    private val recommend: suspend (Profile) -> RecommendResult,
    private val save: suspend (Profile, RecommendResult) -> RunEntity,
    private val minStepMs: Long = 400,
    private val now: () -> Long
) {

    /** True from the moment the current run starts saving until its flow ends. */
    var committed = false
        private set

    fun run(profile: Profile): Flow<MatchState> = flow {
        emit(MatchState.Running(0))
        holdSince(now())

        emit(MatchState.Running(1))
        var started = now()
        val result = recommend(profile)
        holdSince(started)

        emit(MatchState.Running(2))
        started = now()
        committed = true
        // Finishes even if the collector is cancelled meanwhile, so a stored run is always the one shown.
        withContext(NonCancellable) { save(profile, result) }
        holdSince(started)

        emit(MatchState.Done)
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(MatchState.Failed(e.message ?: "Unknown error"))
    }.onCompletion { committed = false }

    /** Cancels [job], the one collecting [run], unless the run has started saving. Returns false when it refused. */
    fun cancel(job: Job?): Boolean {
        if (committed) return false
        job?.cancel()
        return true
    }

    /**
     * Makes way for a new run: stops [previous] through [cancel], or, if it has started saving, lets it finish, and
     * returns once it has ended. So two runs never overlap and a run being stored is never cut off.
     */
    suspend fun replace(previous: Job?) {
        cancel(previous)
        previous?.join()
    }

    /** Keeps the current step on screen until [minStepMs] has passed since [start]. */
    private suspend fun holdSince(start: Long) {
        val left = minStepMs - (now() - start)
        if (left > 0) delay(left)
    }
}
