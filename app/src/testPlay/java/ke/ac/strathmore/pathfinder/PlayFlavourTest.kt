package ke.ac.strathmore.pathfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The play flavour is the public app: never the study, never a study key, installed beside the study app. */
class PlayFlavourTest {

    @Test
    fun theStudyIsNeverAvailable() {
        assertFalse(StudyFeature.available)
    }

    @Test
    fun theBuildCarriesNoStudyKey() {
        assertEquals("", BuildConfig.STUDY_API_KEY)
    }

    @Test
    fun thePlayBuildHasItsOwnIdAndVersion() {
        assertEquals("ke.ac.strathmore.pathfinder.play", BuildConfig.APPLICATION_ID)
        assertEquals("0.6.0-dev", BuildConfig.VERSION_NAME)
    }
}
