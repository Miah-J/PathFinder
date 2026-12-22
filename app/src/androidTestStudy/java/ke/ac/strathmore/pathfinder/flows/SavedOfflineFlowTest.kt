package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import ke.ac.strathmore.pathfinder.R
import org.hamcrest.Matchers.not
import org.junit.Test

/** Saved without a connection: the offline banner, the saved family still there, and updating held back. */
class SavedOfflineFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun savedWorksOffline() {
        seedRun()
        seedSaved("Data/AI", SCORE)
        launch()
        openEarlierResults()
        Flavour.api.goOffline()
        tapTab(R.string.nav_saved)
        waitForText(R.string.offline_banner)
        seeText(SEEDED_TOP_NAME, inside = R.id.saved_list)
        seeText(R.string.update_offline)
        onView(withId(R.id.btn_update)).check(matches(not(isEnabled())))
    }

    private companion object {
        const val SCORE = 44
    }
}
