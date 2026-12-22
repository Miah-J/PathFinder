package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import org.junit.Test

/** A first match fails, the error explains it, and "Try again" brings the results. */
class FailedMatchFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun failureThenTryAgain() {
        launch()
        buildProfile()
        Flavour.nextMatchFails()
        tap(R.id.btn_find)
        waitForText(Flavour.errorTitle)
        seeText(R.string.try_again)
        Flavour.matchSucceeds()
        tap(R.id.btn_retry)
        waitForText(R.string.matches_title)
        seeText(R.string.explore_route)
    }
}
