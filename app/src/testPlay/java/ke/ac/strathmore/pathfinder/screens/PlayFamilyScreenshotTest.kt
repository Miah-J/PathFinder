package ke.ac.strathmore.pathfinder.screens

import androidx.core.os.bundleOf
import ke.ac.strathmore.pathfinder.R
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.Repository
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * Career family version 2 and the Route planner, which only play shows: the pager on the closest match and on a
 * later family, the planner, and its empty state.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PlayFamilyScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun pagerClosestMatch() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.familyPagerFragment, bundleOf("family" to "Data/AI"))
        shot("play_family_pager_top")
    }

    @Test
    fun pagerLaterFamily() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.familyPagerFragment, bundleOf("family" to "Web Developer"))
        shot("play_family_pager_web")
    }

    @Test
    fun planner() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.plannerFragment, bundleOf("family" to "Data/AI"))
        shot("play_planner")
    }

    @Test
    fun plannerEmpty() {
        // Follow the plan until no skill adds more than a point, so the run's answers leave nothing to plan.
        val profile = runBlocking {
            Repository(app).withEngine { engine ->
                var p = PROFILE
                repeat(MAX_ADDED) {
                    val step = engine.plan(p, FAMILY, steps = 1).firstOrNull()?.takeIf { it.gain > 1.0 }
                        ?: return@withEngine p
                    p = Profile(p.educationId, p.years, LinkedHashSet(p.skills + step.skill))
                }
                p
            }
        }
        seedRun(profile = requireNotNull(profile))
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.plannerFragment, bundleOf("family" to FAMILY))
        shot("play_planner_empty")
    }

    companion object {
        private const val FAMILY = "Game/Graphics"
        private const val MAX_ADDED = 40

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
