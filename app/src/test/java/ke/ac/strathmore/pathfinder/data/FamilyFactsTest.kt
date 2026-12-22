package ke.ac.strathmore.pathfinder.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyFactsTest {

    private val json = """
        {"model_version":"v1","survey_years":[2025,2024],"families":{
          "Data/AI":{"train_n":120,"options":{
            "LanguageHaveWorkedWith_Python":{"share":0.8,"lift":0.3},
            "DatabaseHaveWorkedWith_Supabase":{"share":0.02,"lift":-0.01},
            "PlatformHaveWorkedWith_Supabase":{"share":0.07,"lift":0.004},
            "MiscTechHaveWorkedWith_NumPy":{"share":null,"lift":0.0}}},
          "Web Developer":{"train_n":900,"options":{
            "LanguageHaveWorkedWith_Python":{"share":0.4,"lift":-0.1}}}}}
    """.trimIndent()

    private val python = SkillOption("Python", columns = listOf("LanguageHaveWorkedWith"))
    private val supabase = SkillOption("Supabase", columns = listOf("DatabaseHaveWorkedWith", "PlatformHaveWorkedWith"))
    private val numpy = SkillOption("NumPy", columns = listOf("MiscTechHaveWorkedWith"))
    private val cobol = SkillOption("COBOL", columns = listOf("LanguageHaveWorkedWith"))

    @Test
    fun readsTheFileHeaderAndEachFamilysTrainingRows() {
        val facts = FamilyFacts(json)
        assertEquals("v1", facts.modelVersion)
        assertEquals(listOf(2025, 2024), facts.surveyYears)
        assertEquals(120, facts.trainRows("Data/AI"))
        assertEquals(900, facts.trainRows("Web Developer"))
        assertNull(facts.trainRows("Game/Graphics"))
    }

    @Test
    fun anOptionTakesItsLargestShareAndLiftOverItsColumns() {
        val facts = FamilyFacts(json)
        assertEquals(FamilyFacts.Fact(0.8, 0.3), facts.fact("Data/AI", python))
        assertEquals(FamilyFacts.Fact(0.07, 0.004), facts.fact("Data/AI", supabase))
        assertEquals(FamilyFacts.Fact(0.4, -0.1), facts.fact("Web Developer", python))
    }

    @Test
    fun aMissingEntryOrANullShareCountsAsZero() {
        val facts = FamilyFacts(json)
        assertEquals(FamilyFacts.Fact(0.0, 0.0), facts.fact("Data/AI", numpy))
        assertEquals(FamilyFacts.Fact(0.0, 0.0), facts.fact("Data/AI", cobol))
        assertEquals(FamilyFacts.Fact(0.0, 0.0), facts.fact("Game/Graphics", python))
    }

    /**
     * The play flavour's file comes from the on-device pair, whose two models train on the same 134,013 rows (2023 to
     * 2026), so one file serves both; it names whichever of the two was exported last.
     */
    @Test
    fun theExportedFileCoversEveryFamilyAndCatalogOption() {
        val facts = FamilyFacts(File("src/play/assets/family_facts.json").readText())
        val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
        val pair = listOf("calibration.json", "calibration_wants.json")
            .map { Calibration(File("src/play/assets/$it").readText()).modelVersion }
        assertTrue(facts.modelVersion in pair)
        assertEquals(listOf(2026, 2025, 2024, 2023), facts.surveyYears)
        val families = listOf("Data/AI", "DevOps/Cloud", "Game/Graphics", "Mobile Developer", "Systems/Embedded",
            "Web Developer")
        assertEquals(134_013, families.sumOf { facts.trainRows(it)!! })
        val pythonForData = facts.fact("Data/AI", catalog.option("Python")!!)
        assertTrue(pythonForData.share > 0.5 && pythonForData.lift > 0)
    }
}
