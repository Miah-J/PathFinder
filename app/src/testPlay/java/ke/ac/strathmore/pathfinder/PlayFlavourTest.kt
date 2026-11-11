package ke.ac.strathmore.pathfinder

import java.io.File
import ke.ac.strathmore.pathfinder.data.MATCHER_LOCAL
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun matchesRunOnThePhone() {
        assertEquals(MATCHER_LOCAL, BuildConfig.MATCHER)
        assertTrue(matchingIsLocal)
    }

    @Test
    fun thePlayManifestRemovesTheInternetPermission() {
        // Matching runs on the phone, so the public app asks for no internet access (review focus 3 of track F).
        val manifest = File("src/play/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.INTERNET\" tools:node=\"remove\""))
    }
}
