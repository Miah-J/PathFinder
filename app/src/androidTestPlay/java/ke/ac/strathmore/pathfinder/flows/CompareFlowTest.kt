package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.withText
import ke.ac.strathmore.pathfinder.R
import org.junit.Test

/**
 * Compare two families (play): from an open Matches row and from a saved family's menu, the second family picked in
 * the sheet; the pair survives a rebuild of the screen, before and after the second family is changed, and back
 * returns to the screen it came from.
 */
class CompareFlowTest(look: Look) : FlowTest(look) {

    @Test
    fun fromAnOpenRowThenChangeTheSecondFamily() {
        seedRun()
        launch()
        openEarlierResults()
        tapText(WEB)
        tap(R.id.btn_compare)
        seeText(str(R.string.compare_sheet_title, WEB))
        // Turning the phone keeps the sheet, and its pick still reaches the screen.
        recreate()
        tapText(SEEDED_TOP_NAME, inside = R.id.choices)

        seeText(str(R.string.compare_title, WEB, SEEDED_TOP_NAME))
        see(R.id.route)
        seeText(str(R.string.compare_only, WEB))

        tap(R.id.btn_change)
        tapText(DEVOPS, inside = R.id.choices)
        seeText(str(R.string.compare_title, WEB, DEVOPS))
        recreate()
        seeText(str(R.string.compare_title, WEB, DEVOPS))
        seeText(str(R.string.compare_only, DEVOPS))

        pressBack()
        waitForText(R.string.matches_title)
        see(R.id.btn_compare) // the row is still open
    }

    @Test
    fun fromASavedFamilysMenu() {
        seedRun()
        seedSaved("Web Developer", SAVED_SCORE)
        launch()
        openEarlierResults()
        tapTab(R.string.nav_saved)
        tap(R.id.btn_more)
        onView(withText(R.string.compare)).inRoot(isPlatformPopup()).perform(click())
        tapText(SEEDED_TOP_NAME, inside = R.id.choices)
        seeText(str(R.string.compare_title, WEB, SEEDED_TOP_NAME))
        seeText(R.string.compare_shared)
        tap(R.id.btn_back)
        seeText(R.string.saved_families_title)
    }

    private companion object {
        const val WEB = "Web development"
        const val SAVED_SCORE = 28
        const val DEVOPS = "DevOps & cloud"
    }
}
