package ke.ac.strathmore.pathfinder.data

import java.io.File
import ke.ac.strathmore.pathfinder.data.engine.TreeModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The play flavour's two models: model.pfm scores a profile without wants, model_wants.pfm one with at least one
 * (the skip rule), each with its own calibration file; and runs saved before wants existed read back with none.
 */
class TwoModelTest {

    private val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
    private val factsJson = File("src/play/assets/family_facts.json").readText()
    private val calibration = Calibration(File("src/play/assets/calibration.json").readText())
    private val wantsCalibration = Calibration(File("src/play/assets/calibration_wants.json").readText())
    private val baseBytes = File("src/play/assets/model.pfm").readBytes()
    private val wantsBytes = File("src/play/assets/model_wants.pfm").readBytes()

    private var wantsLoads = 0
    private fun matcher(withWantsModel: Boolean = true) = LocalMatcher(
        loadBase = { loadEngine({ baseBytes }, { factsJson }, catalog, calibration) },
        loadWants = if (withWantsModel) {
            { wantsLoads++; loadEngine({ wantsBytes }, { factsJson }, catalog, wantsCalibration) }
        } else {
            null
        }
    )

    private val skills = linkedSetOf("Python", "SQL", "JavaScript", "MySQL")
    private val noWants = Profile("some", 2, skills)
    private val withWants = Profile("some", 2, skills, linkedSetOf("Rust", "Kotlin"))

    @Test
    fun theSkipRuleNeedsAWantsModelAndAtLeastOneWant() {
        assertFalse(usesWantsModel(noWants, hasWantsModel = true))
        assertTrue(usesWantsModel(withWants, hasWantsModel = true))
        assertFalse(usesWantsModel(withWants, hasWantsModel = false))
    }

    @Test
    fun aProfileWithoutWantsIsScoredByTheNoWantsModelWhichLoadsAlone() = runBlocking {
        val m = matcher()
        val result = m.recommend(noWants)
        assertEquals(calibration.modelVersion, result.modelVersion)
        assertEquals(0, wantsLoads)
    }

    @Test
    fun aProfileWithWantsIsScoredByTheWantsModel() = runBlocking {
        val m = matcher()
        val result = m.recommend(withWants)
        assertEquals(wantsCalibration.modelVersion, result.modelVersion)
        assertNotEquals(m.recommend(noWants).recommendations, result.recommendations)
        m.recommend(withWants)
        assertEquals("the wants model loads once", 1, wantsLoads)
    }

    @Test
    fun withoutAWantsModelWantsAreIgnored() = runBlocking {
        val m = matcher(withWantsModel = false)
        assertEquals(m.recommend(noWants), m.recommend(withWants))
    }

    @Test
    fun liveScoresFollowTheSameRule() = runBlocking {
        val m = matcher()
        assertEquals(m.engineFor(withWants).scores(withWants), m.scores(withWants))
        assertEquals(m.engine.scores(noWants), m.scores(noWants))
    }

    @Test
    fun theFamilyPageAndPlannerGetTheEngineThatScoresTheProfile() = runBlocking {
        // The Planner promises that Done moves the match by the gain it showed, so it must plan on the model that
        // will score the next run.
        val m = matcher()
        assertEquals(wantsCalibration.modelVersion, m.withEngine(withWants) { it.modelVersion })
        assertEquals(calibration.modelVersion, m.withEngine(noWants) { it.modelVersion })
    }

    @Test
    fun withWantsAPlannerStopMovesTheMatchByTheGainItShowed() = runBlocking {
        // Done adds the skill ticked (Profile.withSkill), so the gain on screen has to count its want as well.
        val m = matcher()
        val (plan, base) = m.withEngine(withWants) { it.plan(withWants, "Data/AI") to it.scores(withWants) }
        assertTrue(plan.isNotEmpty())
        var profile = withWants
        for (step in plan) {
            profile = profile.withSkill(step.skill)
            assertEquals(step.skill, step.scoreAfter, m.scores(profile).getValue("Data/AI"), 1e-9)
        }
        val first = m.withEngine(withWants) { it.gains(withWants, "Data/AI") }.first()
        val after = m.scores(withWants.withSkill(first.skill)).getValue("Data/AI")
        assertEquals(first.points, after - base.getValue("Data/AI"), 1e-9)
    }

    @Test
    fun eachCalibrationFileNamesTheModelItShipsWith() {
        assertEquals(TreeModel.read(baseBytes).version, calibration.modelVersion)
        assertEquals(TreeModel.read(wantsBytes).version, wantsCalibration.modelVersion)
        assertEquals(5, calibration.bySkillCount.size)
        assertEquals(5, wantsCalibration.bySkillCount.size)
        assertTrue(calibration.setThreshold != null && wantsCalibration.setThreshold != null)
    }

    @Test
    fun anOlderRunWithoutWantsReadsBackWithNoneAndIsScoredByTheNoWantsModel() = runBlocking {
        // A run stored before wants existed: no "wants" key at all.
        val stored = """{"educationId":"some","years":2,"skills":["Python","SQL","JavaScript","MySQL"]}"""
        val reopened = decodeProfile(stored, catalog)
        assertEquals(emptySet<String>(), reopened.wants)
        assertEquals(noWants, reopened)
        assertEquals(calibration.modelVersion, matcher().recommend(reopened).modelVersion)
    }

    @Test
    fun aRunWithoutWantsIsStoredExactlyAsBefore() {
        assertEquals("""{"educationId":"some","years":2,"skills":["Python","SQL","JavaScript","MySQL"]}""",
            encodeProfile(noWants))
    }

    @Test
    fun wantsSurviveTheStoredRunAndUnknownOnesAreDropped() {
        assertEquals(withWants, decodeProfile(encodeProfile(withWants), catalog))
        val ghost = decodeProfile(encodeProfile(withWants.copy(wants = linkedSetOf("Rust", "Gone"))), catalog)
        assertEquals(setOf("Rust"), ghost.wants)
    }

    @Test
    fun theCalibrationOfARunIsTheOneOfTheModelThatScoredIt() {
        val c = Calibrations(calibration, wantsCalibration, "catalog-model")
        assertEquals(wantsCalibration, c.forVersion(wantsCalibration.modelVersion))
        assertEquals(calibration, c.forVersion(calibration.modelVersion))
        assertEquals(calibration, c.forVersion("2026-10-13-hgb-sqrt-2023-25-allq"))
        assertEquals(calibration, c.forVersion(null))
    }

    @Test
    fun withoutAWantsFileEveryRunUsesTheOneCalibration() {
        val c = Calibrations(calibration, Calibration(""), "catalog-model")
        assertEquals(calibration, c.forVersion(wantsCalibration.modelVersion))
        assertEquals(calibration, c.forProfile(withWants))
    }
}
