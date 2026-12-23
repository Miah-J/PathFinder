package ke.ac.strathmore.pathfinder.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class StudySyncTest {

    private val dao = FakeDao()
    private val api = FakeStudyApi()
    private val sync = StudySync(dao, api, KEY)
    private var nextId = 1L

    @Test
    fun sendsOnlyUnsyncedRowsForTheCode() {
        dao.runs += run("run-new", code = "P07")
        dao.runs += run("run-sent", code = "P07", syncedAt = 50)
        dao.runs += run("run-other", code = "P08")
        dao.runs += run("run-before-joining", code = null)
        dao.feedback += feedback("fb-new", code = "P07", runUuid = "run-new", fits = false, reason = "I would not enjoy this work")
        dao.feedback += feedback("fb-sent", code = "P07", syncedAt = 50)
        dao.feedback += feedback("fb-other", code = "P08")
        dao.feedback += feedback("fb-before-joining", code = null)

        assertTrue(runBlocking { sync.syncPending("P07") })

        val request = api.requests.single()
        assertEquals(KEY, api.keys.single())
        assertEquals("P07", request.participantCode)
        assertEquals(listOf("run-new"), request.runs.map { it.uuid })
        assertEquals(listOf("fb-new"), request.feedback.map { it.uuid })

        // The run as the server stores it: survey names, the education level's survey value, whole-number scores.
        val sentRun = request.runs.single()
        assertEquals(1_000L, sentRun.createdAt)
        assertEquals("2026-10-13-test", sentRun.modelVersion)
        assertEquals("Bachelor’s degree (B.A., B.S., B.Eng., etc.)", sentRun.education)
        assertEquals(2, sentRun.years)
        assertEquals(listOf("Python", "SQL"), sentRun.skills)
        assertEquals(listOf(SyncResult("Data/AI", 64), SyncResult("Web Developer", 20)), sentRun.results)

        val sentFeedback = request.feedback.single()
        assertEquals("run-new", sentFeedback.runUuid)
        assertEquals("Data/AI", sentFeedback.career)
        assertFalse(sentFeedback.fits)
        assertEquals("I would not enjoy this work", sentFeedback.reason)
        assertEquals(2_000L, sentFeedback.createdAt)
        assertFalse(sentFeedback.deleted)
    }

    @Test
    fun marksAcceptedRowsSynced() {
        dao.runs += run("run-a", code = "P07")
        dao.feedback += feedback("fb-a", code = "P07")
        dao.feedback += feedback("fb-b", code = "P07")

        assertTrue(runBlocking { sync.syncPending("P07") })

        assertNotNull(dao.run("run-a").syncedAt)
        assertNotNull(dao.feedback("fb-a").syncedAt)
        assertNotNull(dao.feedback("fb-b").syncedAt)
        // Nothing is left, so the next sync sends nothing at all.
        assertTrue(runBlocking { sync.syncPending("P07") })
        assertEquals(1, api.requests.size)
    }

    @Test
    fun rowsTheServerDidNotAcceptStayUnsynced() {
        dao.feedback += feedback("fb-a", code = "P07")
        dao.feedback += feedback("fb-b", code = "P07")
        api.script += { body -> ok(feedback = body.feedback.map { it.uuid } - "fb-b") }

        assertFalse(runBlocking { sync.syncPending("P07") })

        assertNotNull(dao.feedback("fb-a").syncedAt)
        assertNull(dao.feedback("fb-b").syncedAt)
        assertEquals(1, api.requests.size)
    }

    @Test
    fun deletedFeedbackIsResentAsDeleted() {
        val old = feedback("fb-old", code = "P07")
        dao.feedback += old
        assertTrue(runBlocking { sync.syncPending("P07") })

        // "Change my answer": the old answer is withdrawn and the new one is a new row.
        runBlocking { dao.softDeleteFeedback(old.id, at = 3_000) }
        dao.feedback += feedback("fb-new", code = "P07", fits = false, reason = "Something else")
        assertTrue(runBlocking { sync.syncPending("P07") })

        val resent = api.requests[1].feedback.associateBy { it.uuid }
        assertTrue(resent.getValue("fb-old").deleted)
        assertFalse(resent.getValue("fb-new").deleted)
        assertNotNull(dao.feedback("fb-old").syncedAt)
        assertNotNull(dao.feedback("fb-new").syncedAt)
        assertEquals(emptyList<FeedbackEntity>(), runBlocking { dao.unsyncedFeedback("P07") })
    }

    @Test
    fun deletionDuringSendIsNotLost() {
        val answer = feedback("fb-a", code = "P07")
        dao.feedback += answer
        // The student changes their answer while the request carrying it as live is still on its way.
        api.script += { body ->
            runBlocking { dao.softDeleteFeedback(answer.id, at = 3_000) }
            ok(feedback = body.feedback.map { it.uuid })
        }
        api.script += { throw IOException("connection reset") }

        assertFalse(runBlocking { sync.syncPending("P07") })

        assertFalse(api.requests[0].feedback.single().deleted)
        assertNull("the server only has the live copy", dao.feedback("fb-a").syncedAt)
        assertEquals(3_000L, dao.feedback("fb-a").deletedAt)

        assertTrue(runBlocking { sync.syncPending("P07") })

        assertTrue(api.requests.last().feedback.single { it.uuid == "fb-a" }.deleted)
        assertNotNull(dao.feedback("fb-a").syncedAt)
    }

    @Test
    fun apiFailureLeavesRowsUnsynced() {
        dao.runs += run("run-a", code = "P07")
        dao.feedback += feedback("fb-a", code = "P07")
        api.script += { throw IOException("no connection") }
        api.script += { httpError(503) }
        api.script += { httpError(401) }
        api.script += { httpError(500) }

        repeat(4) { assertFalse(runBlocking { sync.syncPending("P07") }) }

        assertEquals(4, api.requests.size)
        assertNull(dao.run("run-a").syncedAt)
        assertNull(dao.feedback("fb-a").syncedAt)
    }

    @Test
    fun invalidRequestIsRejectedNotRetried() {
        dao.feedback += feedback("fb-a", code = "P07")
        api.script += { httpError(422) }

        try {
            runBlocking { sync.syncPending("P07") }
            fail("a 422 must be reported as a rejection")
        } catch (e: StudySync.Rejected) {
            assertEquals(422, e.status)
        }
        assertNull(dao.feedback("fb-a").syncedAt)
    }

    @Test
    fun largeBacklogIsSentInBatchesOf500() {
        repeat(501) { dao.runs += run("run-$it", code = "P07", createdAt = it.toLong()) }
        repeat(1_200) { dao.feedback += feedback("fb-$it", code = "P07", createdAt = it.toLong()) }

        assertTrue(runBlocking { sync.syncPending("P07") })

        assertEquals(listOf(500, 1, 0), api.requests.map { it.runs.size })
        assertEquals(listOf(500, 500, 200), api.requests.map { it.feedback.size })
        assertTrue(dao.largestUuidList <= 500)
        assertEquals(emptyList<RunEntity>(), runBlocking { dao.unsyncedRuns("P07") })
        assertEquals(emptyList<FeedbackEntity>(), runBlocking { dao.unsyncedFeedback("P07") })
    }

    @Test
    fun stopsInsteadOfResendingTheSameRequest() {
        dao.feedback += feedback("fb-a", code = "P07")
        dao.markingWorks = false

        assertFalse(runBlocking { sync.syncPending("P07") })

        assertEquals(1, api.requests.size)
    }

    @Test
    fun runWithoutModelVersionIsSentWithAnEmptyOne() {
        dao.runs += run("run-a", code = "P07").copy(modelVersion = null)

        assertTrue(runBlocking { sync.syncPending("P07") })

        assertEquals("", api.requests.single().runs.single().modelVersion)
    }

    @Test
    fun requestMatchesTheServerContract() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setResponseCode(200)
                    .setBody("""{"accepted_runs": ["run-a"], "accepted_feedback": ["fb-a"]}""")
            )
            dao.runs += run("run-a", code = "P07")
            dao.feedback += feedback("fb-a", code = "P07", runUuid = "run-a")
            val realSync = StudySync(dao, StudyApi.create(server.url("/").toString()), KEY)

            assertTrue(runBlocking { realSync.syncPending("P07") })

            val recorded = server.takeRequest()
            assertEquals("POST", recorded.method)
            assertEquals("/study/sync", recorded.path)
            assertEquals(KEY, recorded.getHeader("X-PathFinder-Key"))
            val body = Gson().fromJson(recorded.body.readUtf8(), JsonObject::class.java)
            assertEquals("P07", body["participant_code"].asString)
            val sentRun = body.getAsJsonArray("runs")[0].asJsonObject
            assertEquals(
                setOf("uuid", "created_at", "model_version", "education", "years", "skills", "results"),
                sentRun.keySet()
            )
            // The server wants whole numbers here (strict types): 1000, not 1000.0.
            assertEquals("1000", sentRun["created_at"].toString())
            assertEquals("2", sentRun["years"].toString())
            assertEquals("""{"career":"Data/AI","score":64}""", sentRun.getAsJsonArray("results")[0].toString())
            val sentFeedback = body.getAsJsonArray("feedback")[0].asJsonObject
            assertEquals("run-a", sentFeedback["run_uuid"].asString)
            assertEquals("2000", sentFeedback["created_at"].toString())
            assertEquals("true", sentFeedback["fits"].toString())
            assertEquals("false", sentFeedback["deleted"].toString())
            assertNotNull(dao.run("run-a").syncedAt)
            assertNotNull(dao.feedback("fb-a").syncedAt)
        } finally {
            server.shutdown()
        }
    }

    private fun run(uuid: String, code: String?, syncedAt: Long? = null, createdAt: Long = 1_000) = RunEntity(
        id = nextId++,
        uuid = uuid,
        createdAt = createdAt,
        skillCount = 2,
        topLabel = "Data/AI",
        topScore = 64,
        resultsJson = Gson().toJson(
            listOf(Recommendation("Data/AI", 64, listOf("Python")), Recommendation("Web Developer", 20))
        ),
        profileJson = encodeProfile(Profile("bach", 2, linkedSetOf("Python", "SQL"))),
        modelVersion = "2026-10-13-test",
        participantCode = code,
        syncedAt = syncedAt
    )

    private fun feedback(
        uuid: String,
        code: String?,
        syncedAt: Long? = null,
        runUuid: String? = null,
        fits: Boolean = true,
        reason: String? = null,
        createdAt: Long = 2_000
    ) = FeedbackEntity(
        id = nextId++,
        uuid = uuid,
        runId = null,
        runUuid = runUuid,
        label = "Data/AI",
        fits = fits,
        reason = reason,
        createdAt = createdAt,
        participantCode = code,
        syncedAt = syncedAt
    )

    private companion object {
        const val KEY = "test-key"
    }
}

