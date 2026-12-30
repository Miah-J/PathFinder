package ke.ac.strathmore.pathfinder

import android.app.Application
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import java.io.File
import ke.ac.strathmore.pathfinder.data.FamilyFacts
import ke.ac.strathmore.pathfinder.data.MATCHER_LOCAL
import ke.ac.strathmore.pathfinder.data.matchingIsLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The play flavour is the public app: never the study, never a study key, installed beside the study app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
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
        assertEquals("io.github.miah_j.pathfinder", BuildConfig.APPLICATION_ID)
        assertEquals("1.0.0", BuildConfig.VERSION_NAME)
        assertEquals(4, BuildConfig.VERSION_CODE)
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
    fun noLineNamesTheCareersOfficeOrATeam() {
        // Anyone can install play. The study lines are left out: they show only with a study key, which play lacks.
        val app = ApplicationProvider.getApplicationContext<Application>()
        val lines = R.string::class.java.fields
            .filter { it.declaringClass == R.string::class.java && !it.name.startsWith("study_") }
            .associate { it.name to app.getString(it.getInt(null)) }
        assertTrue(lines.containsKey("matches_note"))
        val wrong = lines.filterValues { it.contains("Careers Office") || it.contains("PathFinder team") }
        assertEquals(emptyMap<String, String>(), wrong)
    }

    @Test
    fun theBuiltAppAsksForNothingButTheNetworkState() {
        // The merged manifest, as the built app has it: a library's permission counts too. Privacy and your data
        // says there is no internet permission.
        val app = ApplicationProvider.getApplicationContext<Application>()
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val android = info.requestedPermissions.orEmpty().filter { it.startsWith("android.permission.") }
        assertEquals(listOf("android.permission.ACCESS_NETWORK_STATE"), android)
    }
}
