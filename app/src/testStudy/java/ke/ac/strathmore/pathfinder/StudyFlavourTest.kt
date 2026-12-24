package ke.ac.strathmore.pathfinder

import ke.ac.strathmore.pathfinder.data.MATCHER_REMOTE
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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

    @Test
    fun matchesStillGoToTheRemoteModel() {
        assertEquals(MATCHER_REMOTE, BuildConfig.MATCHER)
        assertFalse(matchingIsLocal)
    }

    @Test
    fun compareIsNotOffered() {
        // The study build has no model on the phone, so nothing there may lead to Compare.
        assertTrue(File("src/main/res/values/bools.xml").readText().contains("<bool name=\"pf_compare\">false</bool>"))
        assertFalse(File("src/study/res/values/bools.xml").exists())
    }

    @Test
    fun thePrivacyScreenIsNotOffered() {
        // It says nothing leaves the phone, which is not true for a study participant.
        assertTrue(File("src/main/res/values/bools.xml").readText().contains("<bool name=\"pf_privacy\">false</bool>"))
    }
}
