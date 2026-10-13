package ke.ac.strathmore.pathfinder.data

import com.google.gson.Gson
import com.google.gson.JsonParseException
import java.io.IOException

/**
 * Sends a study participant's runs and "does this match feel right?" answers to POST /study/sync. Only rows stamped
 * with the participant's code are sent, and a row is stamped only if it was created after the student joined.
 * Everyone else's data never leaves the phone.
 */
class StudySync(private val dao: PathFinderDao, private val api: StudyApi, private val key: String) {

    /** The server refused the request as invalid (HTTP [status]). That is an app bug: the same rows would fail again. */
    class Rejected(val status: Int) : Exception("Study sync rejected with HTTP $status")

    private val gson = Gson()

    /**
     * Sends everything waiting under [code], at most [BATCH_SIZE] runs and [BATCH_SIZE] answers per request, until
     * nothing is left. Returns true once the server has accepted every row, and false when a request fails (no
     * connection, a timeout, the server down or refusing the key): what is left waits for the next try.
     * Throws [Rejected] on HTTP 422.
     */
    suspend fun syncPending(code: String): Boolean {
        var previous: SyncRequest? = null
        while (true) {
            val runs = dao.unsyncedRuns(code).take(BATCH_SIZE)
            val feedback = dao.unsyncedFeedback(code).take(BATCH_SIZE)
            if (runs.isEmpty() && feedback.isEmpty()) return true

            val request = SyncRequest(code, runs.map { it.toSync() }, feedback.map { it.toSync() })
            // Accepted rows are marked, so the next pass never repeats a request. If it would, stop instead of looping.
            if (request == previous) return false
            previous = request
            val response = try {
                api.sync(key, request)
            } catch (e: IOException) {
                return false
            } catch (e: JsonParseException) {
                return false
            }
            if (!response.isSuccessful) {
                response.errorBody()?.close()   // never read: an error body is not logged or used
                if (response.code() == HTTP_UNPROCESSABLE) throw Rejected(response.code())
                return false
            }
            val accepted = response.body() ?: return false
            val acceptedRuns = accepted.acceptedRuns.orEmpty().toSet()
            val acceptedFeedback = accepted.acceptedFeedback.orEmpty().toSet()

            val at = System.currentTimeMillis()
            val doneRuns = runs.map { it.uuid }.filter { it in acceptedRuns }
            if (doneRuns.isNotEmpty()) dao.markRunsSynced(doneRuns, at)
            // Each answer is marked in the state it was sent in. If the student withdrew one while this request was on
            // its way, the server only has the live copy: it stays queued and goes again as deleted.
            val (sentDeleted, sentLive) = feedback.filter { it.uuid in acceptedFeedback }.partition { it.deletedAt != null }
            if (sentLive.isNotEmpty()) dao.markLiveFeedbackSynced(sentLive.map { it.uuid }, at)
            if (sentDeleted.isNotEmpty()) dao.markDeletedFeedbackSynced(sentDeleted.map { it.uuid }, at)

            // The server names every row it stored. One left out would be sent again on every pass, so stop and retry later.
            if (runs.any { it.uuid !in acceptedRuns } || feedback.any { it.uuid !in acceptedFeedback }) return false
        }
    }

    private fun RunEntity.toSync(): SyncRun {
        val profile = gson.fromJson(profileJson, ProfileSnapshot::class.java)
        val results = gson.fromJson(resultsJson, Array<Recommendation>::class.java)
        return SyncRun(
            uuid = uuid,
            createdAt = createdAt,
            // The server needs a string; a run whose API response named no model is sent as "" (unknown).
            modelVersion = modelVersion.orEmpty(),
            education = SkillCatalog.educationById(profile.educationId)?.surveyValue.orEmpty(),
            years = profile.years,
            skills = profile.skills,
            results = results.take(MAX_RESULTS).map { SyncResult(it.label, it.score) }
        )
    }

    private fun FeedbackEntity.toSync() = SyncFeedback(
        uuid = uuid,
        runUuid = runUuid,
        career = label,
        fits = fits,
        reason = reason,
        createdAt = createdAt,
        deleted = deletedAt != null
    )

    companion object {
        /** Rows of each kind per request: the server's limit, and under SQLite's 999 variables per IN (…) update. */
        const val BATCH_SIZE = 500
        /** The six career families. */
        private const val MAX_RESULTS = 6
        private const val HTTP_UNPROCESSABLE = 422
    }
}
