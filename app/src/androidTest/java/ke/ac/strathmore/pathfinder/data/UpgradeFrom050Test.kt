package ke.ac.strathmore.pathfinder.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.Gson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Review focus 2 of track F: a phone that ran 0.5.0 (database version 2) in the study, with runs, saved families and
 * feedback, some synced and some waiting, upgrades to this build. Every row must still be read through the current
 * database class, the stored JSON must still decode, and nothing waiting for the study server may be lost.
 */
@RunWith(AndroidJUnit4::class)
class UpgradeFrom050Test {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test
    fun aStudyPhonesDatabaseIsReadInFull() {
        val results = """[{"label":"Data/AI","score":64,"reasons":["Python","SQL"]},{"label":"Web Developer","score":21,"reasons":[]}]"""
        val profile = """{"educationId":"some","years":2,"skills":["Python","SQL","Pandas"]}"""
        // As 0.5.0 left it: one run synced, one waiting, one from before the student joined (no code).
        helper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                "INSERT INTO runs (id, uuid, createdAt, skillCount, topLabel, topScore, resultsJson, profileJson, " +
                    "modelVersion, participantCode, syncedAt) VALUES " +
                    "(1, 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa', 1762300000000, 3, 'Data/AI', 64, '$results', '$profile', " +
                    "'2026-10-13-hgb-sqrt-2023-25-allq', NULL, NULL), " +
                    "(2, 'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb', 1762400000000, 3, 'Data/AI', 64, '$results', '$profile', " +
                    "'2026-10-13-hgb-sqrt-2023-25-allq', 'P07', 1762400100000), " +
                    "(3, 'cccccccccccccccccccccccccccccccc', 1762500000000, 3, 'Data/AI', 64, '$results', '$profile', " +
                    "'2026-10-13-hgb-sqrt-2023-25-allq', 'P07', NULL)"
            )
            db.execSQL(
                "INSERT INTO saved_families (label, score, savedAt) VALUES ('Data/AI', 64, 1762400200000), " +
                    "('Web Developer', 21, 1762400300000)"
            )
            db.execSQL(
                "INSERT INTO feedback (id, uuid, runId, runUuid, label, fits, reason, createdAt, participantCode, " +
                    "deletedAt, syncedAt) VALUES " +
                    "(1, 'dddddddddddddddddddddddddddddddd', 2, 'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb', 'Data/AI', 1, NULL, " +
                    "1762400400000, 'P07', NULL, 1762400500000), " +
                    "(2, 'eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee', 3, 'cccccccccccccccccccccccccccccccc', 'Data/AI', 0, " +
                    "'I am missing too many of the skills', 1762500100000, 'P07', 1762500200000, NULL)"
            )
        }

        val db = Room.databaseBuilder(instrumentation.targetContext, AppDatabase::class.java, TEST_DB)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()
        try {
            runBlocking {
                val dao = db.dao()
                val runs = dao.runs().first()
                assertEquals(listOf(3L, 2L, 1L), runs.map { it.id })
                assertEquals(listOf("P07", "P07", null), runs.map { it.participantCode })
                assertEquals(listOf(null, 1762400100000L, null), runs.map { it.syncedAt })
                for (run in runs) {
                    val decoded = Gson().fromJson(run.resultsJson, Array<Recommendation>::class.java).toList()
                    assertEquals(listOf("Data/AI", "Web Developer"), decoded.map { it.label })
                    assertEquals(listOf("Python", "SQL"), decoded[0].reasons)
                    val snapshot = Gson().fromJson(run.profileJson, ProfileSnapshot::class.java)
                    assertEquals(ProfileSnapshot("some", 2, listOf("Python", "SQL", "Pandas")), snapshot)
                }

                assertEquals(listOf("Web Developer", "Data/AI"), dao.saved().first().map { it.label })

                // The waiting run and the withdrawn answer are still queued for the study server.
                assertEquals(listOf("cccccccccccccccccccccccccccccccc"), dao.unsyncedRuns("P07").map { it.uuid })
                val waiting = dao.unsyncedFeedback("P07")
                assertEquals(listOf("eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"), waiting.map { it.uuid })
                assertEquals(1762500200000L, waiting[0].deletedAt)
                assertEquals(1, dao.unsyncedRunCount("P07").first())
                assertEquals(1, dao.unsyncedFeedbackCount("P07").first())

                // Every feedback row reads back, synced or not.
                val all = db.query("SELECT uuid, fits, reason, syncedAt FROM feedback ORDER BY id", null).use { c ->
                    buildList { while (c.moveToNext()) add(listOf(c.getString(0), c.getInt(1), c.getString(2))) }
                }
                assertEquals(
                    listOf(
                        listOf("dddddddddddddddddddddddddddddddd", 1, null),
                        listOf("eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee", 0, "I am missing too many of the skills")
                    ),
                    all
                )
                assertNull(dao.unsyncedRuns("P99").firstOrNull())
            }
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB = "upgrade-from-050-test"
    }
}
