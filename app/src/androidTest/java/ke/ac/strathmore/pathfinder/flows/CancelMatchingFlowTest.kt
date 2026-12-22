package ke.ac.strathmore.pathfinder.flows

import ke.ac.strathmore.pathfinder.R
import org.junit.Test

/**
 * A returning user adds a skill, starts "Update my matches" and backs out while it loads: the earlier results come
 * back with "Update cancelled".
 */
class CancelMatchingFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun cancelWhileMatching() {
        seedRun()
        launch()
        openEarlierResults()
        tapTab(R.string.nav_profile)
        tap(R.id.btn_change_skills)
        seeText(R.string.skills_title)
        tapText("TypeScript", inside = R.id.chips)
        tapText(R.string.done)
        Flavour.nextMatchHangs()
        tap(R.id.btn_update)
        waitForText(R.string.matching_title)
        pressBackNow()
        waitForText(R.string.matches_update_cancelled)
        seeText(R.string.matches_title)
        seeText(SEEDED_TOP_NAME)
    }
}
