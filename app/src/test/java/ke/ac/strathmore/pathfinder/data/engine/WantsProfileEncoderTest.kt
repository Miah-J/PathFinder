package ke.ac.strathmore.pathfinder.data.engine

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.File
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The encoder on the play flavour's wants model (src/play/assets/model_wants.pfm) against the Python one:
 * encoder_golden_play_wants.json holds 200 requests, each with its wants, and the row features.encode_profile gives.
 */
class WantsProfileEncoderTest {

    private class Golden(val columns: List<String>, val profiles: List<GoldenProfile>)

    private class GoldenProfile(
        val answers: Map<String, List<String>>,
        @SerializedName("years_code") val yearsCode: Double,
        val wants: Map<String, List<String>>,
        val ones: List<Int>,
        val years: Double,
        val ignored: List<String>
    )

    private val model = TreeModel.read(File("src/play/assets/model_wants.pfm").readBytes())
    private val noWants = TreeModel.read(File("src/play/assets/model.pfm").readBytes())
    private val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
    private val golden =
        Gson().fromJson(File("src/test/resources/encoder_golden_play_wants.json").readText(), Golden::class.java)
    private val encoder = ProfileEncoder(model.columns, catalog)
    private val yearsAt = model.columns.indexOf("YearsCode")

    @Test
    fun everyGoldenProfileEncodesLikePython() {
        assertEquals(model.columns, golden.columns)
        assertEquals(200, golden.profiles.size)
        val out = DoubleArray(model.columns.size)
        for ((i, p) in golden.profiles.withIndex()) {
            val expected = DoubleArray(model.columns.size).also { row ->
                p.ones.forEach { row[it] = 1.0 }
                row[yearsAt] = p.years
            }
            val ignored = encoder.encodeAnswers(p.answers, p.yearsCode, out, p.wants)
            assertArrayEquals("profile $i: ${p.answers} ${p.wants}", expected, out, 0.0)
            assertEquals("profile $i ignored", p.ignored, ignored)
        }
    }

    @Test
    fun theGoldenSetCoversTheWantCases() {
        val profiles = golden.profiles
        assertTrue("Interests answered with no pick", profiles.any { p -> p.wants.values.all { it.isEmpty() } })
        assertTrue("an unknown want", profiles.any { p -> "Not a real skill" in p.wants.values.flatten() })
        assertTrue("a have question sent as a want", profiles.any { p -> p.wants.keys.any { "HaveWorkedWith" in it } })
        assertTrue("a want question sent as a have",
            profiles.any { p -> p.answers.keys.any { "WantToWorkWith" in it } })
    }

    @Test
    fun aProfilesWantsSetTheWantColumnsOfEachOfItsQuestions() {
        val profile = Profile(null, 3, linkedSetOf("Python"), linkedSetOf("Supabase", "Rust"))
        val out = DoubleArray(model.columns.size)
        encoder.encode(profile, out)
        val ones = model.columns.filterIndexed { i, name -> out[i] == 1.0 && name != "YearsCode" }
        assertEquals(
            listOf("LanguageHaveWorkedWith_Python", "LanguageWantToWorkWith_Rust", "DatabaseWantToWorkWith_Supabase",
                "PlatformWantToWorkWith_Supabase", "EdLevel_Unknown").sorted(),
            ones.sorted()
        )
        assertTrue("no want column is ever missing", out.none { it.isNaN() })
        assertTrue(encoder.readsWants)
    }

    @Test
    fun theNoWantsModelIgnoresWants() {
        val plain = ProfileEncoder(noWants.columns, catalog)
        val with = DoubleArray(noWants.columns.size)
        val without = DoubleArray(noWants.columns.size)
        plain.encode(Profile(null, 3, linkedSetOf("Python"), linkedSetOf("Rust")), with)
        plain.encode(Profile(null, 3, linkedSetOf("Python")), without)
        assertArrayEquals(without, with, 0.0)
        assertEquals(false, plain.readsWants)
    }
}
