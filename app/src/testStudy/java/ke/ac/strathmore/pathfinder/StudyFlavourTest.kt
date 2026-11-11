package ke.ac.strathmore.pathfinder

import org.junit.Assert.assertEquals
import org.junit.Test

/** The study flavour is the participant build: 0.5.0's id and version, and the study only with a key. */
class StudyFlavourTest {

    @Test
    fun theStudyIsAvailableExactlyWhenTheBuildCarriesAKey() {
        assertEquals(BuildConfig.STUDY_API_KEY.isNotEmpty(), StudyFeature.available)
    }

    @Test
    fun theStudyBuildKeepsTheParticipantIdAndVersion() {
        assertEquals("ke.ac.strathmore.pathfinder", BuildConfig.APPLICATION_ID)
        assertEquals(3, BuildConfig.VERSION_CODE)
        assertEquals("0.5.0", BuildConfig.VERSION_NAME)
    }
}
