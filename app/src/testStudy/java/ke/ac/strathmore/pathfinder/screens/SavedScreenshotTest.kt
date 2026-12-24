package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Recommendation
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * Saved: families and the timeline, a timeline with nothing saved, an earlier run in its sheet, and the empty state.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class SavedScreenshotTest(look: Look) : ScreenTest(look) {

    private fun seedTwoRuns() {
        seedRun(
            createdAt = OCT_19 - 6 * DAY,
            profile = PROFILE.copy(skills = linkedSetOf("Python", "SQL", "JavaScript", "HTML/CSS")),
            results = listOf(
                Recommendation("Web Developer", 38, listOf("JavaScript", "HTML/CSS")),
                Recommendation("Data/AI", 32, listOf("Python", "SQL")),
                Recommendation("DevOps/Cloud", 12),
                Recommendation("Systems/Embedded", 9),
                Recommendation("Mobile Developer", 6),
                Recommendation("Game/Graphics", 3),
            ),
        )
        seedRun()
    }

    @Test
    fun familiesAndTimeline() {
        seedTwoRuns()
        seedSaved("Data/AI", 38, OCT_19 - 6 * DAY)
        seedSaved("Game/Graphics", 4, OCT_19 - 6 * DAY)
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.savedFragment)
        shot("saved_list")
    }

    @Test
    fun nothingSaved() {
        seedTwoRuns()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.savedFragment)
        shot("saved_nothing_saved")
    }

    @Test
    fun runSheet() {
        seedTwoRuns()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.savedFragment)
        tapText("13 Oct 2026")
        // Per flavour: play's two models are newer than the seeded runs' model, so its sheet says "earlier version".
        flavourShot("saved_run_sheet")
    }

    @Test
    fun empty() {
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.savedFragment)
        shot("saved_empty")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
