package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.AppDatabase
import ke.ac.strathmore.pathfinder.data.PlanItemEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Profile, Privacy and your data, Delete everything: asked first, then a new user's Welcome and an empty database. */
class DeleteEverythingFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun deletesEverythingAfterAskingAndStartsAgain() {
        seedRun()
        seedSaved("Data/AI", SCORE)
        runBlocking { AppDatabase.get(app).dao().setPlanItem(PlanItemEntity("Data/AI", "Docker", "done", 1)) }
        launch()
        openEarlierResults()
        tapTab(R.string.nav_profile)
        tap(R.id.privacy_item)
        seeText(R.string.privacy_kept)

        // Keeping the data changes nothing.
        tap(R.id.btn_delete)
        seeText(R.string.privacy_dialog_title)
        tapText(R.string.privacy_keep)
        seeText(R.string.privacy_kept)
        assertEquals(1, count("runs"))

        // A rotation while the question is open asks it again.
        tap(R.id.btn_delete)
        seeText(R.string.privacy_dialog_title)
        recreate()
        seeText(R.string.privacy_dialog_title)
        tapText(R.string.privacy_delete)

        waitForText(R.string.welcome_cta)
        listOf("runs", "saved_families", "feedback", "plan_items", "sqlite_sequence").forEach {
            assertEquals("$it has rows", 0, count(it))
        }
        assertNull(vm.runProfile.value)
        assertEquals(emptySet<String>(), vm.draft.value.skills)

        // The app starts over: a rebuilt screen is still a new user's, and a first match works.
        recreate()
        buildProfile()
        Flavour.matchSucceeds()
        findMatches()
        waitForText(R.string.matches_title)
        assertEquals(1, count("runs"))
    }

    private fun count(table: String): Int =
        AppDatabase.get(app).query("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }

    private companion object {
        const val SCORE = 44
    }
}
