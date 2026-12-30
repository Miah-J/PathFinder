package ke.ac.strathmore.pathfinder.screens

import android.view.View
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.navigation.findNavController
import ke.ac.strathmore.pathfinder.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What Journey does: the replay, the chart as TalkBack uses it, removing a family with Undo, and where it leads. */
@RunWith(RobolectricTestRunner::class)
@Suppress("TooManyFunctions") // One screen, one test each for what it does.
class JourneyTest : JourneyScreenTest(Look.LIGHT_200) {

    private val chart get() = compose.onNodeWithContentDescription(app.getString(R.string.journey_chart_desc))

    private fun open(runs: Int = 4) {
        seedJourney(runs, MODEL_VERSION)
        launch()
        openJourney()
    }

    private fun shownRun(): String? = chart.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    private fun reveal(text: String) =
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test
    fun noReplayWithAnimationsRemoved() {
        open()
        assertFalse(compose.isDescribed(app.getString(R.string.journey_replay_desc)))
        assertTrue(shownRun(), shownRun().orEmpty().startsWith("Run 4 of 4, 19 Oct 2026."))
    }

    @Test
    fun replayStepsThroughTheRunsAndEndsOnTheLatest() {
        setAnimatorScale(1f)
        open()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(app.getString(R.string.journey_replay_desc)).performClick()
        compose.mainClock.advanceTimeBy(STEP_MS / 2)
        assertTrue(shownRun(), shownRun().orEmpty().startsWith("Run 1 of 4"))
        assertTrue(compose.isDescribed(app.getString(R.string.journey_replay_stop_desc)))
        compose.mainClock.advanceTimeBy(STEP_MS * 2)
        assertTrue(shownRun(), shownRun().orEmpty().startsWith("Run 2 of 4"))
        compose.mainClock.advanceTimeBy(STEP_MS * 4)
        assertTrue(shownRun(), shownRun().orEmpty().startsWith("Run 4 of 4"))
        assertTrue(compose.isDescribed(app.getString(R.string.journey_replay_desc)))
    }

    @Test
    fun noReplayForOneRun() {
        setAnimatorScale(1f)
        open(runs = 1)
        assertFalse(compose.isDescribed(app.getString(R.string.journey_replay_desc)))
    }

    @Test
    fun talkBackStepsThroughTheRunsAndOpensOne() {
        open(runs = 7)
        chart.performSemanticsAction(SemanticsActions.SetProgress) { step -> step(0f) }
        compose.waitForIdle()
        assertTrue(shownRun(), shownRun().orEmpty().startsWith("Run 1 of 7, 13 Oct 2026."))
        // TalkBack's double tap, not a touch: that would pick the run under the finger.
        chart.performSemanticsAction(SemanticsActions.OnClick)
        // The oldest run is past the cut: the list opens and brings it on screen, marked as selected.
        val row = hasText("13 Oct 2026", substring = true) and hasClickAction()
        compose.waitUntil(WAIT_MS) { compose.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(row).assertIsDisplayed().assertIsSelected()
    }

    /** The menu's entries are also actions of the row itself, the one TalkBack stops at. */
    @Test
    fun aSavedFamilysMenuIsInTalkBacksActions() {
        seedSaved("Web Developer", 35)
        open()
        reveal(WEB)
        val row = compose.onNode(hasText(WEB) and hasText("saved", substring = true) and hasClickAction())
        val actions = row.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        assertEquals(listOf(R.string.compare, R.string.remove_from_saved).map(app::getString), actions.map { it.label })
    }

    @Test
    fun removingAFamilyCanBeUndone() {
        seedSaved("Web Developer", 35)
        open()
        val more = app.getString(R.string.saved_more, WEB)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(more))
        compose.onNodeWithContentDescription(more).performClick()
        compose.onNodeWithText(app.getString(R.string.remove_from_saved)).performClick()
        compose.waitUntil(WAIT_MS) { vm.saved.value.isEmpty() }
        // Settling first would let the snackbar's time run out.
        tap(R.string.undo)
        compose.waitForIdle()
        assertEquals(35, vm.saved.value.single().score)
        assertTrue(compose.isDescribed(more))
    }

    @Test
    fun leadsToAFamilyAndToSkills() {
        seedSaved("Web Developer", 35)
        open()
        reveal(app.getString(R.string.update_skills))
        compose.onNodeWithText(app.getString(R.string.update_skills)).performClick()
        settle()
        assertEquals(R.id.skillsFragment, here())
        onActivity { it.findNavController(R.id.nav_host).popBackStack() }
        // Back where it was, at the end of the list.
        compose.waitUntil(WAIT_MS) { compose.isShown(app.getString(R.string.update_skills)) }
        reveal(WEB)
        compose.onNode(hasText(WEB) and hasText("saved", substring = true) and hasClickAction()).performClick()
        settle()
        assertEquals(R.id.familyPagerFragment, here())
    }

    @Test
    fun theLastControlClearsTheBottomBar() {
        open(runs = 7)
        val label = app.getString(R.string.update_skills)
        reveal(label)
        compose.waitForIdle()
        val button = compose.onNodeWithText(label).assertIsDisplayed().assertHeightIsAtLeast(48.dp).fetchSemanticsNode()
        onActivity { activity ->
            val bar = IntArray(2).also { activity.findViewById<View>(R.id.nav_bar).getLocationInWindow(it) }
            assertTrue("it is behind the bottom bar", button.boundsInWindow.bottom <= bar[1])
            assertEquals("part of it is cut off", button.size.height.toFloat(), button.boundsInWindow.height, 1f)
        }
    }

    private fun here(): Int? {
        var id: Int? = null
        onActivity { id = it.findNavController(R.id.nav_host).currentDestination?.id }
        return id
    }

    private companion object {
        const val STEP_MS = 400L
        const val WEB = "Web development"
    }
}
