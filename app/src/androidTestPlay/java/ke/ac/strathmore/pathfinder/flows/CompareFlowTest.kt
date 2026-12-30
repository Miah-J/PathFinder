package ke.ac.strathmore.pathfinder.flows

import android.view.View
import androidx.annotation.IdRes
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import ke.ac.strathmore.pathfinder.R
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.junit.Rule
import org.junit.Test

/**
 * Compare two families (play): from an open Matches row and from a saved family's menu, the second family picked in
 * the sheet; the pair survives a rebuild of the screen, before and after the second family is changed, and back
 * returns to the screen it came from.
 */
class CompareFlowTest(look: Look) : FlowTest(look) {

    @get:Rule
    val savedTab = SavedTab()

    @Test
    fun fromAnOpenRowThenChangeTheSecondFamily() {
        seedRun()
        launch()
        openEarlierResults()
        tapText(WEB)
        tap(R.id.btn_compare)
        inSheet(shows(str(R.string.compare_sheet_title, WEB))).check(matches(isDisplayed()))
        // Turning the phone keeps the sheet, and its pick still reaches the screen.
        recreate()
        pick(SEEDED_TOP_NAME)

        seeText(str(R.string.compare_title, WEB, SEEDED_TOP_NAME))
        see(R.id.route)
        seeText(str(R.string.compare_only, WEB))

        tapSettled(R.id.btn_change)
        pick(DEVOPS)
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
        savedTab.openMenu(WEB)
        savedTab.tap(R.string.compare)
        pick(SEEDED_TOP_NAME)
        seeText(str(R.string.compare_title, WEB, SEEDED_TOP_NAME))
        seeText(R.string.compare_shared)
        tapSettled(R.id.btn_back)
        savedTab.lists(WEB)
    }

    /**
     * Taps [id] once it has stopped moving. Espresso doesn't wait for the screen to finish zooming in, when the tap
     * would land beside the button, or for a scroll to end, when it would only stop the scroll.
     */
    private fun tapSettled(@IdRes id: Int) {
        see(id)
        Thread.sleep(SETTLE_MS)
        tap(id)
    }

    /** Taps [family] in the sheet, by a real touch. */
    private fun pick(family: String) {
        inSheet(allOf(shows(family), isDescendantOfA(withId(R.id.choices)))).perform(click())
    }

    /**
     * [matcher] in the sheet's own window. A rebuilt activity adds a restored sheet's window before its own, so
     * Espresso would look behind the sheet; and it doesn't wait for a sheet still sliding up, and would tap past it.
     */
    private fun inSheet(matcher: Matcher<View>): ViewInteraction {
        Thread.sleep(SETTLE_MS)
        return onView(matcher).inRoot(isDialog())
    }

    private companion object {
        const val SETTLE_MS = 800L
        const val WEB = "Web development"
        const val SAVED_SCORE = 28
        const val DEVOPS = "DevOps & cloud"
    }
}
