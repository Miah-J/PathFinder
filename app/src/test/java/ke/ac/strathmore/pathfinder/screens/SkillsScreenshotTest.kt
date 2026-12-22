package ke.ac.strathmore.pathfinder.screens

import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/** Skills (step 2 of 3): no picks, three picks (the button wakes), and a search with no match. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class SkillsScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun nothingPicked() {
        launch()
        vm.setEducation("some")
        vm.setYears(2)
        navigate(R.id.skillsFragment)
        flavourShot("skills_none")
    }

    @Test
    fun threePicked() {
        launch()
        vm.setEducation("some")
        vm.setYears(2)
        listOf("Python", "SQL", "JavaScript").forEach { vm.setSkill(it, true) }
        navigate(R.id.skillsFragment)
        flavourShot("skills_three")
    }

    @Test
    fun searchWithNoMatch() {
        launch()
        vm.setEducation("some")
        vm.setYears(2)
        navigate(R.id.skillsFragment)
        type("zzzz")
        flavourShot("skills_no_match")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
