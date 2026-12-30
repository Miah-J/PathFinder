package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.AppViewModel.MatchState
import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * Matches: results, a row opened in place, the score sheet, the answers-changed banner, the loading state (Matching),
 * and the empty state. The error states differ by flavour (testStudy, testPlay).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class MatchesScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun results() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        flavourShot("matches_results")
    }

    @Test
    fun rowOpen() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        tapText("Web development")
        flavourShot("matches_row_open")
    }

    @Test
    fun scoreSheet() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        tap(R.string.score_explain)
        flavourShot("matches_score_sheet")
    }

    @Test
    fun answersChanged() {
        seedRun()
        launch()
        vm.setSkill("Docker", true)
        navigate(R.id.matchesFragment)
        flavourShot("matches_answers_changed")
    }

    @Test
    fun loading() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        vm.matchState.value = MatchState.Running(1)
        flavourShot("matching_loading")
    }

    @Test
    fun empty() {
        launch()
        navigate(R.id.matchesFragment)
        flavourShot("matches_empty")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
