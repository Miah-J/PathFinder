package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * States only the study flavour reaches: the two error copies (no connection, server unreachable) and the offline
 * states of Matches, Saved and Profile.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class StudyScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun errorOffline() {
        launch()
        navigate(R.id.matchesFragment)
        vm.failAs(online = false)
        shot("study_matches_error_offline")
    }

    @Test
    fun errorOnline() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        vm.failAs(online = true)
        shot("study_matches_error_online")
    }

    @Test
    fun matchesOffline() {
        setOnline(false)
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        shot("study_matches_offline")
    }

    @Test
    fun savedOffline() {
        setOnline(false)
        seedRun()
        seedSaved("Data/AI", 40)
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.savedFragment)
        shot("study_saved_offline")
    }

    @Test
    fun profileOfflineWithChanges() {
        setOnline(false)
        seedRun()
        launch()
        vm.setSkill("Docker", true)
        navigate(R.id.matchesFragment)
        navigate(R.id.profileFragment)
        shot("study_profile_offline")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
