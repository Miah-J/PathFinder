package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBackUnconditionally
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import ke.ac.strathmore.pathfinder.R
import org.hamcrest.Matchers.not
import org.junit.Assert.assertFalse
import org.junit.Test

/** A returning user sees "See my matches" on Welcome; it opens their results, and back then leaves the app. */
class ReturningUserFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun seeMyMatches() {
        seedRun()
        launch()
        seeText(R.string.welcome_cta_returning)
        onView(withText(R.string.welcome_cta)).check(doesNotExist())
        onView(withId(R.id.note)).check(matches(not(isDisplayed())))
        tap(R.id.btn_start)
        waitForText(R.string.matches_title)
        seeText(SEEDED_TOP_NAME)

        pressBackUnconditionally()
        Thread.sleep(LEAVE_MS)
        assertFalse("back from Matches should leave the app", appInFront)
    }

    private companion object {
        const val LEAVE_MS = 1_000L
    }
}
