package ke.ac.strathmore.pathfinder

import java.io.File
import ke.ac.strathmore.pathfinder.data.FamilyFacts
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
    fun theScreensQuoteTheOnDeviceModelsTrainingData() {
        val facts = FamilyFacts(File("src/play/assets/family_facts.json").readText())
        val families = listOf("Data/AI", "DevOps/Cloud", "Game/Graphics", "Mobile Developer", "Systems/Embedded",
            "Web Developer")
        val rows = families.sumOf { facts.trainRows(it)!! }
        val integers = File("src/play/res/values/integers.xml").readText()
        assertTrue(integers.contains("name=\"pf_model_train_rows\">$rows<"))

        // Every shared line that names survey years needs a play version that names the on-device models' years.
        val years = "${facts.surveyYears.min()}(–| to )${facts.surveyYears.max()}"
        val yearRange = Regex("""name="(\w+)">[^<]*\d{4}(–| to )\d{4}""")
        val shared = yearRange.findAll(File("src/main/res/values/strings.xml").readText())
            .map { it.groupValues[1] }.toList()
        val play = File("src/play/res/values/strings.xml").readText()
        assertTrue(shared.isNotEmpty())
        for (name in shared) assertTrue(name, Regex("name=\"$name\">[^<]*$years").containsMatchIn(play))
    }

    @Test
    fun thePlayManifestRemovesTheInternetPermission() {
        // Matching runs on the phone, so the public app asks for no internet access.
        val manifest = File("src/play/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.INTERNET\" tools:node=\"remove\""))
    }
}
