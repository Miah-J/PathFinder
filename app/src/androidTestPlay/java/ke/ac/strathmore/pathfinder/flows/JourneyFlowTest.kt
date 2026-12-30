package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import org.junit.Rule
import org.junit.Test

/**
 * Journey, play's Saved. Play matches on the phone and has no internet permission, so unlike the study build's Saved it
 * never waits for a connection: "Update my skills" is always available and leads to Skills.
 */
class JourneyFlowTest(look: Look) : FlowTest(look) {
    @get:Rule
    val savedTab = SavedTab()

    @Test
    fun journeyNeverWaitsForAConnection() {
        seedRun()
        seedSaved("Data/AI", SCORE)
        launch()
        openEarlierResults()
        tapTab(R.string.nav_saved)
        savedTab.lists(SEEDED_TOP_NAME)
        savedTab.updateSkills()
        seeText(R.string.skills_title)
    }

    private companion object {
        const val SCORE = 44
    }
}
