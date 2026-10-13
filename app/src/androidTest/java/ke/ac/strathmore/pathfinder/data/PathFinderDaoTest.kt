package ke.ac.strathmore.pathfinder.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The queries the study sync is built on, against a real (in-memory) Room database. */
@RunWith(AndroidJUnit4::class)
class PathFinderDaoTest {

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java)
            .build()
    }

    @After
    fun close() = db.close()

    @Test
    fun unsyncedRunsAreThoseOfTheCodeNotYetAccepted() = runBlocking {
        dao.insertRun(run("run-a", code = "P07", createdAt = 2))
        dao.insertRun(run("run-b", code = "P07", createdAt = 1))
        dao.insertRun(run("run-c", code = "P08", createdAt = 3))
        dao.insertRun(run("run-d", code = null, createdAt = 4))
        dao.insertRun(run("run-e", code = "P07", createdAt = 5, syncedAt = 100))

        assertEquals(listOf("run-b", "run-a"), dao.unsyncedRuns("P07").map { it.uuid })

        dao.markRunsSynced(listOf("run-b"), at = 200)

        assertEquals(listOf("run-a"), dao.unsyncedRuns("P07").map { it.uuid })
        assertEquals(listOf("run-c"), dao.unsyncedRuns("P08").map { it.uuid })
    }

    @Test
    fun markLiveFeedbackSyncedOnlyTouchesTheListedUuids() = runBlocking {
        dao.insertFeedback(feedback("fb-a", code = "P07"))
        dao.insertFeedback(feedback("fb-b", code = "P07"))

        dao.markLiveFeedbackSynced(listOf("fb-a"), at = 300)

        assertEquals(listOf("fb-b"), dao.unsyncedFeedback("P07").map { it.uuid })
    }

    @Test
    fun answerWithdrawnDuringASendStaysQueuedAsDeleted() = runBlocking {
        val id = dao.insertFeedback(feedback("fb-a", code = "P07"))
        // Sent live; withdrawn before the server's answer arrives.
        dao.softDeleteFeedback(id, at = 400)

        dao.markLiveFeedbackSynced(listOf("fb-a"), at = 500)

        val queued = dao.unsyncedFeedback("P07").single()
        assertEquals(400L, queued.deletedAt)
        assertNull(queued.syncedAt)

        // A live answer is not marked by the update meant for withdrawn ones either.
        dao.insertFeedback(feedback("fb-b", code = "P07"))
        dao.markDeletedFeedbackSynced(listOf("fb-a", "fb-b"), at = 600)

        assertEquals(listOf("fb-b"), dao.unsyncedFeedback("P07").map { it.uuid })
    }

    @Test
    fun softDeleteKeepsTheRowAndQueuesItForTheServerAgain() = runBlocking {
        val id = dao.insertFeedback(feedback("fb-a", code = "P07", syncedAt = 300))
        assertEquals(emptyList<FeedbackEntity>(), dao.unsyncedFeedback("P07"))

        dao.softDeleteFeedback(id, at = 400)

        val queued = dao.unsyncedFeedback("P07").single()
        assertEquals("fb-a", queued.uuid)
        assertEquals(400L, queued.deletedAt)
        assertNull(queued.syncedAt)

        // Once the server has the deletion, deleting again must not queue it a second time.
        dao.markDeletedFeedbackSynced(listOf("fb-a"), at = 500)
        dao.softDeleteFeedback(id, at = 600)

        assertEquals(emptyList<FeedbackEntity>(), dao.unsyncedFeedback("P07"))
        db.query("SELECT deletedAt, syncedAt FROM feedback WHERE id = $id", null).use { cursor ->
            cursor.moveToFirst()
            assertEquals(400L, cursor.getLong(0))
            assertEquals(500L, cursor.getLong(1))
        }
    }

    private fun run(uuid: String, code: String?, createdAt: Long, syncedAt: Long? = null) = RunEntity(
        uuid = uuid, createdAt = createdAt, skillCount = 3, topLabel = "Data/AI", topScore = 60,
        resultsJson = "[]", profileJson = "{}", participantCode = code, syncedAt = syncedAt,
    )

    private fun feedback(uuid: String, code: String?, syncedAt: Long? = null) = FeedbackEntity(
        uuid = uuid, runId = null, runUuid = null, label = "Data/AI", fits = true, reason = null,
        createdAt = 1, participantCode = code, syncedAt = syncedAt,
    )
}