private fun ok(runs: List<String> = emptyList(), feedback: List<String> = emptyList()): Response<SyncResponse> =
    Response.success(SyncResponse(runs, feedback))

private fun httpError(status: Int): Response<SyncResponse> =
    Response.error(status, """{"detail": "x"}""".toResponseBody("application/json".toMediaType()))

/** Answers each request with the next scripted reply; with none left, accepts everything it was sent. */
private class FakeStudyApi : StudyApi {
    val requests = mutableListOf<SyncRequest>()
    val keys = mutableListOf<String>()
    val script = ArrayDeque<(SyncRequest) -> Response<SyncResponse>>()

    override suspend fun sync(key: String, body: SyncRequest): Response<SyncResponse> {
        keys += key
        requests += body
        val reply = script.removeFirstOrNull() ?: return ok(body.runs.map { it.uuid }, body.feedback.map { it.uuid })
        return reply(body)
    }
}

/** The sync queries of [PathFinderDao], in memory, with the same WHERE clauses as the SQL. */
private class FakeDao : PathFinderDao {
    val runs = mutableListOf<RunEntity>()
    val feedback = mutableListOf<FeedbackEntity>()
    var largestUuidList = 0
    /** False: the mark* updates change nothing, as if they matched no row. */
    var markingWorks = true

