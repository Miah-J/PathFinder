package ke.ac.strathmore.pathfinder.screens

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/** Welcome for someone new and for a returning user. Its name and note differ by flavour. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class WelcomeScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun newUser() {
        launch()
        flavourShot("welcome_new")
    }

    @Test
    fun returningUser() {
        seedRun()
        launch()
        flavourShot("welcome_returning")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
