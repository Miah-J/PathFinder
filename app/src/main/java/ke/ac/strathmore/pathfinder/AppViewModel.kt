package ke.ac.strathmore.pathfinder

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ke.ac.strathmore.pathfinder.data.FeedbackEntity
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Recommendation
import ke.ac.strathmore.pathfinder.data.Repository
import ke.ac.strathmore.pathfinder.data.RunEntity
import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity
import ke.ac.strathmore.pathfinder.data.StudyPrefs
import ke.ac.strathmore.pathfinder.data.SyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** Shared by every screen (activityViewModels), so the profile survives moving between steps. */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    val repo = Repository(app)

    val educationId = MutableStateFlow<String?>(null)
    val years = MutableStateFlow(1)
    val skills = MutableStateFlow<Set<String>>(emptySet())
    val results = MutableStateFlow<List<Recommendation>>(emptyList())

    sealed interface MatchState {
        data object Idle : MatchState
        data class Running(val step: Int) : MatchState
        data object Done : MatchState
        data class Failed(val message: String) : MatchState
    }

    val matchState = MutableStateFlow<MatchState>(MatchState.Idle)
    private var matchJob: Job? = null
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

    private val studyPrefs = StudyPrefs(app)
    /** False in builds made without a study key: the study section is hidden and nothing is ever synced. */
    val studyAvailable = BuildConfig.STUDY_API_KEY.isNotEmpty()
    private val _studyCode = MutableStateFlow(studyPrefs.participantCode)
    /** The study code this student joined with, or null when they are not taking part. */
    val studyCode: StateFlow<String?> = _studyCode.asStateFlow()

    init {
        // App start: send anything a participant saved while offline or before the app was closed.
        SyncWorker.enqueue(app)
        viewModelScope.launch {
            val last = repo.dao.latestRun()
            if (last != null) {
                results.value = repo.decodeResults(last.resultsJson)
                // Skills the current catalog no longer offers are dropped here, so they are never sent or shown.
                val p = repo.decodeProfile(last.profileJson)
                educationId.value = p.educationId
                years.value = p.years
                skills.value = p.skills
                rememberRun(last)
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

    fun profile() = Profile(educationId.value, years.value, skills.value)

    fun setSkill(name: String, picked: Boolean) {
        skills.value = if (picked) skills.value + name else skills.value - name
    }

    fun runMatching() {
        matchJob?.cancel()
        matchJob = viewModelScope.launch {
            try {
                matchState.value = MatchState.Running(0)
                delay(600)
                matchState.value = MatchState.Running(1)
                val result = repo.recommend(profile())
                matchState.value = MatchState.Running(2)
                delay(500)
                results.value = result.recommendations
                rememberRun(repo.saveRun(profile(), result, studyPrefs.participantCode))
                SyncWorker.enqueue(getApplication())
                matchState.value = MatchState.Done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                matchState.value = MatchState.Failed(e.message ?: "Unknown error")
            }
        }
    }

    fun cancelMatching() {
        matchJob?.cancel()
        matchState.value = MatchState.Idle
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
}
