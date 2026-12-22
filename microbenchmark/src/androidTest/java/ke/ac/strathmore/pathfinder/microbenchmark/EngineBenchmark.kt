package ke.ac.strathmore.pathfinder.microbenchmark

import android.content.Context
import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ke.ac.strathmore.pathfinder.data.Calibration
import ke.ac.strathmore.pathfinder.data.LocalMatcher
import ke.ac.strathmore.pathfinder.data.Profile
import ke.ac.strathmore.pathfinder.data.SkillCatalog
import ke.ac.strathmore.pathfinder.data.engine.MatchEngine
import ke.ac.strathmore.pathfinder.data.engine.ProfileEncoder
import ke.ac.strathmore.pathfinder.data.engine.TreeModel
import ke.ac.strathmore.pathfinder.data.loadEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The on-device engine on the phone, with the play flavour's two models. Budgets (track X, E5; F 0.1): load under
 * 50 ms, one match under 1 ms (20 ms at most), gains under 20 ms, a five-step plan under 100 ms, the Skills re-score
 * under 8 ms. A load here reads an asset the page cache already holds, so it is a warm load.
 */
@RunWith(AndroidJUnit4::class)
class EngineBenchmark {
    @get:Rule
    val rule = BenchmarkRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().context
    private val catalog = SkillCatalog(asset("skill_catalog.json"))
    private val calibration = Calibration(asset("calibration.json"))
    private val wantsCalibration = Calibration(asset("calibration_wants.json"))
    private val engine = engine(MODEL)
    private val wantsEngine = engine(MODEL_WANTS)
    private val top = engine.scores(PROFILE).maxBy { it.value }.key

    @Test
    fun loadModel() = rule.measureRepeated { TreeModel.read(bytes(MODEL)) }

    @Test
    fun loadWantsModel() = rule.measureRepeated { TreeModel.read(bytes(MODEL_WANTS)) }

    /** What the first match pays: the model, the encoder, the family facts and the calibration. */
    @Test
    fun loadEngine() = rule.measureRepeated { engine(MODEL) }

    @Test
    fun loadWantsEngine() = rule.measureRepeated { engine(MODEL_WANTS) }

    @Test
    fun encode() {
        val model = TreeModel.read(bytes(MODEL))
        val encoder = ProfileEncoder(model.columns, catalog)
        val row = DoubleArray(model.columns.size)
        rule.measureRepeated { encoder.encode(PROFILE, row) }
    }

    /** One match: six families scored, ranked and given their three reasons (leave-one-out effects). */
    @Test
    fun match() = rule.measureRepeated { engine.match(PROFILE) }

    @Test
    fun matchWithWants() = rule.measureRepeated { wantsEngine.match(PROFILE_WITH_WANTS) }

    /** Six scores, no reasons: what the Skills strip and the Planner ask for. */
    @Test
    fun scores() = rule.measureRepeated { engine.scores(PROFILE) }

    @Test
    fun effects() = rule.measureRepeated { engine.effects(PROFILE, top) }

    /** Every candidate's gain for the closest family (the limit only cuts the sorted list). */
    @Test
    fun gains() = rule.measureRepeated { engine.gains(PROFILE, top, limit = Int.MAX_VALUE) }

    @Test
    fun plan() = rule.measureRepeated { engine.plan(PROFILE, top, steps = PLAN_STEPS) }

    /**
     * The Skills screen's live re-score after a pick, as it runs there: LocalMatcher.scores (Dispatchers.Default, the
     * engine's lock) from the main-safe caller, alternating a fourth pick on and off.
     */
    @Test
    fun skillsRescorePerPick() {
        val matcher = LocalMatcher(engine)
        val picks = listOf(PROFILE.copy(skills = PROFILE.skills - "Java"), PROFILE)
        var i = 0
        rule.measureRepeated { runBlocking { matcher.scores(picks[i++ and 1]) } }
        assertEquals(engine.families.size, runBlocking { matcher.scores(PROFILE) }.size)
    }

    private fun engine(asset: String): MatchEngine = loadEngine(
        modelBytes = { bytes(asset) },
        factsJson = { asset(FACTS) },
        catalog = catalog,
        calibration = if (asset == MODEL_WANTS) wantsCalibration else calibration
    )

    private fun bytes(name: String): ByteArray = context.assets.open(name).use { it.readBytes() }

    private fun asset(name: String): String = context.assets.open(name).bufferedReader().use { it.readText() }

    private companion object {
        const val MODEL = "model.pfm"
        const val MODEL_WANTS = "model_wants.pfm"
        const val FACTS = "family_facts.json"
        const val PLAN_STEPS = 5

        /** A typical student: at university, two years of coding, six common languages. */
        val PROFILE = Profile(
            educationId = "some",
            years = 2,
            skills = setOf("Python", "JavaScript", "SQL", "HTML/CSS", "Java", "TypeScript")
        )
        val PROFILE_WITH_WANTS = PROFILE.copy(wants = setOf("Kotlin", "Docker", "PostgreSQL"))
    }
}
