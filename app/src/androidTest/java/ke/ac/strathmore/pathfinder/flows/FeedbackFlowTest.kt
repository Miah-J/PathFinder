package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import org.junit.Test

/** "Does this match feel right?": yes, then a changed answer, "Not really" with a reason. */
class FeedbackFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun yesThenNotReallyWithReason() {
        seedRun()
        launch()
        openEarlierResults()
        tap(R.id.explore)

        tap(R.id.btn_yes)
        seeText(R.string.fb_thanks)
        seeText(R.string.fb_thanks_fits)

        tap(R.id.btn_change)
        tap(R.id.btn_no)
        seeText(R.string.fb_why)
        tapText(REASON, inside = R.id.fb_reasons)
        seeText(R.string.fb_thanks)
        seeText(str(R.string.fb_thanks_reason, REASON))
    }

    private companion object {
        const val REASON = "I would not enjoy this work"
    }
}
