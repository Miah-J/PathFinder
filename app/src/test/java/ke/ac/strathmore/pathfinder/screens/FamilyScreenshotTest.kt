package ke.ac.strathmore.pathfinder.screens

import androidx.core.os.bundleOf
import ke.ac.strathmore.pathfinder.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/**
 * Career family: the closest match's page, its feedback reasons after "Not really", and the thanks. Play words the
 * O*NET credit and "Talk it through" for everyone, so the screens that show them have a golden per flavour.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class FamilyScreenshotTest(look: Look) : ScreenTest(look) {

    @Test
    fun closestMatch() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.familyFragment, bundleOf("family" to "Data/AI"))
        shot("family_top")
    }

    @Test
    fun skillsToBuild() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.familyFragment, bundleOf("family" to "Web Developer"))
        scrollTo(R.id.fits)
        flavourShot("family_skills")
    }

    @Test
    fun feedbackReasons() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.familyFragment, bundleOf("family" to "Data/AI"))
        scrollTo(R.id.feedback)
        tap(R.string.fb_no)
        scrollTo(R.id.feedback)
        flavourShot("family_feedback_reasons")
    }

    @Test
    fun feedbackThanks() {
        seedRun()
        launch()
        navigate(R.id.matchesFragment)
        navigate(R.id.familyFragment, bundleOf("family" to "Data/AI"))
        scrollTo(R.id.feedback)
        tap(R.string.fb_yes)
        scrollTo(R.id.feedback)
        flavourShot("family_feedback_thanks")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters() = looks()
    }
}
