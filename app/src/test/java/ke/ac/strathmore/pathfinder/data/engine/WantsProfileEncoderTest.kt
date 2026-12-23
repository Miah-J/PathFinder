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

    /**
     * What the Interests step stores (a Profile: skills and wants as option names, education as its id) encodes to the
     * same row as the Python encoder, for every golden request the app could send: wants given, nothing unknown, years
     * whole, and an option under two questions sent under both. The wants model scores that row exactly as
     * scikit-learn does (WantsTreeModelTest), so the phone's scores for such a profile equal the Python reference.
     */
    @Test
    fun theInterestsStepsProfileEncodesLikePython() {
        val out = DoubleArray(model.columns.size)
        var checked = 0
        for ((i, p) in golden.profiles.withIndex()) {
            val profile = asAppProfile(p) ?: continue
            val expected = DoubleArray(model.columns.size).also { row ->
                p.ones.forEach { row[it] = 1.0 }
                row[yearsAt] = p.years
            }
            encoder.encode(profile, out)
            assertArrayEquals("profile $i: $profile", expected, out, 0.0)
            checked++
        }
        assertTrue("checked $checked profiles", checked >= MIN_APP_SHAPED)
    }

    /** [p] as the app would hold it, or null when the app could never send that request. */
    private fun asAppProfile(p: GoldenProfile): Profile? {
        val haves = p.answers.filterKeys { it != "EdLevel" }
        val education = p.answers["EdLevel"]?.firstOrNull()
        val educationId = education?.let { e -> SkillCatalog.education.firstOrNull { it.surveyValue == e }?.id }
        // The app sends an option that sits under two questions (Supabase) under both, so each list names it twice.
        val split = { lists: Map<String, List<String>> ->
            lists.values.flatten().groupingBy { it }.eachCount()
                .any { (name, n) -> catalog.option(name)?.columns?.size == 2 && n != 2 }
        }
        val appShaped = p.ignored.isEmpty() && p.wants.values.flatten().isNotEmpty() &&
            p.yearsCode == Math.floor(p.yearsCode) && (education == null || educationId != null) &&
            haves.keys.all { "HaveWorkedWith" in it } && p.wants.keys.all { "WantToWorkWith" in it } &&
            !split(haves) && !split(p.wants)
        if (!appShaped) return null
        return Profile(
            educationId,
            p.yearsCode.toInt(),
            haves.values.flatten().toCollection(LinkedHashSet()),
            p.wants.values.flatten().toCollection(LinkedHashSet())
        )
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

    private companion object {
        /** Golden requests the app could send; about 190 of the 200 are. */
        const val MIN_APP_SHAPED = 100
    }
}
