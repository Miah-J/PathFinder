package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import ke.ac.strathmore.pathfinder.R
import org.junit.Rule
import org.junit.Test

/** Saving a family and unsaving it, each undone from the snackbar; the family then shows on Saved. */
class SaveUndoFlowTest(look: Look) : FlowTest(look) {
    @get:Rule
    val savedTab = SavedTab()

    @Test
    fun saveAndUnsaveWithUndo() {
        seedRun()
        launch()
        openEarlierResults()
        tap(R.id.explore)
        seeText(SEEDED_TOP_NAME)

        tap(R.id.btn_save)
        seeText(R.string.saved_snack)
        tapText(R.string.undo)
        saveButtonReads(R.string.save)

        tap(R.id.btn_save)
        saveButtonReads(R.string.saved)
        tap(R.id.btn_save)
        seeText(R.string.removed_snack)
        tapText(R.string.undo)
        saveButtonReads(R.string.saved)

        pressBack()
        tapTab(R.string.nav_saved)
        savedTab.lists(SEEDED_TOP_NAME)
    }

    private fun saveButtonReads(label: Int) {
        onView(onPage(withId(R.id.btn_save))).check(matches(withContentDescription(str(label))))
    }
}
