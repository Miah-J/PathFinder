package ke.ac.strathmore.pathfinder

import android.app.Application
import android.database.sqlite.SQLiteException
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ke.ac.strathmore.pathfinder.data.AppDatabase
import ke.ac.strathmore.pathfinder.data.FeedbackEntity
import ke.ac.strathmore.pathfinder.data.MatchRunner
import ke.ac.strathmore.pathfinder.data.OpenRow
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.ProfileState
import ke.ac.strathmore.pathfinder.data.RecommendResult
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.Repository
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.data.StudyPrefs
import ke.ac.strathmore.pathfinder.data.SyncWorker
import ke.ac.strathmore.pathfinder.data.WarmUpGate
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import ke.ac.strathmore.pathfinder.data.minStepMsFor
import ke.ac.strathmore.pathfinder.ui.LOADING_GRACE_MS
import ke.ac.strathmore.pathfinder.ui.isOnline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Shared by every screen (activityViewModels), so the profile survives moving between steps. */
class AppViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {

    val repo = Repository(app)

    private val profileState = ProfileState(handle)
    /** The answers being edited on About and Skills (kept through process death). */
    val draft: StateFlow<Profile> = profileState.draft
    /** The answers behind the results on screen; null before the first run. */
    val runProfile: StateFlow<Profile?> = profileState.runProfile
    /** True when the answers differ from the ones behind the results on screen. */
    val draftChanged: StateFlow<Boolean> = profileState.draftChanged
    /** About can move on once education and years both have an answer. */
    val canContinue: Boolean get() = profileState.canContinue
    /** What the Matches subtitle says about the run on screen. */
    fun header() = profileState.header()

    private val _skills = MutableStateFlow(draft.value.skills)
    /** The draft's skills in pick order, for screens that only read them. Changes go through [setSkill]. */
    val skills: StateFlow<Set<String>> = _skills.asStateFlow()

    val results = MutableStateFlow<List<Recommendation>>(emptyList())

    sealed interface MatchState {
        data object Idle : MatchState
        data class Running(val step: Int) : MatchState
        data object Done : MatchState
        /** [modelDamaged]: the on-device model could not be loaded (play flavour), so the error says so. */
        data class Failed(val message: String, val modelDamaged: Boolean = false) : MatchState
    }

    val matchState = MutableStateFlow<MatchState>(MatchState.Idle)
    /**
     * True from the start of a run until Matches begins drawing its results, so the route draws itself once per run
     * and coming back to Matches later shows it straight away.
     */
    var revealDue = false
    /**
     * True from the start of a run until Matches has signalled that it failed, so the error buzzes once per failure
     * and not again when the screen is rebuilt (a rotation).
     */
    var rejectDue = false
    /**
     * Whether the phone had a connection when the last run failed. The error copy explains that attempt
     * ([ke.ac.strathmore.pathfinder.ui.failureCopy]), so it is fixed when the run fails instead of following the
     * connection afterwards.
     */
    var failedOnline = false
        private set
    /** Whether the last run failed because the on-device model could not be loaded (play flavour only). */
    var failedModelDamaged = false
        private set
    private var matchJob: Job? = null
    /**
     * False for the first [ke.ac.strathmore.pathfinder.ui.LOADING_GRACE_MS] of a run on the phone, so Matches shows
     * its loading state only for a run that is slow. Always true for a remote run.
     */
    val loadingGraceOver = MutableStateFlow(true)
    private var graceJob: Job? = null
    private val runner = MatchRunner(
        recommend = { repo.recommend(it) },
        save = { profile, result -> saveRun(profile, result) },
        online = { getApplication<Application>().isOnline() },
        // On the phone a match takes milliseconds: its steps are not held on screen (data/Matcher.kt).
        minStepMs = minStepMsFor(matchingIsLocal),
        now = SystemClock::elapsedRealtime
    )
    private val warmUpGate = WarmUpGate(now = SystemClock::elapsedRealtime)
    private var lastRunId: Long? = null
    private var lastRunUuid: String? = null
    /** The model that scored the results on screen (the latest run), or null when the run did not record one. */
    var resultsModelVersion: String? = null
        private set

    val runs: StateFlow<List<RunEntity>> =
        repo.dao.runs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val saved: StateFlow<List<SavedFamilyEntity>> =
        repo.dao.saved().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** null until the database has been checked; true when an earlier run exists on this phone. */
    val hasEarlierRun = MutableStateFlow<Boolean?>(null)

