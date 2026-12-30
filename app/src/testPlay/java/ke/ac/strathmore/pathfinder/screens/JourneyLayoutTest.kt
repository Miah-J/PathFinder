package ke.ac.strathmore.pathfinder.screens

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.fragment.NavHostFragment
import ke.ac.strathmore.pathfinder.MainActivity
import ke.ac.strathmore.pathfinder.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Where things sit on Journey: clear of the status bar however the screen was made, and still while it replays. */
@RunWith(RobolectricTestRunner::class)
class JourneyLayoutTest : JourneyScreenTest(Look.LIGHT_100) {

    private fun open() {
        seedJourney(count = 4, MODEL_VERSION)
        launch()
        openJourney()
    }

    /** What the screen on show pads its top by when the status bar is [STATUS_BAR] tall. */
    private fun topPadding(): Int {
        var top = -1
        onActivity { activity ->
            val bars = Insets.of(0, STATUS_BAR, 0, 0)
            ViewCompat.dispatchApplyWindowInsets(
                activity.window.decorView,
                WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.systemBars(), bars).build()
            )
            val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host) as NavHostFragment
            top = host.childFragmentManager.fragments.single().requireView().paddingTop
        }
        return top
    }

    private fun recreate(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        onActivity(MainActivity::recreate)
        waitForJourney()
    }

    @Test
    fun theTitleClearsTheStatusBarWhenOpened() {
        open()
        assertEquals(STATUS_BAR, topPadding())
    }

    @Test
    fun theTitleClearsTheStatusBarAfterAThemeChange() {
        open()
        recreate("+night")
        assertEquals(STATUS_BAR, topPadding())
    }

    @Test
    fun theTitleClearsTheStatusBarAfterARotation() {
        open()
        recreate("+land")
        assertEquals(STATUS_BAR, topPadding())
    }

    @Test
    fun nothingMovesWhileItReplays() = assertStillWhileReplaying()

    @Test
    fun nothingMovesWhileItReplaysAtLargerText() {
        RuntimeEnvironment.setFontScale(1.15f)
        assertStillWhileReplaying()
    }

    @Test
    fun nothingMovesWhileItReplaysAtLargestText() {
        RuntimeEnvironment.setFontScale(2f)
        assertStillWhileReplaying()
    }

    private fun assertStillWhileReplaying() {
        setAnimatorScale(1f)
        open()
        val button = compose.boundsOf(app.getString(R.string.journey_replay_desc))
        val chart = compose.boundsOf(app.getString(R.string.journey_chart_desc))
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(app.getString(R.string.journey_replay_desc)).performClick()
        compose.mainClock.advanceTimeBy(HALF_A_STEP_MS)
        assertEquals(button, compose.boundsOf(app.getString(R.string.journey_replay_stop_desc)))
        assertEquals(chart, compose.boundsOf(app.getString(R.string.journey_chart_desc)))
    }

    private companion object {
        const val STATUS_BAR = 60
        const val HALF_A_STEP_MS = 200L
    }
}

private fun ComposeTestRule.boundsOf(description: String): Rect =
    onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot
