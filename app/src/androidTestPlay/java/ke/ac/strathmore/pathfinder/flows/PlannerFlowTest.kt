package ke.ac.strathmore.pathfinder.flows

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withParent
import androidx.test.espresso.matcher.ViewMatchers.withText
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.engine.PlanStep
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The Route planner (play): open the closest family, Plan this route, mark the first stop Done, and update the matches
 * from the snackbar. Done adds the skill to the answers, and the new run moves the family's score by the gain the stop
 * showed (within a point, since both are rounded).
 */
class PlannerFlowTest(look: Look) : FlowTest(look) {
    @Test
    fun doneOnAStopThenUpdateMovesTheScoreByItsGain() {
        seedRun()
        launch()
        openEarlierResults()
        val first = firstStop()
        val label = vm.repo.skillCatalog.label(first.skill)

        tap(R.id.explore)
        // The page sets the name with a no-break space before "&" (inlineName), so wait on the button instead.
        see(R.id.btn_plan)
        tap(R.id.btn_plan)
        seeText(R.string.planner_title)

        onView(allOf(withId(R.id.btn_done), isDescendantOfA(stopShowing(label)))).perform(reveal(), click())
        seeText(str(R.string.planner_added, label))
        assertTrue("Done adds ${first.skill} to the answers", first.skill in vm.draft.value.skills)

        tapText(R.string.profile_update)
        waitForText(R.string.matches_title)
        val expected = first.scoreAfter.roundToInt()
        waitForScore(FAMILY) { abs(it - expected) <= 1 }
        assertTrue("${first.skill} is in the new run's answers", first.skill in vm.runProfile.value?.skills.orEmpty())
    }

    /** The planner's first stop, worked out the way the screen does: today's model on the run's answers. */
    private fun firstStop(): PlanStep {
        val profile: Profile = vm.runProfile.value ?: PROFILE
        val step = runBlocking { vm.repo.withEngine(profile) { it.plan(profile, FAMILY).firstOrNull() } }
        return requireNotNull(step) { "The model planned nothing for $FAMILY" }
    }

    /** The stop card (a child of the route's stop list) whose name is [label]. */
    private fun stopShowing(label: String) = allOf(withParent(withId(R.id.stops)), hasDescendant(withText(label)))

    /** Waits for the matches on screen to give [family] a score that passes [ok]. */
    private fun waitForScore(family: String, ok: (Int) -> Boolean) {
        val deadline = System.currentTimeMillis() + WAIT_MS
        var last: Int? = null
        while (System.currentTimeMillis() < deadline) {
            last = vm.scoreFor(family)
            if (last != null && ok(last)) return
            Thread.sleep(POLL_MS)
        }
        fail("$family scored $last after the update")
    }

    private companion object {
        const val FAMILY = "Data/AI"
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L
    }
}