    fun run(uuid: String) = runs.single { it.uuid == uuid }
    fun feedback(uuid: String) = feedback.single { it.uuid == uuid }

    override suspend fun unsyncedRuns(code: String) =
        runs.filter { it.participantCode == code && it.syncedAt == null }.sortedBy { it.createdAt }

    override suspend fun unsyncedFeedback(code: String) =
        feedback.filter { it.participantCode == code && it.syncedAt == null }.sortedBy { it.createdAt }

    override suspend fun markRunsSynced(uuids: List<String>, at: Long) {
        noteSize(uuids)
        runs.markWhere(uuids, at)
    }

    override suspend fun markLiveFeedbackSynced(uuids: List<String>, at: Long) {
        noteSize(uuids)
        feedback.markWhere(uuids, at, deleted = false)
    }

    override suspend fun markDeletedFeedbackSynced(uuids: List<String>, at: Long) {
        noteSize(uuids)
        feedback.markWhere(uuids, at, deleted = true)
    }

    // The Route planner's marks are never synced.
    override fun planItems(family: String): Flow<List<PlanItemEntity>> = throw UnsupportedOperationException()
    override suspend fun setPlanItem(item: PlanItemEntity) { throw UnsupportedOperationException() }
    override suspend fun clearPlanItem(family: String, skill: String) { throw UnsupportedOperationException() }

    override suspend fun softDeleteFeedback(id: Long, at: Long) {
        feedback.replaceAll { if (it.id == id && it.deletedAt == null) it.copy(deletedAt = at, syncedAt = null) else it }
    }

    private fun noteSize(uuids: List<String>) {
        largestUuidList = maxOf(largestUuidList, uuids.size)
    }

    private fun MutableList<RunEntity>.markWhere(uuids: List<String>, at: Long) =
        replaceAll { if (markingWorks && it.uuid in uuids) it.copy(syncedAt = at) else it }

    private fun MutableList<FeedbackEntity>.markWhere(uuids: List<String>, at: Long, deleted: Boolean) =
        replaceAll { if (markingWorks && it.uuid in uuids && (it.deletedAt != null) == deleted) it.copy(syncedAt = at) else it }

    // Not used by the sync.
    override suspend fun insertRun(run: RunEntity): Long = throw UnsupportedOperationException()
    override fun unsyncedRunCount(code: String): Flow<Int> = throw UnsupportedOperationException()
    override fun unsyncedFeedbackCount(code: String): Flow<Int> = throw UnsupportedOperationException()
    override fun runs(): Flow<List<RunEntity>> = throw UnsupportedOperationException()
    override suspend fun latestRun(): RunEntity? = throw UnsupportedOperationException()
    override suspend fun save(entity: SavedFamilyEntity) { throw UnsupportedOperationException() }
    override suspend fun unsave(label: String) { throw UnsupportedOperationException() }
    override fun saved(): Flow<List<SavedFamilyEntity>> = throw UnsupportedOperationException()
    override suspend fun insertFeedback(feedback: FeedbackEntity): Long = throw UnsupportedOperationException()
}
