package ke.ac.strathmore.pathfinder.data

import java.io.File
import java.io.IOException
import ke.ac.strathmore.pathfinder.data.engine.MatchEngine
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The one seam both models go through: RemoteMatcher (study) and LocalMatcher (play). */
class MatcherTest {

    private val catalog = SkillCatalog(File("src/main/assets/skill_catalog.json").readText())
    private val modelBytes = File("src/play/assets/model.pfm").readBytes()
    private val factsJson = File("src/play/assets/family_facts.json").readText()
    private val calibration = Calibration(File("src/play/assets/calibration.json").readText())
    private val profile = Profile("some", 2, linkedSetOf("Python", "SQL", "JavaScript", "MySQL"))

    private fun engine(withCatalog: SkillCatalog = catalog): MatchEngine =
        loadEngine({ modelBytes }, { factsJson }, withCatalog, calibration)

    // --- remote: a pure pass-through to RecommendClient ---

    private lateinit var server: MockWebServer

    @Before
    fun start() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    @Test
    fun theRemoteMatcherReturnsExactlyWhatTheClientReturnsForTheSameRequest() = runBlocking {
        val body = """{"model_version":"v","recommendations":[
            {"career":"Data/AI","match_score":64.4,"reasons":["Python"]},
            {"career":"Web Developer","match_score":21.6}]}"""
        repeat(2) { server.enqueue(MockResponse().setResponseCode(200).setBody(body)) }
        val client = RecommendClient(server.url("/").toString(), catalog)
        val direct = client.recommend(profile)
        val viaMatcher = RemoteMatcher(client).recommend(profile)
        assertEquals(direct, viaMatcher)
        assertEquals(server.takeRequest().body.readUtf8(), server.takeRequest().body.readUtf8())
    }

    // --- local ---

    @Test
    fun theLocalMatcherGivesTheEnginesMatch() = runBlocking {
        val result = LocalMatcher(engine()).recommend(profile)
        assertEquals(engine().match(profile), result)
        assertEquals("2026-12-22-hgb-plain-tau-2023-26-allq-thin1", result.modelVersion)
        assertEquals(6, result.recommendations.size)
    }

    @Test
    fun aDamagedOrMissingModelFileIsReportedAsModelUnavailable() {
        assertThrows(ModelUnavailableException::class.java) {
            loadEngine({ modelBytes.copyOf(100) }, { factsJson }, catalog, calibration)
        }
        assertThrows(ModelUnavailableException::class.java) {
            loadEngine({ throw IOException("no such asset") }, { factsJson }, catalog, calibration)
        }
        assertThrows(ModelUnavailableException::class.java) {
            loadEngine({ modelBytes }, { "{not json" }, catalog, calibration)
        }
    }

    /** Review focus 1: a stored run whose skills the current model lacks still opens and re-runs. */
    @Test
    fun aStoredRunWithSkillsTheModelLacksOpensAndReRuns() = runBlocking {
        // "Ghost" is in this catalog but the model has no column for it (a retrain dropped it); "Gone" is in neither.
        val ghostCatalog = SkillCatalog(
            """{"model_version":"x","train_rows":1,"categories":[{"key":"lang","options":[
               {"name":"Python","columns":["LanguageHaveWorkedWith"]},
               {"name":"SQL","columns":["LanguageHaveWorkedWith"]},
               {"name":"Ghost","columns":["LanguageHaveWorkedWith"]}]}]}"""
        )
        val stored = encodeProfile(Profile("bach", 4, linkedSetOf("Python", "Ghost", "Gone", "SQL")))
        val reopened = decodeProfile(stored, ghostCatalog)
        assertEquals(setOf("Python", "Ghost", "SQL"), reopened.skills)

        val matcher = LocalMatcher(engine(ghostCatalog))
        val rerun = matcher.recommend(reopened)
        assertEquals(6, rerun.recommendations.size)
        assertEquals(matcher.recommend(Profile("bach", 4, linkedSetOf("Python", "SQL"))), rerun)
    }

    // --- what the flavour switch changes ---

    @Test
    fun theLocalMatcherShowsEachStepAsItHappensAndTheRemoteOneHoldsIt() {
        assertEquals(0L, minStepMsFor(local = true))
        assertEquals(400L, minStepMsFor(local = false))
    }

    @Test
    fun theSwitchFollowsTheBuildConfigField() {
        assertEquals(ke.ac.strathmore.pathfinder.BuildConfig.MATCHER == MATCHER_LOCAL, matchingIsLocal)
        assertTrue(ke.ac.strathmore.pathfinder.BuildConfig.MATCHER in setOf(MATCHER_LOCAL, MATCHER_REMOTE))
    }
}
