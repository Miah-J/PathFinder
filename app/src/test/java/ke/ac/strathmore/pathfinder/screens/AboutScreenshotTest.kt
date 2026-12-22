package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/** About you (step 1 of 3): nothing answered yet, then both answers given. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class AboutScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun empty() {
        launch()
        navigate(R.id.aboutFragment)
        flavourShot("about_empty")
    }

    // Opens with an education chosen, with animations removed (every look here): the case that used to crash
    // in DrawableContainer.animate (SelectorFadeTest).
    @Test
    fun answered() {
        launch()
        vm.setEducation("some")
        vm.setYears(2)
        navigate(R.id.aboutFragment)
        flavourShot("about_answered")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
