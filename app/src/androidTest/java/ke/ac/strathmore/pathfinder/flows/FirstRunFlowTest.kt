package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import org.junit.Test

/** A new user goes from Welcome through About and Skills to their results. */
class FirstRunFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun welcomeToResults() {
        launch()
        buildProfile()
        Flavour.matchSucceeds()
        tap(R.id.btn_find)
        waitForText(R.string.matches_title)
        seeText(topName())
        seeText(R.string.explore_route)
        seeText(str(R.string.nav_saved), inside = R.id.bottom_nav)
    }
}
