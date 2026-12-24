package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.AppViewModel.Deletion
import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import ke.ac.strathmore.pathfinder.data.AppDatabase
import ke.ac.strathmore.pathfinder.data.FeedbackEntity
import ke.ac.strathmore.pathfinder.data.PlanItemEntity
import ke.ac.strathmore.pathfinder.data.StudyPrefs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** AppViewModel.deleteEverything on the real app and database: nothing is left on the phone or in memory. */
@RunWith(RobolectricTestRunner::class)
class DeleteEverythingTest : ScreenTest(Look.LIGHT_100) {

    private val dao get() = AppDatabase.get(app).dao()

    /** Through the open helper: Room itself refuses a query on the main thread, where these tests run. */
    private fun count(table: String): Int = AppDatabase.get(app).openHelper.writableDatabase
        .query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    private fun deleteAndWait() {
        vm.deleteEverything()
        repeat(DELETE_TRIES) { if (vm.deletion.value == Deletion.RUNNING) settle() }
        assertEquals(Deletion.DONE, vm.deletion.value)
    }

    @Test
    fun everyTableTheFilesAndTheStateAreEmptyAfterwards() {
        val run = seedRun(uuid = MARKER)
        seedSaved("Data/AI", 44)
        runBlocking {
            dao.insertFeedback(
                FeedbackEntity(
                    uuid = "$MARKER-feedback", runId = run.id, runUuid = run.uuid, label = "Data/AI", fits = true,
                    reason = MARKER, createdAt = OCT_19
                )
            )
            dao.setPlanItem(PlanItemEntity("Data/AI", MARKER, "done", OCT_19))
        }
        StudyPrefs(app).participantCode = "P07"
        launch()
        vm.setSkill("Docker", true)
        vm.setExpandedFamily("Web Developer")
        assertTrue("the row is in the file before", MARKER in databaseBytes())

        deleteAndWait()

        listOf("runs", "saved_families", "feedback", "plan_items", "sqlite_sequence").forEach {
            assertEquals("$it has rows", 0, count(it))
        }
        assertFalse("the file still holds a deleted row", MARKER in databaseBytes())
        assertNull(StudyPrefs(app).participantCode)
        assertNull(vm.runProfile.value)
        assertEquals(emptySet<String>(), vm.draft.value.skills)
        assertEquals(emptySet<String>(), vm.skills.value)
        assertNull(vm.draft.value.educationId)
        assertTrue(vm.results.value.isEmpty())
        assertNull(vm.expandedFamily.value)
        assertNull(vm.resultsModelVersion)
        assertNull(vm.studyCode.value)
        assertEquals(MatchState.Idle, vm.matchState.value)
        assertEquals(false, vm.hasEarlierRun.value)
        settle()
        assertTrue(vm.runs.value.isEmpty())
        assertTrue(vm.saved.value.isEmpty())
    }

    @Test
    fun aRunSavedAfterwardsStartsFromTheBeginning() {
        repeat(3) { seedRun(createdAt = OCT_19 + it) }
        launch()
        deleteAndWait()

        assertEquals(1L, seedRun().id) // the row counter was reset too
        assertEquals(1, runBlocking { dao.runs().first() }.size)
    }

    /** The database and its write-ahead log, as text one byte per character. */
    private fun databaseBytes(): String = listOf("", "-wal").map { app.getDatabasePath("pathfinder.db$it") }
        .filter(File::exists).joinToString("") { it.readText(Charsets.ISO_8859_1) }

    private companion object {
        const val MARKER = "marker-that-must-not-stay"
        const val DELETE_TRIES = 20
    }
}
