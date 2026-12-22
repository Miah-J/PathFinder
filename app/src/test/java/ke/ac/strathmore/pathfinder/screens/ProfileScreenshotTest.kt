package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * Profile: matches up to date, answers changed since the run, and before the first run. About PathFinder shows the
 * app version, which differs by flavour, so each flavour has its own goldens.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ProfileScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun upToDate() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.profileFragment)
        flavourShot("profile_up_to_date")
    }

    @Test
    fun answersChanged() {
        seedRun()
        launch()
        vm.setSkill("Docker", true)
        navigate(R.id.matchesFragment)
        navigate(R.id.profileFragment)
        flavourShot("profile_answers_changed")
    }

    @Test
    fun beforeFirstRun() {
        launch()
        vm.setEducation("bach")
        vm.setSkill("Kotlin", true)
        navigate(R.id.profileFragment)
        flavourShot("profile_before_first_run")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