    private val openRow = OpenRow(handle)

    /** The family row open on Matches; see [OpenRow]. */
    val expandedFamily: StateFlow<String?> = openRow.family

    fun setExpandedFamily(label: String?) = openRow.set(label)

    private val studyPrefs = StudyPrefs(app)
    /** False in builds made without a study key: the study section is hidden and nothing is ever synced. */
    val studyAvailable = StudyFeature.available
    private val _studyCode = MutableStateFlow(studyPrefs.participantCode)
    /** The study code this student joined with, or null when they are not taking part. */
    val studyCode: StateFlow<String?> = _studyCode.asStateFlow()

    init {
        // App start: send anything a participant saved while offline or before the app was closed.
        SyncWorker.enqueue(app)
        viewModelScope.launch {
            val last = repo.dao.latestRun()
            if (last != null) {
                // The run's model version and answers are in place before its results are published.
                rememberRun(last)
                // Skills the current catalog no longer offers are dropped here, so they are never sent or shown.
                profileState.restoreRun(repo.decodeProfile(last.profileJson))
                _skills.value = draft.value.skills
                results.value = repo.decodeResults(last.resultsJson)
            }
            hasEarlierRun.value = last != null
        }
    }

    /** Feedback given from now on belongs to this run. */
    private fun rememberRun(run: RunEntity) {
        lastRunId = run.id
        lastRunUuid = run.uuid
        resultsModelVersion = run.modelVersion
    }

    fun setEducation(id: String?) = profileState.setEducation(id)

    fun setYears(years: Int?) = profileState.setYears(years)

    fun setSkill(name: String, picked: Boolean) {
        profileState.setSkill(name, picked)
        _skills.value = draft.value.skills
    }

    /** What the student wants to work with (the Interests step); empty when skipped. Read only by the wants model. */
    fun setWants(wants: Set<String>) = profileState.setWants(wants)

    /**
     * Matches the current answers. The steps report real progress; see [MatchRunner]. A run still in progress is
     * stopped first, unless it has started saving: then it finishes and this one starts after it.
     */
    fun runMatching() {
        val previous = matchJob
        val profile = draft.value
        revealDue = true
        rejectDue = true
        graceJob?.cancel()
        if (matchingIsLocal) {
            // Set before the run starts, so the screen never sees the new run with the last run's grace.
            loadingGraceOver.value = false
            graceJob = viewModelScope.launch {
                delay(LOADING_GRACE_MS)
                loadingGraceOver.value = true
            }
        }
        matchJob = viewModelScope.launch {
            runner.replace(previous)
            runner.run(profile).collect {
                if (it is MatchState.Failed) {
                    failedOnline = getApplication<Application>().isOnline()
                    failedModelDamaged = it.modelDamaged
                }
                matchState.value = it
            }
        }
    }

    /**
     * Wakes the model API in the background so the next match reuses an open connection ([WarmUpGate]). Screens that
     * lead to a match call it as they open. It sends nothing about the student, never shows an error, and does nothing
     * offline or when one ran in the last few minutes.
     */
    fun warmUp() {
        if (matchingIsLocal) return // matches are worked out on the phone: there is no server to wake
        if (!warmUpGate.tryStart(getApplication<Application>().isOnline())) return
        viewModelScope.launch {
            try {
                repo.warmUp()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                warmUpGate.failed() // the next screen may try again
            }
        }
    }

    /** Stores a finished run and makes it the one on screen. Called by [runner] before it reports Done. */
    private suspend fun saveRun(profile: Profile, result: RecommendResult): RunEntity {
        val run = repo.saveRun(profile, result, studyPrefs.participantCode)
        // Only after the save: the results, their model version and their answers change together.
        rememberRun(run)
        profileState.recordRun(profile)
        _skills.value = draft.value.skills
        openRow.closeForNewRun()
        results.value = result.recommendations
        SyncWorker.enqueue(getApplication())
        return run
    }

    /**
     * Stops the run in progress and returns true. A run that has started saving is kept instead: this returns false
     * and the run still ends with Done, so the screen can wait for it rather than claim it was cancelled.
     */
    fun cancelMatching(): Boolean {
        if (!runner.cancel(matchJob)) return false
        matchState.value = MatchState.Idle
        return true
    }

