package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import ke.ac.strathmore.pathfinder.R
import org.hamcrest.Matchers.allOf
import org.junit.rules.ExternalResource

/** The Saved tab for the flows both flavours share. Play's counterpart looks into Compose. */
class SavedTab : ExternalResource() {

    /** The saved family [name] is listed. */
    fun lists(name: String) {
        onView(allOf(shows(name), isDescendantOfA(withId(R.id.saved_list))))
            .perform(reveal()).check(matches(isDisplayed()))
    }
}
