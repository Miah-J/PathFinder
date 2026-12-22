package ke.ac.strathmore.pathfinder.data.engine

import com.google.gson.Gson
import java.io.File
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.data.toRequest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phone's profile encoder against the Python one: encoder_golden_play.json holds 200 requests and the row
 * features.encode_profile gives each for the play flavour's no-wants model (src/play/assets/model.pfm), as the
 * positions of its ones plus years. It replaced the shipped model's encoder_golden.json on 22 Dec 2026, whose model
 * file is no longer in the app; the two have the same 266 columns.
 */
class ProfileEncoderTest {

    private class Golden(
        val columns: List<String>,
        @com.google.gson.annotations.SerializedName("options_under_two_questions") val twice: List<String>,
        val profiles: List<GoldenProfile>
    )

    private class GoldenProfile(
        val answers: Map<String, List<String>>,
        @com.google.gson.annotations.SerializedName("years_code") val yearsCode: Double,
        val ones: List<Int>,
        val years: Double,
        val ignored: List<String>
    )

    private val model = TreeModel.read(File("src/play/assets/model.pfm").readBytes())
    private val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
    private val golden =
        Gson().fromJson(File("src/test/resources/encoder_golden_play.json").readText(), Golden::class.java)
    private val encoder = ProfileEncoder(model.columns, catalog)
    private val yearsAt = model.columns.indexOf("YearsCode")

    private fun expectedRow(p: GoldenProfile) = DoubleArray(model.columns.size).also { row ->
        p.ones.forEach { row[it] = 1.0 }
        row[yearsAt] = p.years
    }

    @Test
    fun everyGoldenProfileEncodesLikeTheServer() {
        assertEquals(model.columns, golden.columns)
        assertEquals(200, golden.profiles.size)
        val out = DoubleArray(model.columns.size)
        for ((i, p) in golden.profiles.withIndex()) {
            val ignored = encoder.encodeAnswers(p.answers, p.yearsCode, out)
            assertArrayEquals("profile $i: ${p.answers}", expectedRow(p), out, 0.0)
            assertEquals("profile $i ignored", p.ignored, ignored)
        }
    }

    @Test
    fun theGoldenSetCoversTheSpecialCases() {
        val profiles = golden.profiles
        assertEquals(listOf("Supabase"), golden.twice)
        assertTrue(profiles.any { it.answers.isEmpty() })
        assertTrue(profiles.any { "Not a real skill" in it.ignored })
        assertTrue(profiles.any { "EdLevel" !in it.answers && model.columns.indexOf("EdLevel_Unknown") in it.ones })
        assertEquals(setOf(0.0, 50.0, 60.0), profiles.map { it.yearsCode }.filter { it in setOf(0.0, 50.0, 60.0) }.toSet())
        assertEquals(listOf(50.0), profiles.filter { it.yearsCode == 60.0 }.map { it.years })
        assertTrue(profiles.any { p -> p.answers.count { (_, v) -> "Supabase" in v } == 2 })
    }

    @Test
    fun aProfileEncodesAsTheRequestTheAppSendsToday() {
        val profiles = listOf(
            Profile("bach", 3, linkedSetOf("Python", "SQL", "Supabase", "Docker")),
            Profile(null, 0, emptySet()),
            Profile("other", 55, linkedSetOf("Kotlin", "Not in the catalog")),
            Profile("sec", 12, catalog.categories.flatMap { c -> c.options.take(5).map { it.name } }.toSet())
        )
        val direct = DoubleArray(model.columns.size)
        val viaRequest = DoubleArray(model.columns.size)
        for (p in profiles) {
            encoder.encode(p, direct)
            val request = p.toRequest(catalog)
            encoder.encodeAnswers(request.answers, request.yearsCode.toDouble(), viaRequest)
            assertArrayEquals(p.toString(), viaRequest, direct, 0.0)
            assertTrue(direct.none { it.isNaN() })
            assertTrue(direct.all { it == 0.0 || it == 1.0 || it == direct[yearsAt] })
        }
    }

    @Test
    fun supabaseSetsBothOfItsColumns() {
        val indices = encoder.featureIndices("Supabase")
        assertEquals(setOf("DatabaseHaveWorkedWith_Supabase", "PlatformHaveWorkedWith_Supabase"),
            indices.map { model.columns[it] }.toSet())
        val out = DoubleArray(model.columns.size)
        encoder.encode(Profile("bach", 2, setOf("Supabase")), out)
        indices.forEach { assertEquals(1.0, out[it], 0.0) }
        assertEquals(1, encoder.featureIndices("Python").size)
        assertEquals(0, encoder.featureIndices("Not a real skill").size)
    }

    @Test
    fun noEducationEncodesAsUnknownAndYearsAreClipped() {
        val out = DoubleArray(model.columns.size)
        encoder.encode(Profile(null, 60, emptySet()), out)
        assertEquals(1.0, out[model.columns.indexOf("EdLevel_Unknown")], 0.0)
        assertEquals(50.0, out[yearsAt], 0.0)
        assertEquals(51.0, out.sum(), 0.0)                // EdLevel_Unknown and years, nothing else
    }

    @Test
    fun aSkillTheModelNoLongerKnowsIsIgnored() {
        // A catalog option whose column the model lacks (a retrain dropped it) is ignored, never an error.
        val ghostCatalog = SkillCatalog(
            """{"model_version":"x","train_rows":1,"categories":[{"key":"lang","options":[
               {"name":"Python","columns":["LanguageHaveWorkedWith"]},
               {"name":"Ghost","columns":["LanguageHaveWorkedWith"]}]}]}"""
        )
        val ghostEncoder = ProfileEncoder(model.columns, ghostCatalog)
        assertEquals(0, ghostEncoder.featureIndices("Ghost").size)
        val withGhost = DoubleArray(model.columns.size)
        val without = DoubleArray(model.columns.size)
        ghostEncoder.encode(Profile("bach", 4, setOf("Python", "Ghost")), withGhost)
        ghostEncoder.encode(Profile("bach", 4, setOf("Python")), without)
        assertArrayEquals(without, withGhost, 0.0)
    }

    @Test
    fun anUnrecognisedModelColumnFailsAtConstruction() {
        // Want columns are known since the wants model (WantsProfileEncoderTest); a count column or any other is not.
        for (extra in listOf("n_all", "LanguageWantsToUse_Python", "Mystery")) {
            val e = assertThrows(IllegalArgumentException::class.java) {
                ProfileEncoder(model.columns + extra, catalog)
            }
            assertTrue("$extra: ${e.message}", e.message!!.contains(extra))
        }
    }

    @Test
    fun columnsWithoutYearsOrUnknownEducationAreRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            ProfileEncoder(model.columns.filter { it != "YearsCode" }, catalog)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ProfileEncoder(model.columns.filter { it != "EdLevel_Unknown" }, catalog)
        }
    }

    @Test
    fun aProfileWithoutYearsIsRefusedAsTheRequestIs() {
        assertThrows(IllegalArgumentException::class.java) {
            encoder.encode(Profile("bach", null, setOf("Python")), DoubleArray(model.columns.size))
        }
    }

    @Test
    fun theOutputArrayMustFitTheModel() {
        assertThrows(IllegalArgumentException::class.java) { encoder.encode(Profile("bach", 1, emptySet()), DoubleArray(3)) }
    }
}
