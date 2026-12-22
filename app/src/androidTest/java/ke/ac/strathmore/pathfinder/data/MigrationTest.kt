package ke.ac.strathmore.pathfinder.data

import android.database.Cursor
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opens a real version 1 database, upgrades it, and checks nothing a tester already had is lost. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test
    fun migrate1To2KeepsRowsAndAddsUuids() {
        // The ids are not contiguous, as on a phone that has deleted feedback before.
        val (runsBefore, savedBefore, feedbackBefore) = helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO runs (id, createdAt, skillCount, topLabel, topScore, resultsJson, profileJson) VALUES " +
                    "(3, 1760000000000, 5, 'Data/AI', 64, '[{\"label\":\"Data/AI\",\"score\":64}]', '{\"years\":2}'), " +
                    "(7, 1760100000000, 8, 'Web Developer', 71, '[{\"label\":\"Web Developer\",\"score\":71}]', '{\"years\":3}'), " +
                    "(8, 1760200000000, 2, 'DevOps/Cloud', 48, '[]', '{\"years\":0}')"
            )
            db.execSQL(
                "INSERT INTO saved_families (label, score, savedAt) VALUES " +
                    "('Data/AI', 64, 1760000500000), ('Web Developer', 71, 1760100500000)"
            )
            db.execSQL(
                "INSERT INTO feedback (id, runId, label, fits, reason, createdAt) VALUES " +
                    "(2, 3, 'Data/AI', 1, NULL, 1760000600000), " +
                    "(5, 7, 'Web Developer', 0, 'I am missing too many of the skills', 1760100600000), " +
                    "(9, NULL, 'Game/Graphics', 1, NULL, 1760300000000)"
            )
            Triple(
                db.rows("SELECT * FROM runs ORDER BY id"),
                db.rows("SELECT * FROM saved_families ORDER BY label"),
                db.rows("SELECT * FROM feedback ORDER BY id"),
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 2, true, AppDatabase.MIGRATION_1_2)
        val runs = migrated.rows("SELECT * FROM runs ORDER BY id")
        val saved = migrated.rows("SELECT * FROM saved_families ORDER BY label")
        val feedback = migrated.rows("SELECT * FROM feedback ORDER BY id")
        migrated.close()

        // Every row survives with the values it had, ids included.
        assertEquals(runsBefore, runs.map { it - RUN_ADDED })
        assertEquals(savedBefore, saved)
        assertEquals(feedbackBefore, feedback.map { it - FEEDBACK_ADDED })

        // Each run and each feedback answer now has its own id the study server can key on.
        val uuids = (runs + feedback).map { it["uuid"] as String }
        assertTrue("uuids look like 32 hex characters: $uuids", uuids.all { UUID_32_HEX.matches(it) })
        assertEquals("uuids are unique", uuids.size, uuids.toSet().size)

        // Nothing is marked as shared with the study, and the new optional fields start empty.
        assertTrue(runs.all { it["syncedAt"] == null && it["modelVersion"] == null && it["participantCode"] == null })
        assertTrue(
            feedback.all { it["syncedAt"] == null && it["deletedAt"] == null && it["participantCode"] == null }
        )

        // An answer that belonged to a run now points at that run's uuid; one without a run stays unlinked.
        val runUuidById = runs.associate { it["id"] to it["uuid"] }
        assertEquals(runUuidById[3L], feedback[0]["runUuid"])
        assertEquals(runUuidById[7L], feedback[1]["runUuid"])
        assertNull(feedback[2]["runUuid"])

        // Room itself accepts the migrated file, reads the rows through the entities and keeps numbering past old ids.
        val db = Room.databaseBuilder(instrumentation.targetContext, AppDatabase::class.java, TEST_DB)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()
        try {
            runBlocking {
                val latest = db.dao().latestRun()
                assertEquals(8L, latest?.id)
                assertEquals(runUuidById[8L], latest?.uuid)
                assertNull(latest?.syncedAt)

                val nextRun = db.dao().insertRun(
                    RunEntity(
                        uuid = "11111111-1111-4111-8111-111111111111", createdAt = 1760400000000, skillCount = 1,
                        topLabel = "Data/AI", topScore = 50, resultsJson = "[]", profileJson = "{}",
                    )
                )
                assertEquals(9L, nextRun)
                val nextFeedback = db.dao().insertFeedback(
                    FeedbackEntity(
                        uuid = "22222222-2222-4222-8222-222222222222", runId = nextRun, runUuid = "11111111-1111-4111-8111-111111111111",
                        label = "Data/AI", fits = true, reason = null, createdAt = 1760400001000,
                    )
                )
                assertEquals(10L, nextFeedback)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate1To2OnEmptyTables() {
        helper.createDatabase(TEST_DB, 1).close()

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 2, true, AppDatabase.MIGRATION_1_2)
        assertEquals(emptyList<Map<String, Any?>>(), migrated.rows("SELECT * FROM runs"))
        assertEquals(emptyList<Map<String, Any?>>(), migrated.rows("SELECT * FROM feedback"))
        migrated.close()
    }

    @Test
    fun migrate2To3KeepsRunsSavedFamiliesAndFeedbackAndAddsPlanItems() {
        val before = helper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                "INSERT INTO runs (id, uuid, createdAt, skillCount, topLabel, topScore, resultsJson, profileJson, " +
                    "modelVersion, participantCode, syncedAt) VALUES " +
                    "(4, 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa', 1760000000000, 5, 'Data/AI', 64, '[]', '{}', " +
                    "'2026-10-13-hgb-sqrt-2023-25-allq', 'P07', 1760000100000)"
            )
            db.execSQL("INSERT INTO saved_families (label, score, savedAt) VALUES ('Data/AI', 64, 1760000500000)")
            db.execSQL(
                "INSERT INTO feedback (id, uuid, runId, runUuid, label, fits, reason, createdAt, participantCode, " +
                    "deletedAt, syncedAt) VALUES (6, 'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb', 4, " +
                    "'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa', 'Data/AI', 0, 'Something else', 1760000600000, " +
                    "'P07', NULL, NULL)"
            )
            listOf(
                db.rows("SELECT * FROM runs"),
                db.rows("SELECT * FROM saved_families"),
                db.rows("SELECT * FROM feedback")
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 3, true, AppDatabase.MIGRATION_2_3)
        val after = listOf(
            migrated.rows("SELECT * FROM runs"), migrated.rows("SELECT * FROM saved_families"),
            migrated.rows("SELECT * FROM feedback")
        )
        assertEquals(before, after)
        assertEquals(emptyList<Map<String, Any?>>(), migrated.rows("SELECT * FROM plan_items"))
        migrated.close()

        // The planner's marks round-trip through Room, keyed by family and skill.
        val db = Room.databaseBuilder(instrumentation.targetContext, AppDatabase::class.java, TEST_DB)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()
        try {
            runBlocking {
                val dao = db.dao()
                dao.setPlanItem(PlanItemEntity("Data/AI", "Pandas", "learning", 1760500000000))
                dao.setPlanItem(PlanItemEntity("Data/AI", "Pandas", "done", 1760500001000))
                dao.setPlanItem(PlanItemEntity("Web Developer", "Pandas", "learning", 1760500002000))
                assertEquals(listOf("done"), dao.planItems("Data/AI").first().map { it.state })
                dao.clearPlanItem("Data/AI", "Pandas")
                assertTrue(dao.planItems("Data/AI").first().isEmpty())
                assertEquals(1, dao.planItems("Web Developer").first().size)
                assertEquals(4L, dao.latestRun()?.id)
            }
        } finally {
            db.close()
        }
    }

    private fun SupportSQLiteDatabase.rows(sql: String): List<Map<String, Any?>> = query(sql).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add((0 until cursor.columnCount).associate { cursor.getColumnName(it) to cursor.value(it) })
            }
        }
    }

    private fun Cursor.value(column: Int): Any? = when (getType(column)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(column)
        else -> getString(column)
    }

    private companion object {
        const val TEST_DB = "migration-test"
        val UUID_32_HEX = Regex("^[0-9a-f]{32}$")
        val RUN_ADDED = listOf("uuid", "modelVersion", "participantCode", "syncedAt")
        val FEEDBACK_ADDED = listOf("uuid", "runUuid", "participantCode", "deletedAt", "syncedAt")
    }
}