    fun resetMatchState() {
        if (matchState.value !is MatchState.Running) matchState.value = MatchState.Idle
    }

    fun scoreFor(label: String): Int? =
        results.value.firstOrNull { it.label == label }?.score
            ?: saved.value.firstOrNull { it.label == label }?.score

    fun reasonsFor(label: String): List<String> =
        results.value.firstOrNull { it.label == label }?.reasons.orEmpty()

    fun isSaved(label: String) = saved.value.any { it.label == label }

    fun toggleSave(label: String) {
        viewModelScope.launch {
            if (isSaved(label)) repo.dao.unsave(label)
            else repo.dao.save(SavedFamilyEntity(label, scoreFor(label) ?: 0, System.currentTimeMillis()))
        }
    }

    fun unsave(label: String) {
        viewModelScope.launch { repo.dao.unsave(label) }
    }

    /** Undo for a removal: puts the family back with the score and date it was first saved with. */
    fun restoreSaved(family: SavedFamilyEntity) {
        viewModelScope.launch { repo.dao.save(family) }
    }

    fun recordFeedback(label: String, fits: Boolean, reason: String?, onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repo.dao.insertFeedback(
                FeedbackEntity(
                    uuid = UUID.randomUUID().toString(),
                    runId = lastRunId,
                    runUuid = lastRunUuid,
                    label = label,
                    fits = fits,
                    reason = reason,
                    createdAt = System.currentTimeMillis(),
                    participantCode = studyPrefs.participantCode
                )
            )
            SyncWorker.enqueue(getApplication())
            onSaved(id)
        }
    }

    fun deleteFeedback(id: Long) {
        viewModelScope.launch {
            repo.dao.softDeleteFeedback(id, System.currentTimeMillis())
            SyncWorker.enqueue(getApplication())
        }
    }

    /** Where "Delete everything" is; the Privacy screen follows it and calls [deletionSeen] once it has acted. */
    enum class Deletion { NONE, RUNNING, DONE, FAILED }

    private val _deletion = MutableStateFlow(Deletion.NONE)
    val deletion: StateFlow<Deletion> = _deletion.asStateFlow()

    /**
     * Deletes everything PathFinder keeps on this phone and forgets it in memory, so the app is as it was when first
     * installed. A match in progress is stopped first, or finishes saving and is then deleted with the rest. If the
     * phone cannot do it (no space left, say) nothing on screen changes and the user can try again.
     */
    fun deleteEverything() {
        if (_deletion.value == Deletion.RUNNING) return
        _deletion.value = Deletion.RUNNING
        viewModelScope.launch {
            runner.replace(matchJob)
            graceJob?.cancel()
            SyncWorker.cancel(getApplication())
            _deletion.value = try {
                withContext(Dispatchers.IO) {
                    AppDatabase.get(getApplication()).eraseEverything()
                    studyPrefs.clear()
                }
                forgetEverything()
                Deletion.DONE
            } catch (e: SQLiteException) {
                Log.w(TAG, "Delete everything failed", e)
                Deletion.FAILED
            }
        }
    }

    fun deletionSeen() {
        _deletion.value = Deletion.NONE
    }

    /** Back to the state of a first start: no answers, no run, no results, every row closed. */
    private fun forgetEverything() {
        profileState.clear()
        openRow.set(null)
        _skills.value = draft.value.skills
        results.value = emptyList()
        matchState.value = MatchState.Idle
        lastRunId = null
        lastRunUuid = null
        resultsModelVersion = null
        revealDue = false
        rejectDue = false
        failedOnline = false
        failedModelDamaged = false
        loadingGraceOver.value = true
        _studyCode.value = null
        hasEarlierRun.value = false
    }

    /**
     * Joins the Phase 2 study under [code] (already checked with [StudyPrefs.parseCode]). Only runs and answers
     * created from now on are shared; earlier ones stay on this phone.
     */
    fun joinStudy(code: String) {
        studyPrefs.participantCode = code
        _studyCode.value = code
        SyncWorker.enqueue(getApplication())
    }

    /** Stops sharing: nothing more is sent, and new runs and answers stay on this phone. */
    fun stopSharing() {
        studyPrefs.participantCode = null
        _studyCode.value = null
        SyncWorker.cancel(getApplication())
    }

    private companion object {
        const val TAG = "AppViewModel"
    }
}
