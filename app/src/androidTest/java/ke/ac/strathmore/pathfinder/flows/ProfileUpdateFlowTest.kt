package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import org.junit.Test

/** A returning user changes their years of coding on Profile and updates their matches. */
class ProfileUpdateFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun editThenUpdateMatches() {
        seedRun()
        launch()
        openEarlierResults()
        tapTab(R.string.nav_profile)
        seeText(R.string.profile_status_current)

        tap(R.id.btn_change_years)
        seeText(R.string.about_title)
        tap(R.id.btn_plus)
        tapText(R.string.done)
        see(R.id.btn_update)

        Flavour.matchSucceeds()
        tap(R.id.btn_update)
        waitForText(R.string.matches_title)
        seeText(R.string.explore_route)
        tapTab(R.string.nav_profile)
        seeText(R.string.profile_status_current)
    }
}
