package ke.ac.strathmore.pathfinder.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * "Delete everything" on a database that began as version 1 and has been in use since: the rows are gone, and so is
 * their text in the database file and its write-ahead log. Works on a file of its own, never the app's.
 */
@RunWith(AndroidJUnit4::class)
class EraseEverythingTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test
    fun anOldDatabaseIsReallyEmptyAfterwards() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            repeat(OLD_RUNS) {
                db.execSQL(
                    "INSERT INTO runs (createdAt, skillCount, topLabel, topScore, resultsJson, profileJson) " +
                        "VALUES ($it, 5, 'Data/AI', 64, '[]', '{\"skills\":[\"$MARKER\"]}')"
                )
            }
            db.execSQL("INSERT INTO saved_families (label, score, savedAt) VALUES ('$MARKER', 64, 1)")
            db.execSQL(
                "INSERT INTO feedback (runId, label, fits, reason, createdAt) VALUES (1, 'Data/AI', 0, '$MARKER', 1)"
            )
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()
        try {
            runBlocking { db.dao().setPlanItem(PlanItemEntity("Data/AI", MARKER, "done", 1)) }
            assertEquals(OLD_RUNS, db.count("runs"))
            assertTrue("the text is in the files before", MARKER in fileText())

            db.eraseEverything()

            TABLES.forEach { assertEquals("$it has rows", 0, db.count(it)) }
            assertFalse("a deleted row is still in the files", MARKER in fileText())
            assertEquals("the write-ahead log is empty", 0L, file("-wal").length())
        } finally {
            db.close()
            context.deleteDatabase(TEST_DB)
        }
    }

    private fun AppDatabase.count(table: String): Int =
        query("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }

    private fun file(suffix: String): File = context.getDatabasePath(TEST_DB + suffix)

    /** The database and its log, one character per byte. */
    private fun fileText(): String = listOf("", "-wal").map(::file).filter(File::exists)
        .joinToString("") { it.readText(Charsets.ISO_8859_1) }

    private companion object {
        const val TEST_DB = "erase-test"
        const val MARKER = "marker-that-must-not-stay"
        const val OLD_RUNS = 40
        val TABLES = listOf("runs", "saved_families", "feedback", "plan_items", "sqlite_sequence")
    }
}
