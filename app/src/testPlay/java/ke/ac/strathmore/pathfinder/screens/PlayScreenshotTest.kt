package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * The state only the play flavour reaches: the damaged-model error, play's only failure, since matching needs no
 * connection.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PlayScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun errorModelDamaged() {
        launch()
        navigate(R.id.matchesFragment)
        vm.failAs(online = true, modelDamaged = true)
        shot("play_matches_error_model")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
