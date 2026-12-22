package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import org.junit.Ignore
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
        shot("about_empty")
    }

    // Crashes with animations removed: opening About with an education already chosen divides by zero in
    // DrawableContainer.animate. The drawable started a 150 ms selector fade when it was created;
    // gateSelectorFades then sets the fade to 0 and the next state change divides by it. Enable once fixed.
    @Ignore("About with an answer crashes when animations are removed; see the comment above")
    @Test
    fun answered() {
        launch()
        vm.setEducation("some")
        vm.setYears(2)
        navigate(R.id.aboutFragment)
        shot("about_answered")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
