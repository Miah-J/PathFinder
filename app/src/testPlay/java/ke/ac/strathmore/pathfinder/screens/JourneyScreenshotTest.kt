package ke.ac.strathmore.pathfinder.screens

import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Repository
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * Journey, the public app's Saved: seven runs and the end of the list, a run picked on the chart, one run, more than
 * twelve runs, runs by two models with one that can't be read, a run in its sheet, and the empty state.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Suppress("TooManyFunctions") // One screen, one test each for its states.
class JourneyScreenshotTest(look: Look) : JourneyScreenTest(look) {

    private val model get() = requireNotNull(Repository(app).calibration.modelVersion)

    private fun open() {
        launch()
        openJourney()
    }

    private fun journeyShot(name: String) {
        compose.waitForIdle()
        shot("play_journey_$name")
    }

    private fun reveal(text: Int, vararg args: Any) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(app.getString(text, *args)))
    }

    @Test
    fun sevenRuns() {
        seedJourney(count = 7, model)
        seedSaved("Data/AI", 38, OCT_19 - 3 * DAY)
        seedSaved("Web Developer", 35, OCT_19 - DAY)
        open()
        journeyShot("seven_runs")
        reveal(R.string.update_skills)
        journeyShot("seven_runs_end")
        reveal(R.string.runs_show_all, 7)
        compose.onNodeWithText(app.getString(R.string.runs_show_all, 7)).performClick()
        reveal(R.string.update_skills)
        journeyShot("seven_runs_all")
    }

    @Test
    fun pickedRun() {
        seedJourney(count = 7, model)
        open()
        // Just past the middle of the chart, which starts after the score labels: the fourth run.
        compose.onNodeWithContentDescription(app.getString(R.string.journey_chart_desc))
            .performTouchInput { click(percentOffset(PICK_X, PICK_Y)) }
        journeyShot("picked_run")
    }

    @Test
    fun oneRun() {
        seedJourney(count = 1, model)
        open()
        journeyShot("one_run")
    }

    @Test
    fun moreThanTwelveRuns() {
        seedJourney(count = 14, model)
        open()
        journeyShot("twelve_runs")
    }

    @Test
    fun twoModelsAndADamagedRun() {
        seedJourney(count = 6, model, earlier = 3)
        seedDamagedRun(createdAt = OCT_19 - DAY / 2, model)
        seedSaved("Data/AI", 34, OCT_19 - 4 * DAY)
        open()
        journeyShot("two_models")
        reveal(R.string.update_skills)
        journeyShot("two_models_end")
    }

    /** With animations on, the title has "Replay" beside it, or under it at large text. */
    @Test
    fun replayButton() {
        setAnimatorScale(1f)
        seedJourney(count = 7, model)
        open()
        journeyShot("replay")
    }

    @Test
    fun runSheet() {
        seedJourney(count = 2, model)
        open()
        val header = app.getString(
            R.string.journey_run_header, "18 Oct 2026", app.resources.getQuantityString(R.plurals.skills_count, 6, 6)
        )
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(header))
        compose.onNodeWithText(header).performClick()
        journeyShot("run_sheet")
    }

    @Test
    fun empty() {
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.savedFragment)
        compose.waitUntil(WAIT_MS) { compose.isShown(app.getString(R.string.empty_title)) }
        journeyShot("empty")
    }

    companion object {
        private const val PICK_X = 0.57f
        private const val PICK_Y = 0.4f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
