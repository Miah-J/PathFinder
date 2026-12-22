package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import ke.ac.strathmore.pathfinder.R
import org.hamcrest.Matchers.not
import org.junit.Test

/**
 * Play's counterpart of the study flavour's Saved offline flow. Play matches on the phone and has no internet
 * permission, so Saved never shows the offline banner and "Update my skills" is always available.
 */
class SavedNeedsNoConnectionFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun savedNeverWaitsForAConnection() {
        seedRun()
        seedSaved("Data/AI", SCORE)
        launch()
        openEarlierResults()
        tapTab(R.string.nav_saved)
        seeText(SEEDED_TOP_NAME, inside = R.id.saved_list)
        onView(withId(R.id.offline)).check(matches(not(isDisplayed())))
        onView(withId(R.id.btn_update)).check(matches(isEnabled()))
    }

    private companion object {
        const val SCORE = 44
    }
}
