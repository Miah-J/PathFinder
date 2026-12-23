package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * The Interests step, which only play shows: on arrival (every pick kept), answered (a pick left behind and one to
 * try), a search with no match, and Profile's "Want to work with" row.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PlayInterestsScreenshotTest(look: Look) : ScreenTest(look) {

    private fun threePicks() {
        vm.setEducation("some")
        vm.setYears(2)
        listOf("Python", "SQL", "JavaScript").forEach { vm.setSkill(it, true) }
    }

    @Test
    fun arrival() {
        launch()
        threePicks()
        navigate(R.id.interestsFragment)
        shot("play_interests_first")
    }

    @Test
    fun answered() {
        launch()
        threePicks()
        vm.setWants(linkedSetOf("Python", "JavaScript", "Rust"))
        navigate(R.id.interestsFragment)
        shot("play_interests_answered")
    }

    @Test
    fun searchWithNoMatch() {
        launch()
        threePicks()
        navigate(R.id.interestsFragment)
        type("zzzz")
        shot("play_interests_no_match")
    }

    @Test
    fun profileWithWants() {
        seedRun(profile = PROFILE.copy(wants = linkedSetOf("Rust", "Docker", "Kubernetes")))
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.profileFragment)
        scrollTo(R.id.wants_item)
        shot("play_profile_wants")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
